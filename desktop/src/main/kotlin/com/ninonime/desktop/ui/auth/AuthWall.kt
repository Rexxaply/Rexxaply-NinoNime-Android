package com.ninonime.desktop.ui.auth

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.AuthLayout
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.NearFit
import com.ninonime.desktop.ui.common.PointerParallax
import com.ninonime.desktop.ui.common.rememberImage

private const val RATIO = .69f

/**
 * Dinding sampul anime yang miring dan bergerak pelan, kolom berselang naik dan turun, dan ikut bergeser dengan kursor.
 * Terang di tepi jendela dan gelap di tengah, supaya kartu masuk tetap jelas. Berhenti bergerak saat jendelanya tidak dipakai.
 */
@Composable
fun AuthWall(covers: List<String>, layout: AuthLayout, pointer: PointerParallax) {
    val shown by animateFloatAsState(if (covers.isEmpty()) 0f else 1f, tween(1400))
    val drift = remember { mutableFloatStateOf(0f) }      // dp yang sudah ditempuh; dibaca saat menggambar saja
    val active = LocalWindowInfo.current.isWindowFocused
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        var last = withFrameNanos { it }
        while (true) withFrameNanos { drift.floatValue += (it - last) / 1e9f * 11f; last = it }
    }
    Box(Modifier.fillMaxSize().clipToBounds().background(Nn.Bg), contentAlignment = Alignment.Center) {
        if (covers.isNotEmpty()) Row(
            Modifier.requiredWidth((layout.columns * (layout.poster + AuthLayout.GAP)).dp).requiredHeight((layout.height * 1.5f + layout.width * .3f).dp).graphicsLayer {
                alpha = shown; rotationZ = -11f
                translationX = -22.dp.toPx() * pointer.now.x; translationY = -14.dp.toPx() * pointer.now.y
            },
            horizontalArrangement = Arrangement.spacedBy(AuthLayout.GAP.dp),
        ) { repeat(layout.columns) { c -> WallColumn(columnOf(covers, c, layout.perColumn), c, layout) { drift.floatValue } } }
        Shade()
    }
}

/** Tiap kolom mulai dari sampul yang berbeda, jadi sampul yang sama tidak bersebelahan. */
internal fun columnOf(covers: List<String>, column: Int, count: Int): List<String> = List(count) { covers[(column * 7 + it) % covers.size] }

@Composable
private fun WallColumn(urls: List<String>, index: Int, layout: AuthLayout, drift: () -> Float) {
    val step = layout.poster / RATIO + AuthLayout.GAP
    val round = step * urls.size
    val shape = RoundedCornerShape((layout.poster * .09f).dp)
    Column(
        Modifier.width(layout.poster.dp).wrapContentHeight(Alignment.Top, unbounded = true).graphicsLayer {
            val p = (drift() * (if (index % 3 == 1) 1.25f else 1f) + index * step * .37f) % round
            translationY = (if (index % 2 == 0) -p else p - round).dp.toPx()
        },
        verticalArrangement = Arrangement.spacedBy(AuthLayout.GAP.dp),
    ) { repeat(2) { urls.forEach { u -> Poster(u, layout.poster, Modifier.fillMaxWidth().aspectRatio(RATIO).clip(shape)) } } }
}

@Composable
private fun Poster(url: String, width: Float, modifier: Modifier) {
    val img by rememberImage(url, width)
    Box(modifier.background(Nn.S1)) { img?.let { Image(it, null, Modifier.fillMaxSize(), contentScale = NearFit) } }
}

/** Peneduh: paling gelap di belakang kartu, memudar ke tepi, dengan sedikit cahaya merah dan emas dari logo. */
@Composable
private fun Shade() = Box(Modifier.fillMaxSize().drawBehind {
    drawRect(Nn.Bg.copy(alpha = .44f))
    drawRect(Brush.radialGradient(0f to Nn.Bg.copy(alpha = .9f), .55f to Nn.Bg.copy(alpha = .55f), 1f to Nn.Bg.copy(alpha = 0f), center = center, radius = size.maxDimension * .62f))
    drawRect(Brush.radialGradient(listOf(Nn.Red.copy(alpha = .20f), Nn.Red.copy(alpha = 0f)), center.copy(x = 0f, y = size.height), size.maxDimension * .55f))
    drawRect(Brush.radialGradient(listOf(Nn.Gold.copy(alpha = .10f), Nn.Gold.copy(alpha = 0f)), center.copy(x = size.width, y = 0f), size.maxDimension * .45f))
})
