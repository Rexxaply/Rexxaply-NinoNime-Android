package com.ninonime.desktop.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.ui.common.SectionTitle

/** Rak Beranda: judulnya seragam, isinya berbeda bentuk menurut jenisnya. */
@Composable
fun ShelfRow(shelf: Shelf, items: List<Anime>, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit, onAll: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    val look = Look.of(shelf.kind)
    SectionTitle(shelf.title, look.icon, look.accent, onAll)
    when (shelf) {
        Shelf.ANIME -> AnimeStage(items, onPlay, onOpen)
        Shelf.DONGHUA -> DonghuaShowcase(items, look.accent, onOpen)
        Shelf.DRAMA -> CinemaRow(shelf.title, items, look.accent, onOpen)
        Shelf.END -> MarathonRow(items, look.accent, onOpen)
        Shelf.MOVIE -> TicketRow(shelf.title, items, look.accent, onOpen)
    }
}
