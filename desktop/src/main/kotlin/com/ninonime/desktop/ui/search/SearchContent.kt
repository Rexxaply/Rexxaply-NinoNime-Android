package com.ninonime.desktop.ui.search

import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.HomeStore
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.shell.SearchField
import com.ninonime.desktop.ui.common.Notice

@Composable
fun SearchContent(result: SearchResult, categories: List<ContentCategory>, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val grid = rememberLazyGridState(); var scene by remember { mutableStateOf(false) }
    LaunchedEffect(result) {      // muat lanjutan begitu tinggal dua baris lagi
        snapshotFlow { grid.layoutInfo.run { totalItemsCount > 0 && (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 2 * m.posters.count } && result.more && !result.loading && !result.failed }
            .collect { if (it) result.next() }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().padding(horizontal = m.pad.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SearchField(remember { HomeStore.hot.orEmpty().take(6).map { it.title } }, Modifier.padding(top = 4.dp, bottom = 2.dp), onImage = { scene = true })
            SearchFilters(categories)
            Text(titleOf(result.key), fontSize = m.h2.sp, fontWeight = FontWeight.Bold)
            when {
                result.items == null && result.failed -> Notice("Belum bisa mencari", "Cek internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi") { result.next() }
                result.items?.isEmpty() == true -> Notice("Tidak ada hasil", "Coba judul lain, atau ganti kategorinya di atas.", icon = "search")
                else -> ResultGrid(result, grid, onOpen)
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(grid), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        if (scene) ScenePanel({ scene = false }, onOpen)
    }
}

private fun titleOf(k: SearchKey) = if (k.text.isEmpty()) "${categoryName(k.category)} terpopuler" else "Hasil untuk \"${k.text}\""

internal fun categoryName(c: ContentCategory) = when (c) { ContentCategory.DONGHUA -> "Donghua"; ContentCategory.DRAMA -> "Drama & Film"; else -> "Anime" }
