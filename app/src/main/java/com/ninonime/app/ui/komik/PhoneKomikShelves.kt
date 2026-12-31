package com.ninonime.app.ui.komik

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPoster
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.cover.BentoShelf
import com.ninonime.app.ui.cover.BentoSkeleton
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.cover.CoverBadge
import com.ninonime.app.ui.cover.SoftCover
import com.ninonime.app.ui.cover.SpotlightShelf
import com.ninonime.app.ui.cover.SpotlightSkeleton
import com.ninonime.app.ui.cover.StripShelf
import com.ninonime.app.ui.cover.StripSkeleton
import com.ninonime.app.ui.cover.Tile

/** Rak Beranda Ninokuu di HP tegak: Manga = Bento, Manhwa = strip ringkas, Manhua = Spotlight. Tablet tetap memakai [KomikShelf] biasa. */
@Composable
internal fun PhoneKomikShelf(type: String, items: List<KomikItem>, row: LazyListState, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit) {
    val tiles = items.map { tileOf(it, onOpen, onRead) }
    val wide = Modifier.edgeToEdge(20.dp)
    when (type) {
        "manga" -> BentoShelf(tiles, row, wide)
        "manhua" -> SpotlightShelf(tiles, row, "Baca", "Update terbaru", wide)
        else -> StripShelf(tiles, row, wide)
    }
}

@Composable
internal fun PhoneKomikSkeleton(type: String) = when (type) { "manga" -> BentoSkeleton(); "manhua" -> SpotlightSkeleton(); else -> StripSkeleton() }

@Composable
private fun tileOf(c: KomikItem, onOpen: (KomikItem) -> Unit, onRead: (KomikItem) -> Unit): Tile = remember(c) {
    val score = scoreText(c.score, c.src)
    Tile(
        key = "${c.src}|${c.id}", title = c.title,
        line = listOf(typeName(c.type), if (score.isEmpty()) "" else "★ $score").filter { it.isNotEmpty() }.joinToString(" · "), genres = c.alt,
        art = { m -> ComicImage(c.src, c.id, c.cover, c.title, m, w = 420) },
        soft = { m -> SoftComic(c, m) },
        badge = { m -> if (score.isNotEmpty()) CoverBadge(score, m) },
        onPlay = { onRead(c) }, onOpen = { onOpen(c) },
    )
}

@Composable
private fun SoftComic(c: KomikItem, modifier: Modifier) {
    val url = remember(c.cover) { KomikImg.direct(c.cover) }
    val headers = remember(c.src, c.cover) { KomikPoster.referer(c.src, c.cover)?.let { mapOf("Referer" to it) }.orEmpty() }
    SoftCover(url, modifier, headers)
}
