package com.ninonime.desktop.ui.browse

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.Ornaments
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Notice

/** Kepala bergambar, saringan, lalu kisi yang bentuk kartunya mengikuti jenis daftarnya. */
@Composable
fun BrowseContent(key: BrowseKey, list: BrowseList, onSort: (String) -> Unit, onGenre: (String) -> Unit, onCat: (String) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val look = remember(key.kind, key.q) { Look.of(key.kind, key.q) }
    val grid = remember(key.kind) { CardGrid.of(key.kind) }
    val fit = grid.fit(m)
    val state = rememberLazyListState()
    val rows = list.items.orEmpty().chunked(fit.count)
    LaunchedEffect(list) {      // muat lanjutan begitu tinggal dua baris lagi
        snapshotFlow { state.layoutInfo.run { totalItemsCount > 0 && (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 3 } && list.more && !list.loading && !list.failed }.collect { if (it) list.next() }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy((m.gap + 6).dp)) {
            item("kepala") { BrowseHeader(look, list.items.orEmpty().take(6), Ornaments.of(key.kind)) }
            if (BrowseRules.filtered(key.kind)) item("saring") { BrowseFilters(key, look.accent, onSort, onGenre, onCat) }
            when {
                list.items == null && list.failed -> item("galat") { Notice("${look.title} belum bisa dimuat", "Sumbernya tidak menjawab. Coba lagi sebentar lagi.", icon = "refresh", action = "Coba lagi") { list.next() } }
                list.items == null -> item("tunggu") { Waiting(260) }
                rows.isEmpty() -> item("kosong") { Notice("Belum ada judul di sini", "Coba saringan yang lain.", icon = look.icon) }
                else -> items(rows.size, { "baris-$it" }) { r -> grid.Row(rows[r], fit, look.accent, onOpen) }
            }
            if (list.items != null && (list.loading || list.failed)) item("lagi") {
                if (list.failed) Box(Modifier.fillMaxWidth(), Alignment.Center) { GhostButton("Muat lagi", icon = "refresh") { list.next() } } else Waiting(80)
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

@Composable
private fun Waiting(height: Int) = Box(Modifier.fillMaxWidth().height(height.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp) }
