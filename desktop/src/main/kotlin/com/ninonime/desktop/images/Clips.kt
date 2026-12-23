package com.ninonime.desktop.images

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import com.ninonime.app.data.BannerRules
import com.ninonime.app.data.MusicConfig
import com.ninonime.app.data.Supa
import com.ninonime.desktop.platform.Dirs
import com.ninonime.desktop.platform.Idle
import java.io.File
import java.security.MessageDigest
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.coroutines.coroutineContext
import okhttp3.Request

/**
 * Video banner dari HP (paling lama 8 detik). Sekali diunduh, videonya diurai jadi deretan gambar kecil di cache, lalu diputar berulang seperti GIF:
 * jendela mpv tidak bisa memudar dan membulat di dalam kartu, gambar bisa.
 */
internal object Clips {
    private const val FPS = 24
    private const val WIDTH = 720
    private const val KEEP = 8
    private const val MAX = BannerRules.MAX_BYTES + 1_000_000
    private val dir by lazy { File(Dirs.cache, "klip").apply { mkdirs() } }
    private val one = Mutex()
    private val work = Dispatchers.Default.limitedParallelism(1)
    /** Mengunduh video ke sebuah berkas; diganti saat pengujian. */
    @Volatile var fetch: suspend (String, File) -> Boolean = ::download

    fun owns(url: String) = url.startsWith("${MusicConfig.PUBLIC_BASE}/b/")

    /** Gambar-gambar video [url] berurutan; kosong bila videonya belum bisa diambil. */
    suspend fun frames(url: String): List<File> = withContext(Dispatchers.IO) {
        val to = File(dir, MessageDigest.getInstance("SHA-1").digest(url.toByteArray()).joinToString("") { "%02x".format(it) })
        one.withLock {
            if (!to.isDirectory) {
                val video = File(dir, "${to.name}.mp4"); val part = File(dir, "${to.name}.sementara").apply { deleteRecursively() }
                try {
                    if (!VideoTool.ready || !fetch(url, video) || !VideoTool.frames(video, part, FPS, WIDTH, runCatching { VideoTool.probe(video).turn }.getOrDefault(0), 8.6) || !part.renameTo(to)) return@withContext emptyList()
                } finally { video.delete(); part.deleteRecursively() }
                dir.listFiles().orEmpty().filter { it.isDirectory && it != to }.sortedByDescending { it.lastModified() }.drop(KEEP - 1).forEach { it.deleteRecursively() }
            } else to.setLastModified(System.currentTimeMillis())
        }
        list(to)
    }
    fun list(d: File) = d.listFiles().orEmpty().filter { it.name.endsWith(".jpg") }.sortedBy { it.name }

    /** Gambar di detik pertama, sama dengan yang dipakai HP untuk warna profil. */
    suspend fun still(url: String): ByteArray? = frames(url).let { it.getOrNull(FPS) ?: it.lastOrNull() }?.let { f -> withContext(Dispatchers.IO) { runCatching { f.readBytes() }.getOrNull() } }

    fun size(): Long = dir.walk().filter { it.isFile }.sumOf { it.length() }
    fun clear() { dir.listFiles().orEmpty().forEach { it.deleteRecursively() } }

    /** Memutar [files] berulang sampai coroutine-nya dibatalkan. [from] = gambar pertama yang tampil, [at] diberi tahu nomor tiap gambar. */
    suspend fun play(files: List<File>, fps: Int = FPS, from: Int = 0, at: (Int) -> Unit = {}, show: (ImageBitmap) -> Unit) = withContext(work) {
        if (files.isEmpty()) return@withContext
        val ring = FrameRing(); val start = System.nanoTime(); val gap = 1_000_000_000L / fps
        var n = 0L
        while (true) {
            coroutineContext.ensureActive(); Idle.awake()
            val i = ((from + n) % files.size).toInt()
            runCatching { ring.decode(files[i].readBytes()) }.getOrNull()?.let { show(it); at(i) }
            // terlambat (PC sibuk): gambar yang sudah lewat dilompati supaya kecepatannya tetap
            n = maxOf(n + 1, (System.nanoTime() - start) / gap)
            delay(((start + n * gap - System.nanoTime()) / 1_000_000).coerceAtLeast(2))
        }
    }

    private suspend fun download(url: String, to: File): Boolean = withContext(Dispatchers.IO) {
        runCatching {
            Supa.http.newBuilder().callTimeout(3, TimeUnit.MINUTES).build().newCall(Request.Builder().url(url).build()).execute().use { r ->
                val body = r.body
                if (!r.isSuccessful || body == null || body.contentLength() > MAX) false else { to.outputStream().use { o -> body.byteStream().copyTo(o) }; to.length() in 1..MAX }
            }
        }.getOrDefault(false)
    }
}

/** Gambar yang sedang tampil dari video banner [url]; null = belum siap. */
@Composable
internal fun rememberClip(url: String, move: Boolean): State<ImageBitmap?> {
    val out = remember(url) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(url, move) {
        if (url.isEmpty() || !move) return@LaunchedEffect
        val files = Clips.frames(url)
        if (files.isNotEmpty()) Clips.play(files) { out.value = it }
    }
    return out
}
