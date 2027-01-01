package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** "Lanjut ke Manga" di samping tombol utama. */
@Composable
internal fun MangaButton(v: MangaView, onClick: () -> Unit) = GhostButton(if (v.busy) "Mencari manganya…" else v.label, icon = "read", enabled = !v.busy, onClick = onClick)

/** Kartu manga asalnya, di kolom info dan tab Season. */
@Composable
internal fun MangaCard(v: MangaView, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape((m.radius * 1.1f).dp)
    val bg by animateColorAsState(if (src.hovered()) Nn.S2 else LocalPageTone.current.card)
    Row(modifier.fillMaxWidth().press(src, shape, !v.busy, onClick = onClick).background(bg).border(1.dp, Nn.Gold.copy(alpha = .4f), shape).padding(10.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(56.dp, 80.dp).background(Nn.S2, RoundedCornerShape(8.dp))) { Cover(v.rel.cover, null, 56f, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Text("Manga", fontSize = (m.small - 1).sp, color = Nn.Gold, fontWeight = FontWeight.Bold)
            Text(v.rel.titles.first(), fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(if (v.busy) "Mencari manganya…" else v.label, fontSize = (m.small - 1).sp, color = Nn.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
