package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.ScaleFactor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.source.drama.DramaCovers
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.images.edged
import com.ninonime.desktop.images.rememberMotion
import com.ninonime.desktop.theme.Nn

/** Bitmap untuk [url] pada lebar [width] dp. Saat ukurannya berganti, gambar lama tetap tampil sampai yang baru siap. */
@Composable
fun rememberImage(url: String, width: Float): State<ImageBitmap?> {
    val px = (width * LocalDensity.current.density).toInt()
    val state = remember(url) { mutableStateOf(ImageStore.cached(url, px)) }
    LaunchedEffect(url, px) { if (url.isNotEmpty()) ImageStore.load(url, px)?.let { state.value = it } ?: DramaCovers.failed(url) }
    return state
}

@Composable
fun rememberSoft(url: String): State<ImageBitmap?> {
    val state = remember(url) { mutableStateOf(ImageStore.cachedSoft(url)) }
    LaunchedEffect(url) { if (url.isNotEmpty() && state.value == null) state.value = ImageStore.soft(url).also { if (it == null) DramaCovers.failed(url) } }
    return state
}

/**
 * Sampul yang selalu tampil utuh. Gambar yang perbandingannya beda dari tempatnya tidak dipotong: sisanya diisi versi buram
 * gambar itu sendiri. Beda tipis (sampul MyAnimeList 0,71 di kartu 0,67) dipaskan saja supaya tidak ada garis di tepinya.
 */
@Composable
fun Cover(url: String, desc: String?, width: Float, modifier: Modifier = Modifier) {
    val img by rememberImage(url, width)
    val shown by animateFloatAsState(if (img != null) 1f else 0f, tween(260))
    Box(modifier.background(Nn.S2), contentAlignment = Alignment.Center) {
        val b = img
        if (b == null) Ic("image", size = 26.dp, tint = Nn.Line)
        else Box(Modifier.fillMaxSize().graphicsLayer { alpha = shown }) {
            // latar buram hanya digambar bila gambarnya memang menyisakan ruang
            BoxWithConstraints(Modifier.fillMaxSize()) { if (!NearFit.fills(b.width, b.height, constraints.maxWidth, constraints.maxHeight)) SoftBackdrop(url, Modifier.fillMaxSize()) }
            Image(b, desc, Modifier.fillMaxSize(), contentScale = NearFit, filterQuality = FilterQuality.Medium)
        }
    }
}

internal fun isGif(url: String) = url.substringBefore('?').endsWith(".gif", true)

/** Seperti [Cover], tetapi GIF bergerak selama [move] dan gambarnya selalu memenuhi tempatnya. */
@Composable
internal fun MovingCover(url: String, width: Float, move: Boolean, modifier: Modifier = Modifier) {
    val still by rememberImage(url, width)
    val now by rememberMotion(if (move && isGif(url)) url else "", move)
    (now ?: still)?.let { Image(edged(it, FilterQuality.Medium), null, modifier, contentScale = ContentScale.Crop) }
}

internal object NearFit : ContentScale {
    fun fills(w: Int, h: Int, toW: Int, toH: Int): Boolean { val x = toW.toFloat() / w; val y = toH.toFloat() / h; return maxOf(x, y) / minOf(x, y) <= SLACK }

    override fun computeScaleFactor(srcSize: Size, dstSize: Size): ScaleFactor {
        val x = dstSize.width / srcSize.width; val y = dstSize.height / srcSize.height
        val fit = minOf(x, y)
        return if (maxOf(x, y) / fit <= SLACK) ScaleFactor(x, y) else ScaleFactor(fit, fit)
    }

    private const val SLACK = 1.08f
}

/** Versi buram dari sampul, memenuhi tempatnya (latar banner dan sela di tepi sampul). */
@Composable
fun SoftBackdrop(url: String, modifier: Modifier = Modifier) {
    val soft by rememberSoft(url)
    soft?.let { Image(it, null, modifier, contentScale = ContentScale.Crop, filterQuality = FilterQuality.High) }
}
