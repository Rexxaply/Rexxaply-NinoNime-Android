package com.ninonime.desktop.ui.favorites

import com.ninonime.desktop.ui.common.Panel
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.app.ui.common.ListShelf
import com.ninonime.app.ui.common.ListEditor
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Pill

/** Judul yang disimpan, dibagi Ongoing dan Tamat. Judul bagian dan saringannya ikut tergulir, tab dan pencarian tetap di atas. */
@Composable
internal fun CollectionPane(rows: List<SavedRow>?, failed: Boolean, onOpen: (Anime) -> Unit, onExplore: () -> Unit, onRetry: () -> Unit) {
    val m = LocalMetrics.current
    val v = FavoritesView
    val state = rememberLazyListState()
    val groups = remember(rows, v.filter, v.sort, v.findSaved) { Collection.groups(rows.orEmpty(), v.filter, v.sort, v.findSaved) }
    val nav = LocalNavigator.current; var making by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy((m.gap + 6).dp)) {
            if (v.findSaved.isBlank()) item("buatan") { ListShelf(ListArt, m.pad.dp, Modifier.padding(bottom = 10.dp), card = (m.posters.width * 1.15f).coerceIn(150f, 250f).dp, onNew = { making = true }) { nav.go(Route.AnimeList(it)) } }
            item("kepala") { Head(rows) }
            when {
                rows == null && failed -> item("galat") { Notice("Koleksi belum bisa dimuat", "Cek internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry) }
                rows == null -> item("tunggu") { Box(Modifier.fillMaxWidth().height(240.dp), Alignment.Center) { CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp) } }
                rows.isEmpty() -> item("kosong") { Notice("Belum ada yang disimpan", "Tekan Simpan di halaman Info, nanti muncul di sini.", icon = "favorite", action = "Cari tontonan", onAction = onExplore) }
                groups.isEmpty() -> item("cocok") { Notice(if (v.findSaved.isNotBlank()) "Tidak ada yang cocok dengan \"${v.findSaved.trim()}\"" else "Tidak ada judul ${v.filter.label.lowercase()} di koleksimu", "Ubah pencarian atau pilih Semua.", icon = "favorite") }
                else -> groups.forEach { g ->
                    item("bagian-${g.title}") { GroupTitle(g.title) }
                    items(g.rows.chunked(m.posters.count), { l -> "${g.title}-${l.first().saved.id}" }) { line ->
                        Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
                            line.forEach { r -> SavedCard(r, m.posters.width, Modifier.weight(1f)) { onOpen(r.anime) } }
                            repeat(m.posters.count - line.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        if (making) Panel("Koleksi baru", { making = false }) { ListEditor(null) { making = false; nav.go(Route.AnimeList(it)) } }
    }
}

@Composable
private fun Head(rows: List<SavedRow>?) {
    val m = LocalMetrics.current
    val v = FavoritesView
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Tersimpan", fontSize = m.h2.sp, fontWeight = FontWeight.Bold)
                val fresh = rows.orEmpty().count { it.isNew }
                Text(if (rows == null) "Memuat…" else "${rows.size} judul" + if (fresh > 0) ", $fresh episode baru" else "", fontSize = m.small.sp, color = Nn.Mu)
            }
            SortMenu(v.sort) { v.sort = it }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SavedFilter.entries.forEach { f -> Pill(if (rows == null) f.label else "${f.label} ${rows.count(f::fits)}", v.filter == f, Nn.Red) { v.filter = f } }
        }
    }
}

/** Judul bagian bergaris merah, sama dengan di HP. */
@Composable
private fun GroupTitle(text: String) {
    val m = LocalMetrics.current
    Row(Modifier.padding(horizontal = m.pad.dp).padding(top = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Box(Modifier.width(4.dp).height((m.h2 * 1.1f).dp).background(Nn.Red, RoundedCornerShape(2.dp)))
        Text(text.uppercase(), fontSize = (m.h2 * .92f).sp, fontWeight = FontWeight.Bold, letterSpacing = 2.sp)
    }
}
