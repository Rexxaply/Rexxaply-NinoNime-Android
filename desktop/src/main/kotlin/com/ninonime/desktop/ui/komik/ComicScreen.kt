package com.ninonime.desktop.ui.komik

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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.SectionTitle

/** Halaman satu komik. */
@Composable
fun ComicScreen(route: Route.Comic) {
    val nav = LocalNavigator.current
    val info = remember(route) { Comics.info(route.src, route.id, route.title, route.cover) }
    LaunchedEffect(info, Fresh.tick) { info.load(); KomikLibrary.refresh(); info.marks() }
    ComicContent(info, { Reader.read(info, it) }, { nav.comic(it.src, it.id, it.title, it.cover) }) { AnimeAction(route, info); ComicActions(info) }
}

@Composable
internal fun ComicContent(info: Comics.Info, onRead: (String?) -> Unit, onOpen: (KomikItem) -> Unit, actions: @Composable () -> Unit) {
    val m = LocalMetrics.current
    val list = rememberLazyListState()
    val density = LocalDensity.current
    var find by rememberSaveable { mutableStateOf("") }
    var oldest by rememberSaveable { mutableStateOf(false) }
    val seen = KomikReadMarks.ids(info.src, info.id)
    val last = Reader.resume(info)?.id
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), list, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.section.dp)) {
            item("kepala") { ComicHeader(info, { if (list.firstVisibleItemIndex == 0) list.firstVisibleItemScrollOffset / density.density else 5000f }, { onRead(null) }, actions) }
            val d = info.detail
            if (d == null) { if (info.error == null) item("tunggu") { Spinner(200) } }
            else {
                chapterSection(d.chapters, find, oldest, seen, last, m, { find = it }, { oldest = !oldest }, onRead)
                if (info.similar.isNotEmpty()) item("serupa") {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        SectionTitle("Mirip ini", "favorite", Nn.RedT)
                        DragRow("Mirip ini", info.similar, m.posters, { it.src + it.id }) { c, _ -> ComicCard(c, m.posters.width) { onOpen(c) } }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
