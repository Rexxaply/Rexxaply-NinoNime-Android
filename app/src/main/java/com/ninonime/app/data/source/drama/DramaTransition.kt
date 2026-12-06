package com.ninonime.app.data.source.drama

/**
 * Penanda sekali pakai: Detail dibuka dari ketukan Hero Banner di Hub Drama.
 * Diset hanya oleh banner (bukan kartu rak, hasil Cari, atau tombol Tonton) dan langsung di-reset saat dibaca,
 * jadi tidak pernah bocor ke halaman Detail berikutnya. Murni Kotlin (diuji di jvm-tests).
 */
object DramaTransition {
    @Volatile private var fromBanner = false

    /** Dipanggil banner tepat sebelum membuka Detail. */
    fun markFromBanner() { fromBanner = true }

    /** Mengembalikan penanda lalu me-reset ke false. Panggilan kedua selalu false. */
    @Synchronized fun consumeFromBanner(): Boolean { val v = fromBanner; fromBanner = false; return v }
}
