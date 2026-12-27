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
    private val TAG_CONTENT = Regex("""[\[(]([^\])\n]*)[\])]""")
    private val APOSTROPHE = Regex("""['\u2019]""")
    private val MARKS = Regex("""\p{Mn}+""")
    private val PUNCT = Regex("""[^\p{L}\p{N}]+""")
    private val YEAR_TAIL = Regex("""\s(?:19|20)\d{2}$""")
    /** Akhiran penanda jenis dari API pencarian LK21 (`"Blind (2022) - Series"`), bukan bagian judul. */
    private val SERIES_TAIL = Regex("""\s+series$""")
    private val SPACES = Regex("""\s+""")
    private val ARTICLES = setOf("the", "a", "an")

    /** Kata di dalam kurung yang menandakan judul versi bahasa/dub, mis. "[Indonesian]", "[Hindi Dub]", "(Sub)". */
    private val LANG_MARKERS = setOf(
        "dub", "dubs", "sub", "subs", "subtitle", "subtitles", "audio", "original", "multi", "dual",
        "indonesian", "indo", "english", "japanese", "japan", "korean", "hindi", "arabic", "spanish",
        "french", "german", "russian", "portuguese", "chinese", "mandarin", "thai", "vietnamese",
        "tagalog", "tamil", "telugu", "turkish", "italian", "bengali", "kurdish", "ukrainian", "polish",
    )

    /** Resolusi tertinggi dari `resolutions` MovieBox ("1080" atau daftar "360,720,1080"); 0 = tidak disebut. */
    fun topRes(raw: String?): Int = raw.orEmpty().split(',').maxOf { p -> p.filter { it.isDigit() }.toIntOrNull() ?: 0 }

    /** [base] ditambah isi [other] yang resolusinya di atas semua isi [base], supaya 1080p yang hanya ada di [other] tidak terlewat. */
    fun <T> withHigher(base: List<T>, other: List<T>, resOf: (T) -> Int): List<T> {
        val top = base.maxOfOrNull(resOf) ?: return other
        return if (top <= 0) base else other.filter { resOf(it) > top } + base
    }

    /**
     * Bentuk baku judul: tanpa diakritik, tanda baca, tag `[Indonesian]`/`(2024)`, tahun di ujung, dan akhiran
     * `- Series` (label jenis dari API pencarian LK21).
     */
    fun norm(raw: String): String {
        val flat = Normalizer.normalize(raw, Normalizer.Form.NFD).lowercase(Locale.ROOT)
            .replace(MARKS, "").replace(APOSTROPHE, "").replace(BRACKETS, " ").replace(PUNCT, " ").trim()
        return SERIES_TAIL.replace(YEAR_TAIL.replace(flat, "").replace(SPACES, " ").trim(), "").trim()
    }

    /** Kata bermakna (tanpa artikel) dari [raw]; himpunan kosong bila judul kosong. */
    fun tokens(raw: String): Set<String> = norm(raw).split(' ').filter { it.isNotBlank() && it !in ARTICLES }.toSet()

    /**
     * Penanda bahasa/dub di dalam kurung ("[Indonesian]", "[Hindi Dub]", "(Sub)"), atau null.
     * Dipakai memberi penalti supaya judul bersih mengalahkan versi dub saat pencocokan.
     */
    fun langTag(title: String): String? {
        for (m in TAG_CONTENT.findAll(title)) {
            val inner = m.groupValues[1].trim().lowercase(Locale.ROOT)
            if (inner.isEmpty()) continue
            val words = inner.split(Regex("""[^a-z]+""")).filter { it.isNotBlank() }
            if (words.any { it in LANG_MARKERS }) return inner
        }
        return null
    }

    /** Judul dianggap sama: normalisasi persis, atau semua kata judul ada di kandidat (minimal 2 kata bermakna). */
    fun sameTitle(a: String, b: String): Boolean {
        val na = norm(a)
        val nb = norm(b)
        if (na.isEmpty() || nb.isEmpty()) return false
        if (na == nb) return true
        val ta = tokens(a)
        return ta.size >= 2 && nb.split(' ').containsAll(ta)
    }

    /**
     * Skor kandidat; 0 = tidak layak. Versi ber-tag bahasa/dub diberi penalti agar judul bersih menang.
     *
     * Tahun adalah saringan keras: remake/reboot berjudul sama (mis. "Resident Evil" 2026 vs 2002) tidak boleh tertukar,
     * jadi kandidat dengan tahun valid yang selisihnya lebih dari 1 tahun langsung ditolak walau judulnya persis sama.
     */
    fun score(c: MbCandidate, title: String, alt: String, year: Int?, movie: Boolean): Int {
        val targetYear = year?.takeIf { it > 0 }
        val candYear = c.year?.takeIf { it > 0 }
        if (targetYear != null && candYear != null && kotlin.math.abs(targetYear - candYear) > 1) return 0
        var s = when {
            norm(c.title) == norm(title) -> 100
            alt.isNotBlank() && norm(c.title) == norm(alt) -> 80
            sameTitle(title, c.title) -> 60
            else -> return 0
        }
        if (movie == c.movie) s += 20
        if (targetYear != null && candYear != null) s += if (targetYear == candYear) 40 else 25
        if (c.hasResource) s += 5
        if (langTag(c.title) != null) s -= 15      // "[Indonesian]", "(Dub)": kalah dari judul bersih dengan judul dasar sama
        return s
    }

    /**
     * Kecocokan ketat: judul persis sama (setelah dinormalisasi), jenis sama, dan tahun tidak berselisih lebih dari satu. Dipakai saat
     * hasilnya langsung diputar menggantikan sumber asal judul, jadi judul yang hanya mirip tidak boleh lolos.
     */
    fun strict(c: MbCandidate, title: String, year: Int?, movie: Boolean): Boolean =
        norm(title).isNotEmpty() && norm(c.title) == norm(title) && c.movie == movie && score(c, title, "", year, movie) > 0

    private val SEASON_NAME = Regex("""[\s:\-|(]+season\s*(\d{1,2})\)?\s*$""", RegexOption.IGNORE_CASE)

    /**
     * Judul dasar dan nomor season dari judul seri seperti "Taxi Driver Season 3" (KissKH menulis season di judul, bukan di episode).
     * [season] yang sudah diketahui tetap dipakai.
     */
    fun splitSeason(title: String, season: Int): Pair<String, Int> {
        val m = SEASON_NAME.find(title) ?: return title to season
        val base = title.substring(0, m.range.first).trim().ifEmpty { return title to season }
        return base to (if (season > 0) season else m.groupValues[1].toInt())
    }

    /** Kandidat terbaik untuk [title]/[alt], atau null bila tak ada yang layak. */
    fun pick(items: List<MbCandidate>, title: String, alt: String, year: Int?, movie: Boolean): MbCandidate? =
        items.mapNotNull { c -> score(c, title, alt, year, movie).takeIf { it > 0 }?.let { it to c } }
            .maxByOrNull { it.first }?.second

    /**
     * Indeks yang dipertahankan saat deduplikasi per judul dasar: bila ada judul bersih dan versi ber-tag bahasa
     * (mis. "KPop Demon Hunters" vs "KPop Demon Hunters [Indonesian]"), judul bersih dipilih walau muncul belakangan.
     */
    fun cleanIndices(titles: List<String>): List<Int> {
        val selected = LinkedHashMap<String, Int>()
        titles.forEachIndexed { i, t ->
            val k = norm(t)
            if (k.isEmpty()) return@forEachIndexed
            val cur = selected[k]
            if (cur == null) selected[k] = i
            else if (langTag(titles[cur]) != null && langTag(t) == null) selected[k] = i
        }
        return selected.values.sorted()
    }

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
