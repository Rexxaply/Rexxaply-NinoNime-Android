package com.ninonime.desktop.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Server saja, satu baris per server; resolusinya disebut di bawah namanya dan dipilih di tab Resolusi. */
@Composable
fun ServerRows(v: PlayerView, on: PlayerEvents) = Rows {
    v.servers.forEach { g -> ChoiceRow(g.name, if (g.failed) "Gagal tadi, klik untuk coba lagi" else g.summary, g == v.server) { on.server(g) } }
    val note = when { v.servers.isEmpty() && v.hidden == 0 -> "Servernya sedang dicari."; v.hidden > 0 -> "${v.hidden} server lain berupa halaman WEB dan baru bisa diputar di aplikasi HP."; else -> "" }
    if (note.isNotEmpty()) Note(note)
}

/** Resolusi milik server yang sedang dipakai. */
@Composable
fun QualityRows(v: PlayerView, on: PlayerEvents) = Rows {
    val g = v.server
    when {
        g == null -> Note("Pilih server dulu, resolusinya muncul di sini.")
        g.qualities.none { it.label.isNotEmpty() } -> Note("${g.name} tidak menyebutkan pilihan resolusi. Yang terbaik dipakai otomatis.")
        else -> { Note("Resolusi di ${g.name}"); g.qualities.forEach { q -> ChoiceRow(q.label, hint(q.height), q == v.quality) { on.quality(q) } } }
    }
}

private fun hint(height: Int) = when { height >= 2160 -> "Ultra HD"; height >= 1440 -> "Quad HD"; height >= 1080 -> "Full HD"; height >= 720 -> "HD"; height > 0 -> "Hemat data"; else -> "" }

@Composable
private fun Rows(content: @Composable ColumnScope.() -> Unit) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 20.dp), Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun Note(text: String) = Text(text, Modifier.padding(horizontal = 4.dp, vertical = 4.dp), fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)

@Composable
private fun ChoiceRow(title: String, note: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (on) Nn.Red else if (src.hovered()) Nn.S2 else Nn.S1)
    Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape(14.dp), onClick = onClick).background(bg).heightIn(min = 58.dp).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(title, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (note.isNotBlank()) Text(note, fontSize = 12.5.sp, color = if (on) Color.White.copy(alpha = .82f) else Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (on) Ic("check", size = 18.dp, tint = Color.White)
    }
}
