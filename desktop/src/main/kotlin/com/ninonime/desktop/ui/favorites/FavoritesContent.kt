package com.ninonime.desktop.ui.favorites

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.SavedItem
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.browse.BrowseHeader
import com.ninonime.desktop.ui.browse.CardGrid
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Pill

private val kinds = listOf("" to "Semua", ContentCategory.ANIME.name to "Anime", ContentCategory.DONGHUA.name to "Donghua", ContentCategory.DRAMA.name to "Drama & Film")

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun FavoritesContent(items: List<SavedItem>?, failed: Boolean, filter: String, onFilter: (String) -> Unit, onOpen: (Anime) -> Unit, onExplore: () -> Unit, onRetry: () -> Unit) {
    val m = LocalMetrics.current
    val state = rememberLazyListState()
    val shown = items.orEmpty().filter { it.category != ContentCategory.MATURE && (filter.isEmpty() || it.category.name == filter) }
    val rows = shown.map { it.anime }.distinctBy { it.id }.chunked(m.posters.count)
    val look = Look("Favorit", if (items.isNullOrEmpty()) "Judul yang kamu simpan muncul di HP dan PC." else "${items.size} judul tersimpan, sama dengan di HP.", "favorite", Nn.RedT)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy((m.gap + 6).dp)) {
            item("kepala") { BrowseHeader(look, shown.take(5).map { it.anime }) }
            if (!items.isNullOrEmpty()) item("saring") {
                FlowRow(Modifier.padding(horizontal = m.pad.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { kinds.forEach { (v, label) -> Pill(label, filter == v, look.accent) { onFilter(v) } } }
            }
            when {
                items == null && failed -> item("galat") { Notice("Favorit belum bisa dimuat", "Periksa koneksi internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry) }
                items == null -> item("tunggu") { Box(Modifier.fillMaxWidth().height(240.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp) } }
                items.isEmpty() -> item("kosong") { Notice("Belum ada favorit", "Tekan Simpan di halaman Info, dan judulnya langsung ada di sini.", icon = "favorite", action = "Cari tontonan", onAction = onExplore) }
                rows.isEmpty() -> item("saringan") { Notice("Tidak ada di jenis ini", "Pilih Semua untuk melihat favoritmu yang lain.", icon = "favorite") }
                else -> items(rows.size, { "baris-$it" }) { CardGrid.POSTER.Row(rows[it], m.posters, look.accent, onOpen) }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
