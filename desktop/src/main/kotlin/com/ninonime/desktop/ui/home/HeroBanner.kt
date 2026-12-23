package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.grabX
import com.ninonime.desktop.ui.common.rememberPointerParallax
import com.ninonime.desktop.ui.common.trackPointer
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs

private const val TURN_MS = 7000

/**
 * Banner rekomendasi dengan tiga lapis yang bergerak berbeda kecepatan: latar buram paling lambat, sampul di tengah, teks paling dekat.
 * Bisa digenggam dan digeser ke samping. [scrolled] = jarak gulir halaman (dp). Berganti sendiri selama jendelanya dipakai dan banner
 * tidak disentuh kursor; sisa waktunya terlihat di penanda. [onShow] melaporkan judul yang tampil (untuk cahaya latar halaman).
 */
@Composable
fun HeroBanner(items: List<Anime>, scrolled: () -> Float, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit, onShow: (Anime) -> Unit = {}) {
    val m = LocalMetrics.current
    val layout = remember(m, items.size) { HeroLayout(m, items.size) }
    var turn by rememberSaveable { mutableIntStateOf(0) }
    val at = turn.mod(items.size)
    val pointer = rememberPointerParallax()
    val scope = rememberCoroutineScope()
    val active = LocalWindowInfo.current.isWindowFocused
    val fill = remember(turn) { Animatable(0f) }
    val pull = remember { Animatable(0f) }
    LaunchedEffect(items[at].id) { onShow(items[at]) }
    LaunchedEffect(turn, active, pointer.inside) {
        if (!active || pointer.inside || items.size < 2) return@LaunchedEffect
        fill.animateTo(1f, tween(((1 - fill.value) * TURN_MS).toInt(), easing = LinearEasing))
        while (scrolled() > 200f) delay(600)
        turn++
    }
    Box(
        Modifier.fillMaxWidth().height(layout.height.dp).clipToBounds().trackPointer(pointer)
            .grabX(items.size, onMove = { dx -> scope.launch { pull.snapTo(pull.value + dx) } }, onEnd = { v ->
                val far = pull.value
                if (items.size > 1 && (abs(far) > 90.dp.value * m.width / 900f || abs(v) > 700f)) turn += if (if (abs(v) > 700f) v < 0 else far < 0) 1 else -1
                scope.launch { pull.animateTo(0f, spring(dampingRatio = .8f, stiffness = 180f)) }
            }),
    ) {
        HeroBackdrop(items[at].cover, layout, pointer, scrolled)
        HeroCovers(items, at, layout, pointer, scrolled, { pull.value }) { i -> if (i == at) onOpen(items[i]) else turn += (i - at).mod(items.size) }
        HeroText(items[at], layout, pointer, scrolled, onPlay, onOpen)
        if (items.size > 1) HeroDots(
            items.size, at, { fill.value },
            Modifier.zIndex(60f).graphicsLayer { translationY = (scrolled() * .22f).dp.toPx(); alpha = (1f - scrolled() / 520f).coerceIn(0f, 1f) }.align(if (m.compact) Alignment.BottomCenter else Alignment.BottomStart).padding(start = if (m.compact) 0.dp else (m.pad - 4).dp, bottom = if (m.compact) 2.dp else (layout.height * .055f).dp),
        ) { i -> turn += i - at }
    }
}
