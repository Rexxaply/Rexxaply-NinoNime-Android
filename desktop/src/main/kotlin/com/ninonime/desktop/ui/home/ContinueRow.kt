package com.ninonime.desktop.ui.home

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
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
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt

/** Riwayat tontonan yang sama dengan HP (tersinkron lewat akun), lengkap dengan posisi terakhirnya. */
@Composable
fun ContinueRow(items: List<WatchEntry>, onPlay: (Anime) -> Unit) {
    val m = LocalMetrics.current
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Terakhir Ditonton", "history", Nn.RedT)
        DragRow("Terakhir Ditonton", items.take(24), m.wides, { it.animeId }) { e, _ -> ContinueCard(e, m.wides.width) { onPlay(e.anime) } }
    }
}

/** Sampul di riwayat berbentuk tegak: ditampilkan utuh di kiri, dengan versi buramnya sebagai latar kartu. */
@Composable
private fun ContinueCard(e: WatchEntry, width: Float, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    Box(Modifier.fillMaxWidth().press(src, shape, onClick = onClick).aspectRatio(16f / 8f).tilt(shape, 4f).background(Nn.S1)) {
        SoftBackdrop(coverOf(e), Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .62f)))
        Row(Modifier.fillMaxSize().padding(m.gap.coerceAtMost(16f).dp), horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape((m.radius * .7f).dp))) { Cover(coverOf(e), null, width * .32f, Modifier.fillMaxSize()); PlayMark(src.hovered(), 40f) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(e.title, fontSize = (m.small + 1).sp, lineHeight = (m.small * 1.4f).sp, fontWeight = FontWeight.Bold, color = if (src.hovered()) Nn.RedT else Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val place = EpCode.label(e.category, e.episode) + remaining(e)
                Text(if (m.compact) place.replace("Episode ", "Ep ").replace("menit", "mnt") else place, fontSize = m.small.sp, color = Nn.Soft, maxLines = 1)
                if (e.durMs > 0) Box(Modifier.padding(top = 4.dp).fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .25f))) {
                    Box(Modifier.fillMaxWidth(e.progress).fillMaxHeight().background(Nn.Red))
                }
            }
        }
    }
}

/** ", sisa 12 menit"; kosong bila belum diketahui atau hampir selesai. */
internal fun remaining(e: WatchEntry): String = ((e.durMs - e.posMs) / 60_000).takeIf { e.durMs > 0 && it > 0 }?.let { ", sisa $it menit" }.orEmpty()
