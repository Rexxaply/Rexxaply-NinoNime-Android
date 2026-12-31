package com.ninonime.app.data

/**
 * Apa saja yang tampil di New Update Beranda selain kartunya (murni, diuji jvm-tests). Anime dan donghua dimuat terpisah dan bisa datang
 * tidak bersamaan, jadi patokannya selalu kartu yang tampil ([shown]) menurut saringannya, bukan salah satu daftar.
 */
data class UpdateListState(
    /** Kerangka pengganti kartu: hanya selama belum ada satu kartu pun. */
    val skeleton: Boolean,
    /** Tombol "Tampilkan lebih banyak": hanya di bawah kartu. */
    val button: Boolean,
    /** Tombol "Tampilkan lebih sedikit": begitu lebih dari satu blok terbuka. */
    val fewer: Boolean,
    val foot: Foot,
) {
    /** Sebaris tulisan di bawah kartu; NONE = tidak menggambar apa-apa. */
    enum class Foot { NONE, LOADING, FAILED }

    companion object {
        /** [filter] "all", "anime", atau "donghua"; [limit] = banyaknya kartu yang sedang dibuka, [block] = isi satu blok; [more] = halaman anime berikutnya masih ada. */
        fun of(
            filter: String, shown: Int, limit: Int, block: Int, more: Boolean,
            animeLoading: Boolean, animeFailed: Boolean, donghuaLoading: Boolean, donghuaFailed: Boolean,
        ): UpdateListState {
            val anime = filter != "donghua"; val donghua = filter != "anime"
            val loading = anime && animeLoading || donghua && donghuaLoading
            val failed = anime && animeFailed || donghua && donghuaFailed
            return UpdateListState(
                skeleton = shown == 0 && loading,
                button = shown > 0 && (shown > limit || more && anime),
                fewer = limit > block && shown > block,
                foot = when { loading -> if (shown > 0) Foot.LOADING else Foot.NONE; failed -> Foot.FAILED; else -> Foot.NONE },
            )
        }
    }
}
