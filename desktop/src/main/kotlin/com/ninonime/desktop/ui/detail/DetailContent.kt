package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.foundation.background
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.scrollable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.music.SongDeck
import com.ninonime.desktop.ui.download.AlqanimeBatchSection
import kotlinx.coroutines.launch

/** [episodes] null = masih dimuat; [last] = baris riwayat judul ini. */
data class DetailData(val anime: Anime, val episodes: List<EpInfo>?, val thumbs: Map<Int, String>, val related: List<Anime>, val error: String?, val last: WatchEntry?)

/**
 * Susunan halaman Info; tiap seksi ada di berkasnya sendiri. Layar lebar: kepala halaman, lalu kolom info di kiri yang ikut menempel saat digulir
 * dan tab di kanan. Jendela sempit: kolom info pindah ke atas tab.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun DetailContent(
    d: DetailData, onOpen: (Anime) -> Unit, act: DetailActions, more: DetailMore = DetailMore(), start: InfoTab? = null,
    deck: SongDeck, comments: (@Composable (EpisodeList) -> Unit)? = null, save: @Composable () -> Unit,
) {
    val m = LocalMetrics.current
    val list = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }
    val eps = remember(d.anime, d.episodes) { EpisodeList(d.anime, d.episodes.orEmpty()) }
    var season by remember(eps.groups) { mutableIntStateOf(eps.firstSeason(d.last?.episode)) }
    val tabs = InfoTab.of(d.anime.category, eps.single).filter { it != InfoTab.COMMENTS || comments != null }
    var picked by rememberSaveable(d.anime.id) { mutableStateOf(start ?: InfoTab.EPISODE) }
    val tab = if (picked in tabs) picked else tabs.firstOrNull()
    var staff by rememberSaveable { mutableStateOf(false) }
    var lang by rememberSaveable { mutableStateOf("Japanese") }
    var viewing by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(tab) { tab?.let(act.need) }
    // lagunya milik tab Soundtrack: berhenti begitu tab atau halamannya ditinggalkan, sama seperti di HP
    if (tab == InfoTab.SONGS) DisposableEffect(deck) { onDispose { deck.stop() } }

    val wide = DetailPane.wide(m)
    val pane = remember(m) { DetailPane.of(m) }
    val tabAt = if (wide) 1 else 2
    val side = rememberScrollState()
    val page = remember(list, wide) { PageScroll(list, side.takeIf { wide }) }
    // dibuka dari sebuah diskusi: langsung ke komentarnya
    LaunchedEffect(Unit) { if (start != null) list.scrollToItem(tabAt) }
    val tone = rememberPageTone(d.anime)
    CompositionLocalProvider(LocalPageTone provides tone) { Box(Modifier.fillMaxSize().background(tone.back)) {
        Box(Modifier.fillMaxSize().scrollable(page, Orientation.Vertical, reverseDirection = true)) {
            LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp), userScrollEnabled = false) {
                item("kepala") { DetailHeader(d, eps, scrolled, act, more.manga, save) }
                if (!wide) item("info") { InfoStrip(d.anime, more) }
                if (tabs.size > 1 && tab != null) stickyHeader("tab") {
                    pane.Room { InfoTabs(tabs, tab) { t -> picked = t; if (list.firstVisibleItemIndex >= tabAt) scope.launch { list.scrollToItem(tabAt) } } }
                }
                if (tab == InfoTab.EPISODE && d.anime.category != ContentCategory.MATURE && d.anime.category != ContentCategory.DRAMA) item("archive_batch") {
                    pane.Room { AlqanimeBatchSection(d.anime, Modifier.padding(horizontal = pane.m.pad.dp)) }
                }
                when (tab) {
                    InfoTab.EPISODE -> episodeSection(d, eps, season, pane, { season = it }, act.play)
                    InfoTab.CAST -> castTab(more, pane, staff, lang, { staff = it }, { lang = it }) { act.reload(InfoTab.CAST) }
                    InfoTab.SONGS -> songTab(more, pane, d.anime.cover, deck) { act.reload(InfoTab.SONGS) }
                    InfoTab.SEASON -> seasonTab(more, pane, act)
                    InfoTab.GALLERY -> galleryTab(more, pane, { viewing = it }) { act.reload(InfoTab.GALLERY) }
                    InfoTab.COMMENTS -> item("komentar") { pane.Room { Box(Modifier.padding(horizontal = LocalMetrics.current.pad.dp)) { comments?.invoke(eps) } } }
                    null -> Unit
                }
                if (d.related.isNotEmpty() && (tab == InfoTab.EPISODE || tab == InfoTab.SEASON || tabs.size < 2)) item("serupa") { pane.Room { SimilarRow(d.related, onOpen) } }
                // halaman pendek tetap bisa digulir sampai kepalanya lewat, supaya kolom info yang panjang terbaca seluruhnya
                if (wide && tab != InfoTab.EPISODE) item("alas") { Box(Modifier.fillParentMaxHeight(.35f)) }
            }
            if (wide) Box(Modifier.padding(start = m.pad.dp).width(DetailPane.side(m).dp).beside(list, m.section).verticalScroll(side, enabled = false)) { InfoColumn(d.anime, more, act) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
        viewing?.let { BigPicture(it) { viewing = null } }
    } }
}

/** Menaruh kolom info tepat di bawah kepala halaman, lalu menahannya di atas saat kepalanya sudah lewat. Yang menggulirnya [PageScroll]. */
private fun Modifier.beside(list: LazyListState, gap: Float): Modifier = layout { x, c ->
    val g = gap.dp.roundToPx()
    val head = list.layoutInfo.visibleItemsInfo.firstOrNull { it.index == 0 }
    // sebelum daftarnya pernah diukur letaknya belum diketahui: kolomnya ditahan di luar layar satu bingkai
    val y = if (head != null) maxOf(g, head.offset + head.size + g) else if (list.layoutInfo.totalItemsCount == 0) c.maxHeight else g
    val p = x.measure(c.copy(minHeight = 0, maxHeight = (c.maxHeight - y).coerceAtLeast(0)))
    layout(p.width, c.maxHeight) { p.place(0, y) }
}
