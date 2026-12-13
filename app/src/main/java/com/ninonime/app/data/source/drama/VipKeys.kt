package com.ninonime.app.data.source.drama

/**
 * Awalan kunci katalog NinoNime VIP dan jenis kartunya.
 *
 * Kunci disimpan sebagai `s:<jalur>` (Series, dasar domain series) atau `m:<jalur>` (film, dasar domain film). Awalan
 * inilah yang menentukan domain yang dibuka pemutar, jadi jenis kartu dan awalannya harus berasal dari satu sumber yang
 * sama — dulu tiap pemanggil menyerahkan penanda "film" ke fungsi berparameter "series" (dan sebaliknya), sehingga kartu
 * berjenis Series bisa terkunci `m:` lalu halaman filmnya dibuka untuk episode series.
 */
internal object VipKeys {
    const val SERIES = "s:"
    const val MOVIE = "m:"

    /** Kunci katalog untuk [path]; [series] = kartu dari Nontondrama (episode), bukan film dari LK21. */
    fun of(series: Boolean, path: String): String = (if (series) SERIES else MOVIE) + path

    /**
     * true bila baris pencarian/tautan menandai series: field `type` (API `search.php`) atau akhiran judul `- Series`.
     * Akhiran judul ikut diperiksa supaya baris yang kehilangan `type` tetap dikenali.
     */
    fun isSeriesCard(type: String?, title: String?): Boolean =
        type?.trim()?.equals("series", true) == true ||
            title?.trim()?.endsWith("- Series", ignoreCase = true) == true

    /** Kunci yang dipaksa ke jalur Series bila [series] diminta tetapi [key] masih berawalan film. */
    fun forceSeries(key: String, series: Boolean): String =
        if (series && key.startsWith(MOVIE)) SERIES + key.removePrefix(MOVIE) else key
}
