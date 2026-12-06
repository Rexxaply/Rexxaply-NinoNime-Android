package com.ninonime.app.data.source.drama

/**
 * Konfigurasi terpusat kategori DRAMA (seri non-anime & film). Untuk memasang sumber nyata cukup mengubah file di folder ini:
 *  1. isi [BASE_URL] (mis. "https://contoh.tld", tanpa garis miring di akhir; ganti di sini bila domain berubah),
 *  2. isi fungsi TODO di [DramaFetch] dan [DramaParse].
 * Selama [BASE_URL] kosong, [DramaSource] memakai data contoh ([DramaMock]) sehingga seluruh UI bisa dicoba tanpa jaringan.
 */
object DramaConfig {
    /** Alamat dasar sumber drama, tanpa garis miring akhir. Kosong = mode contoh (mock). */
    val BASE_URL: String = ""

    /** Awal rentang id judul: `stableId(ID_OFFSET, slug)` jatuh di [800_000_000, 1_000_000_000) dan tidak bertabrakan dengan sumber lain. */
    const val ID_OFFSET = 800_000_000

    /** Jumlah judul per halaman pada data contoh. */
    const val MOCK_PAGE = 6

    /** true bila sumber nyata sudah dipasang (otomatis mengikuti [BASE_URL]). */
    val live: Boolean get() = BASE_URL.isNotBlank()
}
