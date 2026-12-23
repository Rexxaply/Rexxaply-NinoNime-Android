package com.ninonime.desktop.ui.favorites

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.WatchEntry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Notice

/** Riwayat tontonan: yang terakhir tampil besar, sisanya berbaris di bawahnya. [onDelete] meminta konfirmasi lebih dulu. */
@Composable
internal fun HistoryPane(list: List<WatchEntry>, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, onDelete: (Set<Int>) -> Unit, onExplore: () -> Unit) {
    val m = LocalMetrics.current
    val q = FavoritesView.findHistory.trim()
    val state = rememberLazyListState()
    if (list.isEmpty()) return Notice("Belum ada riwayat tontonan", "Episode yang kamu tonton di HP atau PC muncul di sini.", icon = "history", action = "Cari tontonan", onAction = onExplore)
    val found = if (q.isEmpty()) list else list.filter { it.title.contains(q, true) }
    val last = found.firstOrNull().takeIf { q.isEmpty() }
    val rest = (if (last != null) found.drop(1) else found).distinctBy { it.animeId }
    val perRow = if (m.content >= 1050) 2 else 1
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            if (last != null) {
                item("j1") { Title("Terakhir ditonton") }
                item("terakhir") { LastWatched(last, { onOpen(last.anime) }, { onPlay(last.anime) }) { onDelete(setOf(last.animeId)) } }
            }
            item("j2") {
                Row(Modifier.fillMaxWidth().padding(end = m.pad.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Title(if (q.isEmpty()) "Tontonan sebelumnya" else "Hasil pencarian", Modifier.weight(1f))
                    Text("${rest.size} judul", fontSize = m.small.sp, color = Nn.Mu)
                    if (q.isEmpty()) LinkText("Bersihkan", icon = "trash") { onDelete(list.mapTo(HashSet()) { it.animeId }) }
                }
            }
            if (found.isEmpty()) item("cocok") { Notice("Tidak ada yang cocok dengan \"$q\"", "Coba sebagian judulnya saja.", icon = "history") }
            items(rest.chunked(perRow), { it.first().animeId }) { line ->
                Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
                    line.forEach { e -> WatchedRow(e, Modifier.weight(1f), { onOpen(e.anime) }, { onPlay(e.anime) }) { onDelete(setOf(e.animeId)) } }
                    repeat(perRow - line.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

@Composable
private fun Title(text: String, modifier: Modifier = Modifier) = LocalMetrics.current.let { m -> Text(text, modifier.padding(horizontal = m.pad.dp).padding(top = 8.dp), fontSize = m.h2.sp, fontWeight = FontWeight.Bold) }
