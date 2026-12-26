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
 *  - versi BD / Blu-ray / Bluray dipisahkan dari TV lewat penanda `bd` (kata terpisah di judul atau tipe `BD`).
 */
object TitleNorm {
    private val NOISE = listOf(
        Regex("""\[[^\]]*]"""), Regex("""\((?:tv|batch|sub\s*indo|subtitle\s*indonesia)\)"""),
        Regex("""\bnonton\b"""), Regex("""\bsub(?:title)?\s*indo(?:nesia)?\b"""), Regex("""\bbatch\b"""),
    )
    private val BD_TOKEN = Regex("""(?<![\p{L}\p{N}])(?:bd|blu[\s-]?ray)(?![\p{L}\p{N}])""")
    private val WS = Regex("""\s+""")
    private val BRACKETS = Regex("""\[[^\]]*]|\([^)]*\)""")
    private val EPISODE_PHRASE = Regex(
        """(?<![\p{L}\p{N}])(?:episode|eps|ep)\s*#?\s*[\(\[]?\s*\d+(?:\.\d+)?\s*(?:[-–—~]\s*\d+(?:\.\d+)?\s*)?[\)\]]?(?![\p{L}\p{N}])""",
    )
    private val MATCH_NOISE = Regex("""(?<![\p{L}\p{N}])(?:uncensored|uncen)(?![\p{L}\p{N}])""")
    private val ENTRY_SUFFIX = Regex("""(?i)(?:\s*[+&]\s*(?:ova|specials?|sp|spesial))+$""")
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

    /** Benar bila teks memuat kata terpisah `BD` / `Blu-ray` / `Bluray`. */
    fun isBd(text: String): Boolean {
        val t = Normalizer.normalize(text, Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), "").lowercase(Locale.ROOT)
        return BD_TOKEN.containsMatchIn(t)
    }

    /**
     * Saring jenis untuk chip Cari: kosong = semua; `BD` cocok bila tipe ATAU judul menandai BD/Blu-ray;
     * jenis lain atau `TV` biasa hanya mencocokkan tipe item persis.
     */
    fun matchesType(want: String, itemType: String, title: String = ""): Boolean = when {
        want.isBlank() -> true
        want.equals("BD", true) -> isBd(itemType) || isBd(title)
        else -> itemType.equals(want, true)
    }

    private data class Parts(val text: String, val season: Int, val bd: Boolean)

    /** Kunci judul: dasar alfanumerik + (bila musim ≥ 2) `|s<N>` + (bila BD) `|bd`. Kosong bila judul tak berisi huruf/angka. */
    fun key(title: String): String {
        val p = split(title)
        val base = KEEP.replace(p.text, "")
        if (base.isEmpty()) return ""
        val withSeason = if (p.season >= 2) "$base|s${p.season}" else base
        return if (p.bd) "$withSeason|bd" else withSeason
    }

    /** Judul bersih (huruf kecil, tanpa derau, penanda musim, & penanda BD) beserta nomor musim dan tanda BD-nya. */
    private fun split(title: String): Parts {
        var t = Normalizer.normalize(title, Normalizer.Form.NFKD).replace(Regex("""\p{M}+"""), "").lowercase(Locale.ROOT)
        NOISE.forEach { t = it.replace(t, " ") }
        t = t.replace(Regex("""\s+"""), " ").trim()
        val bd = BD_TOKEN.containsMatchIn(t)
        if (bd) t = BD_TOKEN.replace(t, " ").replace(Regex("""\s+"""), " ").trim()
        // akhiran "+ OVA" / "& OVA" / "+ Special" / "+ SP" menandai bonus yang menyatu dengan seri induk
        t = ENTRY_SUFFIX.replace(t, "").replace(Regex("""\s+"""), " ").trim()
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
        return Parts(t, season, bd)
    }

    /** Kata tambahan yang menandakan entri LAIN (sekuel, bagian, film, bonus), bukan sekadar sisa judul yang dipotong. */
    private val OTHER_ENTRY = Regex("""movie|ova|ona|oad|specials?|recap|season|musim|part|cour|final|bd|bluray|ii|iii|iv|v|vi|\d+|\d+(?:st|nd|rd|th)""")

    /** Benar bila [short] (minimal 3 kata) adalah awalan kata demi kata dari [long] dengan musim & tanda BD yang sama. */
    fun isCutTitle(short: String, long: String): Boolean {
        val a = split(short)
        val b = split(long)
        if (a.season != b.season || a.bd != b.bd) return false
        val x = a.text.split(KEEP).filter { it.isNotEmpty() }
        val y = b.text.split(KEEP).filter { it.isNotEmpty() }
        if (x.size < 3 || y.size <= x.size || y.subList(0, x.size) != x) return false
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

    /** Kunci dedupe: [key] + penanda BD (dari judul atau tipe) + penanda Movie (tidak digabung dengan serinya). Kosong = tak bisa dibandingkan. */
    fun dedupeKey(title: String, type: String): String {
        val k = key(title)
        if (k.isEmpty()) return ""
        val tagged = if (!k.endsWith("|bd") && isBd(type)) "$k|bd" else k
        return if (type.trim().equals("movie", true)) "$tagged|m" else tagged
    }

    /** Teks judul untuk pencocokan lintas-server yang longgar: tanpa bracket, frasa episode, Uncen, BD, dan derau lain. */
    private fun matchText(title: String): Pair<String, Int> {
        val p = split(title)
        var t = BRACKETS.replace(p.text, " ")
        t = EPISODE_PHRASE.replace(t, " ")
        t = MATCH_NOISE.replace(t, " ")
        return WS.replace(t, " ").trim() to p.season
    }

    /**
     * Kunci pencocokan longgar lintas-server: seperti [key], tetapi `BD`/`Blu-ray`, `Sub Indo`, `Batch`, `Uncensored`,
     * tanda kurung, frasa episode, dan tanda baca dibuang. Musim (≥2) dan penanda Movie (dari [type]) tetap dipertahankan.
     * Kosong bila judul tak berisi huruf/angka.
     */
    fun matchKey(title: String, type: String = ""): String {
        val (t, season) = matchText(title)
        val base = KEEP.replace(t, "")
        if (base.isEmpty()) return ""
        val withSeason = if (season >= 2) "$base|s$season" else base
        return if (type.trim().equals("movie", true)) "$withSeason|m" else withSeason
    }

    /** Versi longgar [isCutTitle]: awalan kata demi kata dengan musim sama, tanpa memisahkan BD (BD sudah dibuang). */
    fun isCutMatch(short: String, long: String): Boolean {
        val (sa, aSeason) = matchText(short)
        val (lb, bSeason) = matchText(long)
        if (aSeason != bSeason) return false
        val x = sa.split(KEEP).filter { it.isNotEmpty() }
        val y = lb.split(KEEP).filter { it.isNotEmpty() }
        if (x.size < 3 || y.size <= x.size || y.subList(0, x.size) != x) return false
        return y.drop(x.size).none { OTHER_ENTRY.matches(it) }
    }

    /** Kandidat pertama dengan [matchKey] persis sama (judul + Movie). */
    fun <T> pickExactMatch(title: String, type: String, candidates: List<T>, titleOf: (T) -> String, typeOf: (T) -> String): T? {
        val want = matchKey(title, type)
        if (want.isEmpty()) return null
        return candidates.firstOrNull { matchKey(titleOf(it), typeOf(it)) == want }
    }

    /** Kandidat awalan judul (longgar, [isCutMatch]) yang tunggal; Movie tidak pernah dipasangkan dengan seri. */
    fun <T> pickCutMatch(title: String, type: String, candidates: List<T>, titleOf: (T) -> String, typeOf: (T) -> String): T? {
        val movie = type.trim().equals("movie", true)
        return candidates.filter {
            typeOf(it).trim().equals("movie", true) == movie && (isCutMatch(title, titleOf(it)) || isCutMatch(titleOf(it), title))
        }.distinctBy { matchKey(titleOf(it), typeOf(it)) }.singleOrNull()
    }

    /** [pickExactMatch], lalu [pickCutMatch] bila tidak ada yang persis. */
    fun <T> pickMatch(title: String, type: String, candidates: List<T>, titleOf: (T) -> String, typeOf: (T) -> String): T? =
        pickExactMatch(title, type, candidates, titleOf, typeOf) ?: pickCutMatch(title, type, candidates, titleOf, typeOf)
}
