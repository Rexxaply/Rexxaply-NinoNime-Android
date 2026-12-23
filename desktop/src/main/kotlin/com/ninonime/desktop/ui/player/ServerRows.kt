package com.ninonime.desktop.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.ui.player.serverDisplayName
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Pilihan server dan resolusinya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ServerRows(v: PlayerView, on: PlayerEvents) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 12.dp).padding(bottom = 20.dp), Arrangement.spacedBy(8.dp)) {
    v.streams.forEachIndexed { i, s -> ServerRow(s, i == v.server, i in v.failed) { on.server(i) } }
    val variants = v.streams.getOrNull(v.server)?.variants.orEmpty()
    if (variants.size > 1) {
        Text("Resolusi", Modifier.padding(start = 4.dp, top = 12.dp), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { variants.forEachIndexed { i, q -> Pill(q.quality.ifBlank { "${q.height}p" }, i == v.variant, Nn.Gold) { on.variant(i) } } }
    }
    val note = when { v.streams.isEmpty() && v.hidden == 0 -> "Servernya sedang dicari."; v.hidden > 0 -> "${v.hidden} server lain berupa halaman WEB dan baru bisa diputar di aplikasi HP."; else -> "" }
    if (note.isNotEmpty()) Text(note, Modifier.padding(horizontal = 4.dp, vertical = 8.dp), fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
}

@Composable
private fun ServerRow(s: VideoStream, on: Boolean, failed: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (on) Nn.Red.copy(alpha = .18f) else if (src.hovered()) Nn.S2 else Nn.S1)
    Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape(14.dp), onClick = onClick).background(bg).heightIn(min = 56.dp).padding(horizontal = 16.dp, vertical = 10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(serverDisplayName(s.serverName), fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val note = if (failed) "gagal diputar tadi" else s.quality
            if (note.isNotBlank()) Text(note, fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1)
        }
        if (on) Ic("check", size = 18.dp, tint = Nn.RedT)
    }
}
