package com.ninonime.desktop.ui.komik

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.ninonime.desktop.komik.ComicCovers
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.rememberImage

/** Sampul komik yang selalu tegak: gambar mendatar dari daftar diganti sampul dari halaman infonya. */
@Composable
internal fun ComicCover(src: String, id: String, cover: String, desc: String?, width: Float, modifier: Modifier = Modifier) {
    val known = ComicCovers.of(src, id)
    val url = remember(src, known, cover) { ComicFetch.cover(src, known ?: cover) }
    if (known != null || !ComicCovers.flat(src)) { Cover(url, desc, width, modifier); return }
    val img by rememberImage(url, width)
    val wide = img?.let { it.width > it.height * .9f } == true
    LaunchedEffect(wide, src, id) { if (wide) ComicCovers.find(src, id) }
    // selama dicarikan, tempatnya dibiarkan kosong supaya gambar mendatarnya tidak sempat berkedip
    Cover(if (wide && !ComicCovers.gaveUp(src, id)) "" else url, desc, width, modifier)
}
