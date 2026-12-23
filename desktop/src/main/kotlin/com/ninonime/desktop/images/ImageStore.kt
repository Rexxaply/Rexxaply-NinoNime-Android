package com.ninonime.desktop.images

import androidx.compose.ui.graphics.ImageBitmap
import com.ninonime.app.data.source.hdCoverUrl
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.put

/** Pintu tunggal gambar untuk semua layar. Permintaan yang sama dari beberapa kartu hanya dikerjakan sekali. */
object ImageStore {
    @Volatile var fetch: ImageFetch = NetFetch
    private val memory = ImageMemory(140L * 1024 * 1024)
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // mengurai gambar memakan prosesor: dua sekaligus, supaya menggulir tetap lancar selama banyak sampul datang
    private val decoding = Dispatchers.Default.limitedParallelism(2)
    private val running = ConcurrentHashMap<String, Deferred<ImageBitmap?>>()
    private val steps = intArrayOf(120, 180, 260, 360, 520, 760, 1100, 1600, 2200)

    /** Dibulatkan ke beberapa ukuran tetap, supaya mengubah ukuran jendela tidak membuat bitmap baru terus. */
    private fun step(width: Int) = steps.firstOrNull { it >= width } ?: steps.last()
    private fun key(url: String, width: Int) = "${step(width)}|$url"
    private fun softKey(url: String) = "buram|$url"

    fun trim(to: Long) = memory.trim(to)
    fun cached(url: String, width: Int): ImageBitmap? = memory.get(key(url, width))
    fun cachedSoft(url: String): ImageBitmap? = memory.get(softKey(url))

    suspend fun load(url: String, width: Int): ImageBitmap? = once(key(url, width)) { source(url, width >= 200)?.let { withContext(decoding) { ImageDecoder.decode(it, step(width)) } } }
    suspend fun soft(url: String): ImageBitmap? = once(softKey(url)) { source(url, false)?.let { withContext(decoding) { ImageDecoder.blurred(it) } } }

    /** Versi beresolusi tinggi dicoba dulu untuk sampul besar; tidak ada → alamat aslinya. */
    private suspend fun source(url: String, hd: Boolean): ByteArray? {
        val big = if (hd) hdCoverUrl(url) else url
        return (if (big != url) fetch.bytes(big) else null) ?: fetch.bytes(url)
    }

    private suspend fun once(key: String, make: suspend () -> ImageBitmap?): ImageBitmap? {
        memory.get(key)?.let { return it }
        val job = running.computeIfAbsent(key) {
            scope.async(start = CoroutineStart.LAZY) {
                try { runCatching { make() }.getOrNull()?.also { memory.put(key, it) } } finally { running.remove(key) }
            }
        }
        return job.await()
    }
}
