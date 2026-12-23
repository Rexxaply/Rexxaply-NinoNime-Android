package com.ninonime.desktop.music

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.MusicConfig
import com.ninonime.app.data.Supa
import com.ninonime.desktop.platform.Dirs
import com.ninonime.desktop.player.MpvRun
import java.io.File
import java.security.MessageDigest
import java.util.Locale
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Lagu profil di disk: diunduh sekali, lalu potongan yang diputar diubah jadi suara mentah (16-bit, stereo) oleh mpv. */
internal object SongFiles {
    const val RATE = 44_100
    /** Byte per satu sampel kiri dan kanan. */
    const val FRAME = 4
    const val CLIP_MS = 30_000
    private const val MAX = 9_000_000L
    private const val KEEP = 20
    private val dir by lazy { File(Dirs.cache, "musik").apply { mkdirs() } }
    private val one = Mutex()
    /** Hanya suara, dan hanya berkas lokal: daftar putar atau alamat di dalam berkasnya tidak pernah dibuka. */
    private val SAFE = listOf("--no-video", "--demuxer-lavf-o=protocol_whitelist=[file],format_whitelist=[mp3,mov,mp4,m4a,ogg,wav,aac]")
    // alamat yang sama dengan yang diterima server (supabase/nn-profile-music.sql)
    private val ITUNES = Regex("https://(audio-ssl\\.itunes\\.apple\\.com|a[0-9]+\\.phobos\\.apple\\.com|[a-z0-9-]+\\.mzstatic\\.com)/\\S+")
    /** Mengunduh isi sebuah alamat; diganti saat pengujian. */
    @Volatile var fetch: (String) -> ByteArray = ::download

    val ready get() = MpvRun.ready
    /** Unggahan sendiri, bukan pratinjau iTunes. */
    fun own(url: String) = url.startsWith("${MusicConfig.PUBLIC_BASE}/m/")
    fun allowed(url: String) = own(url) || ITUNES.matches(url)

    suspend fun file(url: String): File = withContext(Dispatchers.IO) {
        if (!allowed(url)) throw ApiError("Alamat lagunya tidak dikenal.")
        val to = File(dir, MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })
        one.withLock {
            if (to.isFile) to.setLastModified(System.currentTimeMillis())
            else {
                val part = File(dir, "${to.name}.sementara")
                try { part.writeBytes(fetch(url)); if (!part.renameTo(to)) throw ApiError("Lagunya belum bisa disimpan.") } finally { part.delete() }
                dir.listFiles().orEmpty().sortedByDescending { it.lastModified() }.drop(KEEP).forEach { it.delete() }
            }
        }
        to
    }

    /** Paling lama 30 detik mulai [startMs]. */
    suspend fun clip(f: File, startMs: Int): ByteArray = withContext(Dispatchers.IO) {
        val out = File.createTempFile("lagu", ".pcm", dir)
        try {
            val args = SAFE + listOf("--start=${sec(startMs)}", "--length=${sec(CLIP_MS)}", "--audio-samplerate=$RATE", "--audio-channels=stereo", "--audio-format=s16", "--ao=pcm", "--ao-pcm-waveheader=no", "--ao-pcm-file=${out.path}")
            if (!MpvRun.run(25, args, f) || out.length() < FRAME * 1024) throw ApiError("Lagu tidak bisa dibaca.")
            out.readBytes().let { it.copyOf(it.size / FRAME * FRAME) }
        } finally { out.delete() }
    }
    suspend fun clip(url: String, startMs: Int): ByteArray = clip(file(url), startMs)

    /** Panjang seluruh lagunya, milidetik. */
    suspend fun length(f: File): Long {
        val text = MpvRun.log(20, SAFE + listOf("--ao=null", "--length=0.05", "--term-playing-msg=NN|\${=duration}"), f)
        return LENGTH.findAll(text).lastOrNull()?.let { (it.groupValues[1].toDouble() * 1000).toLong() }?.takeIf { it > 0 } ?: throw ApiError("Lagu tidak bisa dibaca.")
    }

    fun size(): Long = dir.listFiles().orEmpty().sumOf { it.length() }
    fun clear() { dir.listFiles().orEmpty().forEach { it.delete() } }

    private fun sec(ms: Int) = "%.3f".format(Locale.ROOT, ms / 1000.0)
    private val LENGTH = Regex("NN\\|([0-9.]+)")

    private fun download(url: String): ByteArray = Supa.http.newBuilder().callTimeout(60, TimeUnit.SECONDS).build().newCall(Request.Builder().url(url).build()).execute().use { r ->
        val body = r.body
        if (!r.isSuccessful || body == null || body.contentLength() > MAX) throw ApiError("Lagunya belum bisa dimuat.")
        body.source().run { request(MAX + 1); if (buffer.size > MAX) throw ApiError("Lagunya terlalu besar."); buffer.readByteArray() }
    }
}
