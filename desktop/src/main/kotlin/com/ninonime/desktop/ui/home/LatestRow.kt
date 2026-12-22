package com.ninonime.desktop.ui.home

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.PagedRow
import com.ninonime.desktop.ui.common.PosterCard

/** Anime dan donghua yang episodenya baru keluar. */
@Composable
fun LatestRow(items: List<Anime>, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.posters
    PagedRow("Update Terbaru", items, fit, { it.id }) { a, _ -> PosterCard(a, fit.width) { onOpen(a) } }
}
