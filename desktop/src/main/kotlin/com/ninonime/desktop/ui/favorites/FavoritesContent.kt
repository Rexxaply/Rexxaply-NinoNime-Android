package com.ninonime.desktop.ui.favorites

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.SlideTabs
import com.ninonime.desktop.ui.download.DownloadAsks

/** Favorit, tersusun seperti di HP: tab Koleksi, Riwayat, dan Unduhan, pencarian di masing-masing, lalu isinya. */
@Composable
fun FavoritesContent(
    rows: List<SavedRow>?, failed: Boolean, history: List<WatchEntry>,
    onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, onForget: (Set<Int>) -> Unit, onExplore: () -> Unit, onRetry: () -> Unit,
) {
    val m = LocalMetrics.current
    val v = FavoritesView
    var ask by remember { mutableStateOf<Set<Int>?>(null) }
    val asks = remember { DownloadAsks() }
    val tabs: @Composable (Modifier) -> Unit = { SlideTabs(listOf("Koleksi", "Riwayat", "Unduhan"), v.tab, it) { t -> v.tab = t } }
    val find: @Composable (Modifier) -> Unit = {
        when (v.tab) {
            0 -> FindField(v.findSaved, "Cari di koleksi", it) { t -> v.findSaved = t }
            1 -> FindField(v.findHistory, "Cari di riwayat", it) { t -> v.findHistory = t }
            else -> FindField(v.findDownloads, "Cari di unduhan", it) { t -> v.findDownloads = t }
        }
    }
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 10.dp, bottom = 14.dp), Arrangement.spacedBy(14.dp)) {
                val title = (m.h2 * 1.5f).coerceAtMost(46f)
                if (m.width < 900) { Text("Favorit", fontSize = title.sp, fontWeight = FontWeight.Bold); tabs(Modifier.fillMaxWidth()); find(Modifier.fillMaxWidth()) }
                else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
                    Text("Favorit", fontSize = title.sp, fontWeight = FontWeight.Bold)
                    tabs(Modifier.width((m.content * .30f).coerceIn(330f, 500f).dp))
                    Box(Modifier.weight(1f), Alignment.CenterEnd) { find(Modifier.width((m.content * .26f).coerceIn(240f, 460f).dp)) }
                }
            }
            AnimatedContent(v.tab, Modifier.fillMaxWidth().weight(1f), transitionSpec = {
                val way = if (targetState > initialState) 1 else -1
                (fadeIn(tween(260, 60)) + slideInHorizontally(tween(340)) { way * it / 14 }) togetherWith (fadeOut(tween(130)) + slideOutHorizontally(tween(240)) { -way * it / 20 })
            }) { t ->
                when (t) {
                    0 -> CollectionPane(rows, failed, onOpen, onExplore, onRetry)
                    1 -> HistoryPane(history, onOpen, onPlay, { ask = it }, onExplore)
                    else -> DownloadsPane(asks)
                }
            }
        }
        asks.Asks()
        ask?.let { ids ->
            Ask(
                if (ids.size == 1) "Hapus dari riwayat?" else "Bersihkan semua riwayat?",
                "Posisi terakhir dan tanda episode yang sudah ditonton ikut hilang, juga di HP yang memakai akun ini.", "Hapus", { ask = null },
            ) { ask = null; onForget(ids) }
        }
    }
}
