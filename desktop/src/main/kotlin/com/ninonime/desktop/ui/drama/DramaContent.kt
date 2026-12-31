package com.ninonime.desktop.ui.drama

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.ui.browse.BrowseHeader
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.RowSkeleton
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.gacha.DramaGacha
import com.ninonime.desktop.ui.home.CinemaRow
import com.ninonime.desktop.ui.home.PosterRow
import com.ninonime.desktop.ui.home.RankRow
import com.ninonime.desktop.ui.home.TicketRow
import kotlinx.coroutines.launch

/** Beranda khusus Drama & Film: banner tren, peringkat Jepang dan Korea, film, negara, gacha, dan genre. */
@Composable
fun DramaContent(d: DramaData, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, onBrowse: (String, String) -> Unit, onRetry: () -> Unit) {
    val m = LocalMetrics.current
    val look = Look.of("drama")
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }
    val scope = rememberCoroutineScope()
    if (d.empty) {
        Column(Modifier.fillMaxSize().padding(top = m.topBar.dp)) {
            BrowseHeader(look, emptyList(), "drama")
            Notice("Drama & Film belum bisa dimuat", "Sumbernya tidak menjawab dari jaringan ini. Coba lagi, atau buka di HP.", icon = "drama", action = "Coba lagi", onAction = onRetry)
        }
        return
    }
    val trend = d.shelves[DramaShelf.TRENDING]
    // urutan seksi, juga dipakai menu di atas untuk meloncat ke Negara dan Genre
    val order = buildList {
        add(if (trend?.isEmpty() == true) "sela" else HERO)
        DramaShelf.entries.filter { it != DramaShelf.TRENDING }.forEach { s ->
            if (d.shelves[s]?.isEmpty() != true) add(s.key)
            if (s == DramaShelf.TOP_KOREA) add(COUNTRY)
        }
        add(GACHA)
        if (d.genres.isNotEmpty()) add(GENRE)
    }
    fun jump(key: String) { val i = order.indexOf(key); if (i >= 0) scope.launch { list.animateScrollToItem(i, -(m.topBar * density.density).toInt()) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            order.forEach { key ->
                when (key) {
                    "sela" -> item(key) { Spacer(Modifier.height((m.topBar * 2).dp)) }
                    HERO -> item(key) { if (trend == null) DramaHeroSkeleton() else DramaHero(trend.take(8), scrolled, onPlay, onOpen) }
                    COUNTRY -> item(key) { CountryRow { onBrowse(DramaShelf.COUNTRY, it) } }
                    GACHA -> item(key) { DramaGacha(d.shelves.values.flatten(), d.genres, onOpen, onPlay) }
                    GENRE -> item(key) { GenreCloud(d.genres, look.accent) { onBrowse(DramaShelf.GENRE, it) } }
                    else -> item(key) { Shelf(DramaShelf.entries.first { it.key == key }, d, onOpen, onBrowse) }
                }
            }
        }
        DramaBar({ ((scrolled() - dramaHeroHeight(m) * .55f) / 90f).coerceIn(0f, 1f) }, { onBrowse(it, "") }, { jump(COUNTRY) }, { jump(GENRE) })
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

private const val HERO = "tren"
private const val COUNTRY = "negara"
private const val GENRE = "genre"
private const val GACHA = "gacha"

@Composable
private fun Shelf(s: DramaShelf, d: DramaData, onOpen: (Anime) -> Unit, onBrowse: (String, String) -> Unit) {
    val items = d.shelves[s] ?: return RowSkeleton(s.title, LocalMetrics.current.posters, 2f / 3f)
    val accent = Look.of("drama").accent
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(s.title, Look.of(s.kind).icon, accent) { onBrowse(s.kind, "") }
        when (s) {
            DramaShelf.TOP_JAPAN, DramaShelf.TOP_KOREA -> RankRow(s.title, items.take(10), onOpen)
            DramaShelf.BOX_MOVIES -> CinemaRow(s.title, items, accent, onOpen)
            DramaShelf.LATEST_MOVIES -> TicketRow(s.title, items, accent, onOpen)
            else -> PosterRow(s.title, items, onOpen)
        }
    }
}
