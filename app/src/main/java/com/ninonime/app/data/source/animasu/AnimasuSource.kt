package com.ninonime.app.data.source.animasu

import android.content.Context
import android.util.Base64
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Broadcast
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DITUNDA
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.GENRE_LIST
import com.ninonime.app.data.JP_DAYS
import com.ninonime.app.data.Library
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.sortSchedule
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.canonicalSlug
import com.ninonime.app.data.source.extractScheduleAirWib
import com.ninonime.app.data.source.fixUrl
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.imgAttr
import com.ninonime.app.data.source.parseLooseDateIso
import com.ninonime.app.data.source.parseScheduleHeading
import com.ninonime.app.data.source.stableId
import com.ninonime.app.data.source.wibMapToDayOfWeek
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.io.File
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber Anime dari Animasu (tema WordPress "animestream").
 *
 * Khusus ANIME: Donghua sudah ditangani [com.ninonime.app.data.source.anichin.AnichinSource]. Animasu tidak punya penanda
 * Donghua di kartu daftar, jadi himpunan slug Donghua dibangun sekali dari arsip `/genre/donghua/` (29 halaman, ±289 judul),
 * disimpan di cache HP, lalu dipakai menyaring SEMUA daftar (Beranda, Cari, Genre, Jadwal, Tamat, Movie) dan diperbarui
 * tiap 12 jam. Halaman detail tetap dicek dari tautan genre `/genre/donghua/` sebagai konfirmasi.
 */
object AnimasuSource : VideoSource {
    override val sourceId = "animasu"
    override val name = "Animasu"
    override val category = ContentCategory.ANIME

    /** Alamat pusat; tinggal disambungkan ke Remote Config bila domain berganti. */
    const val BASE_URL = "https://animasu.love"

    private const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.ANIMASU
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val SCHEDULE_CACHE_MS = 5 * 60 * 1000L
    private const val DONGHUA_CACHE_MS = 12 * 60 * 60 * 1000L
    private const val DONGHUA_FILE = "animasu_donghua.txt"

    @Volatile private var baseUrl = BASE_URL
    @Volatile private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    /** Dipakai tahap Remote Config nanti; abaikan nilai yang tidak valid. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean else if (clean.isEmpty()) baseUrl = BASE_URL
    }

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private class CachedDetail(val at: Long, val detail: ContentDetail)

    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private val scheduleLock = Mutex()
    @Volatile private var scheduleCachedAt = 0L
    @Volatile private var scheduleCached: Map<Int, List<ScheduleItem>>? = null

    // ---------------------------------------------------------------- Himpunan Donghua

    private val donghuaLock = Mutex()
    @Volatile private var donghuaSet: Set<String> = emptySet()
    @Volatile private var donghuaAt = 0L
    @Volatile private var diskChecked = false

    private fun donghuaFile(): File? = appContext?.let { File(it.cacheDir, DONGHUA_FILE) }

    private suspend fun loadDonghuaDisk(): Pair<Long, Set<String>>? = withContext(Dispatchers.IO) {
        val f = donghuaFile() ?: return@withContext null
        if (!f.exists()) return@withContext null
        val lines = runCatching { f.readLines() }.getOrNull() ?: return@withContext null
        val at = lines.firstOrNull()?.trim()?.toLongOrNull() ?: return@withContext null
        val set = lines.drop(1).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        if (set.isEmpty()) null else at to set
    }

    private suspend fun saveDonghuaDisk(at: Long, set: Set<String>) = withContext(Dispatchers.IO) {
        val f = donghuaFile() ?: return@withContext
        runCatching { f.writeText((listOf(at.toString()) + set.sorted()).joinToString("\n")) }
    }

    /** Slug seri kanonis untuk perbandingan Donghua; sufiks "subtitle-indonesia"/"sub-indo" disamakan. */
    private fun donghuaKey(raw: String): String {
        var s = canonicalSlug(raw)
        if (s.startsWith("anime/", true)) s = s.substring(6)
        s = s.replace(Regex("""-(?:subtitle-indonesia|sub-indo)$""", RegexOption.IGNORE_CASE), "")
        return s.trim('-', '/')
    }

    private fun isDonghuaPath(path: String, set: Set<String>): Boolean =
        set.isNotEmpty() && donghuaKey(path) in set

    private suspend fun fetchDonghuaSet(): Set<String> = coroutineScope {
        val first = SourceHttp.doc("$baseUrl/genre/donghua/")
        val out = ConcurrentHashMap.newKeySet<String>()
        fun add(doc: Document) {
            doc.select("div.bs > div.bsx > a[href]").forEach { a ->
                val key = donghuaKey(a.attr("href"))
                if (key.isNotEmpty()) out.add(key)
            }
        }
        add(first)
        val lastPage = first.select(".pagination a.page-numbers")
            .mapNotNull { it.text().trim().toIntOrNull() }
            .maxOrNull() ?: 1
        if (lastPage > 1) {
            val gate = Semaphore(8)
            (2..lastPage).map { p ->
                async {
                    gate.withPermit {
                        runCatching { SourceHttp.doc("$baseUrl/genre/donghua/page/$p/") }
                            .getOrNull()?.let { add(it) }
                    }
                }
            }.awaitAll()
        }
        out.toSet()
    }

    private suspend fun ensureDonghua(): Set<String> {
        val now = System.currentTimeMillis()
        if (donghuaSet.isNotEmpty() && now - donghuaAt < DONGHUA_CACHE_MS) return donghuaSet
        return donghuaLock.withLock {
            val now2 = System.currentTimeMillis()
            if (donghuaSet.isNotEmpty() && now2 - donghuaAt < DONGHUA_CACHE_MS) return@withLock donghuaSet
            if (!diskChecked) {
                diskChecked = true
                loadDonghuaDisk()?.let { (at, set) ->
                    donghuaSet = set
                    donghuaAt = at
                }
            }
            if (donghuaSet.isNotEmpty() && System.currentTimeMillis() - donghuaAt < DONGHUA_CACHE_MS) {
                return@withLock donghuaSet
            }
            val fresh = runCatching { fetchDonghuaSet() }.getOrNull()
            if (!fresh.isNullOrEmpty()) {
                val at = System.currentTimeMillis()
                donghuaSet = fresh
                donghuaAt = at
                saveDonghuaDisk(at, fresh)
            }
            donghuaSet
        }
    }

    // ---------------------------------------------------------------- Utilitas

    private val SCORE_RE = Regex("""\d+(?:[.,]\d+)?""")
    private val DIGIT_RE = Regex("""(\d+)""")
    private val YEAR_RE = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val QUALITY_RE = Regex("""\b(2160p|1440p|1080p|720p|480p|360p|240p)\b""", RegexOption.IGNORE_CASE)
    private val IFRAME_SRC_RE = Regex("""<iframe[^>]+src=["']?([^"'>\s]+)""", RegexOption.IGNORE_CASE)
    private val HTTP_URL_RE = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val ANIMASU_URL_RE = Regex("""^https?://[^/]*animasu[^/]*(/.*)?$""", RegexOption.IGNORE_CASE)

    private val TITLE_PREFIX_RE = Regex("""^\s*Nonton\s+(?:Anime\s+)?""", RegexOption.IGNORE_CASE)
    private val TITLE_SUB_TAIL_RE = Regex("""\s*(?:Subtitle\s+Indonesia|Sub\s*Indo).*$""", RegexOption.IGNORE_CASE)
    private val TITLE_EP_TAIL_RE = Regex("""\s+Episode\s+\d+.*$""", RegexOption.IGNORE_CASE)
    private val TITLE_BADGE_TAIL_RE = Regex("""\s+(?:Serial|Lengkap|Batch)\s*$""", RegexOption.IGNORE_CASE)
    private val TITLE_SCORE_TAIL_RE = Regex("""\s+\d{1,2}[.,]\d+\s*$""")

    private fun onCurrentDomain(url: String): String {
        val full = fixUrl(baseUrl, url)
        val m = ANIMASU_URL_RE.find(full) ?: return full
        return baseUrl + (m.groupValues[1].ifBlank { "/" })
    }

    /** Path seri kanonis `/anime/<slug>/`, juga dari URL episode (`/nonton-.../`) atau slug telanjang. */
    private fun seriesPathOf(raw: String): String {
        val clean = raw.trim()
        if (clean.contains("/anime/", ignoreCase = true)) {
            val slug = clean.substringAfter("/anime/").substringBefore('/').trim('/')
            if (slug.isNotEmpty()) return "/anime/$slug/"
        }
        val path = canonicalPath(clean)
        return when {
            path.startsWith("/anime/") -> path
            path.startsWith("/nonton-") || path.contains("-episode-") -> path
            path == "/" -> "/"
            else -> "/anime/".trimEnd('/') + "/" + path.trim('/') + "/"
        }
    }

    private fun cleanTitle(raw: String): String = raw
        .replace(TITLE_PREFIX_RE, "")
        .replace(TITLE_SUB_TAIL_RE, "")
        .replace(TITLE_EP_TAIL_RE, "")
        .replace(TITLE_BADGE_TAIL_RE, "")
        .replace(TITLE_SCORE_TAIL_RE, "")
        .trim()

    private fun normalizeType(raw: String): String {
        val t = raw.trim().lowercase(Locale.ROOT)
        return when {
            t.contains("movie") -> "Movie"
            t.contains("serial tv") || t == "tv" || t.contains("drama jepang") -> "TV"
            t == "ova" || t.contains(" ova") -> "OVA"
            t == "ona" || t.contains(" ona") -> "ONA"
            t.contains("special") -> "Special"
            t.contains("music") -> "Music"
            t.contains("live action") -> "Live Action"
            t.contains("drama china") -> "Drama China"
            else -> ""
        }
    }

    private fun parseStatusPair(raw: String, defaultOngoing: Boolean = true): Pair<String, Boolean> {
        val s = raw.lowercase(Locale.ROOT)
        return when {
            s.contains("selesai") || s.contains("completed") || s.contains("tamat") || s.contains("finished") || s.contains("end") ->
                "Finished Airing" to false
            s.contains("segera") || s.contains("upcoming") || s.contains("not yet") || s.contains("akan tayang") ->
                "Not yet aired" to false
            s.contains("tayang") || s.contains("ongoing") || s.contains("airing") ->
                "Currently Airing" to true
            defaultOngoing -> "Currently Airing" to true
            else -> "" to false
        }
    }

    /** Nama genre katalog (Inggris) → slug arsip Animasu (Indonesia). */
    private val GENRE_SLUGS = mapOf(
        "action" to "aksi",
        "adventure" to "petualangan",
        "comedy" to "komedi",
        "fantasy" to "fantasi",
        "romance" to "romansa",
        "drama" to "drama",
        "mystery" to "misteri",
        "slice of life" to "slice-of-life",
        "sci-fi" to "sci-fi",
        "sports" to "olahraga",
        "supernatural" to "supranatural",
        "school" to "sekolahan",
        "horror" to "horror",
        "mecha" to "mecha",
        "martial arts" to "martial-arts",
    )

    private fun genreSlugOf(name: String): String {
        val n = name.trim().lowercase(Locale.ROOT)
        return GENRE_SLUGS[n] ?: genreToSlug(name)
    }

    private fun qualityRank(q: String): Int = when (q.lowercase(Locale.ROOT)) {
        "2160p" -> 2160
        "1440p" -> 1440
        "1080p" -> 1080
        "720p" -> 720
        "480p" -> 480
        "360p" -> 360
        "240p" -> 240
        else -> 0
    }

    private fun qualityOf(label: String): String = QUALITY_RE.findAll(label)
        .map { it.groupValues[1].lowercase(Locale.ROOT) }
        .maxByOrNull { qualityRank(it) }
        .orEmpty()

    // ---------------------------------------------------------------- Kartu

    private fun parseCard(
        el: Element,
        forcedStatus: String? = null,
        forcedType: String? = null,
        popRank: Int = -1,
    ): Anime? {
        val a = el.selectFirst("div.bsx > a[href]") ?: el.selectFirst("a[href]") ?: return null
        val href = a.attr("href").trim().ifEmpty { return null }
        if (!href.contains("/anime/", ignoreCase = true)) return null
        val seriesPath = seriesPathOf(href)
        if (!seriesPath.startsWith("/anime/")) return null
        val key = donghuaKey(seriesPath)
        if (key.isEmpty()) return null

        val titleRaw = a.attr("title").trim().ifEmpty {
            el.selectFirst("div.tt")?.text()?.trim().orEmpty()
        }
        val title = cleanTitle(titleRaw).ifEmpty { return null }

        val cover = imgAttr(a.selectFirst("div.limit img, img"), baseUrl)
            .ifEmpty { imgAttr(el.selectFirst("img"), baseUrl) }

        val typeEl = el.selectFirst(".typez")
        val typeText = typeEl?.text()?.trim().orEmpty()
        val typeFromClass = typeEl?.classNames()?.firstOrNull { it.equals("Movie", true) || it.equals("TV", true) }
        val type = normalizeType(forcedType ?: if (typeText.contains('★') || typeText.contains('⭐')) typeFromClass.orEmpty() else typeText)
        val scoreFromBadge = if (typeText.contains('★') || typeText.contains('⭐')) {
            SCORE_RE.find(typeText)?.value?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }
        } else {
            null
        }

        val epText = el.selectFirst(".bt .epx")?.text()?.trim().orEmpty()
        val epMatch = Regex("""(?:episode\s*(\d+)|^(\d+)\s*episode)""", RegexOption.IGNORE_CASE).find(epText)
        val epNum = (epMatch?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: epMatch?.groupValues?.getOrNull(2))
            ?.toIntOrNull()

        val (status, airing) = when {
            forcedStatus != null -> parseStatusPair(forcedStatus, defaultOngoing = true)
            else -> {
                val sb = el.selectFirst(".bt .sb, .status")?.text()?.trim().orEmpty()
                when {
                    sb.isNotEmpty() -> parseStatusPair(sb, defaultOngoing = true)
                    type == "Movie" -> {
                        val iso = parseLooseDateIso(epText)
                        if (iso.isNotEmpty() && iso > LocalDate.now(ZoneOffset.ofHours(7)).toString()) "Not yet aired" to false
                        else if (iso.isNotEmpty()) "Finished Airing" to false
                        else "Currently Airing" to true
                    }
                    else -> "Currently Airing" to true
                }
            }
        }

        return Anime(
            id = stableId(ID_OFFSET, seriesPath),
            title = title,
            cover = cover,
            score = scoreFromBadge,
            eps = epNum,
            status = status,
            airing = airing,
            type = type,
            members = if (popRank >= 0) (100_000L - popRank * 500L).coerceAtLeast(1L) else 0L,
            category = ContentCategory.ANIME,
            sourceId = sourceId,
            sourceKey = seriesPath,
        )
    }

    private fun parseCards(
        doc: Document,
        donghua: Set<String>,
        selector: String = "div.bs",
        forcedStatus: String? = null,
        forcedType: String? = null,
        ranked: Boolean = false,
        rankOffset: Int = 0,
    ): List<Anime> {
        val els = doc.select(selector).ifEmpty { doc.select("div.bs") }
        return els.mapIndexedNotNull { idx, el ->
            parseCard(el, forcedStatus, forcedType, if (ranked) rankOffset + idx else -1)
        }
            .filter { !isDonghuaPath(it.sourceKey, donghua) }
            .distinctBy { it.id }
    }

    private fun hasNextPage(doc: Document): Boolean =
        doc.selectFirst(".hpage a.r, .pagination a.next, a.next.page-numbers, .nav-links a.next") != null

    private fun pageSuffix(page: Int): String = if (page <= 1) "" else "?halaman=$page"

    // ---------------------------------------------------------------- Katalog

    override suspend fun getHot(): List<Anime> {
        val donghua = ensureDonghua()
        val out = LinkedHashMap<Int, Anime>()
        var page = 1
        while (page <= 2 && out.size < 10) {
            val url = if (page <= 1) "$baseUrl/populer/" else "$baseUrl/populer/?halaman=$page"
            val doc = runCatching { SourceHttp.doc(url) }.getOrNull() ?: break
            parseCards(doc, donghua, ranked = true, rankOffset = out.size)
                .forEach { out.putIfAbsent(it.id, it) }
            if (out.size >= 10 || !hasNextPage(doc)) break
            page++
        }
        return out.values.take(10).toList()
    }

    private suspend fun archivePage(
        path: String,
        page: Int,
        forcedStatus: String? = null,
        forcedType: String? = null,
        ranked: Boolean = false,
    ): AnimePage {
        val donghua = ensureDonghua()
        val p = page.coerceAtLeast(1)
        val url = "$baseUrl$path${pageSuffix(p)}"
        val doc = runCatching { SourceHttp.doc(url) }.getOrNull() ?: return AnimePage(emptyList(), false)
        val items = parseCards(doc, donghua, forcedStatus = forcedStatus, forcedType = forcedType, ranked = ranked)
        return AnimePage(items, hasNextPage(doc))
    }

    override suspend fun latestPage(page: Int): AnimePage =
        archivePage("/anime-sedang-tayang-terbaru/", page, forcedStatus = "Ongoing")

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    override suspend fun getCompleted(page: Int): List<Anime> =
        archivePage("/selesai-tayang/", page, forcedStatus = "Finished Airing").items

    override suspend fun getMovies(page: Int): List<Anime> =
        archivePage("/anime-movie/", page, forcedType = "Movie").items

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    private suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreSlugOf(genre)
        if (slug.isEmpty() || slug == "donghua") return AnimePage(emptyList(), false)
        val donghua = ensureDonghua()
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$baseUrl/genre/$slug/" else "$baseUrl/genre/$slug/page/$p/"
        val doc = runCatching { SourceHttp.doc(url) }.getOrNull() ?: return AnimePage(emptyList(), false)
        val items = parseCards(doc, donghua)
        return AnimePage(items, hasNextPage(doc))
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage {
        if (b.kind == "genre" && b.sort == "new" && b.status.isEmpty() && b.minScore == 0 && b.year == 0) {
            val name = GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty()
            return genrePage(name, page)
        }
        val donghua = ensureDonghua()
        val p = page.coerceAtLeast(1)
        val order = when (b.sort) {
            "pop", "score" -> "populer"
            "new" -> "baru"
            "az" -> "judul"
            else -> "update"
        }
        val forcedStatus = when {
            b.kind == "end" || b.status == "done" -> "Finished Airing"
            b.status == "on" || b.kind == "season" -> "Ongoing"
            else -> null
        }
        val forcedType = if (b.kind == "movie") "Movie" else null

        val url = when (b.kind) {
            "end" -> "$baseUrl/selesai-tayang/${pageSuffix(p)}"
            "movie" -> "$baseUrl/anime-movie/${pageSuffix(p)}"
            "genre" -> {
                val slug = genreSlugOf(GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty())
                if (slug.isEmpty() || slug == "donghua") return AnimePage(emptyList(), false)
                if (p <= 1) "$baseUrl/genre/$slug/" else "$baseUrl/genre/$slug/page/$p/"
            }
            else -> {
                val q = ArrayList<String>(4)
                q += "urutan=$order"
                when {
                    b.status == "on" -> q += "status=ongoing"
                    b.status == "done" -> q += "status=completed"
                    b.kind == "season" -> q += "status=ongoing"
                }
                if (b.kind == "movie") q += "tipe=Movie"
                q += "halaman=$p"
                "$baseUrl/pencarian/?${q.joinToString("&")}"
            }
        }

        val doc = runCatching { SourceHttp.doc(url) }.getOrNull() ?: return AnimePage(emptyList(), false)
        var items = parseCards(doc, donghua, forcedStatus = forcedStatus, forcedType = forcedType, ranked = b.sort == "pop")

        if (b.kind == "genre") {
            items = when (b.status) {
                "on" -> items.filter { it.airing }
                "done" -> items.filter { !it.airing && it.status.contains("finished", true) }
                else -> items
            }
        }

        items = items.filter { a ->
            (b.minScore == 0 || (a.score ?: 0.0) >= b.minScore) &&
                (b.year == 0 || a.year == null || a.year == b.year)
        }.let { list ->
            when (b.sort) {
                "score" -> list.sortedByDescending { it.score ?: 0.0 }
                "az" -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                else -> list
            }
        }
        return AnimePage(items, hasNextPage(doc))
    }

    // ---------------------------------------------------------------- Pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val donghua = ensureDonghua()
        val q = query.trim()
        val p = page.coerceAtLeast(1)

        val doc: Document = if (q.isEmpty()) {
            val tipe = if (type.isNotEmpty()) "&tipe=${URLEncoder.encode(type, "UTF-8")}" else ""
            SourceHttp.doc("$baseUrl/pencarian/?urutan=populer$tipe&halaman=$p")
        } else {
            val enc = URLEncoder.encode(q, "UTF-8")
            val url = if (p <= 1) "$baseUrl/?s=$enc" else "$baseUrl/page/$p/?s=$enc"
            runCatching { SourceHttp.doc(url) }.getOrElse { err ->
                if (err is ApiError && err.status == 404) return AnimePage(emptyList(), false)
                throw err
            }
        }

        var items = parseCards(doc, donghua)
        if (type.isNotEmpty()) {
            items = items.filter { it.type.equals(type, ignoreCase = true) }
        }
        return AnimePage(items, hasNextPage(doc))
    }

    // ---------------------------------------------------------------- Jadwal

    private suspend fun fetchFullSchedule(force: Boolean): Map<Int, List<ScheduleItem>> {
        if (!force) {
            scheduleCached?.takeIf { System.currentTimeMillis() - scheduleCachedAt < SCHEDULE_CACHE_MS }?.let { return it }
        }
        return scheduleLock.withLock {
            if (!force) {
                scheduleCached?.takeIf { System.currentTimeMillis() - scheduleCachedAt < SCHEDULE_CACHE_MS }?.let { return@withLock it }
            }
            val donghua = ensureDonghua()
            val doc = SourceHttp.doc("$baseUrl/jadwal/")
            val grouped = HashMap<Int, MutableList<ScheduleItem>>()
            for (d in 0..DITUNDA) grouped[d] = ArrayList()

            for (box in doc.select("div.bixbox")) {
                val headText = box.selectFirst(".releases h3, .releases h2, h3, h2")?.text().orEmpty()
                val day = parseScheduleHeading(headText) ?: continue
                for (card in box.select("div.bs")) {
                    val baseAnime = parseCard(card, forcedStatus = "Ongoing") ?: continue
                    if (isDonghuaPath(baseAnime.sourceKey, donghua)) continue
                    val anime = if (day in 0..6) {
                        baseAnime.copy(bc = Broadcast(JP_DAYS[day], ""))
                    } else {
                        baseAnime.copy(bc = null)
                    }
                    val air = extractScheduleAirWib(card, day)
                    val epText = card.selectFirst(".bt .sb, .bt .ep, .ep-num")?.text()?.trim().orEmpty()
                    val nextEp = DIGIT_RE.find(epText)?.groupValues?.getOrNull(1)?.toIntOrNull()
                        ?.takeIf { it in 1..4999 }
                    grouped.getOrPut(day) { ArrayList() }.add(
                        ScheduleItem(
                            anime = anime,
                            airTimeWib = air?.first,
                            airTimestampUtc = air?.second,
                            nextEpisode = nextEp,
                        ),
                    )
                }
            }

            val result = LinkedHashMap<Int, List<ScheduleItem>>()
            for (d in 0..DITUNDA) {
                result[d] = sortSchedule(grouped[d].orEmpty().distinctBy { it.anime.id })
            }
            scheduleCached = result
            scheduleCachedAt = System.currentTimeMillis()
            result
        }
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> =
        wibMapToDayOfWeek(fetchFullSchedule(force = false))

    override suspend fun scheduleWeek(
        force: Boolean,
        order: List<Int>,
        onDay: (Int, List<ScheduleItem>) -> Unit,
    ): Map<Int, List<ScheduleItem>> {
        val all = fetchFullSchedule(force)
        val out = LinkedHashMap<Int, List<ScheduleItem>>()
        for (d in order) {
            val l = all[d].orEmpty()
            out[d] = l
            onDay(d, l)
        }
        val delayed = all[DITUNDA].orEmpty()
        out[DITUNDA] = delayed
        onDay(DITUNDA, delayed)
        return out
    }

    // ---------------------------------------------------------------- Detail & Episode

    private fun infoValueRaw(doc: Document, vararg labels: String): String {
        for (span in doc.select(".infox .spe span, .spe span")) {
            val b = span.selectFirst("b") ?: continue
            val label = b.text().trim().trimEnd(':', '：').trim()
            if (labels.none { label.equals(it, ignoreCase = true) }) continue
            val clone = span.clone()
            clone.selectFirst("b")?.remove()
            val txt = clone.text().trim().trimStart(':', '：').trim()
            if (txt.isNotEmpty()) return txt
        }
        return ""
    }

    private suspend fun resolveLegacyNumericKey(rawKey: String): String {
        val id = rawKey.trim().toIntOrNull() ?: throw ApiError("Anime tidak ditemukan di Animasu.")
        WatchHistory.ensure()
        val knownTitle = AnimeCache.get(id)?.title
            ?: Library.items?.firstOrNull { it.id == id }?.title
            ?: WatchHistory.entries.firstOrNull { it.animeId == id }?.title
        if (!knownTitle.isNullOrBlank()) {
            val hit = runCatching { search(knownTitle, 1).firstOrNull() }.getOrNull()
            if (hit != null && hit.sourceKey.isNotEmpty()) return hit.sourceKey
        }
        throw ApiError("Anime lama ini perlu dicari ulang di Animasu.")
    }

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        val effectiveKey = if (sourceKey.trim().all { it.isDigit() } && sourceKey.isNotBlank()) {
            resolveLegacyNumericKey(sourceKey)
        } else {
            sourceKey
        }
        val reqPath = seriesPathOf(onCurrentDomain(effectiveKey))
        val now = System.currentTimeMillis()
        detailCache[reqPath]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }

        var doc = SourceHttp.doc(if (reqPath.startsWith("/anime/")) "$baseUrl$reqPath" else onCurrentDomain(reqPath))
        var seriesPath = reqPath

        // Dari halaman episode: ikuti tautan "Informasi Anime" ke halaman seri.
        if (!seriesPath.startsWith("/anime/")) {
            val seriesLink = doc.selectFirst("a[href*=/anime/]")?.attr("href").orEmpty()
            val resolved = seriesLink.takeIf { it.isNotBlank() }?.let { seriesPathOf(onCurrentDomain(it)) }.orEmpty()
            if (resolved.startsWith("/anime/") && resolved != "/anime/") {
                seriesPath = resolved
                runCatching { SourceHttp.doc("$baseUrl$seriesPath") }.getOrNull()?.let { doc = it }
            }
        }

        val donghua = ensureDonghua()
        if (isDonghuaPath(seriesPath, donghua) && doc.selectFirst(".infox .spe a[href*=/genre/donghua/]") != null) {
            // Judul Donghua yang tersasar ke tab Anime tetap dibuang dari daftar; halaman tetap bisa dibuka langsung.
        }

        val rawTitle = doc.selectFirst(".infox h1, h1.entry-title, h1")?.text()?.trim()
            ?: throw ApiError("Judul anime tidak ditemukan.")
        val title = cleanTitle(rawTitle).ifEmpty { rawTitle }

        val alt = doc.selectFirst(".infox span.alter, .alter")?.text()?.trim().orEmpty()

        val cover = imgAttr(doc.selectFirst(".bigcontent .thumb img, .animefull .ime img, div.ime img"), baseUrl)
            .ifEmpty { doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()?.let { fixUrl(baseUrl, it) }.orEmpty() }

        val synParagraphs = doc.select(".sinopsis .desc p, .sinopsis p, .desc p")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val synopsis = if (synParagraphs.isNotEmpty()) {
            synParagraphs.joinToString("\n\n")
        } else {
            doc.selectFirst(".sinopsis .desc, .sinopsis")?.text()?.trim().orEmpty()
        }

        val genres = doc.select(".infox .spe a[href*=/genre/]")
            .map { it.text().trim() }
            .filter { it.isNotBlank() && !it.equals("Donghua", ignoreCase = true) }
            .distinct()

        val statusRaw = infoValueRaw(doc, "Status")
        val (status, airing) = parseStatusPair(statusRaw, defaultOngoing = false)
        val type = normalizeType(infoValueRaw(doc, "Jenis", "Tipe", "Type")).ifEmpty { "TV" }
        val duration = infoValueRaw(doc, "Durasi", "Duration")
        val studios = doc.select(".infox .spe a[href*=/studio/]")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { infoValueRaw(doc, "Studio").split(',').map { it.trim() }.filter { it.isNotEmpty() } }

        val releasedRaw = infoValueRaw(doc, "Rilis", "Tanggal rilis", "Released")
        val seasonRaw = infoValueRaw(doc, "Musim", "Season")
        val year = YEAR_RE.find("$seasonRaw $releasedRaw")?.groupValues?.getOrNull(1)?.toIntOrNull()
        val season = when {
            seasonRaw.contains("winter", true) -> "winter"
            seasonRaw.contains("spring", true) -> "spring"
            seasonRaw.contains("summer", true) -> "summer"
            seasonRaw.contains("fall", true) || seasonRaw.contains("autumn", true) -> "fall"
            else -> ""
        }
        val fromIso = parseLooseDateIso(releasedRaw)

        val scoreRaw = (doc.selectFirst("meta[itemprop=ratingValue]")?.attr("content")
            ?: doc.selectFirst(".rt .rating strong, .rating strong")?.text()).orEmpty().replace(',', '.')
        val score = Regex("""\d+(?:\.\d+)?""").find(scoreRaw)?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

        class RawEp(val key: String, val num: Int?, val title: String)

        val rawEps = doc.select(".bixbox.bxcl ul li").mapNotNull { li ->
            val a = li.selectFirst(".lchx a[href]") ?: li.selectFirst("a[href*=/nonton-]") ?: return@mapNotNull null
            val href = fixUrl(baseUrl, a.attr("href"))
            if (!href.contains("/nonton-", ignoreCase = true)) return@mapNotNull null
            val text = a.text().trim()
            val num = Regex("""episode-(\d+)""", RegexOption.IGNORE_CASE).find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("""(?:Episode|Eps?)\s*(\d+)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.getOrNull(1)?.toIntOrNull()
            RawEp(canonicalPath(href), num, cleanTitle(text))
        }.distinctBy { it.key }

        val ordered = if (rawEps.any { it.num != null }) {
            rawEps.sortedWith(compareBy(nullsLast()) { it.num })
        } else {
            rawEps.asReversed()
        }

        val cleanOneBased = ordered.isNotEmpty() &&
            ordered.all { it.num != null && it.num >= 1 } &&
            ordered.map { it.num!! }.distinct().size == ordered.size &&
            ordered.first().num == 1 &&
            ordered.last().num == ordered.size

        val episodes: List<EpInfo> = ordered.mapIndexed { idx, r ->
            val n = if (cleanOneBased) r.num!! else idx + 1
            val displayTitle = when {
                !cleanOneBased && r.num != null && r.num != n ->
                    if (r.title.isNotEmpty() && !r.title.contains("${r.num}")) "Ep. ${r.num} · ${r.title}" else "Ep. ${r.num}"
                r.title.isNotEmpty() -> r.title
                else -> "Episode $n"
            }
            EpInfo(n = n, title = displayTitle, aired = "", filler = false, key = r.key)
        }

        val animeId = stableId(ID_OFFSET, seriesPath)
        val effectiveStatus = status.ifEmpty {
            if (episodes.isNotEmpty() && type == "Movie") "Finished Airing" else "Currently Airing"
        }
        val effectiveAiring = if (status.isEmpty()) effectiveStatus == "Currently Airing" else airing
        val effectiveEps = episodes.size.takeIf { it > 0 }

        val anime = Anime(
            id = animeId,
            title = title,
            alt = alt,
            cover = cover,
            score = score,
            eps = effectiveEps,
            status = effectiveStatus,
            airing = effectiveAiring,
            type = type,
            year = year,
            season = season,
            duration = duration,
            studios = studios,
            genres = genres,
            synopsis = synopsis,
            from = fromIso,
            category = ContentCategory.ANIME,
            sourceId = sourceId,
            sourceKey = seriesPath,
        )

        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, episodes))
        detailCache[seriesPath] = cached
        if (reqPath != seriesPath) detailCache[reqPath] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadParsedDetail(sourceKey).detail

    override suspend fun getInfo(sourceKey: String): Anime = loadParsedDetail(sourceKey).detail.anime

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadParsedDetail(sourceKey).detail.episodes

    override suspend fun related(sourceKey: String): List<Anime> = emptyList()

    // ---------------------------------------------------------------- Stream

    private suspend fun resolveEpisodeUrl(episodeKey: String): String {
        if (episodeKey.contains('|')) {
            val parts = episodeKey.split('|')
            val seriesKey = parts.getOrNull(1).orEmpty()
            val epNum = parts.getOrNull(2)?.toIntOrNull() ?: 1
            val eps = getEpisodes(seriesKey)
            val matched = eps.firstOrNull { it.n == epNum } ?: eps.getOrNull(epNum - 1)
                ?: throw ApiError("Episode $epNum belum tersedia di Animasu.")
            return onCurrentDomain(matched.key)
        }
        val key = episodeKey.trim()
        if (key.all { it.isDigit() } && key.isNotEmpty()) {
            return onCurrentDomain(resolveLegacyNumericKey(key))
        }
        val path = seriesPathOf(onCurrentDomain(key))
        return if (path.startsWith("/anime/")) "$baseUrl$path" else onCurrentDomain(path)
    }

    private fun unescapeHtml(raw: String): String = raw
        .replace("&amp;", "&")
        .replace("&#038;", "&")
        .replace("&#39;", "'")
        .replace("&quot;", "\"")
        .replace("&#039;", "'")

    private fun fullEmbedUrl(raw: String): String {
        val u = unescapeHtml(raw.trim())
        return when {
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://", true) || u.startsWith("https://", true) -> u
            else -> fixUrl(baseUrl, u)
        }
    }

    private fun decodeMirrorOption(encoded: String): String? {
        if (encoded.startsWith("http://", true) || encoded.startsWith("https://", true) || encoded.startsWith("//")) {
            return fullEmbedUrl(encoded)
        }
        val decoded = runCatching {
            String(Base64.decode(encoded, Base64.DEFAULT), Charsets.UTF_8).trim()
        }.getOrNull() ?: runCatching {
            String(java.util.Base64.getMimeDecoder().decode(encoded), Charsets.UTF_8).trim()
        }.getOrNull() ?: return null

        val src = IFRAME_SRC_RE.find(decoded)?.groupValues?.getOrNull(1)?.trim()
            ?: HTTP_URL_RE.find(decoded)?.value
        return src?.takeIf { it.isNotBlank() }?.let(::fullEmbedUrl)
    }

    /** Urutan server bawaan: host yang stabil di depan, VidHide (sering 404) paling belakang. */
    private fun serverRank(name: String): Int {
        val n = name.lowercase(Locale.ROOT)
        return when {
            n.contains("vidhide") -> 99
            n.contains("ok.ru") || n.contains("okru") -> 0
            n.contains("blogger") -> 1
            n.contains("abyss") -> 2
            n.contains("desustream") || n.contains("desu") -> 3
            n.contains("mega") -> 4
            n.contains("dailymotion") -> 5
            else -> 10
        }
    }

    private fun serverLabelFor(url: String): String {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
            .removePrefix("www.")
        return when {
            host.contains("blogger", true) -> "Blogger"
            host.contains("mega.nz", true) -> "Mega"
            host.contains("vidhide", true) -> "VidHide"
            host.contains("ok.ru", true) -> "Ok.ru"
            host.contains("dailymotion", true) -> "Dailymotion"
            host.contains("yourupload", true) -> "YourUpload"
            host.contains("desustream", true) -> "DesuStream"
            host.contains("abyssplayer", true) -> "AbyssPlayer"
            host.isBlank() -> "Mirror"
            else -> host.substringBefore('.').replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    /** Ok.ru (`data-options` JSON -> multi resolusi). */
    private suspend fun extractOkru(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$baseUrl/"))
        val opts = Regex("""data-options=["']([^"']+)["']""").find(html)?.groupValues?.getOrNull(1)
            ?.replace("&quot;", "\"")
            ?: return emptyList()
        val root = json.parseToJsonElement(opts) as? JsonObject ?: return emptyList()
        val flashvars = root["flashvars"] as? JsonObject ?: return emptyList()
        val metaRaw = flashvars["metadata"] ?: return emptyList()
        val metadata = (metaRaw as? JsonObject)
            ?: (metaRaw as? JsonPrimitive)?.contentOrNull?.let { json.parseToJsonElement(it) as? JsonObject }
            ?: return emptyList()

        val out = ArrayList<VideoStream>()
        (metadata["videos"] as? JsonArray)?.forEach { item ->
            val obj = item as? JsonObject ?: return@forEach
            val nameRaw = (obj["name"] as? JsonPrimitive)?.contentOrNull.orEmpty()
            val videoUrl = (obj["url"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (!videoUrl.startsWith("http", ignoreCase = true)) return@forEach
            val (qLabel, qRank) = when (nameRaw.lowercase(Locale.ROOT)) {
                "ultra" -> "2160p" to 2160
                "quad" -> "1440p" to 1440
                "full" -> "1080p" to 1080
                "hd" -> "720p" to 720
                "sd" -> "480p" to 480
                "low" -> "360p" to 360
                "lowest", "mobile" -> "240p" to 240
                else -> nameRaw.ifEmpty { "Otomatis" } to 400
            }
            out += VideoStream(
                serverName = "Ok.ru",
                quality = qLabel,
                url = videoUrl,
                headers = mapOf("Referer" to "https://ok.ru/", "Origin" to "https://ok.ru", "X-Rank" to qRank.toString()),
                isEmbed = false,
            )
        }
        if (out.isNotEmpty()) {
            return out.sortedByDescending { it.headers["X-Rank"]?.toIntOrNull() ?: 0 }
                .map { it.copy(headers = it.headers - "X-Rank") }
        }
        emptyList<VideoStream>()
    }.getOrDefault(emptyList())

    /** Dailymotion (`player.html?video=<id>` atau `/embed/video/<id>` -> metadata m3u8). */
    private suspend fun extractDailymotion(url: String): List<VideoStream> = runCatching {
        val id = Regex("""(?:video/|[?&]video=)([A-Za-z0-9]+)""").find(url)?.groupValues?.getOrNull(1)
            ?: return emptyList()
        val meta = SourceHttp.get("https://www.dailymotion.com/player/metadata/video/$id", mapOf("Referer" to url))
        val m3u8 = Regex(""""url"\s*:\s*"(https:[^"]+\.m3u8[^"]*)"""").find(meta)?.groupValues?.getOrNull(1)
            ?.replace("\\/", "/")
            ?: return emptyList()
        listOf(
            VideoStream(
                serverName = "Dailymotion",
                quality = "Otomatis",
                url = m3u8,
                headers = mapOf("Referer" to "https://www.dailymotion.com/", "Origin" to "https://www.dailymotion.com"),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    /** YourUpload (`/embed/<id>`): alamat berkas video langsung di halaman embed; butuh Referer yourupload.com. Gagal → kosong (jatuh ke WEB). */
    private suspend fun extractYourUpload(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "https://www.yourupload.com/"))
        val file = Regex("""(?:file|src)\s*[:=]\s*["'](https?://[^"']+?\.(?:mp4|m3u8)[^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&") ?: return emptyList()
        listOf(VideoStream("YourUpload", "Direct", file, mapOf("Referer" to "https://www.yourupload.com/"), isEmbed = false))
    }.getOrDefault(emptyList())

    /** Blogger (`video.g?token=`): `play_url` di VIDEO_CONFIG halaman embed. */
    private suspend fun extractBlogger(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$baseUrl/"))
        val urls = Regex(""""play_url"\s*:\s*"([^"]+)"""").findAll(html).map {
            it.groupValues[1].replace("\\u0026", "&").replace("\\u003d", "=").replace("\\/", "/")
        }.filter { it.startsWith("http") }.toList()
        urls.distinct().mapIndexed { i, u -> VideoStream("Blogger", if (urls.size > 1) "Opsi ${i + 1}" else "Direct", u, mapOf("Referer" to "https://www.blogger.com/"), isEmbed = false) }
    }.getOrDefault(emptyList())

    /** PixelDrain (`/u/<id>`): berkas langsung lewat API publik, tanpa memuat halaman. */
    private fun extractPixelDrain(url: String): List<VideoStream> {
        val id = Regex("""pixeldrain\.com/(?:u|api/file)/([A-Za-z0-9_-]+)""").find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        return listOf(VideoStream("PixelDrain", "Direct", "https://pixeldrain.com/api/file/$id", mapOf("Referer" to "https://pixeldrain.com/", "Origin" to "https://pixeldrain.com"), isEmbed = false))
    }

    private suspend fun extractOrEmbed(url: String, label: String): List<VideoStream> {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
        // ekstraksi ringan saja (batas 6 detik per mirror); host berproteksi Cloudflare/JS berat tetap lewat WEB + auto-sniff
        val direct = kotlinx.coroutines.withTimeoutOrNull(6_000) {
            when {
                host.contains("ok.ru", true) -> extractOkru(url)
                host.contains("dailymotion", true) -> extractDailymotion(url)
                host.contains("yourupload", true) -> extractYourUpload(url)
                host.contains("blogger", true) -> extractBlogger(url)
                host.contains("pixeldrain", true) -> extractPixelDrain(url)
                else -> emptyList()
            }
        }.orEmpty()
        val web = VideoStream(
            serverName = serverLabelFor(url),
            quality = qualityOf(label).ifEmpty { "Web" },
            url = url,
            headers = mapOf("Referer" to "$baseUrl/"),
            isEmbed = true,
        )
        // Direct dipasangkan dengan WEB asalnya: WEB disembunyikan saat Direct menyala, tetap jadi cadangan bila Direct gagal/kedaluwarsa
        return if (direct.isNotEmpty()) direct.map { it.copy(pairUrl = url) } + web else listOf(web)
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val pageUrl = resolveEpisodeUrl(episodeKey)
        val doc = SourceHttp.doc(pageUrl, mapOf("Referer" to "$baseUrl/"))

        val embeds = LinkedHashMap<String, String>() // URL -> label opsi
        doc.select("#pembed iframe, .player-embed iframe").forEach { iframe ->
            val src = iframe.attr("src").trim()
                .takeIf { it.isNotEmpty() && !it.startsWith("about:", true) }
                ?: iframe.attr("data-src").trim()
            if (src.isNotEmpty() && !src.startsWith("about:", true)) {
                embeds.putIfAbsent(fullEmbedUrl(src), "player")
            }
        }

        doc.select("select.mirror option").forEach { option ->
            val encoded = option.attr("value").trim()
            if (encoded.length < 10) return@forEach
            val label = option.text().trim()
            val url = decodeMirrorOption(encoded) ?: return@forEach
            val existing = embeds[url]
            if (existing == null || (existing == "player" && label.isNotEmpty())) {
                embeds[url] = label.ifEmpty { "Mirror" }
            }
        }

        if (embeds.isEmpty()) {
            return listOf(
                VideoStream(
                    serverName = "Animasu Web",
                    quality = "Web",
                    url = pageUrl,
                    headers = mapOf("Referer" to "$baseUrl/"),
                    isEmbed = true,
                ),
            )
        }

        val results = coroutineScope {
            embeds.entries.map { (url, label) ->
                async { extractOrEmbed(url, label) }
            }.awaitAll().flatten()
        }

        val seen = HashMap<String, Int>()
        return results
            .distinctBy { it.url }
            .sortedWith(compareBy({ it.isEmbed }, { serverRank(it.serverName) }, { -qualityRank(it.quality) }))
            .map { s ->
                val key = "${s.serverName}|${s.quality}"
                val count = (seen[key] ?: 0) + 1
                seen[key] = count
                if (count == 1) s else s.copy(serverName = "${s.serverName} #$count")
            }
    }
}
