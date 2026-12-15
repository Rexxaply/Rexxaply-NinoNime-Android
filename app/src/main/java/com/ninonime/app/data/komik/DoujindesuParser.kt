package com.ninonime.app.data.komik

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import java.net.URLDecoder
import java.util.Locale
import kotlin.math.abs
import kotlin.math.ceil

/** Entri taksonomi 18+ (`genre`, `author`, `group`, `series`, `character`) yang dapat diklik untuk memfilter katalog. */
data class DoujinTaxTerm(
    val name: String,
    val slug: String,
    val taxonomy: String,
    val count: Int = 0,
)

/** Satu item katalog 18+ di Beranda / Daftar Penuh / Pencarian / Hasil Filter Kategori. */
data class DoujinItem(
    val id: String,
    val slug: String,
    val title: String,
    val cover: String,
    val type: String,
    val status: String,
    val rating: String,
    val latestChapter: String,
    val genres: List<String>,
    val latestChapterAtMs: Long = 0L,
)

/** Satu halaman daftar katalog 18+ lengkap dengan metadata paginasi numerik. */
data class DoujinPage(
    val items: List<DoujinItem>,
    val page: Int,
    val totalPages: Int,
    val total: Int,
)

/** Satu halaman daftar entri taksonomi (mis. Authors / Groups / Series / Characters). */
data class DoujinTaxPage(
    val terms: List<DoujinTaxTerm>,
    val page: Int,
    val totalPages: Int,
    val total: Int,
)

/** Satu chapter di halaman Detail Komik 18+. */
data class DoujinChapter(
    val id: String,
    val number: String,
    val title: String,
    val createdAt: String,
    val views: Long = 0L,
    val publishedAtMs: Long = 0L,
)

/** Metadata lengkap halaman Detail Komik 18+ dengan 5 taksonomi interaktif. */
data class DoujinDetail(
    val id: String,
    val slug: String,
    val title: String,
    val cover: String,
    val description: String,
    val type: String,
    val status: String,
    val altTitles: List<String>,
    val rating: String,
    val views: Long,
    val authors: List<DoujinTaxTerm>,
    val groups: List<DoujinTaxTerm>,
    val series: List<DoujinTaxTerm>,
    val characters: List<DoujinTaxTerm>,
    val genres: List<DoujinTaxTerm>,
    val chapters: List<DoujinChapter>,
)

/** Token tombol pada komponen paginasi numerik (`1`, `...`, `4`, `5`, `6`, `...`, `422`). */
sealed class DoujinPageToken {
    data class Num(val page: Int) : DoujinPageToken()
    data object Ellipsis : DoujinPageToken()
}

/**
 * Parser & decoder murni (tanpa Android/Compose, diuji di `jvm-tests`) untuk API `doujin.desu.xxx`
 * beserta logika paginasi numerik dinamis.
 */
object DoujindesuParser {
    private const val SALT = "doujindesu-scrapers-cannot-read-this-super-secret-salt-2026-v2"
    private const val SLOT_MS = 3_600_000L
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /**
     * Hitung deretan token tombol paginasi numerik:
     * - `totalPages <= 7` -> `1..totalPages`
     * - Awal (`current <= 4`) -> `1, 2, 3, 4, 5, ..., totalPages`
     * - Tengah -> `1, ..., current-1, current, current+1, ..., totalPages` (contoh: `1 ... 4 [5] 6 ... 422`)
     * - Akhir (`current >= totalPages - 3`) -> `1, ..., totalPages-4..totalPages`
     */
    fun paginationTokens(current: Int, totalPages: Int): List<DoujinPageToken> {
        val total = totalPages.coerceAtLeast(1)
        val cur = current.coerceIn(1, total)
        if (total <= 7) return (1..total).map { DoujinPageToken.Num(it) }
        val out = ArrayList<DoujinPageToken>()
        when {
            cur <= 4 -> {
                for (p in 1..5) out += DoujinPageToken.Num(p)
                out += DoujinPageToken.Ellipsis
                out += DoujinPageToken.Num(total)
            }
            cur >= total - 3 -> {
                out += DoujinPageToken.Num(1)
                out += DoujinPageToken.Ellipsis
                for (p in (total - 4)..total) out += DoujinPageToken.Num(p)
            }
            else -> {
                out += DoujinPageToken.Num(1)
                out += DoujinPageToken.Ellipsis
                out += DoujinPageToken.Num(cur - 1)
                out += DoujinPageToken.Num(cur)
                out += DoujinPageToken.Num(cur + 1)
                out += DoujinPageToken.Ellipsis
                out += DoujinPageToken.Num(total)
            }
        }
        return out
    }

    /** Bangun kunci sesi dekripsi untuk slot waktu [slot] (1 slot = 1 jam). */
    fun deriveKey(slot: Long): String {
        val s = "${SALT}_$slot"
        var r = 0
        for (i in s.indices) {
            r = ((r shl 5) - r + s[i].code)
        }
        var o = abs(r.toLong()).let { if (it == 0L) 123456789L else it }
        val sb = StringBuilder(32)
        for (i in 0 until 32) {
            o = (o * 1664525L + 1013904223L) % 4294967296L
            sb.append((33 + (o % 93L)).toInt().toChar())
        }
        return sb.toString()
    }

    /** Dekode hex payload `_enc_resp_` memakai kunci [key]. */
    fun decryptHex(hex: String, key: String): String {
        val len = hex.length / 2
        val sb = StringBuilder(len)
        val kl = key.length
        var state = 42
        for (idx in 0 until len) {
            val b = hex.substring(idx * 2, idx * 2 + 2).toInt(16)
            val c = (b xor key[idx % kl].code xor (idx * 13) xor state) and 255
            sb.append(c.toChar())
            state = (state + b) % 256
        }
        return percentDecodeUtf8(sb.toString())
    }

    /** Decode URI component (`%XX`) tanpa mengubah `+` menjadi spasi (sama dengan JS `decodeURIComponent`). */
    private fun percentDecodeUtf8(s: String): String {
        val out = java.io.ByteArrayOutputStream(s.length)
        var i = 0
        while (i < s.length) {
            val ch = s[i]
            if (ch == '%' && i + 2 < s.length) {
                val hi = Character.digit(s[i + 1], 16)
                val lo = Character.digit(s[i + 2], 16)
                if (hi >= 0 && lo >= 0) {
                    out.write((hi shl 4) or lo)
                    i += 3
                    continue
                }
            }
            out.write(ch.code and 0xFF)
            i++
        }
        return out.toString(Charsets.UTF_8.name())
    }

    /**
     * Jika respons berbentuk `{"_enc_resp_": "<hex>"}`, dekripsi otomatis mencoba slot waktu sekarang dan ±1 jam.
     * Jika respons sudah JSON biasa, langsung dikembalikan utuh.
     */
    fun decodePayload(rawBody: String, nowMs: Long = System.currentTimeMillis()): String {
        val trimmed = rawBody.trim()
        if (trimmed.isEmpty()) return trimmed
        val root = runCatching { json.parseToJsonElement(trimmed) }.getOrNull() ?: return trimmed
        val enc = (root as? JsonObject)?.get("_enc_resp_").s()
        if (enc.isEmpty()) return trimmed
        val slot = nowMs / SLOT_MS
        for (s in listOf(slot, slot - 1, slot + 1)) {
            val plain = runCatching { decryptHex(enc, deriveKey(s)) }.getOrNull() ?: continue
            if (plain.startsWith("{") || plain.startsWith("[")) {
                if (runCatching { json.parseToJsonElement(plain) }.isSuccess) return plain
            }
        }
        throw IllegalStateException("Gagal mendekripsi payload dari server.")
    }

    /**
     * Parse daftar komik baik dari `/api/manga?...` (JSON array + header `x-total-count`)
     * maupun dari `/api/taxonomy/<type>/<slug>` (JSON object `{ mangaList, pagination }`).
     */
    fun parseMangaList(jsonStr: String, page: Int, limit: Int, totalCountHeader: Int? = null): DoujinPage {
        val el = json.parseToJsonElement(jsonStr)
        val arr: JsonArray
        var total = totalCountHeader ?: 0
        var totalPages = 0
        var curPage = page.coerceAtLeast(1)

        when (el) {
            is JsonArray -> arr = el
            is JsonObject -> {
                arr = (el["mangaList"] as? JsonArray)
                    ?: (el["data"] as? JsonArray)
                    ?: (el["mangas"] as? JsonArray)
                    ?: JsonArray(emptyList())
                val pg = el["pagination"] as? JsonObject
                if (pg != null) {
                    total = pg["total"].i() ?: total
                    totalPages = pg["totalPages"].i() ?: 0
                    curPage = pg["page"].i() ?: curPage
                }
            }
            else -> arr = JsonArray(emptyList())
        }

        val items = arr.mapNotNull { (it as? JsonObject)?.let(::parseItem) }
        val lim = limit.coerceAtLeast(1)
        if (total <= 0) total = (curPage - 1) * lim + items.size
        if (totalPages <= 0) {
            totalPages = if (total > 0) ceil(total.toDouble() / lim).toInt().coerceAtLeast(1) else curPage
        }
        return DoujinPage(items = items, page = curPage, totalPages = totalPages, total = total)
    }

    private fun parseItem(o: JsonObject): DoujinItem? {
        val slug = o["slug"].s()
        val title = o["title"].s()
        if (slug.isEmpty() || title.isEmpty()) return null
        val chs = (o["chapters"] as? JsonArray).orEmpty()
        val firstCh = chs.firstOrNull() as? JsonObject
        val latestCh = firstCh?.get("chapter_number").numStr()
        val latestAtMs = parseTimestampMs(
            firstCh?.get("created_at").s().ifEmpty { o["updated_at"].s() },
        )
        val genres = (o["manga_genres"] as? JsonArray).orEmpty().mapNotNull { ge ->
            ((ge as? JsonObject)?.get("genres") as? JsonObject)?.get("name")?.s()?.takeIf { it.isNotEmpty() }
        }
        return DoujinItem(
            id = o["id"].s().ifEmpty { slug },
            slug = slug,
            title = title,
            cover = o["cover_url"].s(),
            type = formatType(o["type"].s()),
            status = formatStatus(o["status"].s()),
            rating = formatRating(o["rating"].s()),
            latestChapter = latestCh,
            genres = genres,
            latestChapterAtMs = latestAtMs,
        )
    }

    /** Parse detail komik 18+ lengkap dengan metadata klikable (Authors, Groups, Series, Characters, Genres) dan daftar chapter. */
    fun parseDetail(jsonStr: String): DoujinDetail {
        val o = json.parseToJsonElement(jsonStr) as? JsonObject
            ?: throw IllegalStateException("Detail komik 18+ tidak valid.")
        val slug = o["slug"].s()
        val title = o["title"].s().ifEmpty { slug }
        val parsedTerms = parseTermList(o["term_list"].s())

        val genres = LinkedHashMap<String, DoujinTaxTerm>()
        parsedTerms["genre"].orEmpty().forEach { genres[it.slug] = it }
        (o["manga_genres"] as? JsonArray).orEmpty().forEach { ge ->
            val g = (ge as? JsonObject)?.get("genres") as? JsonObject ?: return@forEach
            val gName = g["name"].s()
            val gSlug = g["slug"].s().ifEmpty { slugify(gName) }
            if (gName.isNotEmpty() && gSlug.isNotEmpty()) genres.putIfAbsent(gSlug, DoujinTaxTerm(gName, gSlug, "genres"))
        }

        val authors = LinkedHashMap<String, DoujinTaxTerm>()
        parsedTerms["author"].orEmpty().forEach { authors[it.slug] = it }
        listOf(o["author"].s(), o["artist"].s()).filter { it.isNotBlank() && !it.equals("N/A", true) }.forEach { raw ->
            raw.split(',').map { it.trim() }.filter { it.isNotEmpty() }.forEach { name ->
                val sl = slugify(name)
                if (sl.isNotEmpty()) authors.putIfAbsent(sl, DoujinTaxTerm(name, sl, "authors"))
            }
        }

        val groups = parsedTerms["group"].orEmpty().filterNot { it.name.equals("N/A", true) }.distinctBy { it.slug }
        val series = LinkedHashMap<String, DoujinTaxTerm>()
        parsedTerms["series"].orEmpty().filterNot { it.name.equals("N/A", true) }.forEach { series[it.slug] = it }
        val serField = o["serialization"].s()
        if (serField.isNotBlank() && !serField.equals("N/A", true)) {
            val sl = slugify(serField)
            if (sl.isNotEmpty()) series.putIfAbsent(sl, DoujinTaxTerm(serField, sl, "series"))
        }

        val characters = parsedTerms["character"].orEmpty().filterNot { it.name.equals("N/A", true) }.distinctBy { it.slug }

        val altTitles = o["alt_titles"].s()
            .split(',', '\n', ';')
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        val chapters = (o["chapters"] as? JsonArray).orEmpty().mapNotNull { ce ->
            val co = ce as? JsonObject ?: return@mapNotNull null
            val cid = co["id"].s().ifEmpty { co["slug"].s() }
            if (cid.isEmpty()) return@mapNotNull null
            val num = co["chapter_number"].numStr().ifEmpty { co["number"].numStr() }
            val createdRaw = co["created_at"].s().ifEmpty { co["published_at"].s() }
            DoujinChapter(
                id = cid,
                number = num,
                title = co["title"].s(),
                createdAt = createdRaw,
                views = co["views"].l() ?: co["view_count"].l() ?: 0L,
                publishedAtMs = parseTimestampMs(createdRaw),
            )
        }.distinctBy { it.id }

        return DoujinDetail(
            id = o["id"].s().ifEmpty { slug },
            slug = slug,
            title = title,
            cover = o["cover_url"].s(),
            description = cleanSynopsis(o["description"].s()),
            type = formatType(o["type"].s()),
            status = formatStatus(o["status"].s()),
            altTitles = altTitles,
            rating = formatRating(o["rating"].s()),
            views = o["views"].l() ?: 0L,
            authors = authors.values.toList(),
            groups = groups,
            series = series.values.toList(),
            characters = characters,
            genres = genres.values.toList(),
            chapters = chapters,
        )
    }

    /**
     * Parse string `term_list` format `"Name:taxonomy:slug|..."`.
     * Menormalisasi nama taksonomi ke rute API (`genres`, `authors`, `groups`, `series`, `characters`).
     */
    fun parseTermList(raw: String): Map<String, List<DoujinTaxTerm>> {
        if (raw.isBlank()) return emptyMap()
        val buckets = LinkedHashMap<String, MutableList<DoujinTaxTerm>>()
        for (part in raw.split('|')) {
            val idx2 = part.lastIndexOf(':')
            if (idx2 <= 0) continue
            val idx1 = part.lastIndexOf(':', idx2 - 1)
            if (idx1 <= 0) continue
            val name = part.substring(0, idx1).trim()
            val taxKey = part.substring(idx1 + 1, idx2).trim().lowercase(Locale.ROOT)
            val slug = part.substring(idx2 + 1).trim()
            if (name.isEmpty() || slug.isEmpty() || taxKey.isEmpty()) continue
            val routeTax = when (taxKey) {
                "genre", "genres" -> "genres"
                "author", "authors" -> "authors"
                "group", "groups" -> "groups"
                "series" -> "series"
                "character", "characters" -> "characters"
                else -> taxKey
            }
            val singularKey = when (routeTax) {
                "genres" -> "genre"
                "authors" -> "author"
                "groups" -> "group"
                "characters" -> "character"
                else -> routeTax
            }
            buckets.getOrPut(singularKey) { ArrayList() }.add(DoujinTaxTerm(name, slug, routeTax))
        }
        return buckets
    }

    /** Parse daftar URL gambar dari `/api/chapters/<id>`. */
    fun parseChapterImages(jsonStr: String): List<String> {
        val o = json.parseToJsonElement(jsonStr) as? JsonObject ?: return emptyList()
        val urls = (o["content_urls"] as? JsonArray)
            ?: (o["images"] as? JsonArray)
            ?: return emptyList()
        return urls.mapNotNull { e ->
            val u = e.s().trim()
            if (u.startsWith("http://", true) || u.startsWith("https://", true)) u else null
        }
    }

    /** Parse daftar semua Genre dari `/api/genres`. */
    fun parseGenres(jsonStr: String): List<DoujinTaxTerm> {
        val arr = json.parseToJsonElement(jsonStr) as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o["name"].s().trim('"').trim()
            val slug = o["slug"].s()
            if (name.isEmpty() || slug.isEmpty()) return@mapNotNull null
            val count = o["manga_count"].i()
                ?: ((o["_count"] as? JsonObject)?.get("manga_genres")?.i())
                ?: 0
            DoujinTaxTerm(name = name, slug = slug, taxonomy = "genres", count = count)
        }.sortedBy { it.name.lowercase(Locale.ROOT) }
    }

    /** Parse daftar entri taksonomi berhalaman dari `/api/taxonomy/<taxonomy>`. */
    fun parseTaxonomyTerms(jsonStr: String, taxonomy: String): DoujinTaxPage {
        val o = json.parseToJsonElement(jsonStr) as? JsonObject
            ?: return DoujinTaxPage(emptyList(), 1, 1, 0)
        val arr = (o["terms"] as? JsonArray) ?: (o["data"] as? JsonArray) ?: JsonArray(emptyList())
        val terms = arr.mapNotNull { el ->
            val to = el as? JsonObject ?: return@mapNotNull null
            val name = to["name"].s().trim()
            val slug = to["slug"].s().trim()
            if (name.isEmpty() || slug.isEmpty()) return@mapNotNull null
            DoujinTaxTerm(name = name, slug = slug, taxonomy = taxonomy, count = to["manga_count"].i() ?: 0)
        }
        val pg = o["pagination"] as? JsonObject
        val page = pg?.get("page")?.i() ?: 1
        val totalPages = pg?.get("totalPages")?.i()?.coerceAtLeast(1) ?: 1
        val total = pg?.get("total")?.i() ?: terms.size
        return DoujinTaxPage(terms = terms, page = page, totalPages = totalPages, total = total)
    }

    fun slugify(raw: String): String =
        raw.trim().lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')

    private val HTML_ENTITY_DEC = Regex("&#(\\d+);")
    private val HTML_ENTITY_HEX = Regex("&#[xX]([0-9a-fA-F]+);")
    private val BR_OR_P_CLOSE = Regex("(?i)<\\s*(?:br\\s*/?|/p\\s*|/div\\s*)>")
    private val HTML_TAG = Regex("<[^>]+>")
    private val BROKEN_TAG_FRAG = Regex("(?i)(?:^|[^a-zA-Z0-9])/?(?:strong|em|p|b|i|u|span|div|a|br|h[1-6])>")
    private val RAW_URL = Regex("(?i)https?://\\S+")
    private val MULTI_SPACE = Regex("[ \\t\\u00A0]+")
    private val MULTI_NL = Regex("\\n{3,}")
    private val BATCH_RANGE_LINE = Regex(
        "(?i)(?:^|\\b)(?:chapter|ch\\.?|vol\\.?|volume|episode|ep\\.?|part)\\s*0*\\d+(?:\\.\\d+)?\\s*(?:-|–|—|~|to|s/?d)\\s*0*\\d+(?:\\.\\d+)?(?:\\s*(?:end|tamat|batch|\\(batch\\)|\\[batch\\]|pdf|cbz|rar|zip))?\\s*$",
    )
    private val STANDALONE_RANGE = Regex("(?i)^\\s*\\[?\\(?\\s*0*\\d+(?:\\.\\d+)?\\s*(?:-|–|—|~)\\s*0*\\d+(?:\\.\\d+)?\\s*(?:batch|end|tamat)?\\s*\\)?\\]?\\s*$")
    private val SYNOPSIS_PREFIX = Regex("(?i)^(?:sinopsis|synopsis|deskripsi|description)\\s*[:\\-]\\s*")

    private val JUNK_KEYWORDS = listOf(
        "download batch", "link download", "download disini", "download di sini", "download pdf", "download cbz",
        ".rar", ".zip", "files.rar", "archive.rar",
        "mirror", "google drive", "mediafire", "mega.nz", "zippyshare", "pixeldrain", "krakenfiles", "terabox",
        "password :", "password:", "pass :", "pw :",
    )

    private val PROMO_LINE_KEYWORDS = listOf(
        "baca doujin", "baca komik", "baca manga", "baca manhwa",
        "sub indo", "bahasa indonesia", "full color", "uncensored",
    )

    /**
     * Pipeline pembersihan sinopsis multi-tahap:
     * 1. Multi-pass HTML entity unescaping (hingga 3 pass sampai stabil).
     * 2. Konversi `<br>`/`</p>` -> `\n`, hapus seluruh tag HTML & fragmen tag rusak (`strong>`, `/p>`, dll.).
     * 3. Buang baris/frasa sampah (unduhan batch, rentang batch `Chapter 1-10` / `Ch. 01 - 12 (Batch)`, `.rar`/`.zip`, host mirror, password, baris promo, URL mentah).
     * 4. Deduplikasi paragraf duplikat, normalisasi spasi & maksimal 2 baris baru berturut-turut; kembalikan `""` bila kosong/hanya simbol.
     */
    fun cleanSynopsis(raw: String): String {
        if (raw.isBlank()) return ""
        var text = unescapeHtmlMultiPass(raw, maxPasses = 3)
        text = text.replace("\r\n", "\n").replace('\r', '\n')
        text = BR_OR_P_CLOSE.replace(text, "\n")
        text = HTML_TAG.replace(text, " ")
        text = BROKEN_TAG_FRAG.replace(text, " ")
        text = text.replace(Regex("(?i)</?(?:strong|em|p|b|i|u|span|div|a)\\b"), " ")

        val kept = ArrayList<String>()
        val seenNorm = HashSet<String>()
        for (rawLine in text.split('\n')) {
            val withoutUrls = RAW_URL.replace(rawLine, " ")
            var line = MULTI_SPACE.replace(withoutUrls, " ").trim()
            line = SYNOPSIS_PREFIX.replaceFirst(line, "").trim()
            if (line.isEmpty()) {
                if (kept.isNotEmpty() && kept.last().isNotEmpty()) kept += ""
                continue
            }
            val lower = line.lowercase(Locale.ROOT)
            if (JUNK_KEYWORDS.any { it in lower }) continue
            if (PROMO_LINE_KEYWORDS.any { it in lower } && line.length <= 160) continue
            if (STANDALONE_RANGE.matches(line)) continue
            // Buang baris atau akhiran rentang batch seperti "Chapter 1-10" / "Ch. 01 - 12 (Batch)"
            val strippedRange = BATCH_RANGE_LINE.replace(line, "").trim().trimEnd('-', '–', '—', ':', '|', ',')
            if (strippedRange.isEmpty()) continue
            line = strippedRange
            if (line.none { it.isLetterOrDigit() }) continue
            val normKey = line.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "")
            if (normKey.length >= 16 && !seenNorm.add(normKey)) continue
            kept += line
        }

        val joined = MULTI_NL.replace(kept.joinToString("\n").trim(), "\n\n").trim()
        return if (joined.any { it.isLetterOrDigit() }) joined else ""
    }

    /** Decode entitas HTML berulang hingga stabil (maks [maxPasses] kali) untuk menangani double-encoding seperti `&amp;gt;`. */
    fun unescapeHtmlMultiPass(input: String, maxPasses: Int = 3): String {
        var cur = input
        repeat(maxPasses.coerceAtLeast(1)) {
            val next = unescapeHtmlOnce(cur)
            if (next == cur) return cur
            cur = next
        }
        return cur
    }

    private fun unescapeHtmlOnce(s: String): String {
        if ('&' !in s) return s
        var out = s
            .replace("&nbsp;", " ", ignoreCase = true)
            .replace("&quot;", "\"", ignoreCase = true)
            .replace("&#039;", "'")
            .replace("&#39;", "'")
            .replace("&apos;", "'", ignoreCase = true)
            .replace("&lt;", "<", ignoreCase = true)
            .replace("&gt;", ">", ignoreCase = true)
            .replace("&amp;", "&", ignoreCase = true)
        out = HTML_ENTITY_DEC.replace(out) { m ->
            val cp = m.groupValues[1].toIntOrNull()
            if (cp != null && cp in 32..0x10FFFF) runCatching { String(Character.toChars(cp)) }.getOrDefault(m.value) else " "
        }
        out = HTML_ENTITY_HEX.replace(out) { m ->
            val cp = m.groupValues[1].toIntOrNull(16)
            if (cp != null && cp in 32..0x10FFFF) runCatching { String(Character.toChars(cp)) }.getOrDefault(m.value) else " "
        }
        return out
    }

    private val ID_MONTHS = arrayOf("JAN", "FEB", "MAR", "APR", "MEI", "JUN", "JUL", "AGU", "SEP", "OKT", "NOV", "DES")
    private val ISO_DATE_RE = Regex("^(\\d{4})-(\\d{2})-(\\d{2})")
    private const val DAY_MS = 24L * 60L * 60L * 1000L

    /** Parse timestamp ISO-8601 (`2026-12-15T14:30:00Z`, `2026-12-15 14:30:00`, `2026-12-15`) ke epoch ms; `0L` bila tak valid. */
    fun parseTimestampMs(raw: String): Long {
        val s = raw.trim()
        if (s.isEmpty()) return 0L
        runCatching { return java.time.Instant.parse(s).toEpochMilli() }
        runCatching { return java.time.OffsetDateTime.parse(s).toInstant().toEpochMilli() }
        val normalized = if (' ' in s && 'T' !in s) s.replace(' ', 'T') else s
        runCatching {
            return java.time.LocalDateTime.parse(normalized).toInstant(java.time.ZoneOffset.UTC).toEpochMilli()
        }
        runCatching {
            val m = ISO_DATE_RE.find(s) ?: return 0L
            val ld = java.time.LocalDate.of(
                m.groupValues[1].toInt(),
                m.groupValues[2].toInt(),
                m.groupValues[3].toInt(),
            )
            return ld.atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli()
        }
        return 0L
    }

    /** `true` bila chapter dirilis dalam 24 jam terakhir (`0 <= nowMs - publishedAtMs <= 24 jam`). */
    fun isChapterNew(publishedAtMs: Long, nowMs: Long = System.currentTimeMillis()): Boolean {
        if (publishedAtMs <= 0L) return false
        val diff = nowMs - publishedAtMs
        return diff in 0L..DAY_MS
    }

    /** `true` bila chapter terbaru lebih besar daripada terakhir dibaca pengguna, atau ada rilis baru dalam 24 jam terakhir. */
    fun hasNewUpdate(
        latestChapter: String,
        lastReadChapter: String?,
        latestPublishedAtMs: Long = 0L,
        nowMs: Long = System.currentTimeMillis(),
    ): Boolean {
        val lNum = parseChapterNumber(latestChapter)
        val rNum = lastReadChapter?.let(::parseChapterNumber)
        if (lNum != null && rNum != null && lNum > rNum) return true
        if (latestPublishedAtMs > 0L && isChapterNew(latestPublishedAtMs, nowMs)) {
            if (rNum == null || lNum == null || lNum > rNum) return true
        }
        return false
    }

    private fun parseChapterNumber(raw: String): Double? {
        val trimmed = raw.trim().replace(',', '.')
        trimmed.toDoubleOrNull()?.let { return it }
        return Regex("(\\d+(?:\\.\\d+)?)").find(trimmed)?.groupValues?.getOrNull(1)?.toDoubleOrNull()
    }

    /** Format tanggal ISO (`2026-12-14` / `2026-12-14T...`) menjadi format singkat bulan Indonesia (`14 DES`). */
    fun formatChapterDate(iso: String): String {
        val m = ISO_DATE_RE.find(iso.trim()) ?: return iso.trim().take(10)
        val month = m.groupValues[2].toIntOrNull() ?: return iso.trim().take(10)
        val day = m.groupValues[3].toIntOrNull() ?: return iso.trim().take(10)
        if (month !in 1..12 || day !in 1..31) return iso.trim().take(10)
        return "$day ${ID_MONTHS[month - 1]}"
    }

    /** Format angka jumlah pembaca dengan pemisah ribuan titik (`21138` -> `21.138`). */
    fun formatViewsCount(views: Long): String {
        if (views <= 0L) return ""
        val s = views.toString()
        val sb = StringBuilder(s.length + s.length / 3)
        for (i in s.indices) {
            if (i > 0 && (s.length - i) % 3 == 0) sb.append('.')
            sb.append(s[i])
        }
        return sb.toString()
    }

    /** Format waktu relatif bahasa Indonesia (`Baru saja`, `5 mnt lalu`, `2 jam lalu`, `3 hari lalu`). */
    fun formatRelativeTime(timestampMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        if (timestampMs <= 0L) return ""
        val diffSec = ((nowMs - timestampMs) / 1000L).coerceAtLeast(0L)
        return when {
            diffSec < 60L -> "Baru saja"
            diffSec < 3600L -> "${diffSec / 60L} mnt lalu"
            diffSec < 86_400L -> "${diffSec / 3600L} jam lalu"
            diffSec < 2_592_000L -> "${diffSec / 86_400L} hari lalu"
            diffSec < 31_536_000L -> "${diffSec / 2_592_000L} bln lalu"
            else -> "${diffSec / 31_536_000L} thn lalu"
        }
    }

    /** Filter chapter berdasarkan nomor/judul dan urutkan Descending (terbaru/terbesar dulu) atau Ascending (terlama/terkecil dulu). */
    fun filterAndSortChapters(chapters: List<DoujinChapter>, query: String, ascending: Boolean): List<DoujinChapter> {
        val q = query.trim().lowercase(Locale.ROOT)
        val filtered = if (q.isEmpty()) chapters else chapters.filter { ch ->
            ch.number.lowercase(Locale.ROOT).contains(q) || ch.title.lowercase(Locale.ROOT).contains(q)
        }
        return if (ascending) {
            filtered.sortedWith(compareBy<DoujinChapter> { chapterSortKey(it) }.thenBy { it.id })
        } else {
            filtered.sortedWith(compareByDescending<DoujinChapter> { chapterSortKey(it) }.thenByDescending { it.id })
        }
    }

    private fun chapterSortKey(ch: DoujinChapter): Double {
        ch.number.trim().replace(',', '.').toDoubleOrNull()?.let { return it }
        Regex("(\\d+(?:\\.\\d+)?)").find(ch.number.ifBlank { ch.title })?.groupValues?.getOrNull(1)?.toDoubleOrNull()?.let { return it }
        return -1.0
    }

    private fun formatType(t: String): String = when (t.trim().lowercase(Locale.ROOT)) {
        "doujinshi" -> "Doujinshi"
        "manga" -> "Manga"
        "manhwa" -> "Manhwa"
        "manhua" -> "Manhua"
        else -> t.trim().replaceFirstChar { it.uppercase() }
    }

    private fun formatStatus(s: String): String = when (s.trim().lowercase(Locale.ROOT)) {
        "publishing", "ongoing" -> "Ongoing"
        "completed", "finished" -> "Completed"
        "hiatus" -> "Hiatus"
        else -> s.trim().replaceFirstChar { it.uppercase() }
    }

    private fun formatRating(r: String): String {
        val d = r.toDoubleOrNull() ?: return ""
        return if (d <= 0.0) "" else String.format(Locale.US, "%.1f", d)
    }

    private fun JsonElement?.s(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonElement?.i(): Int? = (this as? JsonPrimitive)?.intOrNull ?: s().toIntOrNull()
    private fun JsonElement?.l(): Long? = (this as? JsonPrimitive)?.longOrNull ?: s().toLongOrNull()
    private fun JsonElement?.numStr(): String {
        val raw = s().trim()
        if (raw.isEmpty()) return ""
        return raw.removeSuffix(".0")
    }
}
