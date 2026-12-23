package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import kotlinx.coroutines.delay

/** [episodes] null = masih dimuat; [last] = baris riwayat judul ini. */
data class DetailData(val anime: Anime, val episodes: List<EpInfo>?, val thumbs: Map<Int, String>, val related: List<Anime>, val error: String?, val last: WatchEntry?)

/** Susunan halaman Info; tiap seksi ada di berkasnya sendiri. */
@Composable
fun DetailContent(d: DetailData, onPlay: (Int) -> Unit, onOpen: (Anime) -> Unit, onRetry: () -> Unit, jump: Boolean = false, comments: (@Composable (EpisodeList) -> Unit)? = null, save: @Composable () -> Unit) {
    val m = LocalMetrics.current
    val list = rememberLazyListState()
    val density = LocalDensity.current
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }
    val eps = remember(d.anime, d.episodes) { EpisodeList(d.anime, d.episodes.orEmpty()) }
    var season by remember(eps.groups) { mutableIntStateOf(eps.firstSeason(d.last?.episode)) }
    // dibuka dari sebuah diskusi: langsung ke komentarnya begitu daftar episodenya siap
    LaunchedEffect(jump, d.episodes != null) { if (jump && d.episodes != null) { delay(350); list.animateScrollToItem((list.layoutInfo.totalItemsCount - (if (d.related.isEmpty()) 1 else 2)).coerceAtLeast(0)) } }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            item("kepala") { DetailHeader(d, eps, scrolled, onPlay, onRetry, save) }
            if (!eps.single) episodeSection(d, eps, season, m, { season = it }, onPlay)
            if (comments != null) item("komentar") { Box(Modifier.padding(horizontal = m.pad.dp)) { comments(eps) } }
            if (d.related.isNotEmpty()) item("serupa") { SimilarRow(d.related, onOpen) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
