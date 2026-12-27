package com.ninonime.desktop.ui.favorites

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.agoText
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.home.remaining

/** Yang terakhir ditonton: latar sampulnya sendiri, posisi terakhir, dan tombol lanjut. Sampul = lanjut nonton, judul = Info. */
@Composable
internal fun LastWatched(e: WatchEntry, onOpen: () -> Unit, onPlay: () -> Unit, onDelete: () -> Unit) {
    val m = LocalMetrics.current
    val h = (m.content * .17f).coerceIn(170f, 300f); val coverH = h - 32
    Box(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).height(h.dp).clip(RoundedCornerShape((m.radius * 1.4f).dp)).background(Nn.S1)) {
        SoftBackdrop(coverOf(e), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(Nn.Bg.copy(alpha = .62f), Nn.Bg.copy(alpha = .82f), Nn.Bg.copy(alpha = .70f)))))
        Row(Modifier.fillMaxSize().padding(16.dp), Arrangement.spacedBy(20.dp), Alignment.CenterVertically) {
            Thumb(e, coverH, onPlay)
            Column(Modifier.weight(1f), Arrangement.spacedBy(8.dp)) {
                TitleLink(e, m.h2 * 1.05f, 2, onOpen)
                Text(about(e), fontSize = m.small.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Bar(e, Modifier.fillMaxWidth(if (m.compact) 1f else .7f))
                if (h > 200 || !m.compact) MainButton("Lanjut nonton", Modifier.padding(top = 4.dp), icon = "play", onClick = onPlay)
            }
            IconBtn("trash", "Hapus ${e.title} dari riwayat", Modifier.align(Alignment.Top), Nn.Soft, onClick = onDelete)
        }
    }
}

/** Satu judul di riwayat. Sampul dan tombol putar melanjutkan tontonan, judulnya membuka Info. */
@Composable
internal fun WatchedRow(e: WatchEntry, modifier: Modifier, onOpen: () -> Unit, onPlay: () -> Unit, onDelete: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) Nn.S2 else Nn.S1)
    Row(modifier.hoverable(src).background(bg, RoundedCornerShape((m.radius * 1.1f).dp)).padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        Thumb(e, 104f, onPlay)
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            TitleLink(e, m.small + 1.5f, 1, onOpen)
            Text(about(e), fontSize = m.small.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Bar(e, Modifier.fillMaxWidth())
        }
        IconBtn("play", "Lanjut nonton ${e.title}", Modifier.background(Nn.Red, RoundedCornerShape(22.dp)), Color.White, onClick = onPlay)
        IconBtn("trash", "Hapus ${e.title} dari riwayat", tint = Nn.Mu, onClick = onDelete)
    }
}

/** Judul yang bisa diklik: memerah saat disorot, dengan tanda info kecil di belakangnya. */
@Composable
private fun TitleLink(e: WatchEntry, size: Float, lines: Int, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val color by animateColorAsState(if (src.hovered()) Nn.RedT else Nn.Tx)
    Row(
        Modifier.semantics { contentDescription = "Info ${e.title}" }.press(src, RoundedCornerShape(8.dp), onClick = onClick).padding(vertical = 2.dp),
        Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
    ) {
        Text(e.title, Modifier.weight(1f, fill = false), fontSize = size.sp, lineHeight = (size * 1.3f).sp, fontWeight = FontWeight.Bold, color = color, maxLines = lines, overflow = TextOverflow.Ellipsis)
        Ic("info", size = (size * 1.02f).coerceIn(14f, 20f).dp, tint = if (src.hovered()) Nn.RedT else Nn.Mu)
    }
}

@Composable
private fun Thumb(e: WatchEntry, height: Float, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape((height * .08f).coerceIn(9f, 18f).dp)
    Box(Modifier.size((height * 2 / 3).dp, height.dp).press(src, shape, onClick = onClick)) { Cover(coverOf(e), "Lanjut nonton ${e.title}", height * 2 / 3, Modifier.fillMaxSize()); PlayMark(src.hovered(), height * .24f) }
}

@Composable
private fun Bar(e: WatchEntry, modifier: Modifier) {
    if (e.durMs > 0) Box(modifier.height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .22f))) { Box(Modifier.fillMaxWidth(e.progress.coerceAtLeast(.02f)).fillMaxHeight().background(Nn.Red)) }
}

/** "Episode 5, sisa 12 menit, 3 jam lalu". */
private fun about(e: WatchEntry): String {
    val hours = ((System.currentTimeMillis() - e.at) / 3_600_000L).coerceAtLeast(0)
    val kind = when (e.category) { ContentCategory.DONGHUA -> "Donghua, "; ContentCategory.DRAMA -> "Drama & Film, "; else -> "" }
    return kind + EpCode.label(e.category, e.episode) + remaining(e) + ", " + if (hours < 1) "baru saja" else agoText(hours) + " lalu"
}
