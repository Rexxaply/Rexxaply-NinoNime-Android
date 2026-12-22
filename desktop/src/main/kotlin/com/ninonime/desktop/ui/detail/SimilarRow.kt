package com.ninonime.desktop.ui.detail

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.PagedRow
import com.ninonime.desktop.ui.common.PosterCard

@Composable
fun SimilarRow(items: List<Anime>, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.posters
    PagedRow("Mungkin kamu suka", items.distinctBy { it.id }, fit, { it.id }) { a, _ -> PosterCard(a, fit.width) { onOpen(a) } }
}
