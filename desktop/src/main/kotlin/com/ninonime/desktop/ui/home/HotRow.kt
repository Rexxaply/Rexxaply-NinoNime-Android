package com.ninonime.desktop.ui.home

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.PagedRow
import com.ninonime.desktop.ui.common.PosterCard

const val HOT_TITLE = "10 Hot Anime"

/** Peringkat 10 besar, dengan nomor urut di sampulnya. */
@Composable
fun HotRow(items: List<Anime>, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.posters
    PagedRow(HOT_TITLE, items, fit, { it.id }) { a, i -> PosterCard(a, fit.width, rank = i + 1) { onOpen(a) } }
}
