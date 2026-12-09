package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.Episode
import com.ninonime.desktop.data.LocalRepository
import com.ninonime.desktop.data.TitleDetail
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.common.BackdropArt
import com.ninonime.desktop.ui.common.Chip
import com.ninonime.desktop.ui.common.ListScrollbar
import com.ninonime.desktop.ui.common.LoadView
import com.ninonime.desktop.ui.common.PosterArt
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.rememberLoad

@Composable
fun DetailScreen(state: AppState, id: String) {
    val repo = LocalRepository.current
    val load by rememberLoad(id) { repo.detail(id) }
    LoadView(load, "Judul tidak ditemukan", "Mungkin sudah dihapus dari katalog.", isEmpty = { it == null }) { d ->
        if (d != null) DetailContent(d) { state.back() }
    }
}

@Composable
private fun DetailContent(d: TitleDetail, onBack: () -> Unit) {
    var episode by remember(d.title.id) { mutableIntStateOf(1) }
    var server by remember(d.title.id) { mutableStateOf(d.servers.first()) }
    var quality by remember(d.title.id) { mutableStateOf(d.qualities.last()) }
    val pickers: @Composable () -> Unit = { Pickers(d, server, { server = it }, quality, { quality = it }, episode) }

    Column(Modifier.fillMaxSize()) {
        Header(d, onBack)
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth()) {
            if (maxWidth >= 900.dp) {
                // Theater / split-pane: info di kiri, daftar episode di kanan (digulir sendiri).
                Row(Modifier.fillMaxSize().padding(horizontal = 24.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                    Column(Modifier.weight(0.42f).fillMaxHeight().padding(top = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                        Text(d.title.synopsis, color = NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                        pickers()
                    }
                    EpisodeList(d.episodes, episode, { episode = it }, Modifier.weight(0.58f).fillMaxHeight())
                }
            } else {
                // Jendela sempit: satu kolom, semuanya digulir bersama.
                Column(Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text(d.title.synopsis, color = NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 4)
                    pickers()
                    EpisodeList(d.episodes, episode, { episode = it }, Modifier.weight(1f).fillMaxWidth())
                }
            }
        }
    }
}

@Composable
private fun Header(d: TitleDetail, onBack: () -> Unit) {
    val t = d.title
    Box(Modifier.fillMaxWidth().height(250.dp)) {
        BackdropArt(t, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, NinoColors.Bg))))
        IconButton(onBack, Modifier.padding(12.dp)) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Kembali (Esc)", tint = NinoColors.TextPrimary) }
        Row(Modifier.align(Alignment.BottomStart).padding(horizontal = 24.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
            PosterArt(t, Modifier.width(128.dp).height(192.dp).clip(RoundedCornerShape(12.dp)).border(1.dp, NinoColors.Outline, RoundedCornerShape(12.dp)))
            Column(Modifier.padding(bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(t.name, color = NinoColors.TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.headlineMedium)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("★ %.1f".format(t.rating), color = NinoColors.Star, style = MaterialTheme.typography.titleSmall)
                    Text("${t.category.label} • ${t.year} • ${t.episodeCount} eps", color = NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium)
                    Text(t.status, color = NinoColors.Accent, style = MaterialTheme.typography.labelLarge, modifier = Modifier.border(1.dp, NinoColors.Accent, RoundedCornerShape(50)).padding(horizontal = 10.dp, vertical = 3.dp))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    t.genres.forEach { Text(it, color = NinoColors.TextPrimary, style = MaterialTheme.typography.labelMedium, modifier = Modifier.clip(RoundedCornerShape(50)).background(NinoColors.SurfaceHigh).padding(horizontal = 10.dp, vertical = 4.dp)) }
                }
            }
        }
    }
}

@Composable
private fun Pickers(d: TitleDetail, server: String, onServer: (String) -> Unit, quality: String, onQuality: (String) -> Unit, episode: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Text("Server", color = NinoColors.TextMuted, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { d.servers.forEach { Chip(it, it == server) { onServer(it) } } }
        Text("Kualitas", color = NinoColors.TextMuted, style = MaterialTheme.typography.labelLarge)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { d.qualities.forEach { Chip(it, it == quality) { onQuality(it) } } }
        // Pemutar belum ada di Fase 1 — tombol hanya menandai pilihan.
        Button({}, colors = ButtonDefaults.buttonColors(containerColor = NinoColors.Accent, contentColor = Color(0xFF10101A))) {
            Icon(Icons.Rounded.PlayArrow, null); Text("Putar Episode $episode • $server • $quality", modifier = Modifier.padding(start = 6.dp))
        }
    }
}

@Composable
private fun EpisodeList(episodes: List<Episode>, selected: Int, onSelect: (Int) -> Unit, modifier: Modifier) {
    val list = rememberLazyListState()
    Column(modifier.padding(top = 16.dp)) {
        SectionTitle("Episode (${episodes.size})", Modifier.padding(bottom = 10.dp))
        Box(Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxSize().padding(end = 12.dp)) {
                itemsIndexed(episodes, key = { _, e -> e.number }) { _, e -> EpisodeRow(e, e.number == selected) { onSelect(e.number) } }
            }
            ListScrollbar(list)
        }
    }
}

@Composable
private fun EpisodeRow(e: Episode, selected: Boolean, onClick: () -> Unit) {
    val source = remember { MutableInteractionSource() }
    val hovered by source.collectIsHoveredAsState()
    val bg = when { selected -> NinoColors.Accent.copy(alpha = 0.18f); hovered -> NinoColors.SurfaceHigh; else -> NinoColors.Surface }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).background(bg).hoverable(source)
            .clickable(interactionSource = source, indication = null, onClick = onClick).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Text("%02d".format(e.number), color = if (selected) NinoColors.Accent else NinoColors.TextMuted, fontWeight = FontWeight.Bold)
        Text(e.name, color = NinoColors.TextPrimary, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Text(e.duration, color = NinoColors.TextMuted, style = MaterialTheme.typography.labelMedium)
        if (hovered || selected) Icon(Icons.Rounded.PlayArrow, "Putar", tint = NinoColors.Accent, modifier = Modifier.size(20.dp))
    }
}
