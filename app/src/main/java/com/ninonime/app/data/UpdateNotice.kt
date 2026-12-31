package com.ninonime.app.data

/** Kapan pembaruan diberitahukan, dan di mana (murni, diuji jvm-tests). Gambarnya di `ui/common/UpdateBar.kt`. */
object UpdateNotice {
    /** Lama pemberitahuan tampil di pemutar sebelum menutup sendiri. */
    const val PLAYER_MS = 10_000L

    /**
     * Boleh diberitahukan sekarang? [settled] = animasi pembuka selesai dan catatan versi sudah ditutup; [offerable] = berkasnya siap, atau
     * memang harus ditanyakan dulu; [asked] = dibuka dari notifikasi, sudah ditawarkan lewat dialognya sendiri; [downloading] = ada unduhan
     * anime atau komik yang akan terputus bila aplikasi dipasang ulang.
     */
    fun open(settled: Boolean, offerable: Boolean, asked: Boolean, installing: Boolean, downloading: Boolean): Boolean =
        settled && offerable && !asked && !installing && !downloading

    /** Mulai tampil di pemutar? Sekali per versi, dan tidak bila versi itu sudah terlihat di Beranda ([told]). */
    fun startInPlayer(open: Boolean, inPlayer: Boolean, loading: Boolean, version: String, told: String): Boolean =
        open && inPlayer && !loading && version.isNotEmpty() && version != told

    /** Jarak bilah Beranda dari bilah status: di bawah kepala halaman ([head]), lalu menempel di atas ([gap]) begitu halamannya digulir. */
    fun top(firstItem: Int, scrolled: Int, head: Int, gap: Int): Int = if (firstItem > 0) gap else (head - scrolled).coerceAtLeast(gap)

    /** "v2.3.607" (akhiran -dev tidak ikut). */
    fun name(version: String): String = "v" + version.substringBefore('-')
}
