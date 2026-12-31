package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.GachaDraw
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.GachaCard
import com.ninonime.app.ui.common.GachaState
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn

private val animeGacha = GachaState<Anime>()
private val dramaGacha = GachaState<Anime>()

/** Judul yang sudah ada di rak Beranda: nama yang lewat selagi mengacak, dan cadangan bila katalognya tidak terjangkau. */
private fun homePool(): List<Anime> =
    (HomeStore.hot.orEmpty() + HomeStore.season.toList() + HomeStore.donghuaSeason.orEmpty() + listOf("anime", "donghua", "end", "movie").flatMap { HomeStore.shelf[it].orEmpty() })
        .filter { GachaDraw.fits(it) && it.category != ContentCategory.DRAMA }.distinctBy { it.id }

private fun dramaPool(): List<Anime> = DramaHubStore.shelves.values.flatten().filter(GachaDraw::fits).distinctBy { it.id }

@Composable
internal fun AnimeGacha() = Column(Modifier.padding(top = 26.dp)) {
    Text("Gacha Anime", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp), modifier = Modifier.padding(bottom = 12.dp))
    WatchGacha(animeGacha, ::homePool, "Genre anime", { GachaLogic.watchGenres() }) { recent, want -> GachaDraw.anime(homePool(), recent, want) }
}

/** Gacha di halaman Drama & Film: seri dan film dari rak dan genre yang sama dengan halamannya. */
@Composable
internal fun DramaGacha(modifier: Modifier) = Column(modifier.padding(start = 20.dp, end = 20.dp, top = 28.dp)) {
    Text("Gacha Drama & Film", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, modifier = Modifier.padding(bottom = 12.dp))
    WatchGacha(dramaGacha, ::dramaPool, "Genre drama & film", { (DramaHubStore.genres?.ifEmpty { null } ?: SourceRegistry.dramaGenres()).map { it.name to it.name } }) { recent, want -> GachaDraw.drama(dramaPool(), recent, want) }
}

@Composable
private fun WatchGacha(state: GachaState<Anime>, pool: () -> List<Anime>, genreTitle: String, genres: suspend () -> List<Pair<String, String>>, draw: suspend (List<String>, List<String>) -> Anime?) {
    val open = LocalOpenAnime.current
    GachaCard(
        state, "Bingung mau nonton apa? Acak kartunya, nanti dipilihkan satu.", "Tonton", "play",
        keyOf = { "${it.id}" },
        faceOf = GachaDraw::face,
        pool = pool, draw = draw, genreTitle = genreTitle, genres = genres,
        art = { a, m -> PosterImage(uprightCover(a), a.title, m) },
        onOpen = { open(it, "gacha") }, onPlay = { PlayerHost.openFirst(it) },
    )
}
