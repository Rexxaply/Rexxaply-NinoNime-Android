package com.ninonime.desktop.ui.drama

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.ui.browse.BrowseHeader
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.RowSkeleton
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.home.CinemaRow
import com.ninonime.desktop.ui.home.HeroBanner
import com.ninonime.desktop.ui.home.HeroSkeleton
import com.ninonime.desktop.ui.home.PosterRow
import com.ninonime.desktop.ui.home.RankRow
import com.ninonime.desktop.ui.home.TicketRow

/** Beranda khusus Drama & Film: banner tren, peringkat Jepang dan Korea, film, negara, dan genre. */
@Composable
fun DramaContent(d: DramaData, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, onBrowse: (String, String) -> Unit, onRetry: () -> Unit) {
    val m = LocalMetrics.current
    val look = Look.of("drama")
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }
    if (d.empty) {
        Column(Modifier.fillMaxSize()) {
            BrowseHeader(look, emptyList())
            Notice("Drama & Film belum bisa dimuat", "Sumbernya tidak menjawab dari jaringan ini. Coba lagi, atau buka lewat aplikasi HP.", icon = "film", action = "Coba lagi", onAction = onRetry)
        }
        return
    }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            item("tren") {
                val trend = d.shelves[DramaShelf.TRENDING]
                Box { when { trend == null -> HeroSkeleton(); trend.isNotEmpty() -> HeroBanner(trend.take(6), scrolled, onPlay, onOpen) }; BackPill(Modifier.zIndex(80f).padding(start = m.pad.dp, top = 12.dp)) }
            }
            DramaShelf.entries.filter { it != DramaShelf.TRENDING }.forEach { s ->
                val items = d.shelves[s]
                if (items == null) item(s.key) { RowSkeleton(s.title, m.posters, 2f / 3f) }
                else if (items.isNotEmpty()) item(s.key) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle(s.title, if (s.moviesOnly) "film" else if (s == DramaShelf.LATEST_SERIES) "tv" else "star", look.accent) { onBrowse(s.kind, "") }
                        when (s) {
                            DramaShelf.TOP_JAPAN, DramaShelf.TOP_KOREA -> RankRow(s.title, items.take(10), onOpen)
                            DramaShelf.BOX_MOVIES -> CinemaRow(s.title, items, look.accent, onOpen)
                            DramaShelf.LATEST_MOVIES -> TicketRow(s.title, items, look.accent, onOpen)
                            else -> PosterRow(s.title, items, onOpen)
                        }
                    }
                }
                if (s == DramaShelf.TOP_KOREA) item("negara") { CountryRow { onBrowse(DramaShelf.COUNTRY, it) } }
            }
            if (d.genres.isNotEmpty()) item("genre") { GenreCloud(d.genres, look.accent) { onBrowse(DramaShelf.GENRE, it) } }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
