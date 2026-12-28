package com.ninonime.desktop.pemutar

import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.common.Toasts
import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentLinkedQueue
import java.util.concurrent.Executors

/**
 * Server kecil untuk uji: /contoh.mp4 (bisa digeser), /sub.srt, /lagu.ogg, /kunci.ogg (hanya untuk User-Agent "UA Lagu", seperti googlevideo),
 * /film.m3u8 dan /film.ts (1920x800, hanya untuk [FILM], seperti CDN drama), /sub.vtt, dan alamat lain yang selalu menjawab 403.
 */
class VideoServer : AutoCloseable {
    private val video = VideoServer::class.java.getResourceAsStream("/contoh.mp4")!!.readBytes()
    private val song = VideoServer::class.java.getResourceAsStream("/uji/lagu.ogg")!!.readBytes()
    private val sub = "1\n00:00:00,200 --> 00:06:30,000\nIni contoh subtitle.\n".toByteArray()
    private val film = VideoServer::class.java.getResourceAsStream("/uji/film.ts")!!.readBytes()
    private val list = "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:4\n#EXTINF:4.0,\nfilm.ts\n#EXT-X-ENDLIST\n".toByteArray()
    private val vtt = "WEBVTT\n\n00:00:00.100 --> 00:00:03.900\nIni contoh subtitle.\n".toByteArray()
    /** Alamat tambahan milik satu uji. */
    val extra = java.util.concurrent.ConcurrentHashMap<String, ByteArray>()
    /** Alamat dan header tiap permintaan. */
    val seen = ConcurrentLinkedQueue<Pair<String, Map<String, String>>>()
    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool { Thread(it).apply { isDaemon = true } }
        createContext("/") { x ->
            seen += x.requestURI.path to x.requestHeaders.entries.associate { it.key.lowercase() to it.value.first() }
            val body = when (x.requestURI.path) { "/contoh.mp4" -> video; "/sub.srt" -> sub; "/lagu.ogg" -> song; "/kunci.ogg" -> song.takeIf { x.requestHeaders.getFirst("User-Agent") == "UA Lagu" }; "/sub.vtt" -> vtt
                "/film.m3u8", "/film.ts" -> (if (x.requestURI.path.endsWith("ts")) film else list).takeIf { FILM.all { (k, v) -> x.requestHeaders.getFirst(k) == v } }; else -> extra[x.requestURI.path] }
            try {
                if (body == null) x.sendResponseHeaders(403, -1) else {
                    val r = x.requestHeaders.getFirst("Range")?.removePrefix("bytes=")?.split("-")
                    val a = r?.get(0)?.toIntOrNull() ?: 0; val b = r?.getOrNull(1)?.toIntOrNull() ?: body.lastIndex
                    x.responseHeaders.add("Accept-Ranges", "bytes")
                    if (r != null) x.responseHeaders.add("Content-Range", "bytes $a-$b/${body.size}")
                    x.sendResponseHeaders(if (r != null) 206 else 200, (b - a + 1).toLong()); x.responseBody.write(body, a, b - a + 1)
                }
            } catch (_: java.io.IOException) {} finally { x.close() }
        }
        start()
    }
    val base = "http://127.0.0.1:${server.address.port}"
    override fun close() = server.stop(0)

    companion object { val FILM = mapOf("User-Agent" to "UA Film", "Referer" to "https://pemutar.contoh/e/1", "Origin" to "https://pemutar.contoh") }
}

/** Menunggu sampai [ok]; gagal dengan [what] bila lewat waktunya. */
fun waitFor(what: String, seconds: Int = 30, ok: () -> Boolean) {
    val end = System.nanoTime() + seconds * 1_000_000_000L
    while (!ok()) { if (System.nanoTime() > end) throw AssertionError("$what tidak terjadi dalam $seconds detik; ${state()}"); Thread.sleep(40) }
}

/** Keadaan pemutar untuk pesan gagal. */
private fun state() = with(Player) { "$phase, episode $episode, server $server dari ${streams.size} (gagal $failed), $posMs/$durMs ms, melayang $floating; ${Toasts.last}" }
