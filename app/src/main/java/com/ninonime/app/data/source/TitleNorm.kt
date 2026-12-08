package com.ninonime.app.data.source

import java.text.Normalizer
import java.util.Locale

/**
 * Normalisasi judul untuk menyamakan judul yang sama lintas sumber (Samehadaku vs Kuronime). Berkas MURNI (dites di jvm-tests).
 *
 * Disengaja KONSERVATIF: dua judul dianggap sama hanya bila kunci persis sama (satu-satunya kelonggaran: [pick], judul dipotong, dipakai penggabungan katalog & sisipan server). Salah menggabung (judul asli tersembunyi) lebih buruk
 * daripada salah tidak menggabung (judul kembar tampil dua kali).
 *  - abaikan huruf besar/kecil, aksen, simbol, spasi;
 *  - buang "Nonton", "Sub Indo", "Subtitle Indonesia", "[BATCH]", "(TV)";
 *  - samakan "Season 2" / "2nd Season" / "Second Season" / "S2" / "Season2" / "Musim 2" / akhiran "II"/"III"/"IV" → penanda `s2`;
 *    "Season 1" dibuang (sama dengan judul dasar);
 *  - "Part N", "Cour N", Movie/OVA/Special TIDAK disamakan dengan seri induknya; Movie dipisahkan dari non-Movie lewat [dedupeKey].
 */
object TitleNorm {
    private val NOISE = listOf(
        Regex("""\[[^\]]*]"""), Regex("""\((?:tv|batch|sub\s*indo|subtitle\s*indonesia)\)"""),
        Regex("""\bnonton\b"""), Regex("""\bsub(?:title)?\s*indo(?:nesia)?\b"""), Regex("""\bbatch\b"""),
    )
    private val ORD = mapOf("second" to 2, "third" to 3, "fourth" to 4, "fifth" to 5, "sixth" to 6)
    private val SEASON_PATTERNS: List<Pair<Regex, (MatchResult) -> Int?>> = listOf(
        Regex("""\b(\d{1,2})(?:st|nd|rd|th)\s+season\b""") to { m -> m.groupValues[1].toIntOrNull() },
        Regex("""\b(second|third|fourth|fifth|sixth)\s+season\b""") to { m -> ORD[m.groupValues[1]] },
        Regex("""\b(?:season|musim)\s*(\d{1,2})\b""") to { m -> m.groupValues[1].toIntOrNull() },
        Regex("""\bs(\d{1,2})\b""") to { m -> m.groupValues[1].toIntOrNull() },
    )
    private val ROMAN_TAIL = Regex("""\s(ii|iii|iv)\s*$""")
    private val ROMAN = mapOf("ii" to 2, "iii" to 3, "iv" to 4)
    private val KEEP = Regex("""[^\p{L}\p{N}]+""")

    /** Kunci judul: dasar alfanumerik + (bila musim ≥ 2) `|s<N>`. Kosong bila judul tak berisi huruf/angka. */
    fun key(title: String): String {
        val (t, season) = split(title)
        val base = KEEP.replace(t, "")
        if (base.isEmpty()) return ""
        return if (season >= 2) "$base|s$season" else base
    }

    /** Judul bersih (huruf kecil, tanpa derau & penanda musim) beserta nomor musimnya. */
    private fun split(title: String): Pair<String, Int> {
        var t = Normalizer.normalize(title, Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), "").lowercase(Locale.ROOT)
        NOISE.forEach { t = it.replace(t, " ") }
        t = t.replace(Regex("""\s+"""), " ").trim()
        var season = 1
        for ((re, get) in SEASON_PATTERNS) {
            val m = re.find(t) ?: continue
            val n = get(m) ?: continue
            season = n
            t = t.removeRange(m.range).let { it.substring(0, m.range.first) + " " + it.substring(m.range.first) }
            break
        }
        if (season == 1) ROMAN_TAIL.find(t)?.let { m ->
            if (t.substring(0, m.range.first).isNotBlank()) { season = ROMAN.getValue(m.groupValues[1]); t = t.substring(0, m.range.first) }
        }
        return t to season
    }

    /** Kata tambahan yang menandakan entri LAIN (sekuel, bagian, film, bonus), bukan sekadar sisa judul yang dipotong. */
    private val OTHER_ENTRY = Regex("""movie|ova|ona|oad|specials?|recap|season|musim|part|cour|final|ii|iii|iv|v|vi|\d+|\d+(?:st|nd|rd|th)""")

    /** Benar bila [short] (minimal 3 kata) adalah awalan kata demi kata dari [long] dengan musim yang sama. */
    fun isCutTitle(short: String, long: String): Boolean {
        val (a, sa) = split(short)
        val (b, sb) = split(long)
        val x = a.split(KEEP).filter { it.isNotEmpty() }
        val y = b.split(KEEP).filter { it.isNotEmpty() }
        if (sa != sb || x.size < 3 || y.size <= x.size || y.subList(0, x.size) != x) return false
        return y.drop(x.size).none { OTHER_ENTRY.matches(it) }
    }

    /**
     * Judul [title] di antara [candidates] sumber lain: yang kuncinya persis sama; bila tak ada, yang salah satunya awalan dari yang lain
     * ([isCutTitle]) — hanya bila kandidat seperti itu tepat satu judul. Movie tidak pernah dipasangkan dengan seri.
     */
    fun <T> pick(title: String, type: String, candidates: List<T>, titleOf: (T) -> String, typeOf: (T) -> String): T? {
        val want = dedupeKey(title, type)
        if (want.isEmpty()) return null
        candidates.firstOrNull { dedupeKey(titleOf(it), typeOf(it)) == want }?.let { return it }
        val movie = type.trim().equals("movie", true)
        return candidates.filter { typeOf(it).trim().equals("movie", true) == movie && (isCutTitle(title, titleOf(it)) || isCutTitle(titleOf(it), title)) }
            .distinctBy { dedupeKey(titleOf(it), typeOf(it)) }.singleOrNull()
    }

    /** Kunci dedupe: [key] + penanda Movie (Movie tak pernah digabung dengan serinya). Kosong = tak bisa dibandingkan. */
    fun dedupeKey(title: String, type: String): String {
        val k = key(title)
        return if (k.isEmpty()) "" else if (type.trim().equals("movie", true)) "$k|m" else k
    }
}
