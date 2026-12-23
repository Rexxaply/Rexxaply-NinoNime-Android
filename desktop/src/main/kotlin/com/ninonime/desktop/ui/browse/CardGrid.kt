package com.ninonime.desktop.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.layout.Fit
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.ui.common.PosterCard
import com.ninonime.desktop.ui.home.ScreenCard
import com.ninonime.desktop.ui.home.StackCard
import com.ninonime.desktop.ui.home.TicketCard
import com.ninonime.desktop.ui.home.UpdateCard

/** Kartu halaman "Lihat semua" sama bentuknya dengan rak Beranda asalnya, jadi halamannya langsung dikenali. */
enum class CardGrid {
    POSTER, TILE, STACK, TICKET, SCREEN;

    fun fit(m: Metrics): Fit = when (this) { TILE -> m.updates; TICKET -> m.tickets; SCREEN -> m.screens; else -> m.posters }

    @Composable
    fun Row(items: List<Anime>, fit: Fit, accent: Color, onOpen: (Anime) -> Unit) {
        val m = LocalMetrics.current
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
            items.forEach { a ->
                Box(Modifier.weight(1f)) {
                    when (this@CardGrid) {
                        POSTER -> PosterCard(a, fit.width) { onOpen(a) }
                        TILE -> UpdateCard(a, accent) { onOpen(a) }
                        STACK -> StackCard(a, fit.width, accent) { onOpen(a) }
                        TICKET -> TicketCard(a, fit.width, accent) { onOpen(a) }
                        SCREEN -> ScreenCard(a, fit.width, accent) { onOpen(a) }
                    }
                }
            }
            repeat(fit.count - items.size) { Spacer(Modifier.weight(1f)) }
        }
    }

    companion object {
        fun of(kind: String): CardGrid = when (kind) {
            "season" -> TILE
            "end" -> STACK
            "movie" -> TICKET
            DramaShelf.LATEST_MOVIES.kind, DramaShelf.BOX_MOVIES.kind -> SCREEN
            else -> POSTER
        }
    }
}
