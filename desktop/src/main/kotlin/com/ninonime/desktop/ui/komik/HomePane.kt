package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.ui.komik.BookShelfHost
import com.ninonime.desktop.komik.ComicList
import com.ninonime.desktop.komik.ComicQuery
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.RowSkeleton
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.leader.LeaderSection

/** Beranda Ninokuu: lanjutan bacaan, rak terpopuler, lalu yang baru diperbarui menurut jenisnya. */
@Composable
internal fun HomePane() {
    val nav = LocalNavigator.current
    val src = Comics.query.src
    val popular = remember(src) { Comics.list(ComicQuery(src, sort = "popular")) }
    val fresh = remember(src) { Comics.list(ComicQuery(src)) }
    val kinds = remember(src) { Comics.types.drop(1).map { (id, name) -> Triple(id, name, Comics.list(ComicQuery(src, type = id))) } }
    LaunchedEffect(src) { (listOf(popular, fresh) + kinds.map { it.third }).forEach { if (it.items == null) it.next() } }
    BookShelfHost(ComicBooks) { HomeRows(com.ninonime.app.data.komik.readingRow(KomikLibrary.hist), popular, fresh, kinds, { nav.comic(it.src, it.id, it.title, it.cover) }, { nav.comic(it.src, it.id, it.title, it.cover) },
        onBook = { c -> ComicBooks.asBook = true; ComicBooks.open(c.src, c.id) { nav.comic(c.src, c.id, c.title, c.cover); nav.current.visit() } },
        onStart = { Reader.read(Comics.info(it.src, it.id, it.title, it.cover)) }) { Reader.read(Comics.info(it.src, it.id, it.title, it.cover)) } }
}

@Composable
internal fun HomeRows(
    reading: List<KomikHistItem>, popular: ComicList, fresh: ComicList, kinds: List<Triple<String, String, ComicList>>,
    onOpen: (KomikItem) -> Unit, onOpenRead: (KomikHistItem) -> Unit, onBook: (KomikItem) -> Unit = onOpen, onStart: (KomikItem) -> Unit = {}, onRead: (KomikHistItem) -> Unit,
) {
    val m = LocalMetrics.current
    val state = rememberLazyListState()
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(top = 4.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            if (reading.isNotEmpty()) item("lanjut") {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionTitle("Lanjut baca", "history", Nn.RedT) { Comics.tab = ComicTab.PAST }
                    DragRow("Lanjut baca", reading, m.reads, { it.src + it.id }) { h, _ -> ReadingCard(h, Modifier.fillMaxWidth(), { onOpenRead(h) }, { onRead(h) }) }
                }
            }
            item("peringkat") { LeaderSection() }
            val error = fresh.error
            if (fresh.items == null && error != null && popular.items == null) item("galat") { Notice("${Comics.sourceName(Comics.query.src)} belum bisa dimuat", "$error Coba lagi, atau pilih sumber lain di kanan atas.", icon = "refresh", action = "Coba lagi") { popular.next(); fresh.next(); kinds.forEach { it.third.next() } } }
            popular.items.let { l -> if (l == null) { if (popular.error == null) item("rak") { RowSkeleton("Paling banyak dibaca", m.posters, 2f / 3f) } } else if (l.isNotEmpty()) item("rak") { BookRow(l.take(14), onOpen) } }
            item("baru") { ComicRow("New Update", "update", Color(0xFFFF8A4C), fresh, "", onOpen) }
            items(kinds, { it.first }) { (id, name, list) -> ComicRow(name, "genre", when (id) { "manhwa" -> Color(0xFF60A5FA); "manhua" -> Color(0xFF4FD1C5); else -> Nn.RedT }, list, id, if (id == "manga") onBook else onOpen, onStart) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

@Composable
private fun ComicRow(title: String, icon: String, accent: Color, list: ComicList, type: String, onOpen: (KomikItem) -> Unit, onStart: (KomikItem) -> Unit = {}) {
    val m = LocalMetrics.current
    val items = list.items
    if (items == null) { if (list.error == null) RowSkeleton(title, m.posters, 2f / 3f); return }
    if (items.isEmpty()) return
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(title, icon, accent) { Comics.query = Comics.query.copy(q = "", type = type, sort = "update", genres = emptyList()); Comics.tab = ComicTab.FIND }
        if (type == "manga" && items.size >= 3) MangaRack(items, onOpen, onStart) else DragRow(title, items, m.posters, { it.src + it.id }) { c, _ -> ComicCard(c, m.posters.width) { onOpen(c) } }
    }
}
