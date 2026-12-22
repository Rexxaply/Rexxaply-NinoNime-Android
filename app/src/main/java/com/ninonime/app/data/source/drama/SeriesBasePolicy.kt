package com.ninonime.app.data.source.drama

/**
 * Urutan dasar (origin) yang dicoba untuk halaman Series NinoNime VIP.
 *
 * Domain dari config dipakai lebih dulu, lalu domain bawaan selalu ikut sebagai cadangan: panel yang tidak sengaja
 * menaruh domain film di `vip_series` membuat halaman series hanya mengalihkan ke `/nontondrama` tanpa satu pun tautan
 * episode, sehingga episode tak pernah terbaca dan pemutar jatuh ke halaman situs yang berat.
 */
internal object SeriesBasePolicy {
    /** [configured] lalu [fallback], dibersihkan dari garis miring akhir, hanya alamat http(s), tanpa duplikat. */
    fun bases(configured: String, fallback: String): List<String> =
        listOf(configured, fallback)
            .map { it.trim().trimEnd('/') }
            .filter { it.startsWith("http://", true) || it.startsWith("https://", true) }
            .distinct()
}
