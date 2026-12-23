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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Pill

/** Judul yang ditonton, lalu daftar episode atau server. Film langsung menampilkan servernya. */
@Composable
fun SidePanel(v: PlayerView, on: PlayerEvents, modifier: Modifier) {
    var picked by rememberSaveable { mutableIntStateOf(0) }
    val tab = if (v.eps.single) 1 else picked
    Column(modifier.background(Nn.Bg).padding(top = 16.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(54.dp, 81.dp).clip(RoundedCornerShape(10.dp))) { Cover(v.anime.cover, null, 54f, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                Text(v.anime.title, fontSize = 15.5.sp, lineHeight = 21.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (v.episode > 0 && !v.eps.single) Text(EpCode.label(v.anime.category, v.episode), fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
            }
        }
        Row(Modifier.padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            if (!v.eps.single) Pill("Episode", tab == 0, Nn.Gold) { picked = 0 }
            Pill(if (v.streams.size > 1) "Server (${v.streams.size})" else "Server", tab == 1, Nn.Gold) { picked = 1 }
        }
        Crossfade(tab, Modifier.fillMaxWidth().weight(1f)) { if (it == 0) EpisodeRows(v, on) else ServerRows(v, on) }
    }
}
