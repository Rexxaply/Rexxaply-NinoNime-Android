package com.ninonime.desktop.ui.browse

import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.graphicsLayer
import com.ninonime.desktop.theme.Ornaments
import com.ninonime.desktop.ui.common.PointerParallax

/** Ornamen khas jenisnya di sisi kiri kepala halaman, memudar ke arah kipas sampul dan sedikit bergeser melawan kursor. */
@Composable
internal fun HeaderOrnament(name: String, accent: Color, pointer: PointerParallax, modifier: Modifier = Modifier) {
    val layers = remember(name) { Ornaments.get(name) }
    Spacer(modifier.graphicsLayer {
        compositingStrategy = CompositingStrategy.Offscreen
        translationX = -9f * density * pointer.now.x; translationY = -5f * density * pointer.now.y
    }.drawWithCache {
        val k = size.height / Ornaments.HEIGHT * 1.04f
        val w = Ornaments.WIDTH * k
        val fade = Brush.horizontalGradient(.66f to Color.Black, 1f to Color.Transparent, startX = 0f, endX = w.coerceAtMost(size.width))
        onDrawBehind {
            scale(k, Offset.Zero) { layers.forEach { drawPath(it.path, if (it.accent) accent else Color.White, it.alpha) } }
            drawRect(fade, blendMode = BlendMode.DstIn)
        }
    })
}
