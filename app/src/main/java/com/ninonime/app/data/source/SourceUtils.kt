package com.ninonime.app.data.source

import com.ninonime.app.data.DITUNDA
import com.ninonime.app.data.hhmm
import com.ninonime.app.data.wibDateOf
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Element
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.zip.CRC32

private val SCHEME_HOST_RE = Regex("^https?://[^/]+", RegexOption.IGNORE_CASE)
private val PROTO_REL_HOST_RE = Regex("^//[^/]+")
private val PACKER_HEAD_RE = Regex(
    """eval\s*\(\s*function\s*\(\s*p\s*,\s*a\s*,\s*c\s*,\s*k\s*,\s*e\s*,\s*[dr]\s*\)""",
    RegexOption.IGNORE_CASE,
)
private val WORD_TOKEN_RE = Regex("""\b[0-9a-zA-Z]+\b""")
private val CLOCK_RE = Regex("""^\s*~?\s*([01]?\d|2[0-3])[:.]([0-5]\d)\s*(?:WIB)?\s*$""", RegexOption.IGNORE_CASE)

/** Slug kanonis: lowercase, tanpa skema/domain/query/fragment, tanpa garis miring awal/akhir. */
fun canonicalSlug(raw: String): String = raw.trim()
    .substringBefore('#')
    .substringBefore('?')
    .replace(SCHEME_HOST_RE, "")
    .replace(PROTO_REL_HOST_RE, "")
    .trim('/')
    .lowercase(Locale.ROOT)

/** Path kanonis dengan garis miring di awal dan akhir (mis. "/anime/one-piece/"). */
fun canonicalPath(raw: String): String {
    val clean = raw.trim()
        .substringBefore('#')
        .substringBefore('?')
        .replace(SCHEME_HOST_RE, "")
        .replace(PROTO_REL_HOST_RE, "")
        .trim()
        .trim('/')
    return if (clean.isEmpty()) "/" else "/$clean/"
}

/** ID integer stabil berbasis CRC32 atas slug kanonis: `offset + ((crc32 % 200_000_000L).toInt())`. */
fun stableId(offset: Int, slug: String): Int {
    val clean = canonicalSlug(slug)
    val crc = CRC32()
    crc.update(clean.toByteArray(Charsets.UTF_8))
    return offset + ((crc.value % 200_000_000L).toInt())
}

/** Origin `https://domain` dari alamat penuh. */
fun originOf(url: String): String =
    SCHEME_HOST_RE.find(url.trim())?.value ?: url.trim().trimEnd('/')

/** Normalisasi URL relatif/protocol-relative terhadap [base]. */
fun fixUrl(base: String, raw: String): String {
    val u = raw.trim()
    if (u.isEmpty()) return ""
    if (u.startsWith("http://", ignoreCase = true) || u.startsWith("https://", ignoreCase = true)) return u
    if (u.startsWith("//")) return "https:$u"
    val cleanBase = base.trim().trimEnd('/')
    if (u.startsWith("/")) return "${originOf(cleanBase)}$u"
    return base.trim().toHttpUrlOrNull()?.resolve(u)?.toString() ?: "$cleanBase/$u"
}

/**
 * Membongkar skrip Dean Edwards P.A.C.K.E.R (`eval(function(p,a,c,k,e,d)...)` / `(p,a,c,k,e,r)`).
 * Mendukung basis <= 62 (termasuk basis 62 pada VidHide/Streamruby) tanpa regex backtracking berulang.
 */
fun unpackJs(html: String): String? {
    val out = ArrayList<String>(2)
    for (m in PACKER_HEAD_RE.findAll(html)) {
        val unpacked = unpackSingleAt(html, m.range.last + 1)
        if (!unpacked.isNullOrEmpty()) out.add(unpacked)
    }
    return if (out.isEmpty()) null else out.joinToString("\n")
}

private fun unpackSingleAt(src: String, startIdx: Int): String? {
    val len = src.length
    var i = startIdx
    while (i < len && src[i] != '{') i++
    if (i >= len) return null

    // Lewati isi tubuh fungsi `{ ... }` dengan pelacakan kurung kurawal & string.
    var depth = 0
    var inQuote = '\u0000'
    while (i < len) {
        val ch = src[i]
        if (inQuote != '\u0000') {
            if (ch == '\\') { i += 2; continue }
            if (ch == inQuote) inQuote = '\u0000'
        } else {
            when (ch) {
                '\'', '"' -> inQuote = ch
                '{' -> depth++
                '}' -> {
                    depth--
                    if (depth == 0) { i++; break }
                }
            }
        }
        i++
    }
    while (i < len && src[i].isWhitespace()) i++
    if (i >= len || src[i] != '(') return null
    i++

    val payloadRes = readJsQuoted(src, i) ?: return null
    val payload = payloadRes.first
    i = skipComma(src, payloadRes.second) ?: return null

    val radixRes = readJsInt(src, i) ?: return null
    val radix = radixRes.first
    if (radix < 2) return null
    i = skipComma(src, radixRes.second) ?: return null

    val countRes = readJsInt(src, i) ?: return null
    val count = countRes.first
    i = skipComma(src, countRes.second) ?: return null

    val dictRes = readJsQuoted(src, i) ?: return null
    val tail = src.substring(dictRes.second, minOf(len, dictRes.second + 32))
    if (!tail.trimStart().startsWith(".split", ignoreCase = true)) return null

    val words = dictRes.first.split('|')
    val dict = HashMap<String, String>(words.size * 2)
    val limit = minOf(count, words.size)
    for (idx in 0 until limit) {
        val w = words[idx]
        if (w.isNotEmpty()) dict[encodePackerBase(idx, radix)] = w
    }
    return WORD_TOKEN_RE.replace(payload) { tok -> dict[tok.value] ?: tok.value }
}

private fun encodePackerBase(num: Int, radix: Int): String {
    if (radix <= 36) return num.toString(radix)
    fun digit(c: Int): String = if (c > 35) (c + 29).toChar().toString() else c.toString(36)
    return if (num < radix) digit(num) else encodePackerBase(num / radix, radix) + digit(num % radix)
}

private fun readJsQuoted(src: String, from: Int): Pair<String, Int>? {
    var i = from
    while (i < src.length && src[i].isWhitespace()) i++
    if (i >= src.length) return null
    val q = src[i]
    if (q != '\'' && q != '"') return null
    i++
    val sb = StringBuilder()
    while (i < src.length) {
        val ch = src[i]
        if (ch == '\\' && i + 1 < src.length) {
            val next = src[i + 1]
            when (next) {
                '\'', '"', '\\', '/' -> sb.append(next)
                'n' -> sb.append('\n')
                'r' -> sb.append('\r')
                't' -> sb.append('\t')
                else -> { sb.append('\\'); sb.append(next) }
            }
            i += 2
            continue
        }
        if (ch == q) return sb.toString() to (i + 1)
        sb.append(ch)
        i++
    }
    return null
}

private fun readJsInt(src: String, from: Int): Pair<Int, Int>? {
    var i = from
    while (i < src.length && src[i].isWhitespace()) i++
    val start = i
    while (i < src.length && src[i].isDigit()) i++
    if (i == start) return null
    val v = src.substring(start, i).toIntOrNull() ?: return null
    return v to i
}

private fun skipComma(src: String, from: Int): Int? {
    var i = from
    while (i < src.length && src[i].isWhitespace()) i++
    return if (i < src.length && src[i] == ',') i + 1 else null
}

/** Placeholder gambar (bukan sampul asli): SVG `data:`, ikon putar, blank/loader, dsb. */
private val IMG_PLACEHOLDER_RE = Regex(
    """(?:^|/)(?:controls-play|blank|placeholder|loader|spinner|pixel|transparent|1x1)(?:[.\-_]|$)""",
    RegexOption.IGNORE_CASE,
)

private fun usableImg(raw: String?): String? {
    val v = raw?.trim().orEmpty()
    if (v.isEmpty()) return null
    if (v.startsWith("data:", ignoreCase = true)) return null
    if (v.startsWith("about:", ignoreCase = true)) return null
    if (IMG_PLACEHOLDER_RE.containsMatchIn(v.substringBefore('?'))) return null
    return v
}

/**
 * Ambil URL gambar yang valid dari elemen `<img>`.
 * Urutan prioritas lazy-load: data-lazy-src, data-litespeed-src, data-src, data-original, data-cfsrc, data-bg, srcset pertama, lalu src.
 * Placeholder (`data:`, ikon putar, blank/loader) dilewati. Bila seluruh atribut kosong/placeholder, coba `<noscript>` di sekitarnya.
 */
internal fun imgAttr(img: Element?, base: String): String {
    if (img == null) return ""
    fun pick(el: Element): String? {
        val srcset = el.attr("srcset").substringBefore(',').trim().substringBefore(' ')
        val order = listOf(
            el.attr("data-lazy-src"),
            el.attr("data-litespeed-src"),
            el.attr("data-src"),
            el.attr("data-original"),
            el.attr("data-cfsrc"),
            el.attr("data-bg"),
            srcset,
            el.attr("src"),
        )
        return order.firstNotNullOfOrNull { usableImg(it) }
    }
    val picked = pick(img)
        ?: img.nextElementSibling()?.takeIf { it.tagName().equals("noscript", true) }?.selectFirst("img")?.let { pick(it) }
        ?: img.parent()?.selectFirst("noscript img")?.let { pick(it) }
        ?: return ""
    return fixUrl(base, picked)
}

/** Ubah nama genre ("Slice of Life", "Sci-Fi") ke slug URL ("slice-of-life", "sci-fi"). */
internal fun genreToSlug(genre: String): String = genre.trim()
    .lowercase(Locale.ROOT)
    .replace(Regex("[^a-z0-9]+"), "-")
    .trim('-')

/** Pemetaan teks kepala bagian jadwal ke indeks hari WIB (0 = Minggu .. 6 = Sabtu) atau [DITUNDA]. */
internal fun parseScheduleHeading(text: String): Int? {
    val t = text.trim().lowercase(Locale.ROOT)
    return when {
        t.contains("senin") || t.contains("monday") -> 1
        t.contains("selasa") || t.contains("tuesday") -> 2
        t.contains("rabu") || t.contains("wednesday") -> 3
        t.contains("kamis") || t.contains("thursday") -> 4
        t.contains("jumat") || t.contains("jum'at") || t.contains("friday") -> 5
        t.contains("sabtu") || t.contains("saturday") -> 6
        t.contains("minggu") || t.contains("ahad") || t.contains("sunday") -> 0
        t.contains("acak") || t.contains("random") || t.contains("tunda") || t.contains("unscheduled") -> DITUNDA
        else -> null
    }
}

/** Konversi peta hari WIB (0..6) ke `Map<DayOfWeek, List<T>>`. */
internal fun <T> wibMapToDayOfWeek(map: Map<Int, List<T>>): Map<DayOfWeek, List<T>> =
    map.filterKeys { it in 0..6 }.mapKeys { (d, _) -> VideoSource.dayOf(d) }

/**
 * Ekstrak jam rilis WIB ("HH:mm") & epoch ms pada minggu berjalan dari atribut/elemen kartu jadwal AnimeStream.
 * Mengembalikan `null` bila tidak ada timestamp/jam valid.
 */
internal fun extractScheduleAirWib(card: Element, wibDay: Int): Pair<String, Long>? {
    if (wibDay !in 0..6) return null
    val wibZone = ZoneOffset.ofHours(7)
    val dayDate = wibDateOf(wibDay)

    fun anchorMinutes(totalMin: Int): Pair<String, Long> {
        val clamped = totalMin.coerceIn(0, 1439)
        val ts = dayDate.atStartOfDay(wibZone).plusMinutes(clamped.toLong()).toInstant().toEpochMilli()
        return hhmm(clamped) to ts
    }

    // 1. Atribut Unix timestamp (data-rlsdt, data-timestamp, data-time, atau data-cndwn absolut).
    val tsAttrs = listOf("data-rlsdt", "data-timestamp", "data-time", "data-release", "data-cndwn")
    for (attr in tsAttrs) {
        val raw = card.attr(attr).ifBlank { card.selectFirst("[$attr]")?.attr(attr).orEmpty() }.trim()
        val num = raw.toLongOrNull() ?: continue
        if (num >= 1_500_000_000L) {
            val ms = if (num >= 1_500_000_000_000L) num else num * 1000L
            val zdt = Instant.ofEpochMilli(ms).atZone(wibZone)
            return anchorMinutes(zdt.hour * 60 + zdt.minute)
        }
        // Countdown relatif (detik) jika wajar (< 8 hari) dan bukan nol.
        if (attr == "data-cndwn" && num != 0L && kotlin.math.abs(num) < 8 * 86_400L) {
            val zdt = Instant.ofEpochMilli(System.currentTimeMillis() + num * 1000L).atZone(wibZone)
            return anchorMinutes(zdt.hour * 60 + zdt.minute)
        }
    }

    // 2. Teks jam eksplisit "HH:mm" pada label kartu (bukan teks status seperti "released").
    for (el in card.select(".bt .epx, .bt .time, .sch-time, time")) {
        val dt = el.attr("datetime").trim()
        if (dt.isNotEmpty()) {
            val parsed = runCatching { java.time.OffsetDateTime.parse(dt).atZoneSameInstant(wibZone) }.getOrNull()
            if (parsed != null) return anchorMinutes(parsed.hour * 60 + parsed.minute)
        }
        val m = CLOCK_RE.find(el.text()) ?: continue
        val h = m.groupValues[1].toIntOrNull() ?: continue
        val min = m.groupValues[2].toIntOrNull() ?: continue
        return anchorMinutes(h * 60 + min)
    }
    return null
}

private val MONTH_MAP = mapOf(
    "jan" to 1, "januari" to 1, "january" to 1,
    "feb" to 2, "februari" to 2, "february" to 2,
    "mar" to 3, "maret" to 3, "march" to 3,
    "apr" to 4, "april" to 4,
    "mei" to 5, "may" to 5,
    "jun" to 6, "juni" to 6, "june" to 6,
    "jul" to 7, "juli" to 7, "july" to 7,
    "agu" to 8, "ags" to 8, "agustus" to 8, "aug" to 8, "august" to 8,
    "sep" to 9, "sept" to 9, "september" to 9,
    "okt" to 10, "oktober" to 10, "oct" to 10, "october" to 10,
    "nov" to 11, "november" to 11,
    "des" to 12, "desember" to 12, "dec" to 12, "december" to 12,
)

/** Ubah tanggal teks Indonesia/Inggris ("05 Oktober 2025", "Oct 5, 2025", "2025-10-05") ke ISO "YYYY-MM-DD". */
internal fun parseLooseDateIso(raw: String): String {
    val s = raw.trim()
    if (s.isEmpty()) return ""
    runCatching { return LocalDate.parse(s.take(10)).toString() }
    // Pola "12 Oktober 2025" / "12 Oct 2025"
    Regex("""(\d{1,2})\s+([A-Za-z]+)[,\s]+(\d{4})""").find(s)?.let { m ->
        val d = m.groupValues[1].toIntOrNull()
        val mo = MONTH_MAP[m.groupValues[2].lowercase(Locale.ROOT)]
        val y = m.groupValues[3].toIntOrNull()
        if (d != null && mo != null && y != null) {
            runCatching { return LocalDate.of(y, mo, d).toString() }
        }
    }
    // Pola "October 12, 2025" / "Oct 12, 2025"
    Regex("""([A-Za-z]+)\s+(\d{1,2})[,\s]+(\d{4})""").find(s)?.let { m ->
        val mo = MONTH_MAP[m.groupValues[1].lowercase(Locale.ROOT)]
        val d = m.groupValues[2].toIntOrNull()
        val y = m.groupValues[3].toIntOrNull()
        if (d != null && mo != null && y != null) {
            runCatching { return LocalDate.of(y, mo, d).toString() }
        }
    }
    return ""
}


/**
 * Penanda akhir episode yang jelas: kata utuh END / TAMAT ("[END]", "- END", "Episode 13 END"), "[FINAL]" / "(FINAL)", atau FINAL di ujung teks.
 * "Final Battle", "Final Exam", Legend, Friend, Weekend, Ending, Endless tidak cocok.
 */
private val END_MARKER = Regex(
    """(?<![\p{L}\p{N}])(end|tamat)(?![\p{L}\p{N}])|[\[(]\s*final\s*[\])]|(?<![\p{L}\p{N}])final\s*${'$'}""",
    RegexOption.IGNORE_CASE,
)

fun hasEndEpisodeMarker(text: String): Boolean = END_MARKER.containsMatchIn(text)

/** True bila ada episode yang labelnya menandai tamat (judul episode atau nomornya). */
fun hasEndEpisodeMarker(episodes: List<com.ninonime.app.data.EpInfo>): Boolean = episodes.any { hasEndEpisodeMarker(it.title) }
