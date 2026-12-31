package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.GachaComic
import com.ninonime.app.data.GachaDraw
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.ui.common.GachaCard
import com.ninonime.app.ui.common.GachaState
import com.ninonime.app.ui.cover.ComicImage

private val komikGacha = GachaState<GachaComic>()

/** Judul yang sudah dimuat di Beranda untuk sumber ini. */
private fun homePool(src: String): List<KomikItem> =
    GachaDraw.comics(KomikCache.homeTop[src].orEmpty() + KomikCache.homeList(src, "", "update").items + HOME_KINDS.flatMap { (id, _) -> KomikCache.homeList(src, id, "update").items })

/** Gacha Komik di Beranda Ninokuu, mengundi dari sumber yang sedang dipilih. */
@Composable
internal fun KomikGacha(src: String, modifier: Modifier, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) = Column(modifier) {
    SectionTitle("Gacha Komik", Modifier.padding(bottom = 12.dp))
    GachaCard(
        komikGacha, "Bingung mau baca apa? Acak kartunya, nanti dipilihkan satu.", "Baca", KomikIcons.READ,
        keyOf = { GachaDraw.keyOf(it.item) },
        faceOf = { GachaDraw.face(it, srcName(it.item.src)) },
        pool = { homePool(src).map { GachaComic(it, null) } }, draw = { recent, want -> GachaDraw.comic(src, srcName(src), homePool(src), (KomikLibrary.hist + KomikCache.reads).mapTo(HashSet()) { "${it.src}|${it.id}" }, recent, want) },
        genreTitle = "Genre komik", genres = { GachaDraw.comicGenres(src) },
        art = { g, m -> ComicImage(g.item.src, g.item.id, g.item.cover, g.item.title, m, w = 360) },
        onOpen = { onOpen(it.item) }, onPlay = { onRead(it.item) },
    )
}
