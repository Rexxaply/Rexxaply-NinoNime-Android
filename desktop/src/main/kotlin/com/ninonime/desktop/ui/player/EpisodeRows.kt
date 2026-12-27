package com.ninonime.desktop.ui.player

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.SeasonLogic
import com.ninonime.app.data.WatchHistory
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.SoftBackdrop
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Daftar episode dengan gambar kecil; terbuka di episode yang sedang diputar. */
@Composable
fun EpisodeRows(v: PlayerView, on: PlayerEvents) {
    var season by remember(v.anime.id, v.eps.seasons) { mutableIntStateOf(v.eps.firstSeason(v.episode)) }
    val list = v.eps.inSeason(season)
    val state = rememberLazyListState()
    LaunchedEffect(v.episode, list.size) { list.indexOf(v.episode).takeIf { it >= 0 }?.let { state.scrollToItem((it - 1).coerceAtLeast(0)) } }
    Column(Modifier.fillMaxSize(), Arrangement.spacedBy(10.dp)) {
        if (v.eps.seasons) Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            v.eps.groups.forEach { g -> Pill(SeasonLogic.chipLabel(g.season), g.season == season, Nn.Tx) { season = g.season } }
        }
        AutoRow(v.auto, on::auto)
        Box(Modifier.fillMaxWidth().weight(1f)) {
            LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(start = 10.dp, end = 14.dp, bottom = 20.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                items(list.size, { list[it] }) { i -> EpisodeRow(v, list[i]) { on.episode(list[i]) } }
            }
            VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        }
    }
}

@Composable
private fun EpisodeRow(v: PlayerView, n: Int, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val on = n == v.episode
    val bg by animateColorAsState(if (on) Nn.Red.copy(alpha = .18f) else if (src.hovered()) Nn.S1 else Nn.S1.clear())
    val label = EpCode.label(v.anime.category, n)
    val title = v.eps.info[n]?.title?.takeIf { it.isNotBlank() && !it.equals(label, true) }
    val seen = WatchHistory.watched(v.anime.id, n)
    Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape(14.dp), onClick = onClick).background(bg).padding(6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.size(100.dp, 56.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S1), Alignment.Center) {
            val thumb = v.thumbs[n].orEmpty()
            if (thumb.isNotEmpty()) Cover(thumb, null, 100f, Modifier.fillMaxSize())
            else { SoftBackdrop(coverOf(v.anime), Modifier.fillMaxSize()); Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .45f))); Text(EpCode.cell(v.anime.category, n), fontSize = 19.sp, fontWeight = FontWeight.Bold) }
            PlayMark(src.hovered() && !on, 30f)
            if (on) Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().height(3.dp).background(Color.White.copy(alpha = .25f))) { Box(Modifier.fillMaxSize().drawBehind { drawRect(Nn.Red, size = size.copy(width = size.width * v.progress().coerceIn(0f, 1f))) }) }
        }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(title ?: label, fontSize = 14.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val note = if (on) (if (v.phase.showsVideo) "sedang diputar" else "sedang dibuka") else if (seen) "sudah ditonton" else if (title != null) label else ""
            if (note.isNotEmpty()) Text(note, fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1)
        }
    }
}
