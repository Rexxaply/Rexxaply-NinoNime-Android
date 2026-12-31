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
import com.ninonime.app.data.komik.KomikHomeFeed
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikPicks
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
import com.ninonime.desktop.ui.gacha.ComicGacha
import com.ninonime.desktop.ui.leader.LeaderSection

/** Beranda Ninokuu: lanjutan bacaan, Top 10, lalu rak-raknya. Susunannya sama dengan di HP. */
@Composable
internal fun HomePane() {
    val nav = LocalNavigator.current
    val src = Comics.query.src
    val popular = remember(src) { Comics.list(ComicQuery(src, sort = "popular")) }
    val fresh = remember(src) { Comics.list(ComicQuery(src)) }
    val kinds = remember(src) { Comics.types.drop(1).map { (id, name) -> Triple(id, name, Comics.list(ComicQuery(src, type = id))) } }
    val filters = Comics.filters[src]
    val last = com.ninonime.app.data.komik.readingRow(KomikLibrary.hist).firstOrNull()
    val pool = remember(src) { Comics.extra("$src|populer") { KomikHomeFeed.pool(src) } }
    val done = remember(src) { Comics.extra("$src|tamat") { p -> KomikHomeFeed.done(src, p) } }
    val genre = remember(src, filters) { filters?.let { f -> KomikPicks.daily(f.genres.map { it.name }, KomikPicks.today(System.currentTimeMillis())) }?.let { g -> g to Comics.extra("$src|genre|$g") { p -> KomikHomeFeed.genre(src, g, p) } } }
    val alike = remember(last?.src, last?.id) { last?.let { l -> l to Comics.extra("${l.src}|mirip|${l.id}") { KomikHomeFeed.similar(l.src, l.id) } } }
    LaunchedEffect(pool, done, genre, alike) { Comics.loadFilters(src); listOfNotNull(pool, done, genre?.second, alike?.second).forEach { if (it.items == null) it.next() } }
    LaunchedEffect(src) { (listOf(popular, fresh) + kinds.map { it.third }).forEach { if (it.items == null) it.next() } }
    HomeRows(com.ninonime.app.data.komik.readingRow(KomikLibrary.hist), popular, fresh, kinds, { nav.comic(it.src, it.id, it.title, it.cover) }, { nav.comic(it.src, it.id, it.title, it.cover) }, HomeFeed(src, pool, done, genre, alike)) { Reader.read(Comics.info(it.src, it.id, it.title, it.cover)) }
}

@Composable
internal fun HomeRows(
    reading: List<KomikHistItem>, popular: ComicList, fresh: ComicList, kinds: List<Triple<String, String, ComicList>>,
    onOpen: (KomikItem) -> Unit, onOpenRead: (KomikHistItem) -> Unit, feed: HomeFeed? = null, onRead: (KomikHistItem) -> Unit,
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
            popular.items.let { l -> if (l == null) { if (popular.error == null) item("rak") { RowSkeleton("Top 10 populer", m.posters, 2f / 3f) } } else if (l.isNotEmpty()) item("rak") { BookRow(l.take(KomikPicks.TOP), onOpen) } }
            item("baru") { FreshList(fresh, onOpen) }
            item("gacha") { ComicGacha(Comics.query.src, popular.items.orEmpty() + fresh.items.orEmpty() + kinds.flatMap { it.third.items.orEmpty() }, onOpen) }
            if (feed != null) item("terbaik") { BestRow(feed, onOpen) }
            item("koleksi") { KindGrid(kinds, onOpen) }
            if (feed != null) {
                item("terbanyak") { MostList(feed, onOpen) }
                feed.alike?.let { (last, list) -> item("mirip") { SimilarRow(last, list, onOpen) } }
                item("tamat") { CoverRow("Sudah tamat", "end", Color(0xFF5DD39E), "", feed.done.ready(), { find(status = "completed", sort = "popular") }, onOpen = onOpen) }
                feed.genre?.let { (name, list) -> item("genre") { CoverRow("Genre hari ini: $name", "genre", Color(0xFFB9A2FF), "Berganti setiap hari", list.ready(), { find(genre = name) }, onOpen = onOpen) } }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
