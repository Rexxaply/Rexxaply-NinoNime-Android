package com.ninonime.app.ui.screens.profile

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Rect
import android.graphics.drawable.Drawable
import android.media.MediaMetadataRetriever
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.platform.LocalContext
import coil.imageLoader
import coil.request.CachePolicy
import coil.request.ImageRequest
import coil.request.SuccessResult
import com.ninonime.app.data.ProfilePalette
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Membaca warna dari banner atau foto. Hasilnya diingat per alamat; gambarnya lewat cache Coil, jadi tidak diunduh dua kali. */
internal object ProfileColors {
    private const val W = 56
    private const val H = 32
    private const val PICTURE = 480
    private val memo = ConcurrentHashMap<String, ProfilePalette.Seed>()

    /** Dipakai selagi gambarnya belum terbaca. */
    val WAITING = ProfilePalette.Seed(0x2A3446, 0x1C2533, 0x8A94A8, false)

    fun known(urls: List<String>) = urls.firstNotNullOfOrNull { memo[it] }

    suspend fun of(ctx: Context, video: String, banner: String, avatar: String): ProfilePalette.Seed {
        for (u in listOf(video, banner, avatar)) {
            if (u.isBlank()) continue
            memo[u]?.let { return it }
            val px = try { if (u == video) frame(u) else image(ctx, u) } catch (e: CancellationException) { throw e } catch (e: Throwable) { null } ?: continue
            withContext(Dispatchers.Default) { ProfilePalette.fromPixels(px) }?.let { memo[u] = it; return it }
        }
        return ProfilePalette.DEFAULT
    }

    /** Gambar untuk alat ambil warna: bingkai [video] bila ada, selain itu [image]. */
    suspend fun picture(ctx: Context, video: String, image: String): Bitmap? = try {
        if (video.isNotBlank()) withContext(Dispatchers.IO) { still(video) { f -> Bitmap.createScaledBitmap(f, PICTURE, (PICTURE * f.height / f.width).coerceAtLeast(1), true).copy(Bitmap.Config.ARGB_8888, false) } }
        else drawable(ctx, image, PICTURE)?.let { d ->
            withContext(Dispatchers.Main.immediate) {
                val h = (PICTURE * d.intrinsicHeight.coerceAtLeast(1) / d.intrinsicWidth.coerceAtLeast(1)).coerceIn(1, PICTURE * 3)
                Bitmap.createBitmap(PICTURE, h, Bitmap.Config.ARGB_8888).also { b -> d.setBounds(0, 0, PICTURE, h); d.draw(Canvas(b)) }
            }
        }
    } catch (e: CancellationException) { throw e } catch (e: Throwable) { null }

    private suspend fun drawable(ctx: Context, url: String, w: Int): Drawable? =
        (ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).size(w).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build()) as? SuccessResult)?.drawable

    private suspend fun image(ctx: Context, url: String): IntArray? {
        val r = ctx.imageLoader.execute(ImageRequest.Builder(ctx).data(url).size(W * 2, H * 2).allowHardware(false).memoryCachePolicy(CachePolicy.DISABLED).build())
        val d = (r as? SuccessResult)?.drawable ?: return null
        return withContext(Dispatchers.Main.immediate) {          // drawable GIF hanya boleh digambar di utas utama
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            d.setBounds(0, 0, W, H); d.draw(Canvas(b)); pixels(b)
        }
    }

    private suspend fun frame(url: String): IntArray? = withContext(Dispatchers.IO) {
        still(url) { f ->
            val b = Bitmap.createBitmap(W, H, Bitmap.Config.ARGB_8888)
            Canvas(b).drawBitmap(f, null, Rect(0, 0, W, H), android.graphics.Paint(android.graphics.Paint.FILTER_BITMAP_FLAG)); pixels(b)
        }
    }

    /** Satu bingkai di detik pertama video. */
    private fun <T> still(url: String, use: (Bitmap) -> T): T? {
        val m = MediaMetadataRetriever()
        try {
            m.setDataSource(url, HashMap<String, String>())
            return m.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let(use)
        } finally { runCatching { m.release() } }
    }

    private fun pixels(b: Bitmap) = IntArray(b.width * b.height).also { b.getPixels(it, 0, b.width, 0, 0, b.width, b.height) }
}

@Composable
internal fun rememberImageSeed(video: String, banner: String, avatar: String): ProfilePalette.Seed {
    val ctx = LocalContext.current.applicationContext
    val first = listOf(video, banner, avatar).filter { it.isNotBlank() }
    val seed by produceState(ProfileColors.known(first.take(1)) ?: if (first.isEmpty()) ProfilePalette.DEFAULT else ProfileColors.WAITING, video, banner, avatar) {
        value = ProfileColors.of(ctx, video, banner, avatar)
    }
    return seed
}
