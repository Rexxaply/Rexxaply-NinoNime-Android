package com.ninonime.desktop.ui.home

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.HomeFeed
import com.ninonime.desktop.data.LocalRepository
import com.ninonime.desktop.data.Title
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.common.BackdropArt
import com.ninonime.desktop.ui.common.LoadView
import com.ninonime.desktop.ui.common.PosterCard
import com.ninonime.desktop.ui.common.PosterRow
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.rememberLoad

@Composable
fun HomeScreen(state: AppState) {
    val repo = LocalRepository.current
    val load by rememberLoad { repo.home() }
    LoadView(load, "Belum ada tayangan", "Katalog masih kosong.", isEmpty = { it.isEmpty }) { feed -> HomeContent(feed) { state.open(it.id) } }
}

@Composable
private fun HomeContent(feed: HomeFeed, onOpen: (Title) -> Unit) {
    val grid = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(168.dp), state = grid,
            contentPadding = PaddingValues(start = 24.dp, end = 24.dp, bottom = 40.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp),
            modifier = Modifier.fillMaxSize(),
        ) {
            feed.hero?.let { h -> item(span = { GridItemSpan(maxLineSpan) }) { HeroBanner(h, onPlay = { onOpen(h) }, onDetail = { onOpen(h) }) } }
            if (feed.continueWatching.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { PosterRow("Lanjut Menonton", feed.continueWatching, onOpen) }
            if (feed.hot.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { PosterRow("10 Hot", feed.hot, onOpen) }
            if (feed.latest.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { PosterRow("Update Terbaru", feed.latest, onOpen) }
            if (feed.explore.isNotEmpty()) item(span = { GridItemSpan(maxLineSpan) }) { SectionTitle("Jelajahi", Modifier.padding(top = 8.dp)) }
            items(feed.explore, key = { "x-" + it.id }) { PosterCard(it, { onOpen(it) }) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).padding(end = 2.dp))
    }
}

/** Hero lebar: backdrop + gradient halus, judul, sinopsis singkat, tombol Putar & Detail. */
@Composable
private fun HeroBanner(t: Title, onPlay: () -> Unit, onDetail: () -> Unit) {
    Box(Modifier.fillMaxWidth().height(380.dp).clip(RoundedCornerShape(18.dp))) {
        BackdropArt(t, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(listOf(NinoColors.Bg.copy(alpha = 0.92f), Color.Transparent))))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color.Transparent, NinoColors.Bg.copy(alpha = 0.75f)))))
        Column(Modifier.align(Alignment.BottomStart).padding(32.dp).widthIn(max = 560.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("${t.category.label} • ${t.year} • ★ %.1f".format(t.rating), color = NinoColors.TextMuted, style = MaterialTheme.typography.labelLarge)
            Text(t.name, color = NinoColors.TextPrimary, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.displaySmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(t.synopsis, color = NinoColors.TextMuted, style = MaterialTheme.typography.bodyMedium, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp), modifier = Modifier.padding(top = 6.dp)) {
                Button(onPlay, colors = ButtonDefaults.buttonColors(containerColor = NinoColors.Accent, contentColor = Color(0xFF10101A))) {
                    Icon(Icons.Rounded.PlayArrow, null); Text("Putar", modifier = Modifier.padding(start = 6.dp))
                }
                OutlinedButton(onDetail) { Icon(Icons.Rounded.Info, null); Text("Detail", modifier = Modifier.padding(start = 6.dp)) }
            }
        }
    }
}
