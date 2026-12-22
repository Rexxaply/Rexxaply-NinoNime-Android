package com.ninonime.desktop.shell

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.WindowMode
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Satu tombol menu; bentuknya mengikuti lebar jendela: ikon saja, ikon + tulisan kecil, atau sebaris. */
@Composable
fun NavItem(tab: Tab, selected: Boolean, mode: WindowMode, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (selected) Nn.Red.copy(alpha = .16f) else if (src.hovered()) Nn.S1 else Nn.Bg)
    val color by animateColorAsState(if (selected) Nn.RedT else Nn.Soft)
    val base = Modifier.semantics { this.selected = selected }.press(src, RoundedCornerShape(18.dp), role = Role.Tab, onClick = onClick).background(bg)
    when (mode) {
        WindowMode.WIDE -> Row(base.size(196.dp, 46.dp).padding(horizontal = 14.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Ic(tab.icon, size = 22.dp, tint = color)
            Text(tab.label, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = color)
        }
        WindowMode.MEDIUM -> Column(base.size(72.dp, 60.dp), Arrangement.spacedBy(4.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Ic(tab.icon, size = 22.dp, tint = color)
            Text(tab.label, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = color)
        }
        else -> Box(base.size(50.dp, 46.dp), Alignment.Center) { Ic(tab.icon, tab.label, 22.dp, color) }
    }
}
