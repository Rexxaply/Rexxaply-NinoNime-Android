package com.ninonime.desktop.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.CoverTone
import com.ninonime.app.data.ProfilePalette
import com.ninonime.app.ui.common.PageTone
import com.ninonime.app.ui.common.softTone
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.profile.rememberSeed

/** Warna halaman Info menurut sampulnya; 18+ memakai warna NinoNime. */
@Composable
internal fun rememberPageTone(a: Anime): PageTone {
    val cover = if (a.category == ContentCategory.MATURE) "" else coverOf(a)
    val seed = rememberSeed(cover, "")
    return softTone(remember(seed, cover) { CoverTone.of(seed.takeIf { cover.isNotEmpty() && it != ProfilePalette.DEFAULT }) })
}
