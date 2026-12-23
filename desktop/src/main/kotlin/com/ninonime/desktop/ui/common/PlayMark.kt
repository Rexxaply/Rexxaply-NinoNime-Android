package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp

/** Saat kartu disorot: bagian bawahnya menggelap dan tombol putar melenting muncul. */
@Composable
fun BoxScope.PlayMark(shown: Boolean, size: Float = 46f, accent: Color = Color.White) {
    val p by animateFloatAsState(if (shown) 1f else 0f, spring(dampingRatio = .55f, stiffness = 420f))
    if (p < .01f && !shown) return
    Box(Modifier.fillMaxSize().graphicsLayer { alpha = p.coerceIn(0f, 1f) }.background(Brush.verticalGradient(.35f to Color.Transparent, 1f to Color(0xD90B1018))))
    Box(Modifier.align(Alignment.Center).size(size.dp).graphicsLayer { alpha = p.coerceIn(0f, 1f); scaleX = .6f + .4f * p; scaleY = scaleX }.background(accent, CircleShape), Alignment.Center) {
        Box(Modifier.offset(x = 1.5.dp)) { Ic("play", size = (size * .42f).dp, tint = Color(0xFF0B1018)) }
    }
}
