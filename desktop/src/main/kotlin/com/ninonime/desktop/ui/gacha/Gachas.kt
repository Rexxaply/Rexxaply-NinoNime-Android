package com.ninonime.desktop.ui.gacha

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.GachaComic
import com.ninonime.app.data.GachaDraw
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.GachaState
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.komik.ComicCover

/* Tiga Gacha yang sama dengan di HP. Hasil terakhirnya tetap ada selama aplikasi terbuka. */

internal val animeGacha = GachaState<Anime>()
internal val dramaGacha = GachaState<Anime>()
internal val comicGacha = GachaState<GachaComic>()

private const val WIDE = 220f

private fun watch(title: String, genreTitle: String, loaded: List<Anime>, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, genres: suspend () -> List<Pair<String, String>>, draw: suspend (List<Anime>, List<String>, List<String>) -> Anime?) = GachaKit<Anime>(
    title, "Bingung mau nonton apa? Acak kartunya, nanti dipilihkan satu.", "Tonton", "play", genreTitle,
    { "${it.id}" }, { GachaDraw.face(it) }, { loaded }, { recent, want -> draw(loaded, recent, want) }, genres, { a, mod -> Cover(coverOf(a), a.title, WIDE, mod) }, onOpen, onPlay,
)

/** [loaded] = judul yang sudah tampil di halamannya. */
@Composable
internal fun AnimeGacha(loaded: List<Anime>, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, state: GachaState<Anime> = animeGacha) {
    val l = loaded.filter { GachaDraw.fits(it) && it.category != ContentCategory.DRAMA }.distinctBy { it.id }
    GachaPanel(state, watch("Gacha Anime", "Genre anime", l, onOpen, onPlay, { GachaLogic.watchGenres() }) { home, recent, want -> GachaDraw.anime(home, recent, want) }, Nn.RedT)
}

@Composable
internal fun DramaGacha(loaded: List<Anime>, genres: List<String>, onOpen: (Anime) -> Unit, onPlay: (Anime) -> Unit, state: GachaState<Anime> = dramaGacha) {
    val l = loaded.filter { GachaDraw.fits(it) }.distinctBy { it.id }
    GachaPanel(state, watch("Gacha Drama & Film", "Genre drama & film", l, onOpen, onPlay, { genres.ifEmpty { SourceRegistry.dramaGenres().map { it.name } }.map { it to it } }) { home, recent, want -> GachaDraw.drama(home, recent, want) }, Look.of("drama").accent)
}

/** Mengundi dari sumber yang sedang dipilih. */
@Composable
internal fun ComicGacha(src: String, loaded: List<KomikItem>, onOpen: (KomikItem) -> Unit, state: GachaState<GachaComic> = comicGacha) {
    val l = GachaDraw.comics(loaded)
    GachaPanel(state, GachaKit(
        "Gacha Komik", "Bingung mau baca apa? Acak kartunya, nanti dipilihkan satu.", "Baca", "read", "Genre komik",
        { GachaDraw.keyOf(it.item) }, { GachaDraw.face(it, Comics.sourceName(it.item.src)) }, { l.map { GachaComic(it, null) } },
        { recent, want -> GachaDraw.comic(src, Comics.sourceName(src), l, KomikLibrary.hist.mapTo(HashSet()) { "${it.src}|${it.id}" }, recent, want) }, { GachaDraw.comicGenres(src) },
        { g, mod -> ComicCover(g.item.src, g.item.id, g.item.cover, g.item.title, WIDE, mod) },
        { onOpen(it.item) }, { g -> g.item.let { c -> Reader.read(Comics.info(c.src, c.id, c.title, c.cover)) } },
    ), Nn.RedT)
}
