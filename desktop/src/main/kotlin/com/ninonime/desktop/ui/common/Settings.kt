package com.ninonime.desktop.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear

/** Kerangka halaman pengaturan: judul, isi yang bisa digulir, dan tombol Kembali bila ditumpuk di atas halaman lain. */
@Composable
fun SettingsPage(title: String, text: String = "", width: Int = 760, content: @Composable ColumnScope.() -> Unit) {
    val m = LocalMetrics.current
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = m.pad.dp).padding(top = 10.dp, bottom = 40.dp), Arrangement.spacedBy(16.dp)) {
            if (LocalNavigator.current.stack.size > 1) BackPill()
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, fontSize = (m.h2 * 1.45f).coerceAtMost(46f).sp, fontWeight = FontWeight.Bold)
                if (text.isNotEmpty()) Text(text, Modifier.widthIn(max = 680.dp), fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft)
            }
            Column(Modifier.widthIn(max = width.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp), content = content)
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

/** Satu kelompok pengaturan dalam satu kartu; barisnya dipisahkan garis tipis. */
@Composable
fun SettingGroup(title: String = "", content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) {
    if (title.isNotEmpty()) Text(title, Modifier.padding(start = 4.dp), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
    Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(6.dp), content = content)
}

/** Baris pengaturan. [onClick] null = hanya keterangan; [end] = isi di sisi kanan. */
@Composable
fun SettingRow(icon: String, title: String, text: String = "", tint: Color = Nn.Gold, onClick: (() -> Unit)? = null, end: @Composable () -> Unit = { if (onClick != null) Ic("chev", size = 17.dp, tint = Nn.Mu) }) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (onClick != null && src.hovered()) Nn.S2 else Nn.S2.clear())
    val shape = RoundedCornerShape(15.dp)
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.press(src, shape, onClick = onClick) else Modifier).background(bg, shape).heightIn(min = 62.dp).padding(horizontal = 14.dp, vertical = 11.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        Ic(icon, size = 21.dp, tint = tint)
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (tint == Nn.RedT) Nn.RedT else Nn.Tx)
            if (text.isNotEmpty()) Text(text, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
        }
        end()
    }
}

@Composable
fun ToggleRow(icon: String, title: String, text: String, on: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) =
    SettingRow(icon, title, text, onClick = if (enabled) ({ onChange(!on) }) else null) { Toggle(on, title, enabled, onChange) }

/** Sakelar merah milik NinoNime PC. */
@Composable
fun Toggle(on: Boolean, desc: String, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    val src = remember { MutableInteractionSource() }
    val x by animateFloatAsState(if (on) 1f else 0f, spring(dampingRatio = .72f, stiffness = 520f))
    val track by animateColorAsState(if (on) Nn.Red else Nn.Line)
    Box(
        Modifier.semantics { contentDescription = desc; stateDescription = if (on) "Menyala" else "Mati" }.press(src, CircleShape, enabled, Role.Switch) { onChange(!on) }
            .size(50.dp, 30.dp).background(track.copy(alpha = if (enabled) 1f else .5f), CircleShape).padding(4.dp), Alignment.CenterStart,
    ) { Box(Modifier.offset(x = (20 * x).dp).size(22.dp).background(Color.White.copy(alpha = if (enabled) 1f else .5f), CircleShape)) }
}
