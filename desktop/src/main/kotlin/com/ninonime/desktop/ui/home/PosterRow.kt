package com.ninonime.desktop.ui.home

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.PosterCard

/** Baris sampul biasa. */
@Composable
fun PosterRow(name: String, items: List<Anime>, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.posters
    DragRow(name, items, fit, { it.id }) { a, _ -> PosterCard(a, fit.width) { onOpen(a) } }
}
