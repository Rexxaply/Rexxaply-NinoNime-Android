package com.ninonime.app.data.source.drama

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URI

/** Satu episode hasil parsing halaman detail LK21/Nontondrama (murni, tanpa Android/Jsoup, diuji di jvm-tests). */
internal data class VipEp(val season: Int, val no: Int, val path: String, val title: String = "Episode $no")

/**
 * Pengurai daftar episode multi-season LK21/Nontondrama (JSON `<script id="season-data">` + tautan/dropdown HTML)
 * serta pencocokan judul serial lintas sumber yang tahan perbedaan tahun antar season maupun embel-embel `"Season 2"`.
 */
internal object VipEpisodes {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val SEASON_DATA_RE = Regex(
        """<script\b[^>]*\bid\s*=\s*["']season-data["'][^>]*>(.*?)</script>""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val EP_SLUG_RE = Regex("""-season-?(\d+)-episode-?(\d+)""", RegexOption.IGNORE_CASE)
    private val EP_ALT_RE = Regex("""(?:season[/_-]?(\d+)[^"'\s<>]*?episode[/_-]?(\d+)|\bs(\d{1,2})e(\d{1,3})\b)""", RegexOption.IGNORE_CASE)
    private val LINK_ATTR_RE = Regex("""\b(?:href|value|data-url|data-href)\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val SEASON_TAIL_RE = Regex("""(?:\s*[:\-|]?\s*(?:season|s|part|bagian)\s*(?:\d+|ii|iii|iv|v)\b.*)$""", RegexOption.IGNORE_CASE)
    private val SUB_INDO_RE = Regex("""\s*sub(?:title)?\s*indo(?:nesia)?.*$""", RegexOption.IGNORE_CASE)
    private val SERIES_SUFFIX_RE = Regex("""\s*-\s*series\s*$""", RegexOption.IGNORE_CASE)
    private val YEAR_PAREN_RE = Regex("""\s*\((?:19|20)\d{2}\)\s*$""")
    private val INT_RE = Regex("""\d+""")

    /**
     * Baca seluruh episode dari semua season yang tersedia di [html]:
     * 1. JSON `<script id="season-data">` (objek per nomor season `{"1":[...],"2":[...]}`, wrapper `{"seasons":...}`, atau array).
     * 2. Tautan & opsi dropdown HTML (`href`, `value`, `data-url`, `data-href`) yang mengandung pola season+episode.
     * Digabung per kunci unik `(season, no)` dan diurutkan naik.
     */
    fun parseAll(html: String, baseUrl: String): List<VipEp> {
        if (html.isBlank()) return emptyList()
        val found = LinkedHashMap<Pair<Int, Int>, VipEp>()
        fun put(ep: VipEp) {
            if (ep.season <= 0 || ep.no <= 0 || ep.path.isBlank() || ep.path == "/") return
            found.putIfAbsent(ep.season to ep.no, ep)
        }

        // 1. JSON <script id="season-data">
        for (m in SEASON_DATA_RE.findAll(html)) {
            val raw = m.groupValues[1].trim()
            if (raw.isEmpty()) continue
            val el = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: continue
            collectSeasonJson(el, baseUrl, null, ::put)
        }

        // 2. Fallback & pelengkap dari tautan / dropdown / tab HTML
        for (m in LINK_ATTR_RE.findAll(html)) {
            val raw = m.groupValues[1].trim()
            if (raw.isEmpty() || raw.startsWith("#") || raw.startsWith("javascript:", true)) continue
            val pair = seasonAndEpFromUrl(raw) ?: continue
            val path = toPath(raw, baseUrl) ?: continue
            put(VipEp(pair.first, pair.second, path, "Episode ${pair.second}"))
        }

        return found.values.sortedWith(compareBy<VipEp> { it.season }.thenBy { it.no })
    }

    private fun collectSeasonJson(el: JsonElement, baseUrl: String, inheritedSeason: Int?, emit: (VipEp) -> Unit) {
        when (el) {
            is JsonObject -> {
                el["seasons"]?.let { collectSeasonJson(it, baseUrl, inheritedSeason, emit); return }
                el["episodes"]?.let { eps ->
                    val se = el.int("season") ?: el.int("season_no") ?: el.int("seasonNumber") ?: inheritedSeason ?: 1
                    collectSeasonJson(eps, baseUrl, se, emit)
                    return
                }
                // Objek episode tunggal?
                if (looksLikeEpisodeObj(el)) {
                    parseEpisodeObj(el, baseUrl, inheritedSeason)?.let(emit)
                    return
                }
                // Peta nomor season → daftar episode: {"1": [...], "2": [...]}
                for ((k, v) in el.entries) {
                    val se = INT_RE.find(k)?.value?.toIntOrNull() ?: inheritedSeason
                    collectSeasonJson(v, baseUrl, se, emit)
                }
            }
            is JsonArray -> {
                for (item in el) {
                    if (item is JsonObject && looksLikeEpisodeObj(item)) {
                        parseEpisodeObj(item, baseUrl, inheritedSeason)?.let(emit)
                    } else {
                        collectSeasonJson(item, baseUrl, inheritedSeason, emit)
                    }
                }
            }
            else -> Unit
        }
    }

    private fun looksLikeEpisodeObj(o: JsonObject): Boolean =
        listOf("slug", "url", "href", "link", "permalink", "episode_no", "episode", "ep", "no").any { it in o }

    private fun parseEpisodeObj(o: JsonObject, baseUrl: String, inheritedSeason: Int?): VipEp? {
        val rawLink = listOfNotNull(o.str("url"), o.str("href"), o.str("link"), o.str("permalink"), o.str("slug")).firstOrNull() ?: return null
        val path = toPath(rawLink, baseUrl) ?: return null
        val fromPath = seasonAndEpFromUrl(path)
        val season = o.int("season_no") ?: o.int("season") ?: o.int("seasonNumber") ?: inheritedSeason ?: fromPath?.first ?: 1
        val no = o.int("episode_no") ?: o.int("episode") ?: o.int("ep") ?: o.int("no") ?: o.int("number") ?: fromPath?.second ?: return null
        if (season <= 0 || no <= 0) return null
        val title = o.str("title")?.takeIf { !it.equals(rawLink, true) } ?: "Episode $no"
        return VipEp(season, no, path, title)
    }

    private fun seasonAndEpFromUrl(raw: String): Pair<Int, Int>? {
        EP_SLUG_RE.find(raw)?.let { m ->
            val s = m.groupValues[1].toIntOrNull() ?: return@let
            val e = m.groupValues[2].toIntOrNull() ?: return@let
            return s to e
        }
        EP_ALT_RE.find(raw)?.let { m ->
            val s = m.groupValues[1].ifEmpty { m.groupValues[3] }.toIntOrNull() ?: return@let
            val e = m.groupValues[2].ifEmpty { m.groupValues[4] }.toIntOrNull() ?: return@let
            return s to e
        }
        return null
    }

    private fun toPath(raw: String, baseUrl: String): String? {
        val u = raw.trim()
        if (u.isEmpty()) return null
        val full = when {
            u.startsWith("http://", true) || u.startsWith("https://", true) -> u
            u.startsWith("//") -> "https:$u"
            u.startsWith("/") -> baseUrl.trimEnd('/') + u
            else -> baseUrl.trimEnd('/') + "/$u"
        }
        val path = runCatching { URI(full).rawPath }.getOrNull()?.trim().orEmpty()
        val clean = if (path.isEmpty()) "/" else "/" + path.trim('/')
        return clean.takeIf { it != "/" }
    }

    /** Buang embel-embel `"Season 2"`, `"S2"`, `"(2026)"`, `"- Series"`, `"Sub Indo"` agar judul dasar cocok lintas sumber. */
    fun stripSeason(raw: String): String = raw.trim()
        .replace(SUB_INDO_RE, "")
        .replace(SERIES_SUFFIX_RE, "")
        .replace(YEAR_PAREN_RE, "")
        .replace(SEASON_TAIL_RE, "")
        .replace(YEAR_PAREN_RE, "")
        .trim()
        .trimEnd(':', '-', '|')
        .trim()

    /** Daftar kueri pencarian berurutan untuk LK21 (judul dasar tanpa embel-embel season dulu, lalu judul asli). */
    fun searchQueries(title: String): List<String> {
        val clean = stripSeason(title)
        val raw = title.trim()
        val norm = MovieBoxMatch.norm(clean)
        return listOf(clean, raw, norm).map { it.trim() }.filter { it.isNotEmpty() }.distinct()
    }

    /**
     * Pilih kandidat terbaik dari hasil pencarian LK21/Nontondrama.
     * Untuk serial multi-season (`!movie`), jika pencocokan ketat dengan tahun gagal (mis. Signal S1 2016 di LK21 vs
     * S2 2026 di IDLIX), izinkan kecocokan judul dasar persis pada kandidat Series tanpa gagal karena selisih tahun.
     */
    fun pickCandidate(items: List<MbCandidate>, title: String, year: Int?, movie: Boolean, season: Int = 0): MbCandidate? {
        if (items.isEmpty()) return null
        val baseTitle = stripSeason(title).ifBlank { title }
        val normalized = items.map { it to stripSeason(it.title) }
        // 1. Pencocokan standar (menghormati saringan tahun ketat untuk film & serial normal)
        val strict = normalized
            .mapNotNull { (orig, stripped) ->
                val s = MovieBoxMatch.score(orig.copy(title = stripped), baseTitle, title, year, movie)
                if (s > 0) s to orig else null
            }.maxByOrNull { it.first }?.second
        if (strict != null) return strict

        // 2. Khusus Series: halaman serial multi-season di LK21 sering menyimpan tahun rilis Season 1 (mis. 2016 untuk S2 2026).
        if (!movie) {
            val wantNorm = MovieBoxMatch.norm(baseTitle)
            if (wantNorm.isNotEmpty()) {
                val exactBase = normalized.filter { (_, stripped) -> MovieBoxMatch.norm(stripped) == wantNorm }.map { it.first }
                if (exactBase.isNotEmpty()) {
                    val seriesPreferred = exactBase.filter { !it.movie }.ifEmpty { exactBase }
                    return seriesPreferred.minByOrNull { c ->
                        val yearDiff = if (year != null && c.year != null) kotlin.math.abs(year - c.year) else 50
                        val langPenalty = if (MovieBoxMatch.langTag(c.title) != null) 1000 else 0
                        yearDiff + langPenalty
                    }
                }
            }
        }
        return null
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
}
