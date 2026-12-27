package com.ninonime.desktop.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.source.drama.DramaCovers

/** Alamat sampul [a]. Sampul Drama & Film yang kosong atau gagal dimuat berganti sendiri dengan sampul judul yang sama dari sumber lain. */
@Composable
fun coverOf(a: Anime): String {
    if (a.category != ContentCategory.DRAMA) return a.cover
    val swaps by DramaCovers.swaps.collectAsState()
    val slot = remember(a) { DramaCovers.slotOf(a) }
    if (a.cover.isBlank()) LaunchedEffect(slot) { DramaCovers.fill(a) }
    return swaps[slot] ?: a.cover
}

/** Sampul satu tontonan di riwayat. */
@Composable
fun coverOf(e: WatchEntry): String =
    if (e.category != ContentCategory.DRAMA) e.cover
    else coverOf(remember(e.animeId, e.cover) { Anime(id = e.animeId, title = e.title, cover = e.cover, category = e.category, sourceId = e.sourceId, sourceKey = e.sourceKey) })
