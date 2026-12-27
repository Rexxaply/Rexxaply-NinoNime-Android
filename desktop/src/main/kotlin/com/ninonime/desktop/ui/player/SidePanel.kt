package com.ninonime.desktop.ui.player

import androidx.compose.animation.Crossfade
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EpCode
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.comment.CommentSection
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.SlideTabs
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.talk.PhotoHost

/** Judul yang ditonton, lalu tab episode, server, dan resolusi. Film tidak punya tab episode. */
@Composable
fun SidePanel(v: PlayerView, on: PlayerEvents, modifier: Modifier) {
    var picked by rememberSaveable { mutableIntStateOf(0) }
    val tabs = if (v.eps.single) listOf("Server", "Resolusi", "Komentar") else listOf("Episode", "Server", "Resolusi", "Komentar")
    val at = picked.coerceIn(0, tabs.lastIndex)
    Box(modifier) { Column(Modifier.fillMaxSize().background(Nn.Bg).padding(top = 16.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(54.dp, 81.dp).clip(RoundedCornerShape(10.dp))) { Cover(coverOf(v.anime), null, 54f, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                Text(v.anime.title, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (v.episode > 0 && !v.eps.single) Text(EpCode.label(v.anime.category, v.episode), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
            }
        }
        SlideTabs(tabs, at, Modifier.fillMaxWidth().padding(horizontal = 16.dp), if (tabs.size > 3) 12.5f else 14.5f) { picked = it }
        Crossfade(tabs[at], Modifier.fillMaxWidth().weight(1f)) { when (it) { "Episode" -> EpisodeRows(v, on); "Server" -> ServerRows(v, on); "Komentar" -> Talks(v); else -> QualityRows(v, on) } }
    }; PhotoHost() }
}

/** Komentar episode yang sedang diputar; ruangnya sama dengan di halaman Info. Fotonya dibuka di dalam panel karena video menutupi apa pun di atasnya. */
@Composable
private fun Talks(v: PlayerView) = Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(start = 16.dp, end = 16.dp, bottom = 24.dp)) { CommentSection(v.anime, emptyList(), v.episode, locked = true) }
