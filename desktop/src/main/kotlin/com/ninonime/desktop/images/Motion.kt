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
import com.ninonime.app.data.source.SourceHttp
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.Codec
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ColorType
import org.jetbrains.skia.Data
import org.jetbrains.skia.Image
import org.jetbrains.skia.ImageInfo

/**
 * WebP bergerak (bingkai avatar, nameplate, efek profil). Bingkainya diurai satu per satu selagi diputar, bukan sekaligus:
 * satu bingkai avatar berisi 48 gambar, jadi menyimpannya utuh memakan 12 MB per avatar.
 */
object Motion {
    private const val MAX = 12L * 1024 * 1024
    private val work = Dispatchers.Default.limitedParallelism(2)
    private val stills = object : LinkedHashMap<String, ImageBitmap>(64, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ImageBitmap>?) = size > 120 }

    internal fun still(key: String): ImageBitmap? = synchronized(stills) { stills[key] }

    /** Isi [key]: berkas di dalam aplikasi ("bingkai/…") atau alamat https, yang disimpan di cache gambar. */
    private suspend fun bytes(key: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!key.startsWith("http")) return@withContext Motion::class.java.getResourceAsStream("/$key")?.use { it.readBytes() }
        ImageDisk.read(key) ?: runCatching {
            SourceHttp.imageClient.newCall(Request.Builder().url(key).build()).execute().use { r -> if (r.isSuccessful && (r.body?.contentLength() ?: 0) <= MAX) r.body?.bytes() else null }
        }.getOrNull()?.also { ImageDisk.write(key, it) }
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
                        do for (i in 0 until maxOf(1, count)) {
                            coroutineContext.ensureActive()
                            val from = System.nanoTime()
                            // tiap gambar menumpuk di atas sebelumnya; bila tidak bisa, diurai dari awal
                            if (i == 0) c.readPixels(b, 0) else runCatching { c.readPixels(b, i, i - 1) }.getOrElse { c.readPixels(b, i) }
                            b.notifyPixelsChanged()
                            val now = Image.makeFromBitmap(b).use { it.toComposeImageBitmap() }
                            if (i == 0) synchronized(stills) { stills.getOrPut(key) { now } }
                            show(now)
                            if (!move || count <= 1) return@withContext
                            delay((times[i].duration.coerceIn(16, 1000) - (System.nanoTime() - from) / 1_000_000).coerceAtLeast(4))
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
