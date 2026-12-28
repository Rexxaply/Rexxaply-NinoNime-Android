package com.ninonime.desktop.player.mpv

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import java.io.Closeable
import java.io.File
import java.util.UUID
import java.util.concurrent.TimeUnit

sealed interface MpvEvent {
    /** Nilai properti yang diamati berubah. */
    data class Prop(val name: String, val value: JsonElement) : MpvEvent
    /** Server menjawab dan isinya dikenali. */
    data object Opened : MpvEvent
    /** Gambar pertama sudah tampil. */
    data object Picture : MpvEvent
    data object Ended : MpvEvent
    /** [http] = kode penolakan server video, 0 = bukan karena itu. */
    data class Failed(val http: Int) : MpvEvent
    /** Tombol di tampilan pemutar. */
    data class Message(val args: List<String>) : MpvEvent
    /** Proses mpv berhenti di luar kendali. */
    data object Gone : MpvEvent
}

/**
 * Satu proses mpv yang menggambar di [place], dipakai untuk banyak video berturut-turut.
 * Semua fungsinya menunggu jawaban mpv: panggil dari utas latar.
 */
class MpvEngine(bin: File, place: MpvPlace, work: File, proxy: String?, volume: Int, extra: List<String> = emptyList(), private val on: (MpvEvent) -> Unit) : Closeable {
    private val path = Wires.path(UUID.randomUUID().toString())
    private val proc: Process
    private val link: MpvLink
    private val reaper = Thread { proc.destroyForcibly() }

    @Volatile private var closed = false
    @Volatile private var media: Media? = null
    @Volatile private var entry = -1L          // entri mpv yang aktif; kejadian milik entri lama diabaikan
    @Volatile private var opened = false
    @Volatile private var pictured = false
    @Volatile private var http = 0
    @Volatile private var posMs = 0L          // posisi dan panjang terakhir yang dilaporkan mpv, untuk [watchedToEnd]
    @Volatile private var durMs = 0L

    init {
        val args = buildList {
            add(bin.path)
            addAll(listOf(
                "--no-config", "--idle=yes", "--force-window=yes", "--keep-open=no", "--title=NinoNime", "--input-ipc-server=$path", "--ytdl=no", "--load-scripts=no", "--no-terminal",
                "--save-position-on-quit=no", "--osc=no", "--osd-level=0", "--osd-bar=no", "--input-default-bindings=no", "--cursor-autohide=2000",
                "--hwdec=auto-safe", "--cache=yes", "--demuxer-max-bytes=150MiB", "--network-timeout=30", "--sub-auto=no", "--audio-file-auto=no", "--slang=id,ind,in,en", "--sub-font=Plus Jakarta Sans", "--sub-font-size=46", "--volume=$volume",
                // CDN sering menyamarkan segmen sebagai .jpg/.html; berkas lokal tetap dilarang lewat daftar protokol. Jangan menambah "file":
                // playlist dari internet jadi bisa membuka berkas di PC. Video unduhan dibuka mpv sendiri, tidak lewat daftar ini
                "--demuxer-lavf-o=allowed_extensions=ALL,extension_picky=0,protocol_whitelist=[http,https,tls,tcp,crypto,data,httpproxy]",
                "--gpu-shader-cache-dir=${File(work, "shader").apply { mkdirs() }.path}",
            ))
            addAll(place.args)
            if (proxy != null) add("--http-proxy=http://$proxy")
            if (place != MpvPlace.Sound) addAll(MpvSkin.install(File(work, "tampilan")))
            addAll(extra)
        }
        proc = ProcessBuilder(args).redirectErrorStream(true).redirectOutput(ProcessBuilder.Redirect.DISCARD).start()
        Runtime.getRuntime().addShutdownHook(reaper)      // aplikasi berhenti mendadak: mpv tidak boleh tertinggal
        link = try { MpvLink(path, WATCHED, { proc.isAlive }, ::event) { if (!closed) on(MpvEvent.Gone) } } catch (e: Exception) { closed = true; proc.destroyForcibly(); throw e }
        // mpv 0.42+ memakai libcurl yang mengabaikan stream-lavf-o (cookie terikat host); mpv lama tidak mengenal opsi ini
        runCatching { link.cmd("set_property", "curl-enabled", false) }
        if (place is MpvPlace.Floating) runCatching { link.cmd("set_property", "window-corners", "round") }      // Windows 11, mpv 0.38+
    }

    fun load(m: Media, speed: Float, subOff: Boolean) {
        require(playableUrl(m.url)) { "alamat video tidak sah" }
        media = m; entry = -1; opened = false; pictured = false; http = 0; posMs = 0; durMs = 0
        val h = MediaHeaders(m.url, m.headers)
        // semua diisi ulang tiap video (termasuk nilai kosong) supaya header judul sebelumnya tidak terbawa
        set("user-agent", h.agent); set("referrer", h.referer); set("http-header-fields", h.fields); set("stream-lavf-o", if (h.cookies.isEmpty()) emptyMap<String, String>() else mapOf("cookies" to h.cookies))
        set("start", "%.3f".format(java.util.Locale.ROOT, m.startMs.coerceAtLeast(0) / 1000.0)); set("force-media-title", m.title)
        set("speed", speed); set("pause", false); set("sid", "auto"); set("sub-visibility", !subOff)
        link.named(buildMap {
            put("name", "loadfile"); put("url", m.url); put("flags", "replace")
            // tanpa ini alamat HLS tak berakhiran .m3u8 dikira daftar putar biasa; hanya berlaku untuk video ini
            if (m.hls) put("options", mapOf("demuxer-lavf-format" to "hls"))
        })
    }

    fun set(prop: String, value: Any?) { link.cmd("set_property", prop, value) }
    fun run(vararg a: Any?): JsonElement = link.cmd(*a)
    /** Seperti [run], tetapi penolakan mpv diabaikan (mis. geser saat belum ada video). */
    fun tryRun(vararg a: Any?) { try { link.cmd(*a) } catch (_: java.io.IOException) {} }
    /** Menghentikan video tanpa menutup mpv. */
    fun stop() { media = null; entry = -1; opened = false; tryRun("stop") }

    private fun event(o: JsonObject) {
        when (o.text("event")) {
            "property-change" -> {
                val name = o.text("name").orEmpty()
                // setelah videonya habis mpv mengirim nilai kosong: yang terakhir diketahui tetap dipegang
                if (opened && (name == "time-pos" || name == "duration")) o.text("data")?.toDoubleOrNull()?.let { val ms = (it * 1000).toLong(); if (name == "duration") durMs = ms else posMs = ms }
                on(MpvEvent.Prop(name, o["data"] ?: kotlinx.serialization.json.JsonNull))
            }
            "client-message" -> on(MpvEvent.Message((o["args"] as? JsonArray).orEmpty().map { it.jsonPrimitive.contentOrNull.orEmpty() }))
            "log-message" -> HTTP_ERROR.find(o.text("text").orEmpty())?.let { http = it.groupValues[1].toInt() }
            "start-file" -> if (media != null) entry = o["playlist_entry_id"]?.jsonPrimitive?.longOrNull ?: 0
            "file-loaded" -> { opened = true; http = 0; media?.let(::addSubs); on(MpvEvent.Opened) }
            "playback-restart" -> if (opened && !pictured) { pictured = true; on(MpvEvent.Picture) }
            "end-file" -> {
                val id = o["playlist_entry_id"]?.jsonPrimitive?.longOrNull ?: 0; val reason = o.text("reason")
                // "stop"/"redirect" = diganti atau ditutup sengaja; entri lama yang baru selesai tidak boleh menimpa video baru
                if (reason != "eof" && reason != "error" || entry < 0 || entry > 0 && id > 0 && id != entry) return
                // satu subtitle atau potongan video yang ditolak server tidak berarti videonya gagal, asalkan sudah terputar sampai habis
                val fine = reason == "eof" && opened && (http < 400 || watchedToEnd(posMs, durMs))
                entry = -1; opened = false
                on(if (fine) MpvEvent.Ended else MpvEvent.Failed(http))
            }
        }
    }

    private fun addSubs(m: Media) = m.subs.filter { playableUrl(it.url) }.forEach { s ->
        if (m.hls) tryRun("set_property", "demuxer-lavf-format", subFormat(s.url))      // tanpa ini subtitlenya ikut dibaca sebagai HLS
        tryRun("sub-add", s.url, if (s.pick) "select" else "auto", s.label, s.lang)      // subtitle yang gagal dimuat tidak menghentikan video
    }

    override fun close() {
        if (closed) return
        closed = true
        tryRun("quit")
        if (!proc.waitFor(3, TimeUnit.SECONDS)) proc.destroyForcibly()
        link.close()
        runCatching { Runtime.getRuntime().removeShutdownHook(reaper) }
        if (!Wires.windows) File(path).delete()
    }

    companion object {
        private val WATCHED = listOf("time-pos", "duration", "pause", "paused-for-cache", "volume", "speed", "eof-reached", "osd-width", "mute", "track-list", "video-params")
        private val HTTP_ERROR = Regex("HTTP error (\\d{3})", RegexOption.IGNORE_CASE)
        private fun JsonObject.text(k: String) = this[k]?.jsonPrimitive?.contentOrNull
    }
}
