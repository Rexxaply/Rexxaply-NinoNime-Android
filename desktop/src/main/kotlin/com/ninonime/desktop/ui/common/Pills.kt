package com.ninonime.desktop.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn

/** Pilihan saringan yang memakai warna halamannya. Tulisannya putih di atas merah tua, gelap di atas warna yang terang. */
@Composable
fun Pill(text: String, on: Boolean, accent: Color, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (on) accent else if (src.hovered()) Nn.S2 else Nn.S1)
    val color by animateColorAsState(if (!on) Nn.Soft else if (accent == Nn.Red) Color.White else Nn.Bg)
    Box(Modifier.height(38.dp).semantics { selected = on }.press(src, RoundedCornerShape(19.dp), onClick = onClick).background(bg).padding(horizontal = 16.dp), Alignment.Center) {
        Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1)
    }
}
