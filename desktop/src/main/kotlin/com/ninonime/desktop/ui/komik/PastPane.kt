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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.source.SearchFilter
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.favorites.FindField
import kotlinx.coroutines.launch

/** Riwayat baca akun ini; diklik langsung melanjutkan di halaman terakhir. */
@Composable
internal fun PastPane() {
    val nav = LocalNavigator.current
    LaunchedEffect(Fresh.tick) { KomikLibrary.refresh() }
    PastList(KomikLibrary.hist, KomikLibrary.loaded, KomikLibrary.error, { nav.comic(it.src, it.id, it.title, it.cover) }, { Reader.read(Comics.info(it.src, it.id, it.title, it.cover)) }) { rows ->
        Boot.scope.launch {
            runCatching { if (rows == null) KomikLibrary.clearHist() else KomikLibrary.removeHist(rows.map { it.src to it.id }) }
                .onSuccess { Toasts.show(if (rows == null) "Riwayat baca dibersihkan" else "Dihapus dari riwayat") }.onFailure { Toasts.show("Belum terhapus. Periksa koneksi internetmu.") }
        }
    }
}

/** [onDelete] null = semuanya. */
@Composable
internal fun PastList(hist: List<KomikHistItem>, loaded: Boolean, error: String?, onOpen: (KomikHistItem) -> Unit, onRead: (KomikHistItem) -> Unit, onDelete: (List<KomikHistItem>?) -> Unit) {
    val m = LocalMetrics.current
    val state = rememberLazyListState()
    var find by rememberSaveable { mutableStateOf("") }
    var ask by remember { mutableStateOf(false) }
    val rows = SearchFilter.filter(find, hist, { it.title }).distinctBy { it.src + it.id }
    val perRow = if (m.content >= 1500) 3 else if (m.content >= 900) 2 else 1
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (hist.isNotEmpty()) item("kepala") {
                Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    FindField(find, "Cari di riwayat baca", Modifier.weight(1f, fill = false).widthIn(max = 460.dp)) { find = it }
                    LinkText("Bersihkan", icon = "trash") { ask = true }
                }
            }
            when {
                hist.isEmpty() && error != null -> item("galat") { Notice("Riwayat baca belum bisa dimuat", "Periksa koneksi internetmu, lalu buka halaman ini lagi.", icon = "refresh") }
                hist.isEmpty() && !loaded -> item("tunggu") { Spinner(260) }
                hist.isEmpty() -> item("kosong") { Notice("Belum ada riwayat baca", "Chapter yang kamu baca di HP atau PC muncul di sini.", icon = "history", action = "Jelajahi komik") { Comics.tab = ComicTab.FIND } }
                rows.isEmpty() -> item("cocok") { Notice("Tidak ada yang cocok dengan \"${find.trim()}\"", "Coba sebagian judulnya saja.", icon = "history") }
                else -> items(rows.chunked(perRow), { l -> l.first().let { it.src + it.id } }) { line ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
                        line.forEach { h -> ReadingCard(h, Modifier.weight(1f), { onOpen(h) }, { onRead(h) }) { onDelete(listOf(h)) } }
                        repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        if (ask) Ask("Bersihkan semua riwayat baca?", "Posisi terakhir tiap komik ikut hilang, juga di HP yang memakai akun ini.", "Hapus", { ask = false }) { ask = false; onDelete(null) }
    }
}
