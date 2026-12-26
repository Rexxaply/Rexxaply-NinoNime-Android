package com.ninonime.app.data.source.alqanime

import java.util.Locale

/**
 * Logika murni isolasi/penyatuan 18+ Alqanime: pengenalan genre Hentong/Hentai (Erotica & Ecchi tetap reguler) dan
 * kunci deduplikasi judul untuk backup silang Nekopoi ↔ Alqanime. Tanpa API Android — dipakai HP, PC, dan jvm-tests.
 */
object AlqanimeAdult {
    private val GENRE_SPLIT = Regex("""[,|/•\n\r]+""")
    private val BRACKET_RE = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val EPISODE_PHRASE_RE = Regex(
        """(?i)\b(?:episode|eps|ep)\s*[\(\[]?\s*\d+(?:\.\d+)?\s*(?:[-–—~]\s*\d+(?:\.\d+)?\s*)?[\)\]]?""",
    )
    private val TAG_RE = Regex(
        """(?i)\b(?:sub(?:title)?\s+indo(?:nesia)?|batch|blu-?ray|bd|uncensored|uncen|episode|eps|ep|ova|special|spesial)\b""",
    )
    private val NON_ALNUM = Regex("""[^a-z0-9]+""")
    private val WS = Regex("""\s+""")

    /** True untuk genre Hentong atau Hentai; Erotica/Ecchi sengaja tidak termasuk. */
    fun isHentongGenre(raw: String): Boolean {
        val terms = raw.split(GENRE_SPLIT).map { it.trim().lowercase(Locale.ROOT) }.filter { it.isNotEmpty() }
        return terms.any { it == "hentong" || it == "hentai" }
    }

    fun isHentongGenres(genres: List<String>): Boolean = genres.any(::isHentongGenre)

    fun slugOf(path: String): String = path.trim().trim('/').lowercase(Locale.ROOT)

    fun isHentongPath(path: String, hentongSlugs: Set<String>): Boolean {
        val slug = slugOf(path)
        if (slug.isEmpty()) return false
        return hentongSlugs.any { it.trim('/').lowercase(Locale.ROOT) == slug }
    }

    /**
     * Kunci judul 18+: huruf kecil, tanda kurung dibuang, tag `[BD]`, `Sub Indo`, `Batch`, `Uncensored`, `Episode NN`
     * dan simbol diabaikan supaya judul Nekopoi dan Alqanime untuk seri yang sama bertemu.
     */
    fun dedupeTitle(raw: String): String {
        var t = raw.lowercase(Locale.ROOT)
        t = EPISODE_PHRASE_RE.replace(t, " ")
        t = BRACKET_RE.replace(t, " ")
        t = TAG_RE.replace(t, " ")
        t = NON_ALNUM.replace(t, " ")
        return WS.replace(t, " ").trim()
    }
}
