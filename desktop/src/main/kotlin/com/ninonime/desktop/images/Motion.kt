package com.ninonime.desktop.images

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toComposeImageBitmap
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * WebP dan GIF bergerak (bingkai avatar, nameplate, efek profil, foto dan banner GIF). Bingkainya diurai satu per satu selagi diputar, bukan sekaligus:
 * satu bingkai avatar berisi 48 gambar, jadi menyimpannya utuh memakan 12 MB per avatar.
 */
object Motion {
    private const val BIG = 300 * 300
    private val work = Dispatchers.Default.limitedParallelism(2)
    private val stills = object : LinkedHashMap<String, ImageBitmap>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 120 }

    internal fun still(key: String): ImageBitmap? = synchronized(stills) { stills[key] }

    /** Isi [key]: berkas di dalam aplikasi ("bingkai/…") atau alamat https, yang disimpan di cache gambar. */
    private suspend fun bytes(key: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!key.startsWith("http")) return@withContext Motion::class.java.getResourceAsStream("/$key")?.use { it.readBytes() }
        ImageStore.fetch.bytes(key)
    }

    /** Memutar sampai coroutine-nya dibatalkan, atau sekali saja bila [once]. [move] false = hanya gambar pertama. */
    internal suspend fun play(key: String, move: Boolean, once: Boolean, show: (ImageBitmap) -> Unit) {
        if (!move) still(key)?.let { show(it); return }
        val raw = bytes(key) ?: return
        withContext(work) {
            Data.makeFromBytes(raw).use { data ->
                Codec.makeFromData(data).use { c ->
                    Bitmap().use { b ->
                        b.allocPixels(ImageInfo(c.width, c.height, ColorType.N32, ColorAlphaType.PREMUL))
                        val count = c.frameCount; val times = c.framesInfo
                        val ring = if (c.width * c.height > BIG) FrameRing() else null
                        do for (i in 0 until maxOf(1, count)) {
                            coroutineContext.ensureActive()
                            val from = System.nanoTime()
                            // tiap gambar menumpuk di atas sebelumnya; bila tidak bisa, diurai dari awal
                            if (i == 0) c.readPixels(b, 0) else runCatching { c.readPixels(b, i, i - 1) }.getOrElse { c.readPixels(b, i) }
                            b.notifyPixelsChanged()
                            val now = Image.makeFromBitmap(b).use { if (ring != null && i > 0) ring.put(it) else it.toComposeImageBitmap() }
                            if (i == 0) synchronized(stills) { stills.getOrPut(key) { now } }
                            show(now)
                            if (!move || count <= 1) return@withContext
                            // GIF tanpa jeda ditampilkan 100 ms per gambar, sama dengan peramban
                            delay(((if (times[i].duration <= 10) 100 else times[i].duration.coerceIn(16, 1000)) - (System.nanoTime() - from) / 1_000_000).coerceAtLeast(4))
                        } while (!once)
                    }
                }
            }
        }
    }
}

/** Gambar yang sedang tampil dari WebP bergerak [key]. [onEnd] dipanggil setelah [once] selesai. */
@Composable
fun rememberMotion(key: String, move: Boolean, once: Boolean = false, onEnd: () -> Unit = {}): State<ImageBitmap?> {
    val out = remember(key) { mutableStateOf(Motion.still(key)) }
    val end by rememberUpdatedState(onEnd)
    LaunchedEffect(key, move) {
        if (key.isNotEmpty()) runCatching { Motion.play(key, move, once) { out.value = it } }.onFailure { coroutineContext.ensureActive() }
        if (once) end()
    }
    return out
}
