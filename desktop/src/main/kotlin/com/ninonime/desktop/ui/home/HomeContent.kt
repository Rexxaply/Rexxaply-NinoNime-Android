package com.ninonime.desktop.ui.home

import com.ninonime.desktop.ui.party.FlashSection
import com.ninonime.app.data.Flashbacks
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Birthday
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.shell.BarShade
import com.ninonime.desktop.ui.comment.DiscussSection
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.RowSkeleton
import com.ninonime.desktop.ui.common.rememberTint
import com.ninonime.desktop.ui.gacha.AnimeGacha
import com.ninonime.desktop.ui.leader.LeaderSection
import com.ninonime.desktop.ui.party.BirthdaySection

/** Susunan Beranda; tiap seksi ada di berkasnya sendiri. */
@Composable
fun HomeContent(data: HomeData, history: List<WatchEntry>, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, onAll: (String) -> Unit, onRetry: () -> Unit, talks: @Composable () -> Unit = { DiscussSection() }, leaders: @Composable () -> Unit = { LeaderSection() }) {
    val m = LocalMetrics.current
    if (data.empty) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Notice("Beranda belum bisa dimuat", "Cek internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry)
        }
        return
    }
    val list = rememberLazyListState()
    LaunchedEffect(history.isNotEmpty()) { Birthday.load(); Flashbacks.load() }
    val density = LocalDensity.current
    // jarak gulir banner dalam dp; dibaca saat menggambar saja, jadi menggulir tidak menyusun ulang halaman
    val scrolled = { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }
    var shown by remember { mutableStateOf("") }
    val glow by rememberTint(shown)
    // cahaya halaman mengikuti warna sampul yang sedang tampil di banner
    Box(Modifier.fillMaxSize().drawBehind { drawRect(Brush.radialGradient(listOf(glow.copy(alpha = .20f), Color.Transparent), Offset(size.width * .78f, size.height * .1f), size.maxDimension * .75f)) }) {
        LazyColumn(Modifier.fillMaxSize(), list, contentPadding = PaddingValues(top = if (data.hero?.isEmpty() == true) m.topBar.dp else 0.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            item("hero") {
                when { data.hero == null -> HeroSkeleton(); data.hero.isNotEmpty() -> HeroBanner(data.hero, scrolled, onPlay, onOpen) { shown = it.cover } }
            }
            if (history.isNotEmpty()) item("lanjut") { ContinueRow(history, onPlay) }
            item("peringkat") { leaders() }
            if (Birthday.line.isNotEmpty()) item("ultah") { BirthdaySection(Birthday.line) }
            if (Flashbacks.now != null || Flashbacks.ready != null) item("balik") { FlashSection() }
            item("terbaru") {
                if (data.latest == null) RowSkeleton("New Update", m.updates, 1.06f) else if (data.latest.isNotEmpty()) LatestRow(data.latest, onOpen) { onAll("season") }
            }
            item("gacha") { AnimeGacha(data.hero.orEmpty() + data.hot.orEmpty() + data.latest.orEmpty() + data.shelves.values.flatten(), onOpen, onPlay) }
            item("quote") { QuoteLine() }
            item("hot") { if (data.hot == null) RowSkeleton(HOT_TITLE, m.ranks, 1.04f) else if (data.hot.isNotEmpty()) HotRow(data.hot, onOpen) { onAll("hot") } }
            Shelf.entries.forEach { s ->
                val items = data.shelves[s]
                if (items == null || items.isNotEmpty()) item("rak-${s.kind}") {
                    if (items == null) RowSkeleton(s.title, m.posters, 2f / 3f) else ShelfRow(s, items, onPlay, onOpen) { onAll(s.kind) }
                }
            }
            item("diskusi") { talks() }
        }
        BarShade { (scrolled() - 60f) / 160f }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
