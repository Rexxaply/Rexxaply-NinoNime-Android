package com.ninonime.app.data

/**
 * Kategori konten katalog (MATURE = 18+, hanya tampil bila MatureMode.show); tiap item katalog menyimpan kategori & sumbernya ([Anime.category], [Anime.sourceId]).
 * DRAMA = seri non-anime & film; terpisah dari Anime/Donghua dan TIDAK PERNAH bercampur dengan 18+. Nomor episodenya memakai [EpCode].
 * Urutan nilai tidak boleh diubah (hanya menambah di belakang).
 */
enum class ContentCategory { ANIME, DONGHUA, MATURE, DRAMA }
