package com.ninonime.desktop.player.mpv

import java.io.File
import java.net.URI

/** Satu berkas subtitle terpisah; [pick] = langsung dipakai. */
data class MediaSub(val url: String, val label: String, val lang: String, val pick: Boolean)

/** Satu video siap putar. [hls] = alamatnya HLS walau tidak berakhiran `.m3u8`. */
data class Media(val url: String, val headers: Map<String, String>, val title: String, val hls: Boolean = false, val subs: List<MediaSub> = emptyList(), val startMs: Long = 0)

/** Header dipilah menurut cara mpv meneruskannya; aturannya sama dengan penerima Cast (pc/cast/payload.go). */
internal class MediaHeaders(url: String, raw: Map<String, String>) {
    var agent = ""; private set
    var referer = ""; private set
    /** Terikat host video: kalau dikirim sebagai header biasa, cookie ikut ke semua host segmen dan pengalihan. */
    var cookies = ""; private set
    val fields = ArrayList<String>()

    init {
        raw.forEach { (k, v0) ->
            val v = v0.filter { it >= ' ' && it != '\u007f' }.trim(); val name = k.trim()
            if (v.isEmpty() || !NAME.matches(name)) return@forEach
            when (name.lowercase()) {
                "user-agent" -> agent = v
                "referer" -> referer = v
                "cookie" -> cookies = cookiesFor(url, v)
                !in SKIP -> fields += "$name: $v"
            }
        }
    }

    private fun cookiesFor(url: String, cookie: String): String {
        val u = runCatching { URI(url) }.getOrNull() ?: return ""
        val host = u.host ?: return ""
        // ffmpeg baru membandingkan nama host saja, yang lama host:port; yang tidak cocok diabaikannya
        val hosts = if (u.port > 0) listOf(host, "$host:${u.port}") else listOf(host)
        return cookie.split(";").map { it.trim() }.filter { "=" in it }.joinToString("") { c -> hosts.joinToString("") { "$c; path=/; domain=$it\n" } }
    }

    private companion object {
        val NAME = Regex("[A-Za-z0-9!#$%&'*+.^_`|~-]{1,100}")
        /** Diatur sendiri oleh pemutar per permintaan. */
        val SKIP = setOf("host", "connection", "content-length", "transfer-encoding", "te", "trailer", "upgrade", "keep-alive", "range", "accept-encoding", "proxy-authorization", "proxy-connection")
    }
}

/** Hanya http/https: mpv juga mengerti file://, edl://, dan lainnya, yang tidak boleh datang dari sumber. */
fun webUrl(s: String): Boolean = s.length <= 16_384 && s.none { it <= ' ' || it == '\u007f' } && runCatching { URI(s.substringBefore('?').substringBefore('#')).let { (it.scheme == "http" || it.scheme == "https") && it.rawAuthority != null } }.getOrDefault(false)

/** Jalur berkas lokal yang boleh diberikan ke mpv (hanya dari unduhan offline aplikasi, bukan skema URL lain). */
fun localPath(s: String): Boolean = s.isNotBlank() && s.none { it == '\u0000' || it == '\n' || it == '\r' } && runCatching { File(s).isAbsolute }.getOrDefault(false)

/** Alamat video atau subtitle yang boleh dimuat mpv: http/https atau berkas lokal. */
fun playableUrl(s: String): Boolean = webUrl(s) || localPath(s)

/** Menurut akhiran alamat, selain itu WebVTT; sama dengan pemutar di HP. */
internal fun subFormat(url: String): String = url.substringBefore('?').substringBefore('#').lowercase().let { p -> when { p.endsWith(".srt") -> "srt"; p.endsWith(".ass") || p.endsWith(".ssa") -> "ass"; else -> "webvtt" } }

/** Posisi terakhirnya sudah di ujung video: sisa paling banyak 10 detik atau 5% dari panjangnya. Panjang yang belum diketahui = belum. */
internal fun watchedToEnd(posMs: Long, durMs: Long): Boolean = durMs > 0 && posMs >= durMs - maxOf(10_000L, durMs / 20).coerceAtMost(durMs / 2)
