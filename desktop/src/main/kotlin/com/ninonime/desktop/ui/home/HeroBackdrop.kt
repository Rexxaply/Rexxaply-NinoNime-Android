package com.ninonime.desktop.ui.home

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.ui.common.PointerParallax
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.SoftBackdrop

/** Lapis paling belakang: sampul buram memenuhi banner, memudar ke warna halaman di bawah dan ke sisi teks. */
@Composable
fun HeroBackdrop(cover: String, layout: HeroLayout, pointer: PointerParallax, scrolled: () -> Float) {
    Box(Modifier.fillMaxSize().graphicsLayer {
        val p = pointer.now
        scaleX = 1.12f; scaleY = 1.16f
        translationX = -16.dp.toPx() * p.x; translationY = -10.dp.toPx() * p.y + (scrolled() * .42f).dp.toPx()
    }) { Crossfade(cover, animationSpec = tween(800)) { SoftBackdrop(it, Modifier.fillMaxSize()) } }
    if (!layout.m.compact) Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(0f to Nn.Bg.copy(alpha = .84f), .45f to Nn.Bg.copy(alpha = .58f), 1f to Nn.Bg.copy(alpha = .28f))))
    else Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .35f)))
    Box(Modifier.fillMaxSize().background(Brush.verticalGradient(.5f to Color.Transparent, 1f to Nn.Bg)))
}
