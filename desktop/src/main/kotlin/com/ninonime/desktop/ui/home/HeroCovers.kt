package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.ui.common.PointerParallax
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.press

/** Lapis tengah: sampul utama dan sampul berikutnya, semuanya utuh. Klik sampul lain untuk memajukannya, klik yang utama membuka Info. */
@Composable
fun HeroCovers(items: List<Anime>, at: Int, layout: HeroLayout, pointer: PointerParallax, scrolled: () -> Float, pull: () -> Float, onPick: (Int) -> Unit) {
    items.forEachIndexed { i, a -> key(a.id) { HeroCover(a, (i - at).mod(items.size), items.size, layout, pointer, scrolled, pull) { onPick(i) } } }
}

@Composable
private fun HeroCover(a: Anime, d: Int, total: Int, layout: HeroLayout, pointer: PointerParallax, scrolled: () -> Float, pull: () -> Float, onClick: () -> Unit) {
    val spot = layout.spot(d)
    // hanya pergantian sampul yang dianimasikan; saat jendela diubah ukurannya letaknya langsung mengikuti
    val move = tween<Float>(750, easing = CubicBezierEasing(.32f, .72f, 0f, 1f))
    val origin = remember(layout) { d }
    val moved = remember(layout) { booleanArrayOf(false) }.also { if (d != origin) it[0] = true }[0]
    val spec = if (moved) move else snap()
    val x by animateFloatAsState(spot.x, spec)
    val scale by animateFloatAsState(spot.scale, spec)
    val alpha by animateFloatAsState(if (spot.visible) 1f else 0f, tween(500))
    if (!spot.visible && alpha == 0f) return
    val shape = RoundedCornerShape((layout.coverW * .07f).coerceIn(14f, 30f).dp)
    val src = remember { MutableInteractionSource() }
    val near = if (d == 0) 1f else .5f
    Box(Modifier.zIndex((total - d).toFloat()).size(layout.coverW.dp, layout.coverH.dp).graphicsLayer {
        val p = pointer.now
        transformOrigin = TransformOrigin(0f, 1f)
        this.alpha = alpha; scaleX = scale; scaleY = scale
        translationX = x.dp.toPx() + 18.dp.toPx() * near * p.x + pull() * (if (d == 0) .55f else .3f)
        translationY = layout.top.dp.toPx() + 9.dp.toPx() * near * p.y + (scrolled() * .12f * near).dp.toPx()
        cameraDistance = 22f * density
        rotationY = 6f * p.x + (pull() / size.width.coerceAtLeast(1f) * 10f).coerceIn(-14f, 14f); rotationX = -4f * p.y
        shadowElevation = (if (d == 0) 14.dp else 6.dp).toPx(); this.shape = shape
    }.press(src, shape, spot.visible, onClick = onClick)) {
        Cover(a.cover, if (d == 0) "Info ${a.title}" else "Tampilkan ${a.title}", layout.coverW, Modifier.fillMaxSize())
    }
}
