package com.ninonime.app.data.source.drama

import java.text.Normalizer
import java.util.Locale

/** Satu kandidat hasil cari MovieBox (judul, kunci detail, tahun, film?, ada resource?). */
internal data class MbCandidate(
    val title: String, val detailPath: String, val year: Int?, val movie: Boolean, val hasResource: Boolean,
)

/** Satu season MovieBox dari `resource.seasons[]`: nomor season + jumlah episode tertinggi. */
internal data class MbSeason(val se: Int, val maxEp: Int)

/**
 * Pencocokan judul MovieBox ↔ judul IDLIX. Fungsi murni (tanpa jaringan/API Android) supaya bisa diuji `jvm-tests`.
 *
 * Aturan sengaja konservatif: judul harus sama setelah normalisasi, atau semua kata bermakna judul (minimal 2) ada di kandidat.
 * Tahun & jenis hanya menaikkan skor, bukan syarat, karena sumber bisa beda satu tahun atau beda label film/seri.
 */
internal object MovieBoxMatch {
    private val BRACKETS = Regex("""[\[(][^\])]*[\])]""")
    private val APOSTROPHE = Regex("""['\u2019]""")
    private val MARKS = Regex("""\p{Mn}+""")
    private val PUNCT = Regex("""[^\p{L}\p{N}]+""")
    private val YEAR_TAIL = Regex("""\s(?:19|20)\d{2}$""")
    private val SPACES = Regex("""\s+""")
    private val ARTICLES = setOf("the", "a", "an")

    /** Bentuk baku judul: tanpa diakritik, tanda baca, tag `[Indonesian]`/`(2024)`, dan tahun di ujung. */
    fun norm(raw: String): String {
        val flat = Normalizer.normalize(raw, Normalizer.Form.NFD).lowercase(Locale.ROOT)
            .replace(MARKS, "").replace(APOSTROPHE, "").replace(BRACKETS, " ").replace(PUNCT, " ").trim()
        return YEAR_TAIL.replace(flat, "").replace(SPACES, " ").trim()
    }

    /** Kata bermakna (tanpa artikel) dari [raw]; himpunan kosong bila judul kosong. */
    fun tokens(raw: String): Set<String> = norm(raw).split(' ').filter { it.isNotBlank() && it !in ARTICLES }.toSet()

    /** Judul dianggap sama: normalisasi persis, atau semua kata judul ada di kandidat (minimal 2 kata bermakna). */
    fun sameTitle(a: String, b: String): Boolean {
        val na = norm(a)
        val nb = norm(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val ta = tokens(a)
        return ta.size >= 2 && nb.split(' ').containsAll(ta)
    }

    /** Skor kandidat; 0 = tidak layak. */
    fun score(c: MbCandidate, title: String, alt: String, year: Int?, movie: Boolean): Int {
        var s = when {
            norm(c.title) == norm(title) -> 100
            alt.isNotBlank() && norm(c.title) == norm(alt) -> 80
            sameTitle(title, c.title) -> 60
            else -> return 0
        }
        if (movie == c.movie) s += 20
        if (year != null && c.year != null) s += if (year == c.year) 40 else if (kotlin.math.abs(year - c.year) <= 1) 25 else 0
        if (c.hasResource) s += 5
        return s
    }

    /** Kandidat terbaik untuk [title]/[alt], atau null bila tak ada yang layak. */
    fun pick(items: List<MbCandidate>, title: String, alt: String, year: Int?, movie: Boolean): MbCandidate? =
        items.mapNotNull { c -> score(c, title, alt, year, movie).takeIf { it > 0 }?.let { it to c } }
            .maxByOrNull { it.first }?.second

    /**
     * Pasangan (season, episode) yang benar-benar ada di [seasons]. Film = (0, 0); null bila episode di luar jangkauan
     * atau season yang diminta tak ada.
     */
    fun episodeOf(seasons: List<MbSeason>, season: Int, no: Int, movie: Boolean): Pair<Int, Int>? {
        if (movie) return 0 to 0
        val usable = seasons.filter { it.maxEp > 0 }
        val chosen = usable.firstOrNull { it.se == season }
            ?: usable.firstOrNull { season <= 0 && usable.size == 1 }
            ?: return null
        if (no < 1 || no > chosen.maxEp) return null
        return chosen.se to no
    }
}
