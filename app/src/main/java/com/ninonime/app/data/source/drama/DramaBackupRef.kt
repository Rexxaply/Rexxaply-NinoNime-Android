package com.ninonime.app.data.source.drama

/**
 * Penanda judul/episode dari kunci episode sumber Drama lain, dipakai sumber cadangan
 * ([KissKhSource], [VipDramaSource], BlurayUFR) untuk mencari padanan episode yang sama.
 *
 * Jenis kunci yang dikenali:
 * - IDLIX: `episode|slug|se|no|id` / `movie|slug|id|1` (judul dari [DramaTitles]).
 * - MovieBox: `mbep|…|se|no` / `mbaudio|…|se|no|movie` / `mbmovie|…` (judul dari [MovieBoxFetch.metaOf]).
 * - KissKh: `<id drama>|<id episode>|<nomor>` (judul dari detail KissKh; season selalu 0).
 * - VIP: `s:/jalur-season-S-episode-E` / `m:/jalur` (judul dari detail VIP).
 * - Tap2Play: `tp|movie|<id>` / `tp|tv|<id>|<se>|<no>` (judul dari detail Tap2Play).
 */
internal data class DramaBackupRef(val title: String, val year: Int?, val movie: Boolean, val season: Int, val no: Int) {
    /** Bentuk untuk sumber yang menaruh season di episodenya (MovieBox, Tap2Play, IDLIX): "Judul Season 3" → "Judul", season 3. */
    fun seasoned(): DramaBackupRef {
        if (movie) return this
        val (base, se) = MovieBoxMatch.splitSeason(title, season)
        // tahun di judul ber-season adalah tahun season itu, bukan tahun serinya
        return if (base == title) this else copy(title = base, season = se, year = year.takeIf { se <= 1 })
    }
}

internal object DramaBackupRefs {
    private val EP = Regex("""-season-?(\d+)-episode-?(\d+)""", RegexOption.IGNORE_CASE)

    /** null = kunci tak dikenali / judul tak diketahui. */
    suspend fun of(episodeKey: String): DramaBackupRef? {
        val rawKey = episodeKey.trim()
        val key = when {
            rawKey.startsWith(DramaEpisodeMerge.VIP_EP_PREFIX) -> rawKey.removePrefix(DramaEpisodeMerge.VIP_EP_PREFIX)
            rawKey.startsWith(DramaEpisodeMerge.DK_EP_PREFIX) -> rawKey.removePrefix(DramaEpisodeMerge.DK_EP_PREFIX)
            else -> rawKey
        }
        val head = key.substringBefore('|')
        if (head == "mbep" || head == "mbaudio" || head == "mbmovie") {
            val meta = runCatching { MovieBoxFetch.metaOf(key) }.getOrNull() ?: return null
            val p = key.split('|')
            val (se, no) = when (head) {
                "mbep" -> (p.getOrNull(3)?.toIntOrNull() ?: 0) to (p.getOrNull(4)?.toIntOrNull() ?: 1)
                "mbaudio" -> (p.getOrNull(5)?.toIntOrNull() ?: 0) to (p.getOrNull(6)?.toIntOrNull() ?: 1)
                else -> 0 to 1
            }
            return DramaBackupRef(meta.title, meta.year, meta.movie, se, no)
        }
        if (head == "episode" || head == "movie") {
            val meta = DramaTitles.ofKey(key) ?: return null
            val p = key.split('|')
            val (se, no) = if (head == "movie") 0 to 1 else (p.getOrNull(2)?.toIntOrNull() ?: 0) to (p.getOrNull(3)?.toIntOrNull() ?: 1)
            return DramaBackupRef(meta.title, meta.year, head == "movie", se, no)
        }
        // KissKh: "<id drama>|<id episode>|<nomor>"
        if (head.toIntOrNull() != null) {
            val detail = runCatching { KissKhSource.getDetail(head) }.getOrNull() ?: return null
            val no = key.split('|').getOrNull(2)?.toIntOrNull() ?: return null
            return DramaBackupRef(detail.anime.title, detail.anime.year, detail.anime.type == "Movie", 0, no)
        }
        // VIP: "s:/jalur…" (series) atau "m:/jalur…" (film)
        if (key.startsWith("s:") || key.startsWith("m:")) {
            val movie = key.startsWith("m:")
            val detail = runCatching { VipDramaSource.getDetail(key) }.getOrNull() ?: return null
            val m = EP.find(key)
            return DramaBackupRef(
                title = detail.anime.title,
                year = detail.anime.year,
                movie = movie,
                season = m?.groupValues?.get(1)?.toIntOrNull() ?: 0,
                no = m?.groupValues?.get(2)?.toIntOrNull() ?: 1,
            )
        }
        // Tap2Play: "tp|movie|<id>" (film) atau "tp|tv|<id>|<se>|<no>" (seri; detail memakai "tp|tv|<id>")
        if (head == "tp") {
            val p = key.split('|')
            val detailKey = when (p.getOrNull(1)) {
                "movie" -> key
                "tv" -> {
                    val id = p.getOrNull(2)?.takeIf { it.isNotBlank() } ?: return null
                    com.ninonime.app.data.source.tap2play.Tap2PlayParser.keyOf(false, id)
                }
                else -> return null
            }
            val detail = runCatching {
                com.ninonime.app.data.source.tap2play.Tap2PlaySource.getDetail(detailKey)
            }.getOrNull() ?: return null
            return DramaBackupRef(
                title = detail.anime.title,
                year = detail.anime.year,
                movie = p.getOrNull(1) == "movie",
                season = p.getOrNull(3)?.toIntOrNull() ?: 0,
                no = p.getOrNull(4)?.toIntOrNull() ?: 1,
            )
        }
        return null
    }

    /**
     * Indeks episode yang cocok: film = episode pertama; selain itu utamakan kecocokan ketat `(season, no)`.
     * Fallback hanya berdasarkan `no` diizinkan bila `ref.season <= 1` atau daftar tujuan tanpa info season (`season == 0`),
     * supaya permintaan Season 2 tidak salah memutar Season 1.
     */
    fun <T> episodeIndex(list: List<T>, ref: DramaBackupRef, seasonOf: (T) -> Int, noOf: (T) -> Int): Int? {
        if (list.isEmpty()) return null
        if (ref.movie) return 0
        list.indexOfFirst { seasonOf(it) == ref.season && noOf(it) == ref.no }.takeIf { it >= 0 }?.let { return it }
        if (ref.season <= 1) {
            return list.indexOfFirst { noOf(it) == ref.no }.takeIf { it >= 0 }
        }
        return list.indexOfFirst { seasonOf(it) == 0 && noOf(it) == ref.no }.takeIf { it >= 0 }
    }
}
