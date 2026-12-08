package com.ninonime.app.data.clip

/**
 * Parser subtitle murni (tanpa API Android) untuk burn-in Clip: WebVTT dan SubRip, geser waktu ke rentang klip, dan
 * pencarian teks yang aktif pada satu waktu. Diuji di jvm-tests (SubtitleCuesTest).
 */
object SubtitleCues {
    /** Satu cue; [startMs]/[endMs] dalam milidetik. */
    data class Cue(val startMs: Long, val endMs: Long, val text: String)

    /** Batas pengaman: berkas subtitle liar tidak boleh membuat memori/CPU membengkak. */
    const val MAX_CUES = 6_000
    const val MAX_TEXT = 300

    private val TIME = Regex("""(?:(\d{1,3}):)?(\d{1,2}):(\d{2})[.,](\d{1,3})""")
    private val ARROW = Regex("""^\s*(\S+)\s*-->\s*(\S+)""")
    private val TAG = Regex("""<[^>]*>""")
    private val ASS = Regex("""\{\\[^}]*\}""")

    /** "01:02:03.450", "02:03,450", "2:03.4" → ms; null bila bukan waktu. Pecahan dibaca sebagai pecahan detik ("4" = 400 ms). */
    fun parseTime(s: String): Long? {
        val m = TIME.matchEntire(s.trim()) ?: return null
        val h = m.groupValues[1].ifEmpty { "0" }.toLong()
        val mi = m.groupValues[2].toLong(); val se = m.groupValues[3].toLong()
        if (mi > 59 || se > 59) return null
        val ms = m.groupValues[4].padEnd(3, '0').take(3).toLong()
        return ((h * 60 + mi) * 60 + se) * 1000 + ms
    }

    private fun clean(raw: String): String {
        var t = TAG.replace(ASS.replace(raw, ""), "")
        t = t.replace("&nbsp;", " ").replace("&lt;", "<").replace("&gt;", ">").replace("&amp;", "&")
            .replace("&lrm;", "").replace("&rlm;", "")
        return t.lines().map { it.trim() }.filter { it.isNotEmpty() }.joinToString("\n").take(MAX_TEXT)
    }

    /** Baca isi `.vtt` atau `.srt` (dikenali dari isinya, bukan ekstensi). Blok rusak dilewati; hasil urut menurut waktu mulai. */
    fun parse(content: String): List<Cue> {
        val text = content.removePrefix("﻿").replace("\r\n", "\n").replace('\r', '\n')
        val out = ArrayList<Cue>()
        for (block in text.split(Regex("\n{2,}"))) {
            if (out.size >= MAX_CUES) break
            val lines = block.trim('\n').split('\n')
            val first = lines.firstOrNull()?.trim().orEmpty()
            if (first.startsWith("NOTE") || first.startsWith("STYLE") || first.startsWith("REGION") || first.startsWith("WEBVTT")) continue
            val ai = lines.indexOfFirst { ARROW.containsMatchIn(it) }
            if (ai < 0) continue
            val m = ARROW.find(lines[ai]) ?: continue
            val s = parseTime(m.groupValues[1]) ?: continue
            val e = parseTime(m.groupValues[2]) ?: continue
            if (e <= s) continue
            val body = clean(lines.drop(ai + 1).joinToString("\n"))
            if (body.isNotEmpty()) out += Cue(s, e, body)
        }
        return out.sortedBy { it.startMs }
    }

    /**
     * Cue yang beririsan dengan [startMs]..[endMs], dengan waktu digeser ke awal klip (`cue - startMs`) dan dipotong ke
     * 0..(endMs-startMs). Cue di luar rentang dibuang; hasil urut menurut waktu mulai.
     */
    fun window(cues: List<Cue>, startMs: Long, endMs: Long): List<Cue> {
        if (endMs <= startMs) return emptyList()
        val len = endMs - startMs
        return cues.filter { it.endMs > startMs && it.startMs < endMs }
            .map { Cue((it.startMs - startMs).coerceAtLeast(0L), (it.endMs - startMs).coerceAtMost(len), it.text) }
            .filter { it.endMs > it.startMs }
            .sortedBy { it.startMs }
    }

    /** Teks yang tampil pada [tMs] (cue yang berimpit digabung per baris); null bila tidak ada. Mulai inklusif, akhir eksklusif. */
    fun textAt(cues: List<Cue>, tMs: Long): String? {
        var one: String? = null; var many: ArrayList<String>? = null
        for (c in cues) {
            if (c.startMs > tMs) break          // cue terurut menurut waktu mulai
            if (tMs < c.endMs) {
                if (one == null) one = c.text
                else (many ?: ArrayList<String>().also { it += one!!; many = it }).add(c.text)
            }
        }
        return many?.joinToString("\n") ?: one
    }
}
