package com.ninonime.app.data.source.anichin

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
import com.ninonime.app.data.source.originOf
import com.ninonime.app.data.source.parseLooseDateIso
import com.ninonime.app.data.source.parseScheduleHeading
import com.ninonime.app.data.source.stableId
import com.ninonime.app.data.source.unpackJs
import com.ninonime.app.data.source.wibMapToDayOfWeek
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.Jsoup
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

object AnichinSource : VideoSource {
    override val sourceId = "anichin"
    override val name = "Anichin"
    override val category = ContentCategory.DONGHUA
    override val aliases = setOf("demo-donghua")

    private const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.ANICHIN
    private const val DEFAULT_MAIN_URL = "https://anichin.moe"
    private const val BACKUP_HOST = "anichin.care"
    private const val BACKUP_URL = "https://$BACKUP_HOST/"
    private const val MAIN_URL_CHECK_MS = 30 * 60 * 1000L
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val SCHEDULE_CACHE_MS = 5 * 60 * 1000L

    @Volatile private var mainUrl = DEFAULT_MAIN_URL
    @Volatile private var pinnedByConfig = false

    /** Remote Config (data/config): domain dari server; kosong = kembali ke bawaan + deteksi alihan otomatis. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) { if (clean != mainUrl) archivePrefix = null; mainUrl = clean; pinnedByConfig = true }
        else if (clean.isEmpty() && pinnedByConfig) { pinnedByConfig = false; mainUrl = DEFAULT_MAIN_URL; archivePrefix = null; mainUrlCheckedAt = 0L }
    }
    @Volatile private var mainUrlCheckedAt = 0L
    private val mainUrlLock = Mutex()

    /** Path daftar katalog AnimeStream di Anichin (`/seri/` atau `/anime/`), dideteksi otomatis lalu diingat. */
    @Volatile private var archivePrefix: String? = null

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private class CachedDetail(
        val at: Long,
        val detail: ContentDetail,
        val thumbs: Map<Int, String>,
        val related: List<Anime>,
    )
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private val scheduleLock = Mutex()
    @Volatile private var scheduleCachedAt = 0L
    @Volatile private var scheduleCached: Map<Int, List<ScheduleItem>>? = null

    private val DOMAIN_RE = Regex("""^(https?://[^/]+)""", RegexOption.IGNORE_CASE)
    private val ANICHIN_URL_RE = Regex("""^https?://[^/]*anichin[^/]*(/.*)?$""", RegexOption.IGNORE_CASE)
    private val META_REFRESH_URL_RE = Regex("""url\s*=\s*['"]?([^'">\s]+)""", RegexOption.IGNORE_CASE)
    private val SERIES_PREFIX_RE = Regex("""^(?:seri|anime|donghua)/""", RegexOption.IGNORE_CASE)
    private val EP_SLUG_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)
    private val SUB_INDO_TAIL_RE = Regex("""-(?:subtitle-indonesia|sub-indo).*$""", RegexOption.IGNORE_CASE)
    private val TITLE_CLEAN_RE = Regex("""\s*(?:Subtitle\s+Indonesia|Sub\s*Indo).*$""", RegexOption.IGNORE_CASE)
    private val TITLE_EP_TAIL_RE = Regex("""\s+Episode\s+\d+.*$""", RegexOption.IGNORE_CASE)
    private val YEAR_RE = Regex("""\b(20\d{2}|19\d{2})\b""")
    private val DIGIT_RE = Regex("""(\d+)""")
    private val IFRAME_SRC_RE = Regex("""<iframe[^>]+src=["']?([^"'>\s]+)""", RegexOption.IGNORE_CASE)
    private val HTTP_URL_RE = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val M3U8_URL_RE = Regex("""https?://[^\s"'<>\\]+\.m3u8[^\s"'<>\\]*""", RegexOption.IGNORE_CASE)

    private suspend fun ensureMainUrl() {
        if (pinnedByConfig) return
        if (System.currentTimeMillis() - mainUrlCheckedAt < MAIN_URL_CHECK_MS) return
        mainUrlLock.withLock {
            if (System.currentTimeMillis() - mainUrlCheckedAt < MAIN_URL_CHECK_MS) return
            mainUrlCheckedAt = System.currentTimeMillis()
            val doc = runCatching { SourceHttp.doc(BACKUP_URL) }.getOrNull()
            val refresh = doc?.selectFirst("meta[http-equiv=refresh]")?.attr("content")
                ?.let { META_REFRESH_URL_RE.find(it)?.groupValues?.get(1) }
            val button = doc?.select("a[href]")
                ?.firstOrNull { it.text().contains("Main Website", ignoreCase = true) }
                ?.attr("href")
            val redirectLoc = if (refresh == null && button == null) SourceHttp.location(BACKUP_URL) else null
            val candidate = refresh ?: button ?: redirectLoc
            val target = candidate?.let { DOMAIN_RE.find(it.trim())?.groupValues?.get(1) }
            if (target != null && target.contains("anichin", ignoreCase = true) && !target.contains(BACKUP_HOST, ignoreCase = true)) {
                if (target.trimEnd('/') != mainUrl) {
                    mainUrl = target.trimEnd('/')
                    archivePrefix = null
                }
            }
        }
    }

    private fun onCurrentDomain(url: String): String {
        val full = fixUrl(mainUrl, url)
        val m = ANICHIN_URL_RE.find(full) ?: return full
        return mainUrl + (m.groupValues[1].ifBlank { "/" })
    }

    /**
     * Slug dasar seri untuk perhitungan [stableId] agar URL episode di Beranda (`/judul-episode-12-subtitle-indonesia/`)
     * dan URL seri kanonis (`/seri/judul/` atau `/judul/`) selalu menghasilkan `id: Int` yang identik.
     */
    private fun seriesSlugOf(pathOrUrl: String): String {
        var s = canonicalSlug(pathOrUrl)
        s = SERIES_PREFIX_RE.replace(s, "")
        s = EP_SLUG_TAIL_RE.replace(s, "")
        s = SUB_INDO_TAIL_RE.replace(s, "")
        return s.trim('-', '/')
    }

    private fun cleanTitle(raw: String): String = raw
        .replace(TITLE_CLEAN_RE, "")
        .replace(TITLE_EP_TAIL_RE, "")
        .trim()

    private fun normalizeType(raw: String): String {
        val t = raw.trim()
        return when {
            t.contains("Movie", ignoreCase = true) -> "Movie"
            t.equals("TV", ignoreCase = true) -> "TV"
            t.equals("OVA", ignoreCase = true) -> "OVA"
            t.equals("Special", ignoreCase = true) -> "Special"
            t.equals("ONA", ignoreCase = true) || t.equals("Donghua", ignoreCase = true) -> "ONA"
            else -> t
        }
    }

    private fun parseStatusPair(raw: String, defaultOngoing: Boolean = true): Pair<String, Boolean> {
        val s = raw.lowercase(Locale.ROOT)
        return when {
            s.contains("completed") || s.contains("tamat") || s.contains("finished") || s.contains("end") ->
                "Finished Airing" to false
            s.contains("upcoming") || s.contains("not yet") || s.contains("hiatus") || s.contains("segera") ->
                "Not yet aired" to false
            s.contains("ongoing") || s.contains("airing") ->
                "Currently Airing" to true
            defaultOngoing -> "Currently Airing" to true
            else -> "" to false
        }
    }

    private fun parseItem(
        item: Element,
        forcedStatus: String? = null,
        forcedType: String? = null,
        popRank: Int = -1,
    ): Anime? {
        val a = item.selectFirst(".bsx > a, h2 a[href], h4 a[href], a[href]") ?: return null
        val href = fixUrl(mainUrl, a.attr("href")).ifEmpty { return null }
        val path = canonicalPath(href)
        if (path == "/" || path == "/seri/" || path == "/anime/" || path.startsWith("/genres/") || path.startsWith("/schedule")) {
            return null
        }

        val slugForId = seriesSlugOf(path)
        if (slugForId.isEmpty()) return null

        val poster = imgAttr(item.selectFirst(".limit img, .imgseries img, img"), mainUrl)
        val typeRaw = forcedType ?: item.selectFirst(".typez")?.text()?.trim().orEmpty()
        val type = normalizeType(typeRaw)

        val rawTitle = item.selectFirst(".tt")?.ownText()?.trim()?.ifBlank { null }
            ?: item.selectFirst(".tt h2, h2, h4")?.text()?.trim()?.ifBlank { null }
            ?: a.attr("title").trim().ifBlank { null }
            ?: return null
        val title = cleanTitle(rawTitle).ifEmpty { return null }

        val epText = item.selectFirst(".bt .epx, .epx")?.text()?.trim().orEmpty()
        val epNum = DIGIT_RE.find(epText)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val statusRaw = forcedStatus
            ?: item.selectFirst(".status, .bt .sb")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: epText
        val (status, airing) = parseStatusPair(statusRaw, defaultOngoing = true)

        val scoreText = item.selectFirst(".numscore, .scr, .upscore .scr")?.text()?.trim()?.replace(',', '.').orEmpty()
        val score = Regex("""\d+(?:\.\d+)?""").find(scoreText)?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

        return Anime(
            id = stableId(ID_OFFSET, slugForId),
            title = title,
            cover = poster,
            score = score,
            eps = epNum,
            status = status,
            airing = airing,
            type = type,
            members = if (popRank >= 0) (100_000L - popRank * 500L).coerceAtLeast(1L) else 0L,
            category = ContentCategory.DONGHUA,
            sourceId = sourceId,
            sourceKey = path,
        )
    }

    private fun parseItems(
        doc: Element,
        selector: String,
        forcedStatus: String? = null,
        forcedType: String? = null,
        ranked: Boolean = false,
    ): List<Anime> = doc.select(selector).mapIndexedNotNull { idx, item ->
        parseItem(item, forcedStatus = forcedStatus, forcedType = forcedType, popRank = if (ranked) idx else -1)
    }.distinctBy { it.id }

    private fun hasNextPage(doc: Document, itemCount: Int): Boolean {
        if (doc.selectFirst(".hpage a.r, .pagination a.next, a.next.page-numbers, .nav-links a.next") != null) return true
        if (doc.selectFirst(".hpage, .pagination, .page-numbers") != null) return false
        return itemCount >= 12
    }

    private suspend fun queryArchivePage(
        page: Int,
        params: String,
        forcedStatus: String? = null,
        forcedType: String? = null,
        ranked: Boolean = false,
    ): AnimePage {
        ensureMainUrl()
        val p = page.coerceAtLeast(1)
        val candidates = archivePrefix?.let { listOf(it) } ?: listOf("/seri/", "/anime/")
        for (prefix in candidates) {
            val url = "$mainUrl$prefix?page=$p&$params"
            val doc = runCatching { SourceHttp.doc(url) }.getOrNull() ?: continue
            val items = parseItems(doc, "div.listupd article.bs, article.bs", forcedStatus, forcedType, ranked)
            if (items.isNotEmpty()) {
                archivePrefix = prefix
                return AnimePage(items, hasNextPage(doc, items.size))
            }
            if (archivePrefix == prefix && p > 1) {
                return AnimePage(emptyList(), false)
            }
        }
        return AnimePage(emptyList(), false)
    }

    // ---------------------------------------------------------------- Katalog

    override suspend fun getHot(): List<Anime> {
        ensureMainUrl()
        val fromArchive = queryArchivePage(1, "status=ongoing&order=popular", forcedStatus = "Ongoing", ranked = true).items
        if (fromArchive.isNotEmpty()) return fromArchive.take(10)

        val homeDoc = SourceHttp.doc("$mainUrl/")
        val sidebarPop = parseItems(homeDoc, ".wpop-items li, .serieslist.pop li", ranked = true)
        if (sidebarPop.isNotEmpty()) return sidebarPop.take(10)

        val recGen = homeDoc.selectFirst(".series-gen")
        if (recGen != null) {
            val recItems = parseItems(recGen, "article.bs", ranked = true)
            if (recItems.isNotEmpty()) return recItems.take(10)
        }
        return parseItems(homeDoc, "article.bs", ranked = true).take(10)
    }

    override suspend fun latestPage(page: Int): AnimePage {
        ensureMainUrl()
        val url = if (page <= 1) "$mainUrl/" else "$mainUrl/page/$page/"
        val doc = SourceHttp.doc(url)
        val primary = parseItems(doc, ".releases.latesthome + .listupd article.bs, .listupd.normal article.bs")
        val items = primary.ifEmpty { parseItems(doc, "div.listupd article.bs") }
        return AnimePage(items, items.isNotEmpty() && hasNextPage(doc, items.size))
    }

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun getCompleted(page: Int): List<Anime> = queryArchivePage(
        page = page,
        params = "status=completed&order=update",
        forcedStatus = "Completed",
    ).items

    override suspend fun getMovies(page: Int): List<Anime> = queryArchivePage(
        page = page,
        params = "type=movie&order=update",
        forcedType = "Movie",
    ).items

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    private suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isEmpty()) return AnimePage(emptyList(), false)
        ensureMainUrl()
        val taxUrl = if (page <= 1) "$mainUrl/genres/$slug/" else "$mainUrl/genres/$slug/page/$page/"
        val doc = runCatching { SourceHttp.doc(taxUrl) }.getOrNull()
        if (doc != null) {
            val items = parseItems(doc, "div.listupd article.bs, article.bs")
            if (items.isNotEmpty()) return AnimePage(items, hasNextPage(doc, items.size))
        }
        return queryArchivePage(page = page, params = "genre[]=$slug&order=update")
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage {
        if (b.kind == "donghua" && b.sort == "upd" && b.status.isEmpty() && b.minScore == 0 && b.year == 0) {
            val arch = queryArchivePage(page, "order=update")
            if (arch.items.isNotEmpty()) return arch
            return latestPage(page)
        }
        if (b.kind == "genre" && b.sort == "new" && b.status.isEmpty() && b.minScore == 0 && b.year == 0) {
            val name = GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty()
            return genrePage(name, page)
        }
        val order = when (b.sort) {
            "pop", "score" -> "popular"
            "az" -> "title"
            "za" -> "titlereverse"
            "new" -> "latest"
            else -> "update"
        }
        val params = ArrayList<String>(4)
        when (b.kind) {
            "end" -> params += "status=completed"
            "movie" -> params += "type=movie"
            "season" -> if (b.status.isEmpty()) params += "status=ongoing"
            "genre" -> {
                val slug = genreToSlug(GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty())
                if (slug.isNotEmpty()) params += "genre[]=$slug"
            }
        }
        if (b.kind != "end") {
            when (b.status) {
                "on" -> params += "status=ongoing"
                "done" -> params += "status=completed"
            }
        }
        params += "order=$order"

        val forcedStatus = when {
            b.kind == "end" || b.status == "done" -> "Completed"
            b.status == "on" || b.kind == "season" -> "Ongoing"
            else -> null
        }
        val forcedType = if (b.kind == "movie") "Movie" else null
        val res = queryArchivePage(page, params.joinToString("&"), forcedStatus, forcedType, ranked = b.sort == "pop")
        val filtered = res.items.filter { a ->
            (b.minScore == 0 || (a.score ?: 0.0) >= b.minScore) &&
                (b.year == 0 || a.year == null || a.year == b.year)
        }.let { list ->
            when (b.sort) {
                "score" -> list.sortedByDescending { it.score ?: 0.0 }
                "az" -> list.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                else -> list
            }
        }
        return AnimePage(filtered, res.next)
    }

    // ---------------------------------------------------------------- Pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        ensureMainUrl()
        val q = query.trim()
        if (q.isEmpty()) {
            val params = buildString {
                if (type.isNotEmpty()) append("type=").append(type.lowercase(Locale.ROOT)).append('&')
                append("order=popular")
            }
            val res = queryArchivePage(page, params, forcedType = type.takeIf { it.isNotEmpty() }, ranked = true)
            if (res.items.isNotEmpty() || type.isNotEmpty()) return res
            return latestPage(page)
        }
        val enc = URLEncoder.encode(q, "UTF-8")
        val url = if (page <= 1) "$mainUrl/?s=$enc" else "$mainUrl/page/$page/?s=$enc"
        val doc = runCatching { SourceHttp.doc(url) }.getOrElse { err ->
            if (err is ApiError && err.status == 404) return AnimePage(emptyList(), false)
            throw err
        }
        val all = parseItems(doc, "div.listupd article.bs, article.bs")
        val filtered = when {
            type.isEmpty() -> all
            type.equals("Movie", true) -> all.filter { it.type.equals("Movie", true) }
            type.equals("ONA", true) -> all.filter { it.type.isEmpty() || it.type.equals("ONA", true) }
            else -> all.filter { it.type.isEmpty() || it.type.equals(type, true) }
        }
        return AnimePage(filtered, all.isNotEmpty() && hasNextPage(doc, all.size))
    }

    /**
     * Saringan Status & Urutan untuk tab Cari (Donghua). Tanpa kata kunci: arsip `/seri/?status=ongoing|completed&type=..&order=update|latest|popular|title|titlereverse`.
     * Dengan kata kunci (`/?s=` tak punya parameter itu): hasil disaring/diurutkan di aplikasi. Bila arsip kosong/gagal -> jatuh ke jalur itu juga.
     */
    override suspend fun searchFiltered(query: String, type: String, status: String, sort: String, page: Int): AnimePage {
        val q = query.trim()
        val order = when (sort) { "update", "latest", "popular", "title", "titlereverse" -> sort; else -> "popular" }
        val defaults = status.isEmpty() && order == "popular"
        if (defaults) return searchPage(query, type, page)
        if (q.isEmpty()) {
            val params = buildString {
                if (status == "on") append("status=ongoing&") else if (status == "done") append("status=completed&")
                if (type.isNotEmpty()) append("type=").append(type.lowercase(Locale.ROOT)).append('&')
                append("order=").append(order)
            }
            val res = runCatching {
                queryArchivePage(
                    page, params, forcedStatus = when (status) { "on" -> "Ongoing"; "done" -> "Completed"; else -> null },
                    forcedType = type.takeIf { it.isNotEmpty() }, ranked = order == "popular",
                )
            }.getOrNull()
            if (res != null && res.items.isNotEmpty()) return res
        }
        val base = searchPage(query, type, page)
        var l = base.items
        if (status == "on") l = l.filter { it.airing }
        if (status == "done") l = l.filter { !it.airing }
        l = when (order) {
            "title" -> l.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            "titlereverse" -> l.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
            else -> l
        }
        return AnimePage(l, base.next)
    }

    /** Kartu arsip/cari Anichin tidak membawa genre: kata kunci + genre lewat arsip genre, kunci daftar genre lebih dalam. */
    override val cardsHaveGenres: Boolean get() = false

    override suspend fun genreListPage(slug: String, type: String, status: String, sort: String, page: Int): AnimePage {
        val order = when (sort) { "update", "latest", "popular", "title", "titlereverse" -> sort; else -> "popular" }
        val params = buildString {
            append("genre[]=").append(slug).append('&')
            if (status == "on") append("status=ongoing&") else if (status == "done") append("status=completed&")
            if (type.isNotEmpty()) append("type=").append(type.lowercase(Locale.ROOT)).append('&')
            append("order=").append(order)
        }
        val res = try {
            queryArchivePage(page, params, forcedStatus = when (status) { "on" -> "Ongoing"; "done" -> "Completed"; else -> null },
                forcedType = type.takeIf { it.isNotEmpty() }, ranked = order == "popular")
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { null }   // arsip gagal -> taksonomi /genres/slug/ (galatnya diteruskan ke pemanggil)
        if (res != null && res.items.isNotEmpty()) return res
        val g = genrePage(slug, page)
        var l = g.items
        if (type.isNotEmpty()) l = l.filter { it.type.equals(type, true) }
        if (status == "on") l = l.filter { it.airing }
        if (status == "done") l = l.filter { !it.airing }
        return AnimePage(l, g.next)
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
            ensureMainUrl()
            val doc = SourceHttp.doc("$mainUrl/schedule/")
            val grouped = HashMap<Int, MutableList<ScheduleItem>>()
            for (d in 0..DITUNDA) grouped[d] = ArrayList()

            val boxes = doc.select("div.bixbox.schedulepage, div.bixbox, div.sch_list, section")
            for (box in boxes) {
                val headText = box.selectFirst(".releases h3, .releases h2, .releases span, h3, h2")?.text().orEmpty()
                val day = parseScheduleHeading(headText) ?: continue
                val cards = box.select("div.bs, article.bs, li")
                for (card in cards) {
                    val baseAnime = parseItem(card, forcedStatus = "Ongoing") ?: continue
                    val anime = if (day in 0..6) {
                        baseAnime.copy(bc = Broadcast(JP_DAYS[day], ""))
                    } else {
                        baseAnime.copy(bc = null)
                    }
                    val air = extractScheduleAirWib(card, day)
                    val epNumText = card.selectFirst(".bt .sb, .bt .ep, .ep-num, .bt .epx:not(.cndwn)")?.text()?.trim().orEmpty()
                    val nextEp = DIGIT_RE.find(epNumText)?.groupValues?.getOrNull(1)?.toIntOrNull()?.takeIf { it in 1..4999 }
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

    private suspend fun resolveLegacyNumericKey(rawKey: String): String {
        val id = rawKey.trim().toIntOrNull() ?: throw ApiError("Donghua tidak ditemukan di Anichin.")
        val knownTitle = AnimeCache.get(id)?.title
            ?: Library.items?.firstOrNull { it.id == id }?.title
            ?: WatchHistory.entries.firstOrNull { it.animeId == id }?.title
        if (!knownTitle.isNullOrBlank()) {
            val hit = runCatching { search(knownTitle, 1).firstOrNull() }.getOrNull()
            if (hit != null && hit.sourceKey.isNotEmpty()) return hit.sourceKey
        }
        throw ApiError("Donghua lama ini perlu dicari ulang di Anichin.")
    }

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        val effectiveKey = if (sourceKey.trim().all { it.isDigit() } && sourceKey.isNotBlank()) {
            resolveLegacyNumericKey(sourceKey)
        } else {
            sourceKey
        }
        val reqPath = canonicalPath(effectiveKey)
        val now = System.currentTimeMillis()
        detailCache[reqPath]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }

        ensureMainUrl()
        val fullUrl = onCurrentDomain(effectiveKey)
        val doc = SourceHttp.doc(fullUrl)

        val breadcrumbLink = doc.selectFirst(".ts-breadcrumb [itemprop=itemListElement]:nth-child(2) a")
        val breadcrumbName = breadcrumbLink?.selectFirst("[itemprop=name]")?.text()?.trim()?.ifBlank { null }
            ?: breadcrumbLink?.text()?.trim()?.ifBlank { null }
        val breadcrumbHref = breadcrumbLink?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }?.let { onCurrentDomain(it) }
        val breadcrumbPath = breadcrumbHref?.let(::canonicalPath)?.takeIf { p ->
            p != "/" && p != "/seri/" && p != "/anime/" && p != "/donghua/" && !p.startsWith("/genres/")
        }

        val isEpisodePage = breadcrumbPath != null && breadcrumbPath != reqPath
        val seriesDoc = if (isEpisodePage) {
            runCatching { SourceHttp.doc(onCurrentDomain(breadcrumbPath!!)) }.getOrNull()
        } else {
            null
        }
        val metaDoc = seriesDoc ?: doc
        val seriesPath = breadcrumbPath ?: reqPath

        val rawTitle = (if (isEpisodePage) breadcrumbName else null)
            ?: metaDoc.selectFirst("h1.entry-title, .infolimit h2")?.text()?.trim()?.ifBlank { null }
            ?: breadcrumbName
            ?: doc.selectFirst("h1.entry-title, .infolimit h2")?.text()?.trim()?.ifBlank { null }
            ?: throw ApiError("Judul donghua tidak ditemukan.")
        val title = cleanTitle(rawTitle).ifEmpty { rawTitle }

        val alt = metaDoc.selectFirst(".alter, .infolimit span.alter")?.text()?.trim().orEmpty()

        val poster = imgAttr(metaDoc.selectFirst(".thumb img, .thumbook img, .single-info .thumb img"), mainUrl)
            .ifEmpty { imgAttr(doc.selectFirst(".thumb img, .thumbook img"), mainUrl) }
            .ifEmpty {
                metaDoc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()?.let { fixUrl(mainUrl, it) }.orEmpty()
            }

        val synParagraphs = metaDoc.select(".desc p, .entry-content p, .synp p")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val synopsis = if (synParagraphs.isNotEmpty()) {
            synParagraphs.joinToString("\n\n")
        } else {
            metaDoc.select(".desc, .synp").text().trim()
        }

        val tags = metaDoc.select(".genxed a, .infox a[href*=/genres/], .spe a[href*=/genres/]")
            .ifEmpty { doc.select(".genxed a, a[href*=/genres/]") }
            .mapNotNull { it.text().trim().ifBlank { null } }
            .distinct()

        fun speValue(target: Document, vararg labels: String): String {
            for (lb in labels) {
                val el = target.selectFirst(".spe span:contains($lb)") ?: continue
                val txt = el.text().trim()
                return if (txt.contains(':')) txt.substringAfter(':').trim() else txt.replace(Regex("(?i)^$lb\\s*"), "").trim()
            }
            return ""
        }

        val statusRaw = speValue(metaDoc, "Status").ifEmpty { speValue(doc, "Status") }
        val (status, airing) = parseStatusPair(statusRaw, defaultOngoing = false)

        val releaseRaw = metaDoc.select(".spe span:contains(Tanggal rilis), .spe span:contains(Released)").text()
            .ifEmpty { doc.select(".spe span:contains(Tanggal rilis), .spe span:contains(Released)").text() }
        val year = YEAR_RE.find(releaseRaw)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val fromIso = parseLooseDateIso(
            speValue(metaDoc, "Tanggal rilis", "Released").substringBefore(" to ").substringBefore(" s/d ").trim(),
        )

        val studios = metaDoc.select(".spe span:contains(Studio) a").map { it.text().trim() }.filter { it.isNotEmpty() }
            .ifEmpty { speValue(metaDoc, "Studio").split(',').map { it.trim() }.filter { it.isNotEmpty() } }
        val duration = speValue(metaDoc, "Durasi", "Duration")

        val typeText = metaDoc.selectFirst(".typez, .spe span:contains(Tipe), .spe span:contains(Type)")?.text()?.trim()
            ?: doc.selectFirst(".typez, .spe span:contains(Tipe), .spe span:contains(Type)")?.text()?.trim().orEmpty()
        val type = normalizeType(typeText).ifEmpty { "ONA" }

        val scoreRaw = metaDoc.selectFirst(".rating strong, [itemprop=ratingValue], .numscore")?.text()?.replace(',', '.').orEmpty()
        val score = Regex("""\d+(?:\.\d+)?""").find(scoreRaw)?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

        val plannedEps = DIGIT_RE.find(speValue(metaDoc, "Episodes", "Total Episode"))?.value?.toIntOrNull()

        // Daftar episode dari .eplister atau .episodelist
        class RawEp(val key: String, val num: Int?, val title: String, val aired: String, val thumb: String)

        fun readEplister(d: Document): List<RawEp> = d.select(".eplister ul li a").mapNotNull { a ->
            val epHref = fixUrl(mainUrl, a.attr("href")).ifEmpty { return@mapNotNull null }
            val epTitle = a.selectFirst(".epl-title")?.text()?.trim().orEmpty()
            val numText = a.selectFirst(".epl-num")?.text()?.trim().orEmpty()
            val epNum = DIGIT_RE.find(numText)?.value?.toIntOrNull()
                ?: Regex("""episode-(\d+)""", RegexOption.IGNORE_CASE).find(epHref)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val dateText = a.selectFirst(".epl-date")?.text()?.trim().orEmpty()
            RawEp(canonicalPath(epHref), epNum, cleanTitle(epTitle), parseLooseDateIso(dateText), "")
        }

        fun readEpisodeList(d: Document): List<RawEp> = d.select(".episodelist ul li a").mapNotNull { a ->
            val epHref = fixUrl(mainUrl, a.attr("href")).ifEmpty { return@mapNotNull null }
            val epThumb = imgAttr(a.selectFirst(".thumbnel img, img"), mainUrl)
            val epTitle = a.selectFirst(".playinfo h3")?.text()?.trim().orEmpty()
            val epInfo = a.selectFirst(".playinfo span")?.text()?.trim().orEmpty()
            val epNum = Regex("""(?:Eps?|Episode)\s*(\d+)""", RegexOption.IGNORE_CASE).find(epInfo)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("""(?:Eps?|Episode)\s*(\d+)""", RegexOption.IGNORE_CASE).find(epTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("""episode-(\d+)""", RegexOption.IGNORE_CASE).find(epHref)?.groupValues?.getOrNull(1)?.toIntOrNull()
            val datePart = epInfo.substringAfter('-', "").trim()
            RawEp(canonicalPath(epHref), epNum, cleanTitle(epTitle), parseLooseDateIso(datePart), epThumb)
        }

        val rawList = readEplister(metaDoc)
            .ifEmpty { readEplister(doc) }
            .ifEmpty { readEpisodeList(doc) }
            .ifEmpty { readEpisodeList(metaDoc) }
            .distinctBy { it.key }

        val sortedRaw = if (rawList.any { it.num != null }) {
            rawList.sortedWith(compareBy(nullsLast()) { it.num })
        } else {
            rawList.asReversed()
        }

        // Gabungkan thumbnail dari halaman episode (.episodelist) bila daftar utama diambil dari .eplister.
        val extraThumbsByKey = if (doc !== metaDoc) {
            readEpisodeList(doc).filter { it.thumb.isNotEmpty() }.associate { it.key to it.thumb }
        } else {
            emptyMap()
        }

        val cleanOneBased = sortedRaw.isNotEmpty() &&
            sortedRaw.all { it.num != null && it.num >= 1 } &&
            sortedRaw.map { it.num!! }.distinct().size == sortedRaw.size &&
            sortedRaw.first().num == 1 &&
            sortedRaw.last().num == sortedRaw.size

        val thumbsMap = HashMap<Int, String>()
        val episodes: List<EpInfo> = if (sortedRaw.isNotEmpty()) {
            sortedRaw.mapIndexed { idx, r ->
                val n = if (cleanOneBased) r.num!! else idx + 1
                val displayTitle = when {
                    !cleanOneBased && r.num != null && r.num != n ->
                        if (r.title.isNotEmpty() && !r.title.contains("${r.num}")) "Ep. ${r.num} · ${r.title}" else "Ep. ${r.num}"
                    r.title.isNotEmpty() -> r.title
                    else -> "Episode $n"
                }
                val th = r.thumb.ifEmpty { extraThumbsByKey[r.key].orEmpty() }
                if (th.isNotEmpty()) thumbsMap[n] = th
                EpInfo(n = n, title = displayTitle, aired = r.aired, filler = false, key = r.key)
            }
        } else if (doc.selectFirst("#embed_holder, .player-embed, #pembed, select.mirror") != null) {
            // Movie satu halaman tanpa daftar episode terpisah.
            listOf(EpInfo(n = 1, title = title, aired = fromIso, filler = false, key = reqPath))
        } else {
            emptyList()
        }

        val idSlug = seriesSlugOf(seriesPath).ifEmpty { canonicalSlug(seriesPath) }
        val animeId = stableId(ID_OFFSET, idSlug)
        val effectiveStatus = status.ifEmpty {
            if (type == "Movie" && episodes.isNotEmpty()) "Finished Airing" else "Currently Airing"
        }
        val effectiveAiring = if (status.isEmpty()) effectiveStatus == "Currently Airing" else airing
        val effectiveEps = if (episodes.isNotEmpty()) episodes.size else plannedEps

        val anime = Anime(
            id = animeId,
            title = title,
            alt = alt,
            cover = poster,
            score = score,
            eps = effectiveEps,
            status = effectiveStatus,
            airing = effectiveAiring,
            type = type,
            year = year,
            duration = duration,
            studios = studios,
            genres = tags,
            synopsis = synopsis,
            from = fromIso,
            category = ContentCategory.DONGHUA,
            sourceId = sourceId,
            sourceKey = seriesPath,
        )

        val related = metaDoc.select(
            ".relat article.bs, div.bixbox:has(h3:contains(Related), h3:contains(Recommended), h3:contains(Rekomendasi)) article.bs",
        ).mapNotNull { parseItem(it) }
            .filter { it.id != animeId }
            .distinctBy { it.id }
            .take(12)

        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, episodes), thumbsMap, related)
        detailCache[seriesPath] = cached
        if (reqPath != seriesPath) detailCache[reqPath] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadParsedDetail(sourceKey).detail

    override suspend fun getInfo(sourceKey: String): Anime = loadParsedDetail(sourceKey).detail.anime

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadParsedDetail(sourceKey).detail.episodes

    override suspend fun episodeThumbs(sourceKey: String): Map<Int, String> = loadParsedDetail(sourceKey).thumbs

    override suspend fun related(sourceKey: String): List<Anime> = loadParsedDetail(sourceKey).related

    // ---------------------------------------------------------------- Stream & 6 Extractor

    private suspend fun resolveEpisodeUrl(episodeKey: String): String {
        if (episodeKey.contains('|')) {
            val parts = episodeKey.split('|')
            val seriesKey = parts.getOrNull(1).orEmpty()
            val epNum = parts.getOrNull(2)?.toIntOrNull() ?: 1
            val eps = getEpisodes(seriesKey)
            val matched = eps.firstOrNull { it.n == epNum } ?: eps.getOrNull(epNum - 1)
                ?: throw ApiError("Episode $epNum belum tersedia di Anichin.")
            return onCurrentDomain(matched.key)
        }
        return onCurrentDomain(episodeKey)
    }

    private fun fullEmbedUrl(raw: String): String {
        val u = raw.trim()
        return when {
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://", true) || u.startsWith("https://", true) -> u
            else -> fixUrl(mainUrl, u)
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

    /** 1. Ok.ru (`data-options` JSON -> multi resolusi 1080p/720p/480p/360p/240p). */
    private suspend fun extractOkru(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$mainUrl/"))
        val opts = Jsoup.parse(html).selectFirst("[data-options]")?.attr("data-options")
            ?.takeIf { it.isNotBlank() }
            ?: Regex("""data-options=["']([^"']+)["']""").find(html)?.groupValues?.getOrNull(1)?.replace("&quot;", "\"")
            ?: return emptyList()

        val root = json.parseToJsonElement(opts) as? JsonObject ?: return emptyList()
        val flashvars = root["flashvars"] as? JsonObject ?: return emptyList()
        val metaRaw = flashvars["metadata"] ?: return emptyList()
        val metadata = (metaRaw as? JsonObject)
            ?: (metaRaw as? JsonPrimitive)?.contentOrNull?.let { json.parseToJsonElement(it) as? JsonObject }
            ?: return emptyList()

        val out = ArrayList<VideoStream>()
        val videos = metadata["videos"] as? JsonArray
        videos?.forEach { item ->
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

        val hlsUrl = ((metadata["hlsManifestUrl"] ?: metadata["hlsMasterPlaylistUrl"]) as? JsonPrimitive)
            ?.contentOrNull?.trim().orEmpty()
        if (hlsUrl.startsWith("http", ignoreCase = true)) {
            return listOf(
                VideoStream(
                    serverName = "Ok.ru HLS",
                    quality = "Otomatis",
                    url = hlsUrl,
                    headers = mapOf("Referer" to "https://ok.ru/", "Origin" to "https://ok.ru"),
                    isEmbed = false,
                ),
            )
        }
        emptyList<VideoStream>()
    }.getOrDefault(emptyList())

    /** 2. VidHide (`morencius`, `minochinos`, `vidhide`, `bingezove`, `vidhidepre` -> `unpackJs` -> `.m3u8`). */
    private suspend fun extractVidhide(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$mainUrl/"))
        val sourceText = (unpackJs(html)?.let { "$it\n$html" } ?: html).replace("\\/", "/")
        val candidate = Regex(""""hls[234]"\s*:\s*"([^"]+\.m3u8[^"]*)"""").find(sourceText)?.groupValues?.getOrNull(1)
            ?: Regex("""['"]file['"]\s*:\s*['"]([^'"]+\.m3u8[^'"]*)['"]""").find(sourceText)?.groupValues?.getOrNull(1)
            ?: M3U8_URL_RE.find(sourceText)?.value
            ?: return emptyList()

        val m3u8Url = fixUrl(url, candidate)
        if (!m3u8Url.startsWith("http", ignoreCase = true)) return emptyList()
        val origin = originOf(url)
        listOf(
            VideoStream(
                serverName = "VidHide",
                quality = "Otomatis",
                url = m3u8Url,
                headers = mapOf("Referer" to url, "Origin" to origin),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    /** 3. Rumble (`rumble.com/embed/<id>/` -> `.m3u8`). */
    private suspend fun extractRumble(url: String): List<VideoStream> = runCatching {
        val videoId = Regex("""(?:embed/|v=)([a-zA-Z0-9]+)""").find(url)?.groupValues?.getOrNull(1)
            ?: return emptyList()
        val page = SourceHttp.get("https://rumble.com/embed/$videoId/", mapOf("Referer" to "$mainUrl/"))
            .replace("\\/", "/")
        val hls = Regex(""""hls"\s*:\s*\{\s*"auto"\s*:\s*\{\s*"url"\s*:\s*"([^"]+)"""").find(page)?.groupValues?.getOrNull(1)
            ?: Regex("""https://rumble\.com/hls-vod/[^"\s]+\.m3u8[^"\s]*""").find(page)?.value
            ?: M3U8_URL_RE.find(page)?.value
            ?: return emptyList()

        listOf(
            VideoStream(
                serverName = "Rumble",
                quality = "Otomatis",
                url = hls,
                headers = mapOf("Referer" to "https://rumble.com/"),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    /** 4. Playmogo / Dood (`/pass_md5/...` -> direct video dengan `Referer: https://playmogo.com`). */
    private suspend fun extractPlaymogo(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$mainUrl/"))
        val passMd5 = Regex("""/pass_md5/([^/]+)/([^/\s"')]+)""").find(html) ?: return emptyList()
        val videoBase = runCatching {
            SourceHttp.get("https://playmogo.com${passMd5.value}", mapOf("Referer" to url)).trim()
        }.getOrNull()?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: runCatching {
                SourceHttp.get("${originOf(url)}${passMd5.value}", mapOf("Referer" to url)).trim()
            }.getOrNull()?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: return emptyList()

        val token = passMd5.groupValues[2]
        val expiry = (System.currentTimeMillis() + 86_400_000L).toString()
        val videoUrl = if (videoBase.endsWith("~")) "$videoBase$token?token=$token&expiry=$expiry" else videoBase
        if (!videoUrl.startsWith("http", ignoreCase = true)) return emptyList()

        listOf(
            VideoStream(
                serverName = "DoodStream",
                quality = "Otomatis",
                url = videoUrl,
                headers = mapOf("Referer" to "https://playmogo.com"),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    /** 5. Streamruby (`nuvorel`, `streamruby`, `rubystm` -> `sources: [{file: "...m3u8"}]`). */
    private suspend fun extractStreamruby(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$mainUrl/"))
        val sourceText = (unpackJs(html)?.let { "$it\n$html" } ?: html).replace("\\/", "/")
        val m3u8 = Regex("""sources\s*:\s*\[\s*\{\s*['"]?file['"]?\s*:\s*['"]([^'"]+)['"]""").find(sourceText)?.groupValues?.getOrNull(1)
            ?: M3U8_URL_RE.find(sourceText)?.value
            ?: return emptyList()

        val fullM3u8 = fixUrl(url, m3u8)
        if (!fullM3u8.startsWith("http", ignoreCase = true)) return emptyList()
        val origin = originOf(url)
        listOf(
            VideoStream(
                serverName = "Streamruby",
                quality = "Otomatis",
                url = fullM3u8,
                headers = mapOf("Referer" to "$origin/", "Origin" to origin),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    /** 6. Odysee (`contentUrl` JSON-LD -> direct video). */
    private suspend fun extractOdysee(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$mainUrl/"))
        val file = Regex(""""contentUrl"\s*:\s*"(https?://[^"]+)"""").find(html)?.groupValues?.getOrNull(1)
            ?.replace("\\/", "/")
            ?: return emptyList()

        listOf(
            VideoStream(
                serverName = "Odysee",
                quality = "Otomatis",
                url = file,
                headers = mapOf("Referer" to "https://odysee.com/"),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    private fun readableFallbackLabel(rawLabel: String, embedUrl: String): String {
        val trimmed = rawLabel.trim()
        if (trimmed.isNotEmpty() && !trimmed.equals("player", ignoreCase = true)) return trimmed
        val host = embedUrl.substringAfter("://").substringBefore('/').removePrefix("www.").removePrefix("player.")
        return when {
            host.contains("dailymotion", true) || host.contains("nunadrama", true) -> "Dailymotion"
            host.contains("ok.ru", true) -> "Ok.ru Web"
            host.contains("rumble", true) -> "Rumble Web"
            host.contains("odysee", true) -> "Odysee Web"
            host.isNotBlank() -> host.substringBefore('.').replaceFirstChar { it.titlecase(Locale.ROOT) }
            else -> "Mirror Web"
        }
    }

    private suspend fun extractOrFallback(embedUrl: String, rawLabel: String): List<VideoStream> {
        val u = embedUrl.lowercase(Locale.ROOT)
        val extracted = when {
            u.contains("ok.ru") -> extractOkru(embedUrl)
            u.contains("morencius") || u.contains("minochinos") || u.contains("vidhide") ||
                u.contains("bingezove") || u.contains("vidhidepre") -> extractVidhide(embedUrl)
            u.contains("rumble.com") -> extractRumble(embedUrl)
            u.contains("playmogo") || u.contains("dood") -> extractPlaymogo(embedUrl)
            u.contains("nuvorel") || u.contains("streamruby") || u.contains("rubystm") -> extractStreamruby(embedUrl)
            u.contains("odysee.com") -> extractOdysee(embedUrl)
            else -> emptyList()
        }
        if (extracted.isNotEmpty()) {
            // Bila opsi select.mirror menyertakan keterangan resolusi/sub dan serverName generik, jaga kejelasan label.
            return extracted
        }
        val fallbackLabel = readableFallbackLabel(rawLabel, embedUrl)
        return listOf(
            VideoStream(
                serverName = fallbackLabel,
                quality = "Web",
                url = embedUrl,
                headers = mapOf("Referer" to "$mainUrl/"),
                isEmbed = true,
            ),
        )
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        ensureMainUrl()
        val pageUrl = resolveEpisodeUrl(episodeKey)
        val doc = SourceHttp.doc(pageUrl, mapOf("Referer" to "$mainUrl/"))

        val embeds = LinkedHashMap<String, String>()
        doc.select("#embed_holder iframe, .player-embed iframe, #pembed iframe").forEach { iframe ->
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
                    serverName = "Anichin Web",
                    quality = "Web",
                    url = pageUrl,
                    headers = mapOf("Referer" to "$mainUrl/"),
                    isEmbed = true,
                ),
            )
        }

        val results = coroutineScope {
            embeds.entries.map { (url, label) ->
                async { extractOrFallback(url, label) }
            }.awaitAll().flatten()
        }

        // Pastikan nama server unik bila ada beberapa mirror berjenis sama (mis. "VidHide", "VidHide #2").
        val seenNames = HashMap<String, Int>()
        return results
            .distinctBy { it.url }
            .sortedBy { it.isEmbed }
            .map { s ->
                val count = (seenNames[s.serverName] ?: 0) + 1
                seenNames[s.serverName] = count
                if (count == 1) s else s.copy(serverName = "${s.serverName} #$count")
            }
    }
}
