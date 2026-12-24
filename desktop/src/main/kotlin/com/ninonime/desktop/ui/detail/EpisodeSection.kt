package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.SeasonLogic
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Chip
import com.ninonime.desktop.ui.common.SectionHead

/**
 * Episode sebagai baris-baris LazyColumn: judul dengan ribuan episode (One Piece) tetap ringan karena hanya baris yang terlihat yang dibuat.
 */
fun LazyListScope.episodeSection(d: DetailData, eps: EpisodeList, season: Int, pane: DetailPane, onSeason: (Int) -> Unit, onPlay: (Int) -> Unit) {
    val m = pane.m
    val shown = eps.inSeason(season)
    item("ep-judul") { pane.Room { EpisodeHead(eps, season, shown.size, d.episodes == null, m, onSeason) } }
    if (shown.isEmpty()) return
    val fit = m.episodes
    val rows = shown.asReversed().chunked(fit.count)      // terbaru di atas, seperti bawaan HP
    // baris digabung per beberapa supaya jaraknya mengikuti kartu, bukan jarak antarseksi
    val packs = rows.chunked(4)
    items(packs.size, key = { "ep-$season-$it" }) { p ->
        pane.Room {
            Column(pane.follow(p).fillMaxWidth().padding(horizontal = m.pad.dp), verticalArrangement = Arrangement.spacedBy(m.gap.dp)) {
                packs[p].forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(m.gap.dp)) { row.forEach { n -> Box(Modifier.width(fit.width.dp)) { EpisodeCard(d, eps, n, fit.width) { onPlay(n) } } } }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpisodeHead(eps: EpisodeList, season: Int, count: Int, loading: Boolean, m: Metrics, onSeason: (Int) -> Unit) = Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionHead(if (count > 0) "Episode ($count)" else "Episode")
    if (eps.seasons) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        eps.groups.forEach { g -> Chip(SeasonLogic.chipLabel(g.season), g.season == season) { onSeason(g.season) } }
    }
    if (count == 0) Text(if (loading) "Memuat daftar episode…" else "Belum ada episode yang tayang.", color = Nn.Mu)
}
