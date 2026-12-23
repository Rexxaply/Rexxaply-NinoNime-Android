package com.ninonime.desktop.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.SectionTitle

/** Update Terbaru: yang paling baru tampil setinggi dua kartu, sisanya bertumpuk dua. Di jendela sempit satu kartu per kolom. */
@Composable
fun LatestRow(items: List<Anime>, onOpen: (Anime) -> Unit, onAll: () -> Unit) {
    val m = LocalMetrics.current
    val look = Look.of("season")
    val columns = remember(items, m.compact) {
        if (m.compact || items.size < 3) items.map { listOf(it) } else listOf(items.take(1)) + items.drop(1).chunked(2).filter { it.size == 2 }
    }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle(look.title, look.icon, look.accent, onAll)
        DragRow(look.title, columns, m.updates, { it.first().id }) { col, i ->
            if (i == 0 && !m.compact && columns.size > 1 && items.size >= 3) UpdateFeature(col[0], look.accent) { onOpen(col[0]) }
            else Column(verticalArrangement = Arrangement.spacedBy(m.gap.dp)) { col.forEach { a -> UpdateCard(a, look.accent) { onOpen(a) } } }
        }
    }
}
