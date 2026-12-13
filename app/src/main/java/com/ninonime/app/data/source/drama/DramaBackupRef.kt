package com.ninonime.app.data.source.drama

/**
 * Penanda judul/episode dari kunci episode sumber Drama lain (IDLIX / MovieBox), dipakai sumber cadangan
 * ([KissKhSource], [VipDramaSource]) untuk mencari padanan episode yang sama.
 *
 * Salah satu dari dua jenis kunci:
 * - IDLIX: `episode|slug|se|no|id` / `movie|slug|id|1` (judul dari [DramaTitles]).
 * - MovieBox: `mbep|…|se|no` / `mbaudio|…|se|no|movie` / `mbmovie|…` (judul dari [MovieBoxFetch.metaOf]).
 */
internal data class DramaBackupRef(val title: String, val year: Int?, val movie: Boolean, val season: Int, val no: Int)

internal object DramaBackupRefs {
    /** null = kunci tak dikenali / judul tak diketahui. */
    suspend fun of(episodeKey: String): DramaBackupRef? {
        val head = episodeKey.substringBefore('|')
        if (head == "mbep" || head == "mbaudio" || head == "mbmovie") {
            val meta = runCatching { MovieBoxFetch.metaOf(episodeKey) }.getOrNull() ?: return null
            val p = episodeKey.split('|')
            val (se, no) = when (head) {
                "mbep" -> (p.getOrNull(3)?.toIntOrNull() ?: 0) to (p.getOrNull(4)?.toIntOrNull() ?: 1)
                "mbaudio" -> (p.getOrNull(5)?.toIntOrNull() ?: 0) to (p.getOrNull(6)?.toIntOrNull() ?: 1)
                else -> 0 to 1
            }
            return DramaBackupRef(meta.title, meta.year, meta.movie, se, no)
        }
        if (head != "episode" && head != "movie") return null
        val meta = DramaTitles.ofKey(episodeKey) ?: return null
        val p = episodeKey.split('|')
        val (se, no) = if (head == "movie") 0 to 1 else (p.getOrNull(2)?.toIntOrNull() ?: 0) to (p.getOrNull(3)?.toIntOrNull() ?: 1)
        return DramaBackupRef(meta.title, meta.year, head == "movie", se, no)
    }

    /** Indeks episode yang cocok: film = episode pertama; selain itu season+no yang sama, lalu nomor yang sama. */
    fun <T> episodeIndex(list: List<T>, ref: DramaBackupRef, seasonOf: (T) -> Int, noOf: (T) -> Int): Int? {
        if (list.isEmpty()) return null
        if (ref.movie) return 0
        return list.indexOfFirst { seasonOf(it) == ref.season && noOf(it) == ref.no }
            .takeIf { it >= 0 } ?: list.indexOfFirst { noOf(it) == ref.no }.takeIf { it >= 0 }
    }
}
