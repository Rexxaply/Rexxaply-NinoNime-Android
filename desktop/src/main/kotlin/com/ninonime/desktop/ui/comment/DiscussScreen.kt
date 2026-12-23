package com.ninonime.desktop.ui.comment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Discussion
import com.ninonime.app.data.Social
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.Notice

private const val PAGE = 20

/** Semua diskusi, terbaru dulu; yang lama menyusul saat digulir. */
@Composable
internal fun DiscussScreen() {
    val nav = LocalNavigator.current
    var list by remember { mutableStateOf(Social.discussCache) }; var error by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf(false) }; var kick by remember { mutableIntStateOf(0) }
    LaunchedEffect(kick) {
        error = null
        runCatching { Social.discussions(limit = PAGE) }.onSuccess { l -> list = l; Social.discussCache = l; more = l.size >= PAGE && l.all { it.threaded } }.onFailure { if (list == null) error = it.message ?: "Diskusi belum bisa dimuat." }
    }
    DiscussList(list, error, more, { kick++ }, {
        val now = list.orEmpty()
        runCatching { Social.discussions(before = now.last().c.id, limit = PAGE) }.onSuccess { n -> list = (now + n).distinctBy { it.c.id }; more = n.size >= PAGE }.onFailure { more = false }
    }) { nav.discuss(it) }
}

@Composable
internal fun DiscussList(list: List<Discussion>?, error: String?, more: Boolean, onRetry: () -> Unit, onMore: suspend () -> Unit, onOpen: (Discussion) -> Unit) {
    val m = LocalMetrics.current; val grid = rememberLazyGridState()
    val near by remember(grid) { derivedStateOf { grid.layoutInfo.let { (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 4 } } }
    LaunchedEffect(near, more, list?.size) { if (near && more && !list.isNullOrEmpty()) onMore() }
    LazyVerticalGrid(GridCells.Fixed(m.tickets.count), Modifier.fillMaxSize(), grid, PaddingValues(start = m.pad.dp, end = m.pad.dp, top = 10.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(m.gap.dp), horizontalArrangement = Arrangement.spacedBy(m.gap.dp)) {
        item(span = { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(bottom = 8.dp), Arrangement.spacedBy(12.dp)) {
                BackPill()
                Text("Diskusi", fontSize = (m.h2 * 1.45f).coerceAtMost(46f).sp, fontWeight = FontWeight.Bold)
            }
        }
        when {
            error != null -> item(span = { GridItemSpan(maxLineSpan) }) { Notice("Diskusi belum bisa dimuat", error, icon = "refresh", action = "Coba lagi", onAction = onRetry) }
            list == null -> item(span = { GridItemSpan(maxLineSpan) }) { Text("Memuat diskusi…", fontSize = 14.5.sp, color = Nn.Mu) }
            list.isEmpty() -> item(span = { GridItemSpan(maxLineSpan) }) { Notice("Belum ada diskusi", "Tulis komentar di halaman Info anime untuk memulai.", icon = "msg") }
            else -> items(list, { it.c.id }) { d -> DiscussCard(d, 4, Modifier.height(258.dp)) { onOpen(d) } }
        }
    }
}
