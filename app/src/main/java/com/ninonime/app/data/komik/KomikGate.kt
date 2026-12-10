package com.ninonime.app.data.komik

/**
 * Pengaman rilis Mode Baca (Ninokuu di dalam NinoNime). Murni (tanpa API Android) supaya bisa diuji di jvm-tests.
 *
 * Mode Baca terbuka bila build dev ATAU [KomikConfig.RELEASED] = true. Di build rilis (main) dengan RELEASED = false
 * tombol "Beralih ke Ninokuu" hanya menampilkan "Segera hadir"; tanpa splash, tanpa layar komik.
 */
object KomikGate {
    fun open(dev: Boolean, released: Boolean): Boolean = dev || released

    /** Mode yang benar-benar dipakai: Baca hanya jika diminta DAN gerbang terbuka; selain itu selalu Tonton. */
    fun readActive(wantRead: Boolean, open: Boolean): Boolean = open && wantRead

    /** Rute komik (k-home, k-cari, k-detail/...) hanya boleh dibuka bila gerbang terbuka. */
    fun routeAllowed(route: String?, open: Boolean): Boolean = open || route == null || !route.startsWith("k-")
}
