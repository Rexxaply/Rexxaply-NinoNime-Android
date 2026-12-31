package com.ninonime.desktop.ui.komik

import androidx.compose.animation.ContentTransform
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeOut
import com.ninonime.app.data.komik.BookMotion
import com.ninonime.app.ui.komik.BookShelf
import com.ninonime.desktop.nav.Route

/* Animasi buku rak Manga di PC. Mesinnya sama dengan di HP (`:app` ui/komik/BookFlight.kt); di sini hanya sambungannya ke halaman PC. */

internal val ComicBooks = BookShelf()

/** Penanda satu kunjungan: komik yang sama dibuka dua kali = dua penanda, jadi buku yang lama tidak ikut terpakai. */
internal fun Route.visit(): String = System.identityHashCode(this).toString()

/** Pergantian halaman saat bukunya membuka atau menutup; null = bukan buku, pakai gerakan biasa. Gambarnya diurus `BookPage`. */
internal fun bookMove(from: Route, to: Route, deeper: Boolean): ContentTransform? = when {
    deeper && ComicBooks.of(to.visit()) != null -> ContentTransform(EnterTransition.None, fadeOut(tween(BookMotion.OPEN_MS), targetAlpha = .99f))      // Beranda tetap terlihat di bawahnya; tepat 1 = tidak ada yang dianimasikan, jadi langsung dilepas
    !deeper && to == Route.Comics && ComicBooks.of(from.visit()) != null -> ContentTransform(EnterTransition.None, ExitTransition.None, targetContentZIndex = -1f)
    else -> null
}
