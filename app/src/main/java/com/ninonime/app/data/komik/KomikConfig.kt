package com.ninonime.app.data.komik

import com.ninonime.app.BuildConfig

/**
 * Pengaman rilis Mode Baca (Ninokuu di dalam NinoNime).
 *
 * Mode Baca dirilis ke publik di v2.0.0 atas izin Reza (RELEASED = true).
 * Bila diset false lagi: build dev (BuildConfig.DEV) tetap memakai Mode Baca penuh; build main hanya menampilkan "Segera hadir".
 */
object KomikConfig {
    const val RELEASED = true
    val open: Boolean get() = KomikGate.open(BuildConfig.DEV, RELEASED)
}
