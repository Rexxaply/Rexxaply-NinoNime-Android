package com.ninonime.app.data.source.drama

/**
 * Konfigurasi terpusat kategori DRAMA (seri non-anime & film). Untuk memasang sumber nyata cukup mengubah file di folder ini:
 *  1. isi [BASE_URL] (mis. "https://contoh.tld", tanpa garis miring di akhir; ganti di sini bila domain berubah),
 *  2. isi fungsi TODO di [DramaFetch] dan [DramaParse].
 * Selama [BASE_URL] kosong, [DramaSource] memakai data contoh ([DramaMock]) sehingga seluruh UI bisa dicoba tanpa jaringan.
 *
 * PENTING sebelum merge ke `main` (build global): gerbang "Coming Soon" di bawah ([RELEASED] = false) SENGAJA dipasang. Di `main`,
 * Drama & Film hanya tampil sebagai teaser (Beranda, Cari) dan semua rute/Detail/Pemutar Drama diblokir, walau [BASE_URL] sudah terisi.
 * Ubah [RELEASED] menjadi true hanya setelah sumber nyata siap dirilis ke pengguna global. Build `dev` selalu terbuka penuh.
 */
object DramaConfig {
    /** Alamat dasar sumber drama, tanpa garis miring akhir. Kosong = mode contoh (mock). */
    val BASE_URL: String = "https://z3.idlixku.com"

    /** Awal rentang id judul: `stableId(ID_OFFSET, slug)` jatuh di [800_000_000, 1_000_000_000) dan tidak bertabrakan dengan sumber lain. */
    const val ID_OFFSET = 800_000_000

    /** Jumlah judul per halaman pada data contoh. */
    const val MOCK_PAGE = 6

    /** Gerbang rilis global. false = di build selain DEV, Drama & Film hanya "Coming Soon". Jangan diubah sebelum sumber nyata siap. */
    const val RELEASED = false

    /** Drama terbuka penuh (Hub, Detail, Pemutar, Cari): build DEV atau sudah [RELEASED]. */
    val open: Boolean get() = DramaGate.open(com.ninonime.app.BuildConfig.DEV, RELEASED)

    /** Drama hanya tampil sebagai teaser "Coming Soon" (kebalikan [open]). */
    val teaser: Boolean get() = !open

    /** true bila sumber nyata sudah dipasang (otomatis mengikuti [BASE_URL]). */
    val live: Boolean get() = BASE_URL.isNotBlank()
}
