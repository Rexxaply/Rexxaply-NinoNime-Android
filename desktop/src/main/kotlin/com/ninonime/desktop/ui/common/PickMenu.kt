package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ninonime.desktop.theme.Nn

/** Tombol yang membuka daftar pilihan. [options] = (nilai, tulisan). */
@Composable
fun PickMenu(icon: String, now: String, options: List<Pair<String, String>>, modifier: Modifier = Modifier, label: String = options.firstOrNull { it.first == now }?.second.orEmpty(), end: Boolean = false, onPick: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val src = remember { MutableInteractionSource() }
    Box(modifier) {
        Row(Modifier.height(42.dp).press(src, RoundedCornerShape(14.dp)) { open = true }.background(if (src.hovered() || open) Nn.S2 else Nn.S1).padding(horizontal = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
            Ic(icon, size = 17.dp, tint = Nn.Mu)
            Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)
        }
        if (open) Popup(if (end) Alignment.TopEnd else Alignment.TopStart, IntOffset(0, with(LocalDensity.current) { 48.dp.roundToPx() }), { open = false }, PopupProperties(focusable = true)) {
            Column(
                Modifier.width(230.dp).heightIn(max = 420.dp).background(Nn.S2, RoundedCornerShape(16.dp)).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(6.dp).verticalScroll(rememberScrollState()),
            ) { options.forEach { (v, text) -> PickLine(text, v == now) { open = false; onPick(v) } } }
        }
    }
}

@Composable
private fun PickLine(text: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().height(44.dp).press(src, RoundedCornerShape(11.dp), onClick = onClick).background(if (src.hovered()) Nn.Line else Nn.S2).padding(horizontal = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1)
        if (on) Ic("check", size = 17.dp, tint = Nn.RedT)
    }
}
