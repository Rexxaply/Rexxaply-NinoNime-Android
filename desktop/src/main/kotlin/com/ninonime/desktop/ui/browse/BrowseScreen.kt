package com.ninonime.desktop.ui.browse

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.Category
import com.ninonime.desktop.data.LocalRepository
import com.ninonime.desktop.data.Title
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.common.Chip
import com.ninonime.desktop.ui.common.LoadView
import com.ninonime.desktop.ui.common.PosterCard
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.rememberLoad
import com.ninonime.desktop.ui.common.valueOrNull

private const val ALL = "Semua"

@Composable
fun BrowseScreen(state: AppState, category: Category) {
    val repo = LocalRepository.current
    val load by rememberLoad(category) { repo.browse(category) }
    var genre by remember(category) { mutableStateOf(ALL) }
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
        SectionTitle(category.label)
        val genres = load.valueOrNull()?.flatMap { it.genres }?.distinct()?.sorted().orEmpty()
        Row(Modifier.padding(vertical = 14.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            (listOf(ALL) + genres).forEach { g -> Chip(g, g == genre) { genre = g } }
        }
        LoadView(load, "Belum ada ${category.label}", "Coba kategori lain.") { items ->
            val shown = if (genre == ALL) items else items.filter { genre in it.genres }
            if (shown.isEmpty()) Text("Tidak ada judul untuk genre \"$genre\".", color = NinoColors.TextMuted)
            else PosterGrid(shown) { state.open(it.id) }
        }
    }
}

/** Grid poster adaptif (jumlah kolom mengikuti lebar jendela) + scrollbar. */
@Composable
fun PosterGrid(items: List<Title>, onOpen: (Title) -> Unit) {
    val grid = rememberLazyGridState()
    Box(Modifier.fillMaxSize()) {
        LazyVerticalGrid(
            columns = GridCells.Adaptive(168.dp), state = grid, contentPadding = PaddingValues(bottom = 40.dp, top = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(20.dp), modifier = Modifier.fillMaxSize(),
        ) { items(items, key = { it.id }) { PosterCard(it, { onOpen(it) }) } }
        VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd))
    }
}
