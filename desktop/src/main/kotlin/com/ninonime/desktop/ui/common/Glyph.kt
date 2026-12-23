package com.ninonime.desktop.ui.common

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Glyphs
import com.ninonime.desktop.theme.Nn

/** Ikon dua warna milik NinoNime PC (lihat [Glyphs]). */
@Composable
fun Glyph(name: String, accent: Color, size: Dp = 24.dp, main: Color = Nn.Tx, modifier: Modifier = Modifier) {
    val layers = remember(name) { Glyphs.get(name) }
    Canvas(modifier.size(size)) { scale(this.size.width / Glyphs.SIZE, Offset.Zero) { layers.forEach { drawPath(it.path, if (it.accent) accent else main) } } }
}
