package com.ninonime.desktop.ui.drama

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.BiasAlignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.grabX
import com.ninonime.desktop.ui.common.rememberAutoTurn
import com.ninonime.desktop.ui.common.rememberImage
import com.ninonime.desktop.ui.common.rememberPointerParallax
import com.ninonime.desktop.ui.common.trackPointer
import com.ninonime.desktop.ui.home.HeroDots
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Tinggi banner Drama & Film, termasuk bagian di balik bilah atas. */
internal fun dramaHeroHeight(m: Metrics) = if (m.compact) (m.height * .74f).coerceIn(420f, 640f) else (m.height * .84f).coerceAtMost(m.content * .6f).coerceIn(400f, 1200f)

/**
 * Banner bioskop: adegan filmnya memenuhi lebar halaman sampai ke balik bilah atas, judulnya besar di kiri bawah. Yang tidak punya gambar
 * adegan memakai sampulnya: versi buram sebagai latar, versi utuhnya di kanan.
 */
@Composable
fun DramaHero(items: List<Anime>, scrolled: () -> Float, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val h = dramaHeroHeight(m)
    val pointer = rememberPointerParallax()
    val turn = rememberAutoTurn(items.size, pointer.inside) { scrolled() > 200f }
    val scope = rememberCoroutineScope()
    val pull = remember { Animatable(0f) }
    val a = items[turn.at]
    val px = (m.content * LocalDensity.current.density).toInt()
    // gambar giliran berikutnya disiapkan lebih dulu supaya pergantiannya tidak menampilkan latar kosong
    LaunchedEffect(turn.at) { delay(900); items[(turn.at + 1) % items.size].backdrop.let { if (it.isNotEmpty()) ImageStore.load(it, px) } }
    Box(
        Modifier.fillMaxWidth().height(h.dp).clipToBounds().trackPointer(pointer)
            .grabX(items.size, onMove = { dx -> scope.launch { pull.snapTo(pull.value + dx) } }, onEnd = { v ->
                val far = pull.value
                if (items.size > 1 && (abs(far) > m.width / 10f || abs(v) > 700f)) turn.move(if (if (abs(v) > 700f) v < 0 else far < 0) 1 else -1)
                scope.launch { pull.animateTo(0f, spring(dampingRatio = .85f, stiffness = 200f)) }
            }),
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer {
            val p = pointer.now
            scaleX = 1.03f; scaleY = 1.03f
            translationX = -9.dp.toPx() * p.x + pull.value * .22f; translationY = -6.dp.toPx() * p.y + (scrolled() * .38f).dp.toPx()
        }) { Crossfade(a, animationSpec = tween(700)) { Scene(it) } }
        Shade()
        DramaHeroText(a, h, scrolled, onPlay, onOpen)
        if (items.size > 1) HeroDots(
            items.size, turn.at, { turn.fill },
            Modifier.align(if (m.compact) Alignment.BottomCenter else Alignment.BottomEnd).padding(end = if (m.compact) 0.dp else m.pad.dp, bottom = (if (m.compact) 4f else h * .07f).dp),
        ) { i -> turn.move(i - turn.at) }
    }
}

@Composable
private fun Scene(a: Anime) {
    val m = LocalMetrics.current
    val img by rememberImage(a.backdrop, m.content)
    Box(Modifier.fillMaxSize().background(Nn.S1)) {
        val b = img
        if (b != null) Image(b, null, Modifier.fillMaxSize(), alignment = BiasAlignment(0f, -.4f), contentScale = ContentScale.Crop, filterQuality = FilterQuality.Medium)
        else {
            SoftBackdrop(coverOf(a), Modifier.fillMaxSize())
            if (a.backdrop.isEmpty()) {
                val w = if (m.compact) m.content * .5f else m.content * .19f
                Box(Modifier.align(if (m.compact) BiasAlignment(0f, -.55f) else BiasAlignment(.72f, .05f)).width(w.dp).height((w * 1.5f).dp)) { Cover(coverOf(a), null, w, Modifier.fillMaxSize()) }
            }
        }
    }
}

/** Gelap di sisi tulisan, di balik bilah atas, dan menyatu dengan halaman di bawahnya; sisi kanan gambarnya dibiarkan terang. */
@Composable
private fun Shade() {
    if (!LocalMetrics.current.compact) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Nn.Bg.copy(alpha = .92f), .32f to Nn.Bg.copy(alpha = .62f), .66f to Color.Transparent)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Nn.Bg.copy(alpha = .62f), .2f to Color.Transparent, .55f to Color.Transparent, .84f to Nn.Bg.copy(alpha = .72f), 1f to Nn.Bg)))
}

/** Tempat banner selama dimuat; tingginya sama supaya halaman tidak melompat. */
@Composable
fun DramaHeroSkeleton() = Box(Modifier.fillMaxWidth().height(dramaHeroHeight(LocalMetrics.current).dp).background(Brush.verticalGradient(listOf(Nn.S1, Nn.Bg))))
