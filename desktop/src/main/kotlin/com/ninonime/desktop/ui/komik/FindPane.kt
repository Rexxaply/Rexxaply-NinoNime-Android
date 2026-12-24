package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.KomikFilterData
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.desktop.komik.ComicList
import com.ninonime.desktop.komik.ComicQuery
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.shell.SearchField
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Notice
import kotlinx.coroutines.delay

/** Jelajah: pencarian dari kolom di atas, saringan, dan kisi yang terus memuat. */
@Composable
internal fun FindPane() {
    val nav = LocalNavigator.current
    var applied by remember { mutableStateOf(Comics.query) }
    val now = Comics.query
    LaunchedEffect(now) { if (now.q.trim() != applied.q.trim()) delay(450); applied = now }
    val list = remember(applied) { Comics.list(applied.copy(q = applied.q.trim())) }
    LaunchedEffect(list) { if (list.items == null) list.next() }
    LaunchedEffect(now.src) { Comics.loadFilters(now.src) }
    FindResults(now, list, Comics.filters[now.src]) { nav.comic(it.src, it.id, it.title, it.cover) }
}

@Composable
internal fun FindResults(q: ComicQuery, list: ComicList, filters: KomikFilterData?, onOpen: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    val state = rememberLazyListState()
    val rows = list.items.orEmpty().chunked(m.posters.count)
    LaunchedEffect(list) {
        snapshotFlow { state.layoutInfo.run { totalItemsCount > 0 && (visibleItemsInfo.lastOrNull()?.index ?: 0) >= totalItemsCount - 3 } && list.more && !list.loading && list.error == null }.collect { if (it) list.next() }
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy((m.gap + 6).dp)) {
            item("cari") { SearchField(remember(list.items == null) { list.items.orEmpty().take(6).map { it.title } }, Modifier.padding(horizontal = m.pad.dp), comics = true) }
            item("saring") { FindFilters(q, filters) }
            val error = list.error
            when {
                list.items == null && error != null -> item("galat") { Notice("Belum bisa dimuat", "$error Coba lagi, atau pilih sumber lain.", icon = "refresh", action = "Coba lagi") { list.next() } }
                list.items == null -> item("tunggu") { Spinner(260) }
                rows.isEmpty() -> item("kosong") { Notice(if (q.q.isBlank()) "Tidak ada komik dengan filter ini" else "\"${q.q.trim()}\" tidak ada di ${Comics.sourceName(q.src)}", "Kurangi filternya, atau cari di sumber lain.", icon = "search") }
                else -> items(rows.size, { "baris-$it" }) { r ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
                        rows[r].forEach { c -> ComicCard(c, m.posters.width, Modifier.weight(1f)) { onOpen(c) } }
                        repeat(m.posters.count - rows[r].size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (list.items != null && (list.loading || error != null)) item("lagi") {
                if (error != null) Box(Modifier.fillMaxWidth(), Alignment.Center) { GhostButton("Muat lagi", icon = "refresh") { list.next() } } else Spinner(80)
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

@Composable
internal fun Spinner(height: Int) = Box(Modifier.fillMaxWidth().height(height.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp) }
