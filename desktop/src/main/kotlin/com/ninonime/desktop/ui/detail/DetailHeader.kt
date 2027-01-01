package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.MetaLine
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.tilt

/** Sampul utuh, judul, keterangan, tombol, dan sinopsis di atas latar buram yang ikut bergerak saat digulir. */
@Composable
fun DetailHeader(d: DetailData, eps: EpisodeList, scrolled: () -> Float, act: DetailActions, manga: MangaView?, save: @Composable () -> Unit) {
    val m = LocalMetrics.current; val tone = LocalPageTone.current
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        SoftBackdrop(d.anime.backdrop.ifEmpty { coverOf(d.anime) }, Modifier.matchParentSize().graphicsLayer { scaleX = 1.15f; scaleY = 1.15f; translationY = (scrolled() * .4f).dp.toPx() })
        Box(Modifier.matchParentSize().background(tone.fade))
        val shape = RoundedCornerShape((m.radius * 1.2f).dp)
        val poster = @Composable { Box(Modifier.width(m.detailPoster.dp).aspectRatio(2f / 3f).tilt(shape, 4f)) { Cover(coverOf(d.anime), "Sampul ${d.anime.title}", m.detailPoster, Modifier.fillMaxSize()) } }
        BackPill(Modifier.padding(start = m.pad.dp, top = 12.dp))
        if (m.compact) Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 60.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) {
            poster(); DetailText(d, eps, act, manga, save)
        } else Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 68.dp, bottom = 16.dp), Arrangement.spacedBy((m.pad * 1.2f).dp), Alignment.CenterVertically) {
            poster(); DetailText(d, eps, act, manga, save)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DetailText(d: DetailData, eps: EpisodeList, act: DetailActions, manga: MangaView?, save: @Composable () -> Unit) {
    val m = LocalMetrics.current
    val a = d.anime; val tone = LocalPageTone.current
    val align = if (m.compact) TextAlign.Center else TextAlign.Start
    val side = if (m.compact) Alignment.CenterHorizontally else Alignment.Start
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(14.dp), horizontalAlignment = side) {
        Text(a.title, fontSize = m.detailTitle.sp, lineHeight = (m.detailTitle * 1.12f).sp, letterSpacing = (-.3).sp, fontWeight = FontWeight.Bold, textAlign = align, maxLines = 4, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading))
        MetaLine(a, m.small)
        if (d.error != null) LinkText("${d.error} Coba lagi", icon = "refresh", onClick = act.retry)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, side), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            MainButton(eps.playLabel(d.last?.episode), icon = "play", fill = tone.button, ink = tone.onButton) { act.play(d.last?.episode?.takeIf { it in eps.all } ?: eps.all.firstOrNull() ?: 1) }
            save()
            if (manga != null) MangaButton(manga, act.manga)
        }
        manga?.note?.let { Text(it, fontSize = m.small.sp, color = Nn.Mu, textAlign = align) }
        if (a.synopsis.isNotBlank()) Synopsis(a.synopsis)
    }
}

/** Sinopsis empat baris; "Selengkapnya" hanya muncul bila memang terpotong. */
@Composable
internal fun Synopsis(text: String) {
    val m = LocalMetrics.current
    var open by remember(text) { mutableStateOf(false) }
    var long by remember(text) { mutableStateOf(false) }
    Column(Modifier.widthIn(max = 860.dp)) {
        Text(text, fontSize = m.text.sp, lineHeight = (m.text * 1.65f).sp, color = Nn.Soft, maxLines = if (open) Int.MAX_VALUE else 4, overflow = TextOverflow.Ellipsis, onTextLayout = { if (!open) long = it.hasVisualOverflow })
        if (long || open) LinkText(if (open) "Ringkas" else "Selengkapnya") { open = !open }
    }
}
