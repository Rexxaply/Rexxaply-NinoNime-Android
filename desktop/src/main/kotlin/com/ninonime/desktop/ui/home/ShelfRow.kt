package com.ninonime.desktop.ui.home

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.PagedRow
import com.ninonime.desktop.ui.common.PosterCard

/** Satu rak Beranda (Anime, Donghua, Drama & Film, Tamat, Movie). */
@Composable
fun ShelfRow(shelf: Shelf, items: List<Anime>, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.posters
    PagedRow(shelf.title, items, fit, { it.id }) { a, _ -> PosterCard(a, fit.width) { onOpen(a) } }
}
