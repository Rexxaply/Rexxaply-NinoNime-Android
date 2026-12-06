package com.ninonime.app.data

/**
 * Kategori konten katalog (MATURE = 18+, hanya tampil bila MatureMode.show); tiap item katalog menyimpan kategori & sumbernya ([Anime.category], [Anime.sourceId]).
 * DRAMA = seri non-anime & film; terpisah dari Anime/Donghua dan TIDAK PERNAH bercampur dengan 18+. Nomor episodenya memakai [EpCode].
 * Urutan nilai tidak boleh diubah (hanya menambah di belakang).
 */
enum class ContentCategory { ANIME, DONGHUA, MATURE, DRAMA }

/**
 * Apakah kategori ini boleh punya lonceng notifikasi episode baru. Hanya ANIME dan DONGHUA: Drama tidak punya jadwal/pengecek episode
 * di bot, dan 18+ tidak pernah ikut notifikasi.
 */
fun notifyAllowed(category: ContentCategory): Boolean = category == ContentCategory.ANIME || category == ContentCategory.DONGHUA
