package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.agoText
import com.ninonime.app.data.epAirTime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

@Composable
fun EpisodeCard(d: DetailData, eps: EpisodeList, n: Int, width: Float, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val a = d.anime
    val info = eps.info[n]
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    val seen = WatchHistory.watched(a.id, n)
    val label = EpCode.label(a.category, n)
    val title = info?.title?.takeIf { it.isNotBlank() && !it.equals(label, true) }
    val ago = remember(a, n, info) { epAirTime(a, n, info?.aired)?.let { (System.currentTimeMillis() - it) / 3_600_000 }?.takeIf { it >= 0 }?.let { agoText(it) } }
    Column(Modifier.fillMaxWidth().press(src, shape, onClick = onClick), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(16f / 9f).clip(shape).background(Nn.S1), contentAlignment = Alignment.Center) {
            val thumb = d.thumbs[n].orEmpty()
            if (thumb.isNotEmpty()) Cover(thumb, null, width, Modifier.fillMaxSize()) else SoftBackdrop(coverOf(a), Modifier.fillMaxSize())
            if (thumb.isEmpty() || src.hovered()) Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .4f)))
            if (src.hovered()) Ic("play", size = 34.dp, tint = Color.White)
            else if (thumb.isEmpty()) Text(EpCode.cell(a.category, n), fontSize = (m.h2 * 1.2f).sp, fontWeight = FontWeight.Bold)
            val last = d.last?.takeIf { it.episode == n && it.durMs > 0 }
            if (last != null) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(4.dp).background(Color.White.copy(alpha = .25f))) {
                Box(Modifier.fillMaxWidth(last.progress).fillMaxHeight().background(Nn.Red))
            }
        }
        Column(Modifier.padding(horizontal = 2.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title?.let { "${EpCode.cell(a.category, n)}. $it" } ?: label, fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold,
                color = if (seen) Nn.RedT else Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val note = listOfNotNull(ago?.let { if (it == "baru saja") it else "$it lalu" }, "sudah ditonton".takeIf { seen }).joinToString(", ")
            if (note.isNotEmpty()) Text(note, fontSize = (m.small - 1).sp, color = Nn.Mu, maxLines = 1)
        }
    }
}
