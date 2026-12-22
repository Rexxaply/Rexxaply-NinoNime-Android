package com.ninonime.app.data.komik

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.text.Normalizer
import java.time.Instant
import java.time.LocalDateTime
import java.time.OffsetDateTime
import java.time.ZoneId

/** Baris koleksi komik dalam berkas backup. */
data class BackupLibRow(
    val src: String,
    val id: String,
    val title: String,
    val cover: String = "",
    val notify: Boolean = false,
    val shelf: String = "",
    val addedAt: String = "",
)

/** Baris riwayat baca komik dalam berkas backup. */
data class BackupHistRow(
    val src: String,
    val id: String,
    val title: String,
    val cover: String = "",
    val chapter: String,
    val page: Int = 1,
    val readAt: String = "",
)

/**
 * Satu judul tergabung dari format `bk.portable.backup` (favorites + history milik aplikasi BacaKomik).
 * Mengikuti resep `parseBackup` di `NinoKuu-Manga` (`app/js/import.js`) ditambah ekstraksi slug BacaKomik.
 */
data class BkEntry(
    val key: String,
    val title: String,
    val type: String = "",
    val cover: String = "",
    val fav: Boolean = false,
    val chapter: String = "",
    val readAtIso: String = "",
    val bkSlug: String = "",
    val score: String = "",
    val readingStatus: String = "",
)

/** Kandidat hasil pencarian lintas sumber komik untuk pencocokan impor BK. */
data class SearchCandidate(
    val src: String,
    val id: String,
    val title: String,
    val alt: String = "",
    val cover: String = "",
)

enum class BkMatchStatus { EXISTING, MATCHED, NOT_FOUND }

data class BkMatchResult(
    val status: BkMatchStatus,
    val hit: SearchCandidate? = null,
    val rank: Int = 2,
)

/** Hasil pembacaan berkas backup (.json): mendukung Ninokuu, NinoNime, dan BacaKomik (`bk.portable.backup`). */
sealed class ParsedBackup {
    data class Ninokuu(
        val lib: List<BackupLibRow>,
        val hist: List<BackupHistRow>,
        val settings: Map<String, String> = emptyMap(),
        val readChs: Map<String, List<String>> = emptyMap(),
    ) : ParsedBackup()

    data class NinoNime(
        val raw: JsonObject,
        val komik: Ninokuu?,
    ) : ParsedBackup()

    data class BkPortable(
        val entries: List<BkEntry>,
        val schemaVersion: Int,
        val sourceAppId: String,
    ) : ParsedBackup()
}

/**
 * Mesin murni Backup, Restore, & Impor `bk.portable.backup` (tanpa ketergantungan Android/Compose, teruji di `jvm-tests`).
 * - Prioritas pencocokan BK: server `bacakomik` terlebih dahulu (slug langsung / pencarian judul), lalu otomatis fallback
 *   ke sumber aktif lainnya berdasarkan judul (`by name`) memakai logika `normQ` + `titleQ` seperti "Cari di sumber lain".
 */
object KomikBackup {
    private val WIB = ZoneId.of("Asia/Jakarta")
    private val parser = Json { ignoreUnknownKeys = true; isLenient = true }
    private val VALID_TYPES = setOf("manga", "manhwa", "manhua")
    private val SLUG_RE = Regex("^[\\w%.-]{1,200}$")
    private val PURE_DIGITS = Regex("^\\d+$")
    private val WIB_DT_RE = Regex("^(\\d{4}-\\d{2}-\\d{2})[ T](\\d{2}:\\d{2}(?::\\d{2})?)")
    private val CH_NUM_RE = Regex("(\\d+(?:[.,]\\d+)?)")

    /** Urutan prioritas sumber impor BK: BacaKomik utama, lalu fallback sumber komik aktif lainnya by name. */
    val BK_SOURCE_PRIORITY = listOf("bacakomik", "komiku", "kiryuu", "shinigami", "westmanga")

    /** Normalisasi judul untuk kunci dedup & pencocokan nama (sama dengan `normQ` di Ninokuu & Cari di sumber lain). */
    fun normQ(s: String): String =
        Normalizer.normalize(s.lowercase(), Normalizer.Form.NFKD)
            .replace(Regex("\\p{M}+"), "")
            .replace(Regex("[\u2019'`]"), "")
            .replace(Regex("[^\\p{L}\\p{N}]+"), " ")
            .trim()

    /** Kata kunci pencarian ringkas (potong sebelum subjudul/tanda kurung, maks. 6 kata — sama dengan `titleQ` Ninokuu). */
    fun titleQ(t: String): String =
        t.split(Regex("\\s[~(\\[|\u2013\u2014:]|\\s-\\s|[~(\\[]"))
            .firstOrNull().orEmpty()
            .trim()
            .split(Regex("\\s+"))
            .filter { it.isNotEmpty() }
            .take(6)
            .joinToString(" ")

    /** Ekstrak nomor chapter bersih dari `chapterLabel` BK (mis. "Chapter 124" -> "124", "Ch. 12.5" -> "12.5"). */
    fun cleanChapterLabel(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""
        val m = CH_NUM_RE.find(trimmed)
        if (m != null) {
            val num = m.groupValues[1].replace(',', '.')
            val d = num.toDoubleOrNull()
            if (d != null && d == kotlin.math.floor(d) && !num.contains('.')) return d.toLong().toString()
            return num.take(40)
        }
        return trimmed.replace(Regex("^(?i)(chapter|ch\\.?)\\s*"), "").trim().take(40)
    }

    /** Konversi waktu `lastReadAt` WIB ("YYYY-MM-DD HH:mm:ss" atau ISO) menjadi ISO-8601 UTC. */
    fun wibToIso(raw: String): String {
        val s = raw.trim()
        if (s.isEmpty()) return ""
        runCatching { return OffsetDateTime.parse(s).toInstant().toString() }
        runCatching { return Instant.parse(s).toString() }
        val m = WIB_DT_RE.find(s) ?: return ""
        val dtPart = if (m.groupValues[2].length == 5) "${m.groupValues[1]}T${m.groupValues[2]}:00" else "${m.groupValues[1]}T${m.groupValues[2]}"
        return runCatching { LocalDateTime.parse(dtPart).atZone(WIB).toInstant().toString() }.getOrDefault("")
    }

    /** Ekstrak slug BacaKomik dari `comicUrl` atau `comicId` (mengikuti aturan `bkSlug` di `ninokuu-api`). */
    fun extractBkSlug(comicUrl: String, comicId: String = "", chapterUrl: String = ""): String {
        fun fromUrlOrId(v: String, allowPlainId: Boolean): String {
            val raw = v.trim()
            if (raw.isEmpty()) return ""
            var path = raw
                .replace(Regex("^https?://[^/]+", RegexOption.IGNORE_CASE), "")
                .substringBefore('?')
                .substringBefore('#')
                .trim('/')
            if (path.startsWith("komik/", ignoreCase = true)) {
                path = path.substringAfter('/').trim('/')
            } else if (!allowPlainId && !raw.contains("/komik/", ignoreCase = true)) {
                return ""
            }
            if ('/' in path) path = path.substringBefore('/')
            if (path.isEmpty() || !SLUG_RE.matches(path)) return ""
            if (PURE_DIGITS.matches(path)) return "" // ID numerik internal aplikasi BK bukan slug web BacaKomik
            return path
        }
        fromUrlOrId(comicUrl, allowPlainId = false).takeIf { it.isNotEmpty() }?.let { return it }
        fromUrlOrId(comicId, allowPlainId = true).takeIf { it.isNotEmpty() }?.let { return it }
        // Fallback ringan dari chapterUrl bila berbentuk /ch/<slug>-chapter-<n>/ atau /<slug>-chapter-<n>/
        val chPath = chapterUrl.trim()
            .replace(Regex("^https?://[^/]+", RegexOption.IGNORE_CASE), "")
            .substringBefore('?')
            .trim('/')
            .removePrefix("ch/")
            .trim('/')
        val beforeCh = Regex("^([a-z0-9][a-z0-9-]*?)-chapter-\\d", RegexOption.IGNORE_CASE).find(chPath)?.groupValues?.getOrNull(1).orEmpty()
        return if (beforeCh.isNotEmpty() && SLUG_RE.matches(beforeCh)) beforeCh else ""
    }

    /**
     * Nilai kecocokan kandidat terhadap judul target (sama dengan logika `import.js` + `OtherSourcesSheet` "Cari di sumber lain"):
     * - 0 = cocok persis (judul ternormalisasi sama, atau judul utuh >= 2 kata termuat utuh sebagai frasa di judul alternatif)
     * - 1 = semua kata kunci `titleQ` muncul sebagai awalan kata pada judul/alternatif
     * - 2 = tidak cocok
     */
    fun rankCandidate(wantTitle: String, query: String, candTitle: String, candAlt: String = ""): Int {
        val want = normQ(wantTitle)
        if (want.isEmpty()) return 2
        val t = normQ(candTitle)
        val a = normQ(candAlt)
        if (t == want) return 0
        if (want.contains(' ') && (" $a ".contains(" $want ") || " $t ".contains(" $want "))) return 0
        val qNorm = normQ(query.ifBlank { wantTitle })
        val ws = qNorm.split(' ').filter { it.isNotEmpty() }
        if (ws.isEmpty()) return 2
        val hay = " $t $a "
        return if (ws.all { w -> hay.contains(" $w") }) 1 else 2
    }

    /**
     * Cocokkan satu entri `bk.portable.backup` dengan prioritas:
     * 1. Bila judul sudah ada di koleksi (`existingLib`) -> pakai komik yang sudah ada (tanpa duplikasi koleksi).
     * 2. Prioritas server `bacakomik`: cek detail slug langsung (bila tersedia & judul cocok) atau `search("bacakomik", q)`.
     * 3. Fallback `by name`: bila tidak ditemukan / tidak cocok di BacaKomik, cari berurutan ke sumber aktif lainnya.
     */
    suspend fun resolveBkEntry(
        entry: BkEntry,
        sources: List<String> = BK_SOURCE_PRIORITY,
        existingLib: List<SearchCandidate> = emptyList(),
        search: suspend (src: String, query: String) -> List<SearchCandidate>,
        detailBySlug: (suspend (src: String, slug: String) -> SearchCandidate?)? = null,
    ): BkMatchResult {
        val existing = existingLib.firstOrNull { normQ(it.title) == entry.key }
        if (existing != null) return BkMatchResult(BkMatchStatus.EXISTING, existing, rank = 0)

        val q = titleQ(entry.title).ifBlank { entry.title }
        val ordered = buildList {
            if ("bacakomik" in sources) add("bacakomik")
            sources.forEach { if (it != "bacakomik") add(it) }
        }
        var bestFallback: SearchCandidate? = null

        for (src in ordered) {
            if (src == "bacakomik" && entry.bkSlug.isNotEmpty() && detailBySlug != null) {
                val direct = runCatching { detailBySlug("bacakomik", entry.bkSlug) }.getOrNull()
                if (direct != null && rankCandidate(entry.title, q, direct.title, direct.alt) <= 1) {
                    return BkMatchResult(BkMatchStatus.MATCHED, direct, rank = 0)
                }
            }
            val items = runCatching { search(src, q) }.getOrNull().orEmpty()
            if (items.isEmpty()) continue
            val ranked = items.map { rankCandidate(entry.title, q, it.title, it.alt) to it }
                .filter { it.first < 2 }
                .sortedBy { it.first }
            val top = ranked.firstOrNull() ?: continue
            if (top.first == 0) {
                return BkMatchResult(BkMatchStatus.MATCHED, top.second, rank = 0)
            }
            // Di server utama BacaKomik, kecocokan semua kata (rank 1) langsung diterima; di sumber lain disimpan sebagai kandidat terbaik bila tak ada rank 0
            if (src == "bacakomik" && top.first == 1) {
                return BkMatchResult(BkMatchStatus.MATCHED, top.second, rank = 1)
            }
            if (bestFallback == null) bestFallback = top.second
        }
        return if (bestFallback != null) BkMatchResult(BkMatchStatus.MATCHED, bestFallback, rank = 1)
        else BkMatchResult(BkMatchStatus.NOT_FOUND)
    }

    // ---------- JSON Serialize & Parse ----------

    private fun JsonElement?.str(): String = (this as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
    private fun JsonElement?.intOr(d: Int): Int = (this as? JsonPrimitive)?.intOrNull ?: str().toIntOrNull() ?: d
    private fun JsonElement?.boolOr(d: Boolean): Boolean = (this as? JsonPrimitive)?.booleanOrNull ?: when (str().lowercase()) {
        "true", "1" -> true; "false", "0" -> false; else -> d
    }

    /** Buat JSON backup format Ninokuu (`app: "ninokuu", v: 1`). */
    fun buildNinokuuJson(
        lib: List<BackupLibRow>,
        hist: List<BackupHistRow>,
        settings: Map<String, String> = emptyMap(),
        readChs: Map<String, List<String>> = emptyMap(),
        atIso: String = Instant.now().toString(),
    ): JsonObject = buildJsonObject {
        put("app", "ninokuu")
        put("kind", "ninokuu-backup")
        put("v", 1)
        put("at", atIso)
        put("lib", buildJsonArray {
            lib.forEach { m ->
                add(buildJsonObject {
                    put("source", m.src); put("comic_id", m.id); put("title", m.title); put("cover", m.cover)
                    put("notify", m.notify); put("shelf", m.shelf); put("added_at", m.addedAt)
                })
            }
        })
        put("hist", buildJsonArray {
            hist.forEach { h ->
                add(buildJsonObject {
                    put("source", h.src); put("comic_id", h.id); put("title", h.title); put("cover", h.cover)
                    put("chapter", h.chapter); put("page", h.page); put("read_at", h.readAt)
                })
            }
        })
        put("settings", buildJsonObject { settings.forEach { (k, v) -> put(k, v) } })
        put("readChs", buildJsonObject {
            readChs.forEach { (k, list) ->
                if (list.isNotEmpty()) put(k, buildJsonArray { list.forEach { add(JsonPrimitive(it)) } })
            }
        })
    }

    private fun parseNinokuuObject(o: JsonObject): ParsedBackup.Ninokuu {
        val libArr = (o["lib"] as? JsonArray).orEmpty()
        val histArr = (o["hist"] as? JsonArray).orEmpty()
        val lib = libArr.mapNotNull { el ->
            val m = el as? JsonObject ?: return@mapNotNull null
            val src = m["source"].str().ifEmpty { m["src"].str() }
            val id = m["comic_id"].str().ifEmpty { m["id"].str() }
            val title = m["title"].str()
            if (src.isEmpty() || id.isEmpty()) null
            else BackupLibRow(src, id, title.ifEmpty { id }, m["cover"].str(), m["notify"].boolOr(false), m["shelf"].str(), m["added_at"].str().ifEmpty { m["addedAt"].str() })
        }
        val hist = histArr.mapNotNull { el ->
            val h = el as? JsonObject ?: return@mapNotNull null
            val src = h["source"].str().ifEmpty { h["src"].str() }
            val id = h["comic_id"].str().ifEmpty { h["id"].str() }
            if (src.isEmpty() || id.isEmpty()) null
            else BackupHistRow(src, id, h["title"].str().ifEmpty { id }, h["cover"].str(), h["chapter"].str().ifEmpty { "1" }, h["page"].intOr(1).coerceAtLeast(1), h["read_at"].str().ifEmpty { h["readAt"].str() })
        }
        val settings = (o["settings"] as? JsonObject)?.entries?.associate { (k, v) -> k to v.str() }.orEmpty()
        val readChs = (o["readChs"] as? JsonObject)?.entries?.mapNotNull { (k, v) ->
            val list = (v as? JsonArray)?.mapNotNull { it.str().takeIf(String::isNotEmpty) }.orEmpty()
            if (list.isEmpty()) null else k to list
        }?.toMap().orEmpty()
        return ParsedBackup.Ninokuu(lib, hist, settings, readChs)
    }

    /** Parse berkas JSON backup menjadi salah satu dari [ParsedBackup.Ninokuu], [ParsedBackup.NinoNime], atau [ParsedBackup.BkPortable]. */
    fun parseBackupFile(text: String): ParsedBackup {
        val root = try {
            parser.parseToJsonElement(text.trimStart('\uFEFF')) as? JsonObject
        } catch (_: Exception) {
            null
        } ?: throw IllegalArgumentException("File ini bukan file backup JSON yang valid.")

        val kind = root["kind"].str()
        val app = root["app"].str()
        val format = root["format"].str()
        val sourceAppId = root["sourceAppId"].str()

        // 1. Format NinoNime native ("ninonime-backup", opsional memuat blok "komik")
        if (kind == "ninonime-backup") {
            val komikObj = root["komik"] as? JsonObject
            return ParsedBackup.NinoNime(root, komikObj?.let(::parseNinokuuObject))
        }

        // 2. Format Ninokuu native ("app": "ninokuu" atau "kind": "ninokuu-backup")
        if (app == "ninokuu" || kind == "ninokuu-backup" || (root["lib"] is JsonArray && root["data"] == null)) {
            return parseNinokuuObject(root)
        }

        // 3. Format BacaKomik `bk.portable.backup` (schemaVersion 3, sourceAppId com.bkkomiklitenew.newversialter)
        val dataObj = (root["data"] as? JsonObject) ?: root
        val favArr = dataObj["favorites"] as? JsonArray
        val histArr = dataObj["history"] as? JsonArray
        val isBk = format == "bk.portable.backup" ||
            sourceAppId == "com.bkkomiklitenew.newversialter" ||
            dataObj !== root ||
            favArr?.any { (it as? JsonObject)?.let { o -> "comicId" in o || "comicUrl" in o || "imageUrl" in o } == true } == true ||
            histArr?.any { (it as? JsonObject)?.let { o -> "chapterLabel" in o || "chapterUrl" in o || "lastReadAt" in o } == true } == true

        if (!isBk || (favArr.isNullOrEmpty() && histArr.isNullOrEmpty())) {
            throw IllegalArgumentException("Tidak menemukan data backup NinoNime, Ninokuu, atau BacaKomik di file ini.")
        }

        class MutableBk(
            val key: String,
            var title: String,
            var type: String = "",
            var cover: String = "",
            var fav: Boolean = false,
            var chapter: String = "",
            var readAtIso: String = "",
            var bkSlug: String = "",
            var score: String = "",
            var readingStatus: String = "",
        )

        val map = LinkedHashMap<String, MutableBk>()
        fun upsert(obj: JsonObject, isFav: Boolean) {
            val title = obj["title"].str().take(300)
            if (title.isEmpty()) return
            val k = normQ(title)
            if (k.isEmpty()) return
            val e = map.getOrPut(k) { MutableBk(k, title) }
            val ty = obj["type"].str().lowercase()
            if (e.type.isEmpty() && ty in VALID_TYPES) e.type = ty
            val img = obj["imageUrl"].str()
            if (e.cover.isEmpty() && (img.startsWith("http://", true) || img.startsWith("https://", true))) {
                e.cover = img.take(1000)
            }
            val slug = extractBkSlug(
                comicUrl = obj["comicUrl"].str(),
                comicId = obj["comicId"].str(),
                chapterUrl = obj["chapterUrl"].str(),
            )
            if (e.bkSlug.isEmpty() && slug.isNotEmpty()) e.bkSlug = slug
            if (isFav) {
                e.fav = true
                if (e.score.isEmpty()) e.score = obj["score"].str()
                if (e.readingStatus.isEmpty()) e.readingStatus = obj["readingStatus"].str()
            } else {
                val atIso = wibToIso(obj["lastReadAt"].str())
                val ch = cleanChapterLabel(obj["chapterLabel"].str())
                if (ch.isNotEmpty() && (e.readAtIso.isEmpty() || (atIso.isNotEmpty() && atIso > e.readAtIso))) {
                    e.chapter = ch
                    if (atIso.isNotEmpty()) e.readAtIso = atIso
                }
            }
        }

        favArr.orEmpty().forEach { (it as? JsonObject)?.let { o -> upsert(o, isFav = true) } }
        histArr.orEmpty().forEach { (it as? JsonObject)?.let { o -> upsert(o, isFav = false) } }

        if (map.isEmpty()) {
            throw IllegalArgumentException("Tidak ada judul favorit atau riwayat yang valid di file backup BacaKomik ini.")
        }

        val sorted = map.values
            .map { BkEntry(it.key, it.title, it.type, it.cover, it.fav, it.chapter, it.readAtIso, it.bkSlug, it.score, it.readingStatus) }
            .sortedWith(compareByDescending<BkEntry> { it.readAtIso }.thenBy(String.CASE_INSENSITIVE_ORDER) { it.title })

        return ParsedBackup.BkPortable(
            entries = sorted,
            schemaVersion = root["schemaVersion"].intOr(3),
            sourceAppId = sourceAppId.ifEmpty { "com.bkkomiklitenew.newversialter" },
        )
    }
}
