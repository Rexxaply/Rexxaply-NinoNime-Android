package com.ninonime.app.data.download

import java.util.Locale

/**
 * Logika murni (tanpa API Android) untuk memasangkan berkas subtitle softsub hasil ekstrak Batch Offline
 * (`.ass`/`.ssa`/`.srt`/`.vtt`) ke episode video offline berdasarkan nomor episode pada nama berkas.
 *
 * Nama berkas subtitle dari paket Kusonime umumnya seperti `[Kusonime] Judul BD - 01.ass` atau
 * `[Kusonime] Judul BD - 12 END.ass`; sumber lain bisa memakai `S01E05`, `Episode 3`, `Ep07`, atau `Judul 01`.
 * Angka resolusi/tahun/bracket/kodek diabaikan dan rentang multi-episode (`01-12`) tidak dipasangkan
 * supaya tidak salah menempel ke episode terakhir saja.
 */
object OfflineSubtitleMatch {
    private val SXX_EXX_RE = Regex("""(?i)(?:^|[^a-z0-9])S\d{1,2}\s*[._ -]?\s*E(?:P)?\s*(\d{1,4})(?![0-9])""")
    private val EP_MARKER_RE = Regex("""(?i)(?:^|[^a-z0-9])(?:episode|eps|ep)\s*[-_.]?#?\s*(\d{1,4})(?![0-9])""")
    private val RANGE_RE = Regex("""(?<!\d)(\d{1,4})\s*[-~–—]\s*(\d{1,4})(?!\d)""")
    private val RES_RE = Regex("""(?i)(?<![a-z0-9])(?:2160|1440|1080|720|480|360|240)p(?![a-z0-9])""")
    private val YEAR_RE = Regex("""(?<!\d)(?:19|20)\d{2}(?!\d)""")
    private val SEASON_RE = Regex("""(?i)(?<![a-z0-9])S\d{1,2}(?![a-z0-9])""")
    private val NOISE_RE = Regex(
        """(?i)(?<![a-z0-9])(?:v\d+|x264|x265|h264|h265|10bit|8bit|aac|flac|hevc|avc|mp4|mkv|webm|bd|bdrip|webrip|bluray|sub|subs|font|fontsubs|end|final)(?![a-z0-9])""",
    )
    private val BRACKET_RE = Regex("""\[[^\]]*]|\([^)]*\)|\{[^}]*\}""")
    private val NUM_RE = Regex("""(?<!\d)(\d{1,3})(?!\d)""")
    private val SUB_EXTS = setOf("ass", "ssa", "srt", "vtt")

    private fun extOf(name: String): String =
        name.replace('\\', '/').substringAfterLast('/').substringAfterLast('.', "").lowercase(Locale.ROOT)

    /** Nomor episode dari nama berkas subtitle; null bila bukan subtitle, tidak dikenali, atau berupa rentang multi-episode. */
    fun episodeOf(fileName: String): Int? {
        if (extOf(fileName) !in SUB_EXTS) return null
        val base = fileName.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.')
        if (base.isBlank()) return null
        SXX_EXX_RE.find(base)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { return if (it > 0) it else null }
        }
        EP_MARKER_RE.find(base)?.let { m ->
            m.groupValues[1].toIntOrNull()?.let { return if (it > 0) it else null }
        }
        var t = RES_RE.replace(base, " ")
        t = SEASON_RE.replace(t, " ")
        t = NOISE_RE.replace(t, " ")
        t = BRACKET_RE.replace(t, " ")
        t = YEAR_RE.replace(t, " ")
        // Rentang seperti "01-12" atau "01~12" = satu berkas untuk banyak episode: jangan dipasangkan ke satu episode.
        if (RANGE_RE.containsMatchIn(t)) return null
        val nums = NUM_RE.findAll(t).mapNotNull { it.groupValues[1].toIntOrNull() }.filter { it > 0 }.toList()
        return nums.lastOrNull()
    }

    /** Bahasa dari akhiran nama berkas subtitle (mis. `.id.ass`, `.en.srt`); kosong bila tidak ada petunjuk. */
    fun languageOf(fileName: String): String {
        val base = fileName.replace('\\', '/').substringAfterLast('/').substringBeforeLast('.').lowercase(Locale.ROOT)
        val tokens = base.split(Regex("""[^a-z]+""")).filter { it.isNotEmpty() }
        return when {
            tokens.any { it in setOf("id", "ind", "indo", "indonesia", "indonesian") } -> "id"
            tokens.any { it in setOf("en", "eng", "english") } -> "en"
            else -> ""
        }
    }

    /** Label trek subtitle untuk pemutar, mis. "Softsub (Indonesia)" atau "Softsub". */
    fun labelOf(fileName: String): String = when (languageOf(fileName)) {
        "id" -> "Softsub (Indonesia)"
        "en" -> "Softsub (English)"
        else -> "Softsub"
    }

    private fun extRank(name: String): Int = when (extOf(name)) {
        "ass" -> 0
        "ssa" -> 1
        "srt" -> 2
        "vtt" -> 3
        else -> 9
    }

    /**
     * Petakan nama berkas subtitle ke nomor episode video yang tersedia.
     * [episodes] = nomor episode yang benar-benar ada offline; subtitle di luar daftar ini diabaikan.
     * Tiap daftar diurutkan: `.ass` dulu, lalu `.ssa`, `.srt`, `.vtt`, lalu nama.
     */
    fun match(subtitles: List<String>, episodes: Collection<Int>): Map<Int, List<String>> {
        val known = episodes.toSet()
        if (known.isEmpty() || subtitles.isEmpty()) return emptyMap()
        val grouped = sortedMapOf<Int, MutableList<String>>()
        for (name in subtitles) {
            val ep = episodeOf(name) ?: continue
            if (ep !in known) continue
            grouped.getOrPut(ep) { ArrayList() }.add(name)
        }
        return grouped.mapValues { (_, names) ->
            names.sortedWith(compareBy<String> { extRank(it) }.thenBy { it.lowercase(Locale.ROOT) })
        }
    }
}
