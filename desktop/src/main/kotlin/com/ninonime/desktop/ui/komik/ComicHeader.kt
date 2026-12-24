package com.ninonime.desktop.ui.komik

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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.tilt
import com.ninonime.desktop.ui.detail.Synopsis

/** Sampul seperti buku, judul, keterangan, tombol, genre, dan sinopsis. */
@Composable
internal fun ComicHeader(info: Comics.Info, scrolled: () -> Float, onRead: () -> Unit, actions: @Composable () -> Unit) {
    val m = LocalMetrics.current
    val cover = remember(info.cover) { ComicFetch.cover(info.src, info.cover) }
    Box(Modifier.fillMaxWidth().clipToBounds()) {
        SoftBackdrop(cover, Modifier.matchParentSize().graphicsLayer { scaleX = 1.15f; scaleY = 1.15f; translationY = (scrolled() * .4f).dp.toPx() })
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(listOf(Nn.Bg.copy(alpha = .55f), Nn.Bg.copy(alpha = .8f), Nn.Bg))))
        BackPill(Modifier.padding(start = m.pad.dp, top = 12.dp))
        val poster = @Composable {
            val shape = RoundedCornerShape((m.radius * 1.2f).dp)
            Box(Modifier.width(m.detailPoster.dp).aspectRatio(.7f).tilt(shape, 4f)) { ComicCover(info.src, info.id, info.cover, "Sampul ${info.title}", m.detailPoster, Modifier.fillMaxSize()) }
        }
        if (m.compact) Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 60.dp, bottom = 16.dp), Arrangement.spacedBy(16.dp), Alignment.CenterHorizontally) { poster(); ComicText(info, onRead, actions) }
        else Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 68.dp, bottom = 16.dp), Arrangement.spacedBy((m.pad * 1.2f).dp), Alignment.CenterVertically) { poster(); ComicText(info, onRead, actions) }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ComicText(info: Comics.Info, onRead: () -> Unit, actions: @Composable () -> Unit) {
    val m = LocalMetrics.current
    val d = info.detail
    val side = if (m.compact) Alignment.CenterHorizontally else Alignment.Start
    Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), side) {
        Text(info.title, fontSize = m.detailTitle.sp, lineHeight = (m.detailTitle * 1.12f).sp, letterSpacing = (-.3).sp, fontWeight = FontWeight.Bold, textAlign = if (m.compact) TextAlign.Center else TextAlign.Start, maxLines = 4, overflow = TextOverflow.Ellipsis)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(16.dp, side), verticalArrangement = Arrangement.spacedBy(6.dp)) { facts(info).forEach { (t, c) -> Text(t, fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = c, maxLines = 1) } }
        info.error?.let { LinkText("$it Coba lagi", icon = "refresh") { info.load() } }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp, side), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val resume = Reader.resume(info)
            MainButton(if (resume != null) "Lanjut ${chapterName(resume.ch).replaceFirstChar { it.lowercase() }}" else Reader.start(info)?.let { "Mulai chapter ${it.ch}" } ?: "Mulai baca", icon = "read", enabled = d == null || d.chapters.isNotEmpty(), onClick = onRead)
            actions()
        }
        val tags = d?.tags.orEmpty()
        if (tags.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp, side), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            tags.take(14).forEach { Text(it, Modifier.background(Color.White.copy(alpha = .08f), RoundedCornerShape(9.dp)).padding(horizontal = 11.dp, vertical = 5.dp), fontSize = 12.5.sp, color = Nn.Soft, maxLines = 1) }
        }
        if (!d?.desc.isNullOrBlank()) Synopsis(d!!.desc.trim())
    }
}

private fun facts(info: Comics.Info): List<Pair<String, Color>> = buildList {
    val d = info.detail
    add(Comics.sourceName(info.src) to Nn.RedT)
    if (d == null) return@buildList
    if (d.type.isNotEmpty()) add(Comics.typeName(d.type) to Nn.Tx)
    scoreOf(d.score).let { if (it.isNotEmpty()) add("Skor $it" to Nn.Gold) }
    when (d.status) { "ongoing" -> add("Berjalan" to Nn.Ok); "completed" -> add("Tamat" to Nn.Mu); "hiatus" -> add("Hiatus" to Nn.Gold); "" -> {}; else -> add(Comics.typeName(d.status) to Nn.Mu) }
    add("${d.chapters.size} chapter" to Nn.Tx)
    if (d.author.isNotBlank()) add(d.author to Nn.Soft)
}
