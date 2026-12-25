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
import com.ninonime.desktop.platform.Idle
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
    private val work = Dispatchers.Default.limitedParallelism(2)
    private val stills = ImageMemory(24L * 1024 * 1024)

    internal fun still(key: String): ImageBitmap? = stills.get(key)
    internal fun forget() = stills.trim(0)

    /** Isi [key]: berkas di dalam aplikasi ("bingkai/…") atau alamat https, yang disimpan di cache gambar. */
    private suspend fun bytes(key: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!key.startsWith("http")) return@withContext Motion::class.java.getResourceAsStream("/$key")?.use { it.readBytes() }
        ImageStore.fetch.bytes(key)
    }

    /** Memutar sampai coroutine-nya dibatalkan, atau sekali saja bila [once]. [move] false = hanya gambar pertama. */
    internal suspend fun play(key: String, move: Boolean, once: Boolean, show: (ImageBitmap) -> Unit) {
        if (!move) still(key)?.let { show(it); return }
        // berkas mentahnya tidak dipegang selama diputar: salinannya sudah ada di dalam Data
        val file = bytes(key)?.let { Data.makeFromBytes(it) } ?: return
        withContext(work) {
            file.use { data ->
                Codec.makeFromData(data).use { c ->
                    Pixels.check(c.width, c.height, Pixels.MOVING)
                    Bitmap().use { b ->
                        b.allocPixels(ImageInfo(c.width, c.height, ColorType.N32, ColorAlphaType.PREMUL))
                        val count = c.frameCount; val times = c.framesInfo
                        // tempatnya dipakai bergiliran. Memesan memori baru untuk tiap gambar menumpuk ratusan MB: Java tidak tahu memori di luar
                        // miliknya sudah penuh, jadi lama sekali baru dibersihkan
                        val ring = FrameRing(); var first: ImageBitmap? = null
                        do for (i in 0 until maxOf(1, count)) {
                            Idle.awake()
                            coroutineContext.ensureActive()
                            val from = System.nanoTime()
                            // tiap gambar menumpuk di atas sebelumnya; bila tidak bisa, diurai dari awal
                            if (i == 0) c.readPixels(b, 0) else runCatching { c.readPixels(b, i, i - 1) }.getOrElse { c.readPixels(b, i) }
                            b.notifyPixelsChanged()
                            val now = if (i == 0) first ?: (still(key) ?: Image.makeFromBitmap(b).use { it.toComposeImageBitmap() }.also { stills.put(key, it) }).also { first = it }
                                else Image.makeFromBitmap(b).use(ring::put)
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
