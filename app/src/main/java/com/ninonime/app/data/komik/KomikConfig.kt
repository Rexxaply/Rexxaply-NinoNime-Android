package com.ninonime.app.data.komik

import com.ninonime.app.BuildConfig

/**
 * Pengaman rilis Mode Baca (Ninokuu di dalam NinoNime).
 *
 * RELEASED harus tetap `false` sampai Reza memberi izin eksplisit merilis Mode Baca ke publik.
 * Selama false: build dev (BuildConfig.DEV) memakai Mode Baca penuh; build main hanya menampilkan "Segera hadir".
 */
object KomikConfig {
    const val RELEASED = false
    val open: Boolean get() = KomikGate.open(BuildConfig.DEV, RELEASED)
}
