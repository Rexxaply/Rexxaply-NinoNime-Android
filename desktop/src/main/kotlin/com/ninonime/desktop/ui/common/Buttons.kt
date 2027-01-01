package com.ninonime.desktop.ui.common

import androidx.compose.ui.graphics.lerp
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear

private val Round = RoundedCornerShape(14.dp)

/** Tombol merah untuk satu tindakan utama di tiap halaman. */
@Composable
fun MainButton(text: String, modifier: Modifier = Modifier, icon: String? = null, busy: Boolean = false, enabled: Boolean = true, fill: Color = Nn.Red, ink: Color = Color.White, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val on = enabled && !busy
    val bg by animateColorAsState(if (!on) fill.copy(alpha = .45f) else if (!src.hovered()) fill else if (fill == Nn.Red) Nn.RedHover else lerp(fill, Color.White, .14f))
    Row(
        modifier.height(m.button.dp).press(src, Round, on, onClick = onClick).background(bg).padding(horizontal = 26.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) CircularProgressIndicator(Modifier.size(18.dp), ink, 2.dp) else if (icon != null) Ic(icon, size = 18.dp, tint = ink)
        Text(text, color = ink, fontSize = m.text.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Tombol kedua: garis tipis di atas latar gelap. [active] = keadaan menyala (mis. sudah difavoritkan). */
@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, icon: String? = null, active: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) Nn.S2 else Nn.S1.copy(alpha = .75f))
    Row(
        modifier.height(m.button.dp).press(src, Round, enabled, onClick = onClick).background(bg)
            .border(1.dp, if (active) Nn.RedT.copy(alpha = .5f) else Color.White.copy(alpha = .22f), Round).padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(9.dp, Alignment.CenterHorizontally), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Ic(icon, size = 18.dp, tint = if (active) Nn.RedT else Nn.Tx)
        Text(text, color = if (active) Nn.RedT else Nn.Tx, fontSize = m.text.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Tombol ikon bulat, minimal 44 dp supaya mudah dikenai. */
@Composable
fun IconBtn(icon: String, desc: String, modifier: Modifier = Modifier, tint: Color = Nn.Tx, size: Dp = 44.dp, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (enabled && src.hovered()) Nn.S2 else Nn.S2.clear())
    Box(modifier.size(size).press(src, CircleShape, enabled, onClick = onClick).background(bg), contentAlignment = Alignment.Center) {
        Ic(icon, desc, 20.dp, if (enabled) tint else Nn.Mu.copy(alpha = .45f))
    }
}

/** Pilihan kecil (jenis, season). */
@Composable
fun Chip(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) Nn.Red else if (src.hovered()) Nn.S2 else Nn.S1)
    Box(modifier.height(40.dp).press(src, Round, onClick = onClick).background(bg).padding(horizontal = 16.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (selected) Color.White else Nn.Soft, maxLines = 1)
    }
}

/** Tautan teks emas. */
@Composable
fun LinkText(text: String, modifier: Modifier = Modifier, icon: String? = null, enabled: Boolean = true, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val color = if (src.hovered()) Color(0xFFFFD27A) else Nn.Gold
    Row(
        modifier.height(40.dp).press(src, RoundedCornerShape(10.dp), enabled, onClick = onClick).padding(horizontal = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) Ic(icon, size = 16.dp, tint = color)
        Text(text, color = color, fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
    }
}
