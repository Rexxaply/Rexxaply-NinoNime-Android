package com.ninonime.app.data.source.drama

/**
 * Ingatan kecil judul IDLIX yang sedang dibuka (slug → judul, tahun, jenis). Isinya dipakai pencarian MovieBox saat
 * [DramaFetch.streams] dipanggil, karena kontrak `getStreams` hanya membawa kunci episode.
 *
 * Selalu diisi dari [DramaFetch.detail]. Bila kosong (mis. pemutar dibuka langsung dari Riwayat setelah proses dimatikan),
 * [ofKey] menurunkan kata kunci dari slug IDLIX tanpa tahun — MovieBox tetap dicoba, dan bila ragu jalur IDLIX dipakai.
 */
internal object DramaTitles {
    data class Meta(val title: String, val year: Int?, val movie: Boolean)

    private const val MAX = 32
    private val map = object : LinkedHashMap<String, Meta>(MAX, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Meta>) = size > MAX
    }

    @Synchronized
    fun put(slug: String, title: String, year: Int?, movie: Boolean) {
        val key = slug.trim().removePrefix("series/").removePrefix("movie/").removePrefix(MovieBoxFetch.KEY_PREFIX)
        if (key.isEmpty() || title.isBlank()) return
        map[key] = Meta(title, year, movie)
    }

    @Synchronized
    private fun known(slug: String): Meta? = map[slug]

    /**
     * Meta untuk kunci episode IDLIX (`movie|<slug>|<id>|1` / `episode|<slug>|<se>|<no>|<id>`), atau null bila kunci tak
     * dikenali. Cadangan cold start memakai slug apa adanya (minimal 2 huruf).
     */
    @Synchronized
    fun ofKey(episodeKey: String): Meta? {
        val parts = episodeKey.split('|')
        val slug = parts.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
        known(slug)?.let { return it }
        val guess = slug.replace('-', ' ').replace(Regex("\\s+"), " ").trim()
        return if (guess.length < 2) null else Meta(guess, null, parts[0] == "movie")
    }
}
