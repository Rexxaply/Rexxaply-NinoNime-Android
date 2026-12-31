package com.ninonime.desktop.ui.common

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ninonime.desktop.layout.Fit
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

private const val EDGE = 8f      // ruang supaya kartu tepi yang membesar saat disorot tidak terpotong

/**
 * Baris kartu yang bisa digenggam lalu digeser, digulir (roda mendatar atau trackpad), atau dipindah dengan panah yang muncul saat didekati.
 * Isinya selalu bilangan bulat kartu ([fit]) dan berhenti tepat di tepi kartu. Kartu masuk bergantian saat barisnya pertama kali terlihat.
 */
@Composable
fun <T> DragRow(name: String, items: List<T>, fit: Fit, id: (T) -> Any, modifier: Modifier = Modifier, list: LazyListState = rememberLazyListState(), card: @Composable (T, Int) -> Unit) {
    val m = LocalMetrics.current
    val scope = rememberCoroutineScope()
    val step = with(LocalDensity.current) { (fit.width + m.gap).dp.toPx() }
    val glide = remember(list, scope, step) { RowGlide(list, scope) { step } }
    val src = remember { MutableInteractionSource() }
    val near = src.hovered()
    val enter = rememberEnter(name)
    Box(modifier.fillMaxWidth().hoverable(src)) {
        LazyRow(
            Modifier.fillMaxWidth().padding(horizontal = (m.pad - EDGE).dp).grabX(glide, glide::hold, glide::move, glide::release), list,
            contentPadding = PaddingValues(horizontal = EDGE.dp), horizontalArrangement = Arrangement.spacedBy(m.gap.dp),
        ) {
            items(items.size, key = { id(items[it]) }) { i ->
                Box(Modifier.width(fit.width.dp).graphicsLayer {
                    val p = enter(minOf(i, fit.count))
                    alpha = p; translationX = (1 - p) * 46.dp.toPx(); scaleX = .94f + .06f * p; scaleY = scaleX
                }) { card(items[i], i) }
            }
        }
        if (!m.compact) {
            Arrow(near && list.canScrollBackward, "back", "Geser $name ke kiri", Alignment.CenterStart) { glide.jump(-fit.count) }
            Arrow(near && list.canScrollForward, "chev", "Geser $name ke kanan", Alignment.CenterEnd) { glide.jump(fit.count) }
        }
    }
}

@Composable
internal fun BoxScope.Arrow(shown: Boolean, icon: String, desc: String, side: Alignment, onClick: () -> Unit) = AnimatedVisibility(
    shown, Modifier.align(side).zIndex(2f).padding(horizontal = (LocalMetrics.current.pad * .3f).coerceAtLeast(4f).dp),
    enter = fadeIn(tween(160)) + scaleIn(initialScale = .7f), exit = fadeOut(tween(120)) + scaleOut(targetScale = .7f),
) { IconBtn(icon, desc, Modifier.background(Nn.Bg.copy(alpha = .86f), CircleShape), size = 46.dp, onClick = onClick) }

/** Kemajuan animasi masuk (0..1) untuk kartu ke-i; hanya diputar sekali per baris, tidak diulang saat kembali ke halamannya. */
@Composable
fun rememberEnter(key: String): (Int) -> Float {
    var done by rememberSaveable(key) { mutableStateOf(false) }
    val t = remember(key) { Animatable(if (done) 99f else 0f) }
    LaunchedEffect(key) { if (!done) { done = true; t.animateTo(20f, tween(2000, easing = LinearEasing)); t.snapTo(99f) } }
    // satu kartu butuh 4 satuan (±400 md), kartu berikutnya menyusul 0,6 satuan
    return { i -> ((t.value - i * .6f) / 4f).coerceIn(0f, 1f).let { 1 - (1 - it) * (1 - it) * (1 - it) } }
}
