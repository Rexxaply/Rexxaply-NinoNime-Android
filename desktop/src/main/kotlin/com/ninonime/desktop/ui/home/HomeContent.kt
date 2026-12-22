package com.ninonime.desktop.ui.home

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.RowSkeleton

/** Susunan Beranda; tiap seksi ada di berkasnya sendiri. */
@Composable
fun HomeContent(data: HomeData, history: List<WatchEntry>, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, onRetry: () -> Unit) {
    val m = LocalMetrics.current
    if (data.empty) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Notice("Beranda belum bisa dimuat", "Periksa koneksi internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry)
        }
        return
    }
    val list = rememberLazyListState()
    val density = LocalDensity.current
    // jarak gulir banner dalam dp; dibaca saat menggambar saja, jadi menggulir tidak menyusun ulang halaman
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            item("hero") {
                when { data.hero == null -> HeroSkeleton(); data.hero.isNotEmpty() -> HeroBanner(data.hero, scrolled, onPlay, onOpen) }
            }
            if (history.isNotEmpty()) item("lanjut") { ContinueRow(history, onPlay) }
            item("terbaru") {
                if (data.latest == null) RowSkeleton("Update Terbaru", m.posters, 2f / 3f) else if (data.latest.isNotEmpty()) LatestRow(data.latest, onOpen)
            }
            item("quote") { QuoteLine() }
            item("hot") { if (data.hot == null) RowSkeleton(HOT_TITLE, m.posters, 2f / 3f) else if (data.hot.isNotEmpty()) HotRow(data.hot, onOpen) }
            Shelf.entries.forEach { s ->
                val items = data.shelves[s]
                if (items == null || items.isNotEmpty()) item("rak-${s.kind}") {
                    if (items == null) RowSkeleton(s.title, m.posters, 2f / 3f) else ShelfRow(s, items, onOpen)
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
