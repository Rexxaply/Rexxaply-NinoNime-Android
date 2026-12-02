package com.ninonime.app.ui.nav

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Letak bilah navigasi. AUTO = bawah di HP, samping kanan di layar lebar (tablet / miring). */
enum class NavPos(val key: String, val label: String) {
    AUTO("auto", "Otomatis"), BOTTOM("bottom", "Bawah"), RIGHT("right", "Kanan"), LEFT("left", "Kiri");
}

/** Pilihan letak bilah, disimpan di HP (SharedPreferences) dan langsung berlaku. */
object NavPrefs {
    var pos by mutableStateOf(NavPos.entries.firstOrNull { it.key == Supa.prefs().getString("nav_pos", "auto") } ?: NavPos.AUTO)
        private set
    fun set(p: NavPos) { pos = p; Supa.prefs().edit().putString("nav_pos", p.key).apply() }

    /** null = bilah bawah; selain itu rel samping di sisi tersebut. */
    fun side(widthDp: Int): NavPos? = when (pos) {
        NavPos.BOTTOM -> null
        NavPos.RIGHT, NavPos.LEFT -> pos
        NavPos.AUTO -> if (widthDp >= 840) NavPos.RIGHT else null
    }
}

val RAIL_WIDTH: Dp = 84.dp

/** Rel navigasi vertikal untuk layar lebar; gaya sama dengan bilah bawah (kapsul gelap, tab aktif merah). */
@Composable
fun SideRail(current: Tab?, onSelect: (Tab) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(30.dp)
    Column(
        modifier.width(RAIL_WIDTH - 20.dp).clip(shape).background(Color(0xEB161C2A))
            .border(1.dp, Color.White.copy(alpha = .14f), shape).padding(vertical = 10.dp, horizontal = 6.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        for (t in Tab.entries) {
            val on = t == current
            val c = if (on) Nn.RedT else Color(0xFFC2C9D6)
            Column(
                Modifier.fillMaxWidth().height(60.dp).clip(RoundedCornerShape(20.dp))
                    .background(if (on) Color(0x29E0242B) else Color.Transparent)
                    .selectable(selected = on, role = Role.Tab, interactionSource = MutableInteractionSource(), indication = null, onClick = { onSelect(t) }),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
            ) {
                Icon(NnIcons.get(t.icon), null, tint = c, modifier = Modifier.size(22.dp))
                Text(t.label, color = c, fontFamily = Jakarta, fontSize = 10.5.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, maxLines = 1, modifier = Modifier.padding(top = 3.dp))
            }
        }
    }
}
