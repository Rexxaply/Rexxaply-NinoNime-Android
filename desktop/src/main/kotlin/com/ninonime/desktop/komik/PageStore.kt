package com.ninonime.desktop.komik

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import com.ninonime.desktop.images.Pixels
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Satu halaman komik siap tampil. Halaman panjang (manhwa) dipotong mendatar, karena kartu grafis tidak menerima satu gambar setinggi itu. */
class PageImage(val width: Int, val height: Int, val slices: List<ImageBitmap>) {
    val ratio get() = width.toFloat() / height
    internal val bytes get() = width.toLong() * height * 4
}

/** Memuat dan mengingat halaman yang sedang dibaca. */
object PageStore {
    private const val SLICE = 2048
    private const val MAX_BYTES = 240L * 1024 * 1024
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private val gate = Semaphore(5)
    private val decoding = Dispatchers.Default.limitedParallelism(2)
    private val running = ConcurrentHashMap<String, Deferred<PageImage?>>()
    private val memory = LinkedHashMap<String, PageImage>(32, .75f, true)
    private var size = 0L
    /** Diganti gambar buatan saat uji. */
    internal var fetch: (String) -> ByteArray? = ComicFetch::page

    /** Lebar dibulatkan supaya menggeser ukuran jendela tidak mengurai ulang terus. */
    private fun step(px: Int) = ((px + 199) / 200 * 200).coerceIn(400, 2400)
    private fun key(url: String, px: Int) = "${step(px)}|$url"

    fun cached(url: String, px: Int): PageImage? = synchronized(memory) { memory[key(url, px)] }

    suspend fun load(url: String, px: Int): PageImage? {
        val k = key(url, px)
        cached(url, px)?.let { return it }
        return running.computeIfAbsent(k) {
            scope.async(start = CoroutineStart.LAZY) {
                try { gate.withPermit { fetch(url) }?.let { b -> withContext(decoding) { runCatching { decode(b, step(px)) }.getOrNull() } }?.also { put(k, it) } } finally { running.remove(k) }
            }
        }.await()
    }

    private fun put(k: String, p: PageImage) = synchronized(memory) {
        memory.put(k, p)?.let { size -= it.bytes }; size += p.bytes
        val i = memory.entries.iterator()
        while (size > MAX_BYTES && i.hasNext()) { val e = i.next(); if (e.key != k) { size -= e.value.bytes; i.remove() } }
    }

    fun clear() = synchronized(memory) { memory.clear(); size = 0 }

    internal fun decode(b: ByteArray, width: Int): PageImage = Pixels.open(b, Pixels.PAGE).use { img ->
        // tidak pernah diperbesar di sini; layar yang lebih lebar memperbesarnya saat menggambar
        val w = min(width, img.width); val h = max(1, (img.height.toFloat() * w / img.width).roundToInt())
        val k = img.width.toFloat() / w
        val smooth = FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR)
        PageImage(w, h, (0 until h step SLICE).map { top ->
            val part = min(SLICE, h - top)
            Surface.makeRasterN32Premul(w, part).use { s ->
                s.canvas.drawImageRect(img, Rect.makeXYWH(0f, top * k, w * k, part * k), Rect.makeWH(w.toFloat(), part.toFloat()), smooth, null, true)
                s.makeImageSnapshot().use { it.toComposeImageBitmap() }
            }
        })
    }
}
