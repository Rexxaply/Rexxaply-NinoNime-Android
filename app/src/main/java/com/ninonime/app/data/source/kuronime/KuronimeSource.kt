package com.ninonime.app.data.source.kuronime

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
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.DayOfWeek
import java.util.Base64
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

object KuronimeSource : VideoSource {
    override val sourceId = "kuronime"
    override val name = "Kuronime"
    override val category = ContentCategory.ANIME
    override val aliases = setOf("jikan", "demo")

    private const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.KURONIME
    private const val DEFAULT_MAIN_URL = "https://kuronime.sbs"
    private const val BACKUP_URL = "https://kuronime.net/api/anime/home_page_default?ref=single_page"
    private const val SOURCES_API = "https://animeku.org/api/v9/sources"
    private const val BLOG_PLAYER = "https://blog.animeku.org/player2.php?id="
    private const val MAIN_URL_CHECK_MS = 30 * 60 * 1000L
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val SCHEDULE_CACHE_MS = 5 * 60 * 1000L

    @Volatile private var mainUrl = DEFAULT_MAIN_URL
    @Volatile private var pinnedByConfig = false

    /** Remote Config (data/config): domain dari server; kosong = kembali ke bawaan + deteksi alihan otomatis. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) { mainUrl = clean; pinnedByConfig = true }
        else if (clean.isEmpty() && pinnedByConfig) { pinnedByConfig = false; mainUrl = DEFAULT_MAIN_URL; mainUrlCheckedAt = 0L }
    }
    @Volatile private var mainUrlCheckedAt = 0L
    private val mainUrlLock = Mutex()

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
    private val KURONIME_URL_RE = Regex("""^https?://[^/]*kuronime[^/]*(/.*)?$""", RegexOption.IGNORE_CASE)
    private val EP_SLUG_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)
    private val SUB_INDO_TAIL_RE = Regex("""-(?:subtitle-indonesia|sub-indo).*$""", RegexOption.IGNORE_CASE)
    private val TITLE_CLEAN_RE = Regex("""\s*(?:Subtitle\s+Indonesia|Sub\s*Indo).*$""", RegexOption.IGNORE_CASE)
    private val TITLE_EP_TAIL_RE = Regex("""\s+Episode\s+\d+.*$""", RegexOption.IGNORE_CASE)
    /** Angka rating bintang yang menempel di akhir judul kartu (mis. "Fool Night 8.35"). */
    private val TITLE_TRAILING_SCORE_RE = Regex("""\s+\d{1,2}[.,]\d+\s*$""")
    private val PIXELDRAIN_RE = Regex("""pixeldrain\.com/(?:u|e|api/file)/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
    private val QUALITY_RE = Regex("""\b(2160p|1440p|1080p|720p|480p|360p|240p)\b""", RegexOption.IGNORE_CASE)
    private val YEAR_RE = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val DIGIT_RE = Regex("""(\d+)""")
    private val TOKEN_RE = Regex("""_\w+\s*=\s*["']([A-Za-z0-9+/=]{32,})["']""")
    private val GENERIC_GENRES = setOf("genres", "genre", "daftar genre", "donghua")
    private val PASS_PHRASE = "3&!Z0M,VIZ;dZW=="

    private suspend fun ensureMainUrl() {
        if (pinnedByConfig) return
        if (System.currentTimeMillis() - mainUrlCheckedAt < MAIN_URL_CHECK_MS) return
        mainUrlLock.withLock {
            if (System.currentTimeMillis() - mainUrlCheckedAt < MAIN_URL_CHECK_MS) return
            mainUrlCheckedAt = System.currentTimeMillis()
            val loc = SourceHttp.location(BACKUP_URL)
            val target = loc?.let { DOMAIN_RE.find(it.trim())?.groupValues?.get(1) }
            if (target != null && target.contains("kuronime", ignoreCase = true) && !target.contains("kuronime.net", ignoreCase = true)) {
                mainUrl = target.trimEnd('/')
            }
        }
    }

    private fun onCurrentDomain(url: String): String {
        val full = fixUrl(mainUrl, url)
        val m = KURONIME_URL_RE.find(full) ?: return full
        return mainUrl + (m.groupValues[1].ifBlank { "/" })
    }

    /** Normalisasi URL/slug seri atau episode ke path seri kanonis `/anime/<slug>/`. */
    private fun episodeToAnimePath(url: String): String {
        val clean = url.trim().substringBefore('#').substringBefore('?').trimEnd('/')
        if (clean.contains("/anime/", ignoreCase = true)) {
            val slug = clean.substringAfter("/anime/").trim('/').substringBefore('/').lowercase(Locale.ROOT)
            if (slug.isNotEmpty()) return "/anime/$slug/"
        }
        val last = clean.substringAfterLast('/')
        val hadNonton = last.startsWith("nonton-", ignoreCase = true)
        val withoutPrefix = if (hadNonton) last.substring(7) else last
        var slug = EP_SLUG_TAIL_RE.replace(withoutPrefix, "")
        if (hadNonton || slug != withoutPrefix) {
            slug = SUB_INDO_TAIL_RE.replace(slug, "")
        }
        slug = slug.trim('-', '/').lowercase(Locale.ROOT)
        return if (slug.isEmpty()) "/anime/" else "/anime/$slug/"
    }

    private fun episodeToAnimeUrl(url: String): String = mainUrl + episodeToAnimePath(url)

    private fun cleanTitle(raw: String): String = raw
        .replace(TITLE_CLEAN_RE, "")
        .replace(TITLE_EP_TAIL_RE, "")
        .replace(Regex("""^\s*Nonton\s+Anime\s+""", RegexOption.IGNORE_CASE), "")
        .replace(TITLE_TRAILING_SCORE_RE, "")
        .trim()

    private fun normalizeType(raw: String): String {
        val t = raw.trim()
        return when {
            t.equals("Movie", true) -> "Movie"
            t.equals("OVA", true) -> "OVA"
            t.equals("ONA", true) -> "ONA"
            t.equals("Special", true) -> "Special"
            t.equals("TV", true) || t.equals("BD", true) -> "TV"
            else -> t
        }
    }

    private fun parseStatusPair(raw: String, defaultOngoing: Boolean = true): Pair<String, Boolean> {
        val s = raw.lowercase(Locale.ROOT)
        return when {
            s.contains("completed") || s.contains("tamat") || s.contains("finished") || s.contains("end") ->
                "Finished Airing" to false
            s.contains("upcoming") || s.contains("not yet") || s.contains("segera") ->
                "Not yet aired" to false
            s.contains("ongoing") || s.contains("airing") || s.contains("tayang") ->
                "Currently Airing" to true
            defaultOngoing -> "Currently Airing" to true
            else -> "" to false
        }
    }

    private fun parseCard(
        el: Element,
        forcedStatus: String? = null,
        forcedType: String? = null,
        popRank: Int = -1,
    ): Anime? {
        val wrap = el.selectFirst("div.bsux, div.bsx") ?: el
        val a = wrap.selectFirst("a[href]") ?: el.selectFirst("h2 a[href], h4 a[href], a[href]") ?: return null
        val href = a.attr("href").trim().ifEmpty { return null }
        if (href.contains("/genres/") || href.contains("/season/") || href.contains("/studio/")) return null

        val seriesPath = episodeToAnimePath(href)
        if (seriesPath == "/anime/") return null

        val rawTitle = a.attr("title").trim().ifEmpty { null }
            ?: wrap.selectFirst("div.bsuxtt h2, div.tt h2, div.tt h3, h2, h4")?.text()?.trim()?.ifEmpty { null }
            ?: wrap.selectFirst("div.tt")?.let { n -> n.ownText().trim().ifEmpty { n.text().trim() } }?.ifEmpty { null }
            ?: return null
        val title = cleanTitle(rawTitle).ifEmpty { return null }

        // Sampul: lewati ikon putar/placeholder; ambil gambar pertama yang punya URL nyata (termasuk lazy-load & wp.com).
        val cover = a.select("div.limit img, img[itemprop=image], img")
            .asSequence().map { imgAttr(it, mainUrl) }.firstOrNull { it.isNotEmpty() }
            ?: imgAttr(el.selectFirst("div.imgseries img"), mainUrl)

        val epText = wrap.selectFirst("div.bt div.ep, div.bt span.epx, .epx, .ep")?.text()?.trim().orEmpty()
        val epNum = DIGIT_RE.find(epText)?.groupValues?.getOrNull(1)?.toIntOrNull()

        val statusRaw = forcedStatus
            ?: wrap.selectFirst(".status, .bt .sb, span.sb")?.text()?.trim()
                ?.takeIf { it.isNotEmpty() }
            ?: epText
        val (status, airing) = parseStatusPair(statusRaw, defaultOngoing = true)

        val typeRaw = forcedType
            ?: wrap.selectFirst(".typez, .bt .type, span.type")?.text()?.trim().orEmpty()
        val type = normalizeType(typeRaw)

        val scoreText = wrap.selectFirst("div.rating i, .rating i, .scr, .numscore, .upscore .scr")?.text()?.trim()?.replace(',', '.').orEmpty()
        val score = Regex("""\d+(?:\.\d+)?""").find(scoreText)?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

        return Anime(
            id = stableId(ID_OFFSET, seriesPath),
            title = title,
            cover = cover,
            score = score,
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
        selector: String = "article.bsu, article.bs",
        forcedStatus: String? = null,
        forcedType: String? = null,
        ranked: Boolean = false,
    ): List<Anime> {
        val els = doc.select(selector).ifEmpty { doc.select("article.bs, article.bsu, .serieslist li") }
        return els.mapIndexedNotNull { idx, el ->
            parseCard(el, forcedStatus = forcedStatus, forcedType = forcedType, popRank = if (ranked) idx else -1)
        }.distinctBy { it.id }
    }

    private fun hasNextPage(doc: Document, itemCount: Int): Boolean {
        if (doc.selectFirst(".hpage a.r, .pagination a.next, a.next.page-numbers, .nav-links a.next") != null) return true
        if (doc.selectFirst(".hpage, .pagination, .page-numbers") != null) return false
        return itemCount >= 12
    }

    // ---------------------------------------------------------------- Katalog

    override suspend fun getHot(): List<Anime> {
        ensureMainUrl()
        val popDoc = runCatching { SourceHttp.doc("$mainUrl/anime/?status=ongoing&order=popular") }.getOrNull()
        val fromArchive = popDoc?.let { parseCards(it, ranked = true) }.orEmpty()
        if (fromArchive.isNotEmpty()) return fromArchive.take(10)

        val homeDoc = SourceHttp.doc("$mainUrl/")
        val sidebarPop = homeDoc.select(".serieslist.pop li, .wpop-items li")
            .mapIndexedNotNull { idx, li -> parseCard(li, popRank = idx) }
            .distinctBy { it.id }
        if (sidebarPop.isNotEmpty()) return sidebarPop.take(10)
        return parseCards(homeDoc, ranked = true).take(10)
    }

    override suspend fun latestPage(page: Int): AnimePage {
        ensureMainUrl()
        val url = if (page <= 1) "$mainUrl/" else "$mainUrl/page/$page/"
        val doc = SourceHttp.doc(url)
        val primary = doc.select("div.bixbox div.listupd.excstf article.bsu, div.excstf article.bsu, article.bsu")
        val items = if (primary.isNotEmpty()) {
            primary.mapNotNull { parseCard(it) }.distinctBy { it.id }
        } else {
            parseCards(doc)
        }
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
            val items = parseCards(doc)
            if (items.isNotEmpty()) return AnimePage(items, hasNextPage(doc, items.size))
        }
        return queryArchivePage(page = page, params = "genre[]=$slug&order=update")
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
        // Kuronime memakai paginasi berbasis path (tema WordPress): /anime/page/2/. Parameter "?page=2" DIABAIKAN
        // dan justru mengembalikan halaman 1 lagi — itu sebabnya "Muat lagi" dulu mentok di item yang sama.
        val url = if (p <= 1) "$mainUrl/anime/?$params" else "$mainUrl/anime/page/$p/?$params"
        val doc = runCatching { SourceHttp.doc(url) }.getOrNull() ?: return AnimePage(emptyList(), false)
        val items = parseCards(doc, forcedStatus = forcedStatus, forcedType = forcedType, ranked = ranked)
        return AnimePage(items, items.isNotEmpty() && hasNextPage(doc, items.size))
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage {
        if (b.kind == "season" && b.sort == "new" && b.status.isEmpty() && b.minScore == 0 && b.year == 0) {
            return latestPage(page)
        }
        if (b.kind == "genre" && b.sort == "new" && b.status.isEmpty() && b.minScore == 0 && b.year == 0) {
            val name = GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty()
            return genrePage(name, page)
        }
        val order = when (b.sort) {
            "pop", "score" -> "popular"
            "az" -> "title"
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
            return queryArchivePage(
                page = page,
                params = params,
                forcedType = type.takeIf { it.isNotEmpty() },
                ranked = true,
            )
        }
        val enc = URLEncoder.encode(q, "UTF-8")
        val url = if (page <= 1) "$mainUrl/?s=$enc" else "$mainUrl/page/$page/?s=$enc"
        val doc = runCatching { SourceHttp.doc(url) }.getOrElse { err ->
            if (err is ApiError && err.status == 404) return AnimePage(emptyList(), false)
            throw err
        }
        val all = parseCards(doc)
        val filtered = if (type.isEmpty()) all else all.filter { it.type.isEmpty() || it.type.equals(type, ignoreCase = true) }
        return AnimePage(filtered, all.isNotEmpty() && hasNextPage(doc, all.size))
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
            val doc = SourceHttp.doc("$mainUrl/jadwal-rilis/")
            val grouped = HashMap<Int, MutableList<ScheduleItem>>()
            for (d in 0..DITUNDA) grouped[d] = ArrayList()

            val boxes = doc.select("div.bixbox.schedulepage, div.bixbox, div.sch_list, section")
            for (box in boxes) {
                val headText = box.selectFirst(".releases h3, .releases h2, .releases span, h3, h2")?.text().orEmpty()
                val day = parseScheduleHeading(headText) ?: continue
                val cards = box.select("div.bs, article.bs, article.bsu, li")
                for (card in cards) {
                    val baseAnime = parseCard(card, forcedStatus = "Ongoing") ?: continue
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
                val list = grouped[d].orEmpty().distinctBy { it.anime.id }
                result[d] = sortSchedule(list)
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
        val id = rawKey.trim().toIntOrNull() ?: throw ApiError("Anime tidak ditemukan di Kuronime.")
        val knownTitle = AnimeCache.get(id)?.title
            ?: Library.items?.firstOrNull { it.id == id }?.title
            ?: WatchHistory.entries.firstOrNull { it.animeId == id }?.title
        if (!knownTitle.isNullOrBlank()) {
            val hit = runCatching { search(knownTitle, 1).firstOrNull() }.getOrNull()
            if (hit != null && hit.sourceKey.isNotEmpty()) return hit.sourceKey
        }
        throw ApiError("Anime lama ini perlu dicari ulang di Kuronime.")
    }

    /** Baca nilai baris info detail: `div.infodetail li > b` (markup kuronime.sbs) lalu `.spe`/`.infox` span "Label: nilai". */
    private fun infoValueRaw(doc: Document, vararg labels: String): String {
        for (li in doc.select("div.infodetail li")) {
            val b = li.selectFirst("b") ?: continue
            val label = b.text().trim().trimEnd(':', '：').trim()
            if (labels.none { label.equals(it, ignoreCase = true) }) continue
            val clone = li.clone()
            clone.selectFirst("b")?.remove()
            val txt = clone.text().trim().trimStart(':', '：').trim()
            if (txt.isNotEmpty()) return txt
        }
        for (lb in labels) {
            val el = doc.selectFirst(".spe span:contains($lb), .info-content .spe span:contains($lb), .infox span:contains($lb)") ?: continue
            val txt = el.text().trim()
            val value = if (txt.contains(':')) txt.substringAfter(':').trim()
            else txt.replace(Regex("(?i)^${Regex.escape(lb)}\\s*"), "").trim()
            if (value.isNotEmpty()) return value
        }
        return ""
    }

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        val effectiveKey = if (sourceKey.trim().all { it.isDigit() } && sourceKey.isNotBlank()) {
            resolveLegacyNumericKey(sourceKey)
        } else {
            sourceKey
        }
        val normalizedPath = episodeToAnimePath(effectiveKey)
        val now = System.currentTimeMillis()
        detailCache[normalizedPath]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }

        ensureMainUrl()
        var seriesPath = normalizedPath
        var doc = try {
            SourceHttp.doc(mainUrl + seriesPath)
        } catch (e: ApiError) {
            if (e.status == 404 && !effectiveKey.contains("/anime/")) {
                val epDoc = SourceHttp.doc(onCurrentDomain(effectiveKey))
                val seriesLink = epDoc.selectFirst("a[href*=/anime/]")?.attr("href")
                if (!seriesLink.isNullOrBlank()) {
                    seriesPath = episodeToAnimePath(seriesLink)
                    SourceHttp.doc(mainUrl + seriesPath)
                } else {
                    epDoc
                }
            } else {
                throw e
            }
        }

        // Bila halaman awal ternyata halaman episode, ikuti tautan seri `/anime/<slug>/` jika tersedia.
        if (doc.selectFirst("div.bixbox ul li a[href*=nonton-], .eplister ul li a") == null) {
            val seriesLink = doc.selectFirst(".ts-breadcrumb a[href*=/anime/], .breadcrumb a[href*=/anime/], .nvs a[href*=/anime/]")?.attr("href")
            if (!seriesLink.isNullOrBlank()) {
                val targetPath = episodeToAnimePath(seriesLink)
                if (targetPath != seriesPath && targetPath != "/anime/") {
                    runCatching { SourceHttp.doc(mainUrl + targetPath) }.getOrNull()?.let {
                        seriesPath = targetPath
                        doc = it
                    }
                }
            }
        }

        val rawTitle = doc.selectFirst("h1.entry-title, .infox h1, h1")?.text()?.trim()
            ?: throw ApiError("Judul anime tidak ditemukan.")
        val title = cleanTitle(rawTitle).ifEmpty { rawTitle }

        val alt = doc.selectFirst(".alter, .infox span.alter")?.text()?.trim()?.takeIf { it.isNotEmpty() }
            ?: infoValueRaw(doc, "Judul Alternatif", "Synonyms", "English", "Japanese").takeIf { it.isNotEmpty() }
            ?: ""

        val coverImg = doc.selectFirst("div.ime img, div.thumb img, .thumbook img, div.infodetail img")
        val cover = imgAttr(coverImg, mainUrl).ifEmpty {
            doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()?.let { fixUrl(mainUrl, it) }.orEmpty()
        }

        val synopsisParagraphs = doc.select("div.synp p, div.desc p, div.entry-content p")
            .map { it.text().trim() }
            .filter { it.isNotEmpty() }
        val synopsis = if (synopsisParagraphs.isNotEmpty()) {
            synopsisParagraphs.joinToString("\n\n")
        } else {
            doc.selectFirst("div.synp, div.desc, meta[name=description]")?.let {
                if (it.tagName().equals("meta", true)) it.attr("content").trim() else it.text().trim()
            }.orEmpty()
        }

        // Genre: hanya dari kontainer info (hindari menu "Genres"/"Daftar Genre" di navigasi).
        val genres = doc.select(
            "div.genxed a, div.infodetail a[href*=/genres/], div.infox a[href*=/genres/], div.spe a[href*=/genres/]",
        )
            .map { it.text().trim() }
            .filter { it.isNotBlank() && it.lowercase(Locale.ROOT) !in GENERIC_GENRES }
            .distinct()

        fun speValue(vararg labels: String): String = infoValueRaw(doc, *labels)

        val statusRaw = speValue("Status")
        val (status, airing) = parseStatusPair(statusRaw, defaultOngoing = false)

        val type = normalizeType(speValue("Tipe", "Type").ifEmpty { doc.selectFirst(".typez")?.text().orEmpty() })
        val duration = speValue("Durasi", "Duration")
        val studios = doc.select("div.infodetail a[href*=/studio/], .spe span:contains(Studio) a")
            .map { it.text().trim() }.filter { it.isNotEmpty() }
            .ifEmpty { speValue("Studio").split(',').map { it.trim() }.filter { it.isNotEmpty() } }

        val seasonRaw = speValue("Season", "Musim")
        val season = when {
            seasonRaw.contains("winter", true) -> "winter"
            seasonRaw.contains("spring", true) -> "spring"
            seasonRaw.contains("summer", true) -> "summer"
            seasonRaw.contains("fall", true) || seasonRaw.contains("autumn", true) -> "fall"
            else -> ""
        }

        val releasedRaw = speValue("Released on", "Dirilis", "Rilis", "Released", "Tayang")
        val year = YEAR_RE.find("$seasonRaw $releasedRaw")?.groupValues?.getOrNull(1)?.toIntOrNull()
        val fromIso = parseLooseDateIso(releasedRaw.substringBefore(" to ").substringBefore(" s/d ").trim())

        val scoreRaw = (doc.selectFirst("meta[itemprop=ratingValue]")?.attr("content")
            ?: doc.selectFirst(".rating strong, .numscore, .upscore .scr")?.text()).orEmpty().replace(',', '.')
        val score = Regex("""\d+(?:\.\d+)?""").find(scoreRaw)?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

        val plannedEps = DIGIT_RE.find(speValue("Jumlah Episode", "Total Episode", "Episode", "Episodes"))?.value?.toIntOrNull()

        // Daftar episode
        class RawEp(val href: String, val num: Int?, val title: String, val aired: String, val thumb: String)
        val rawEpNodes = doc.select("div.bixbox.bxcl ul li, .eplister ul li, div.bixbox ul li")
        val parsedRaw = rawEpNodes.mapNotNull { li ->
            val a = li.selectFirst("a[href*=nonton-]")
                ?: li.selectFirst(".lchx a[href], .eps a[href], .epl-num ~ a[href]")
                ?: (if (li.parent()?.parent()?.hasClass("eplister") == true) li.selectFirst("a[href]") else null)
                ?: return@mapNotNull null
            val href = a.attr("href").trim().ifEmpty { return@mapNotNull null }
            if (href.contains("/genres/") || href.contains("/anime/") || href.contains("/season/") || href.contains("/studio/")) {
                return@mapNotNull null
            }
            val epPath = canonicalPath(fixUrl(mainUrl, href))
            val numCandidate = li.selectFirst(".eps a, .epl-num")?.text()?.trim().orEmpty().ifEmpty { a.text().trim() }
            val epNum = Regex("""(?:Episode|Eps?)\s*(\d+)""", RegexOption.IGNORE_CASE).find(numCandidate)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("""^\s*(\d+)\b""").find(numCandidate)?.groupValues?.getOrNull(1)?.toIntOrNull()
                ?: Regex("""episode-(\d+)""", RegexOption.IGNORE_CASE).find(href)?.groupValues?.getOrNull(1)?.toIntOrNull()

            val epTitleRaw = li.selectFirst(".epl-title, .lchx a")?.text()?.trim().orEmpty().ifEmpty { a.text().trim() }
            val dateRaw = li.selectFirst(".epl-date, .date, span.time")?.text()?.trim().orEmpty()
            val thumb = imgAttr(li.selectFirst("img"), mainUrl)
            RawEp(epPath, epNum, cleanTitle(epTitleRaw), parseLooseDateIso(dateRaw), thumb)
        }.distinctBy { it.href }

        // Urutkan episode dari terlama (1) ke terbaru (N).
        val orderedRaw = if (parsedRaw.size >= 2) {
            val firstNum = parsedRaw.first().num
            val lastNum = parsedRaw.last().num
            when {
                parsedRaw.all { it.num != null } -> parsedRaw.sortedBy { it.num }
                firstNum != null && lastNum != null && firstNum > lastNum -> parsedRaw.asReversed()
                else -> parsedRaw.asReversed()
            }
        } else {
            parsedRaw
        }

        val cleanOneBased = orderedRaw.isNotEmpty() &&
            orderedRaw.all { it.num != null && it.num >= 1 } &&
            orderedRaw.map { it.num!! }.distinct().size == orderedRaw.size &&
            orderedRaw.first().num == 1 &&
            orderedRaw.last().num == orderedRaw.size

        val thumbsMap = HashMap<Int, String>()
        val episodes: List<EpInfo> = if (orderedRaw.isNotEmpty()) {
            orderedRaw.mapIndexed { idx, r ->
                val n = if (cleanOneBased) r.num!! else idx + 1
                val displayTitle = when {
                    !cleanOneBased && r.num != null && r.num != n ->
                        if (r.title.isNotEmpty() && !r.title.contains("${r.num}")) "Ep. ${r.num} · ${r.title}" else "Ep. ${r.num}"
                    r.title.isNotEmpty() -> r.title
                    else -> "Episode $n"
                }
                if (r.thumb.isNotEmpty()) thumbsMap[n] = r.thumb
                EpInfo(n = n, title = displayTitle, aired = r.aired, filler = false, key = r.href)
            }
        } else {
            // Cadangan Movie satu halaman atau tombol nonton tunggal.
            val singleEpHref = doc.selectFirst("a[href*=nonton-]")?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
            if (singleEpHref != null) {
                listOf(EpInfo(1, title, fromIso, false, key = canonicalPath(fixUrl(mainUrl, singleEpHref))))
            } else if (doc.selectFirst("#pembed, #play-asu, .soraddl, select.mirror") != null) {
                listOf(EpInfo(1, title, fromIso, false, key = canonicalPath(doc.location().ifBlank { mainUrl + seriesPath })))
            } else {
                emptyList()
            }
        }

        val animeId = stableId(ID_OFFSET, seriesPath)
        val effectiveStatus = status.ifEmpty { if (airing) "Currently Airing" else if (episodes.isNotEmpty() && type == "Movie") "Finished Airing" else "Currently Airing" }
        val effectiveAiring = if (status.isEmpty()) effectiveStatus == "Currently Airing" else airing
        val effectiveEps = if (episodes.isNotEmpty()) episodes.size else plannedEps

        val anime = Anime(
            id = animeId,
            title = title,
            alt = alt,
            cover = cover,
            score = score,
            eps = effectiveEps,
            status = effectiveStatus,
            airing = effectiveAiring,
            type = type.ifEmpty { "TV" },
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

        val related = doc.select(
            ".relat article.bs, .relat article.bsu, " +
                "div.bixbox:has(h3:contains(Rekomendasi), h3:contains(Related), h2:contains(Rekomendasi)) article.bs, " +
                "div.bixbox:has(h3:contains(Rekomendasi), h3:contains(Related), h2:contains(Rekomendasi)) article.bsu",
        ).mapNotNull { parseCard(it) }
            .filter { it.id != animeId }
            .distinctBy { it.id }
            .take(12)

        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, episodes), thumbsMap, related)
        detailCache[seriesPath] = cached
        if (normalizedPath != seriesPath) detailCache[normalizedPath] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadParsedDetail(sourceKey).detail

    override suspend fun getInfo(sourceKey: String): Anime = loadParsedDetail(sourceKey).detail.anime

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadParsedDetail(sourceKey).detail.episodes

    override suspend fun episodeThumbs(sourceKey: String): Map<Int, String> = loadParsedDetail(sourceKey).thumbs

    override suspend fun related(sourceKey: String): List<Anime> = loadParsedDetail(sourceKey).related

    // ---------------------------------------------------------------- Stream

    private suspend fun resolveEpisodeUrl(episodeKey: String): String {
        if (episodeKey.contains('|')) {
            val parts = episodeKey.split('|')
            val seriesKey = parts.getOrNull(1).orEmpty()
            val epNum = parts.getOrNull(2)?.toIntOrNull() ?: 1
            val eps = getEpisodes(seriesKey)
            val matched = eps.firstOrNull { it.n == epNum } ?: eps.getOrNull(epNum - 1)
                ?: throw ApiError("Episode $epNum belum tersedia di Kuronime.")
            return onCurrentDomain(matched.key)
        }
        return onCurrentDomain(episodeKey)
    }

    private fun detectQualityHint(a: Element): String {
        val own = QUALITY_RE.find(a.text())?.groupValues?.get(1)
        if (own != null) return own.lowercase(Locale.ROOT)
        var p: Element? = a.parent()
        repeat(3) {
            if (p == null) return@repeat
            val strong = p?.selectFirst("strong, b, span.q")?.text().orEmpty()
            QUALITY_RE.find(strong)?.groupValues?.get(1)?.let { return it.lowercase(Locale.ROOT) }
            QUALITY_RE.find(p?.ownText().orEmpty())?.groupValues?.get(1)?.let { return it.lowercase(Locale.ROOT) }
            p = p?.parent()
        }
        return ""
    }

    private fun qualityRank(q: String): Int = when (q.lowercase(Locale.ROOT)) {
        "2160p" -> 2160
        "1440p" -> 1440
        "1080p" -> 1080
        "720p" -> 720
        "480p" -> 480
        "360p" -> 360
        "240p" -> 240
        else -> 500
    }

    // ---------------------------------------------------------------- Mirror AJAX (pintar.js: anon API + AES)

    private class KuronimeSources(
        val embed: JsonObject?,
        val download: JsonObject?,
        val filelions: String?,
        val blog: String?,
        val vip: String?,
    )

    private fun hexToBytes(hex: String): ByteArray {
        val h = hex.trim()
        if (h.length < 2) return ByteArray(0)
        val n = h.length / 2
        val out = ByteArray(n)
        for (i in 0 until n) {
            val hi = Character.digit(h[i * 2], 16)
            val lo = Character.digit(h[i * 2 + 1], 16)
            if (hi < 0 || lo < 0) return ByteArray(0)
            out[i] = ((hi shl 4) or lo).toByte()
        }
        return out
    }

    /** EVP_BytesToKey (MD5, 1 iterasi) seperti CryptoJS: cukup [keyLen] byte pertama. */
    private fun evpBytesToKey(password: ByteArray, salt: ByteArray?, keyLen: Int): ByteArray {
        val out = ByteArray(keyLen)
        var produced = 0
        var prev = ByteArray(0)
        while (produced < keyLen) {
            val md = MessageDigest.getInstance("MD5")
            md.update(prev); md.update(password); if (salt != null) md.update(salt)
            prev = md.digest()
            val n = minOf(prev.size, keyLen - produced)
            System.arraycopy(prev, 0, out, produced, n)
            produced += n
        }
        return out
    }

    /** AES-256-CBC + PKCS7: kunci/iv dari passphrase+salt, iv eksplisit (hex) bila ada. */
    private fun aesDecrypt(ctB64: String, ivHex: String?, saltHex: String?): String? = runCatching {
        val salt = saltHex?.takeIf { it.isNotBlank() }?.let { hexToBytes(it) }?.takeIf { it.isNotEmpty() }
        val derived = evpBytesToKey(PASS_PHRASE.toByteArray(Charsets.UTF_8), salt, 48)
        val key = derived.copyOfRange(0, 32)
        val iv = ivHex?.takeIf { it.isNotBlank() }?.let { hexToBytes(it) }?.takeIf { it.size == 16 }
            ?: derived.copyOfRange(32, 48)
        val cipher = Cipher.getInstance("AES/CBC/PKCS5Padding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(key, "AES"), IvParameterSpec(iv))
        String(cipher.doFinal(Base64.getDecoder().decode(ctB64)), Charsets.UTF_8)
    }.getOrNull()

    private suspend fun fetchSources(pageUrl: String, doc: Document): KuronimeSources? {
        val token = doc.select("script").asSequence()
            .mapNotNull { TOKEN_RE.find(it.data())?.groupValues?.getOrNull(1) }
            .firstOrNull()
            ?: TOKEN_RE.find(doc.html())?.groupValues?.getOrNull(1)
            ?: return null
        val body = """{"id":"${token.replace("\\", "\\\\").replace("\"", "\\\"")}"}"""
        val resp = runCatching {
            SourceHttp.postJson(
                SOURCES_API, body,
                mapOf("Referer" to pageUrl, "Origin" to mainUrl, "X-Requested-With" to "XMLHttpRequest"),
            )
        }.getOrNull() ?: return null
        val root = runCatching { Json.parseToJsonElement(resp) as? JsonObject }.getOrNull() ?: return null
        val status = ((root["status"] as? JsonPrimitive)?.contentOrNull ?: (root["statusCode"] as? JsonPrimitive)?.contentOrNull)?.toIntOrNull()
        val blog = (root["blog"] as? JsonPrimitive)?.contentOrNull
        val vip = (root["src"] as? JsonPrimitive)?.contentOrNull
        if (status != null && status != 200) return null
        val mirrorB64 = (root["mirror"] as? JsonPrimitive)?.contentOrNull ?: return KuronimeSources(null, null, null, blog, vip)
        val env = runCatching {
            Json.parseToJsonElement(String(Base64.getDecoder().decode(mirrorB64), Charsets.UTF_8)) as? JsonObject
        }.getOrNull() ?: return KuronimeSources(null, null, null, blog, vip)
        val ct = (env["ct"] as? JsonPrimitive)?.contentOrNull ?: return KuronimeSources(null, null, null, blog, vip)
        val iv = (env["iv"] as? JsonPrimitive)?.contentOrNull
        val salt = (env["s"] as? JsonPrimitive)?.contentOrNull
        val plain = aesDecrypt(ct, iv, salt) ?: return KuronimeSources(null, null, null, blog, vip)
        val mj = runCatching { Json.parseToJsonElement(plain) as? JsonObject }.getOrNull()
            ?: return KuronimeSources(null, null, null, blog, vip)
        return KuronimeSources(
            embed = mj["embed"] as? JsonObject,
            download = mj["download"] as? JsonObject,
            filelions = (mj["filelions"] as? JsonPrimitive)?.contentOrNull?.takeIf { it.startsWith("http", true) },
            blog = blog,
            vip = vip,
        )
    }

    private fun pixelDrainStreams(src: KuronimeSources): List<VideoStream> {
        val out = ArrayList<VideoStream>()
        for (groups in listOf(src.embed, src.download)) {
            groups ?: continue
            for ((groupName, groupEl) in groups) {
                val group = groupEl as? JsonObject ?: continue
                for ((name, urlEl) in group) {
                    val url = (urlEl as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                    if (url.isEmpty() || !"$groupName $name $url".contains("pixeldrain", ignoreCase = true)) continue
                    val pdId = PIXELDRAIN_RE.find(url)?.groupValues?.getOrNull(1) ?: continue
                    val q = QUALITY_RE.find("$groupName $name")?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()
                    out += VideoStream(
                        serverName = "PixelDrain",
                        quality = q.ifEmpty { "Otomatis" },
                        url = "https://pixeldrain.com/api/file/$pdId",
                        headers = mapOf("Referer" to "https://pixeldrain.com/"),
                        isEmbed = false,
                    )
                }
            }
        }
        return out.distinctBy { it.url }
    }

    private fun embedStreams(src: KuronimeSources, pageUrl: String): List<VideoStream> {
        val out = ArrayList<VideoStream>()
        fun add(label: String, q: String, url: String) {
            if (!url.startsWith("http", ignoreCase = true)) return
            if (out.size >= 8) return
            out += VideoStream(
                serverName = label.ifBlank { "Mirror" },
                quality = q.ifEmpty { "Otomatis" },
                url = url,
                headers = mapOf("Referer" to pageUrl),
                isEmbed = true,
            )
        }
        src.filelions?.let { add("Filelions", "", it) }
        src.embed?.forEach { (groupName, groupEl) ->
            val group = groupEl as? JsonObject ?: return@forEach
            group.forEach { (name, urlEl) ->
                val url = (urlEl as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
                if (url.contains("pixeldrain", ignoreCase = true)) return@forEach
                val q = QUALITY_RE.find(name)?.groupValues?.get(1)?.lowercase(Locale.ROOT).orEmpty()
                add(name.ifBlank { groupName }, q, url)
            }
        }
        src.blog?.takeIf { it.isNotBlank() }?.let { add("Kuronime VIP", "", BLOG_PLAYER + it) }
        src.vip?.let { add("Kuronime VIP", "", it) }
        return out.distinctBy { it.url }
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        ensureMainUrl()
        val pageUrl = resolveEpisodeUrl(episodeKey)
        val doc = SourceHttp.doc(pageUrl, mapOf("Referer" to "$mainUrl/"))

        val direct = ArrayList<VideoStream>()
        val krakenCandidates = ArrayList<Pair<String, String>>()

        doc.select("a[href]").forEach { a ->
            val href = a.attr("href").trim().ifEmpty { return@forEach }
            when {
                href.contains("pixeldrain.com", ignoreCase = true) -> {
                    val pdId = PIXELDRAIN_RE.find(href)?.groupValues?.getOrNull(1) ?: return@forEach
                    val q = detectQualityHint(a)
                    direct += VideoStream(
                        serverName = "PixelDrain",
                        quality = q.ifEmpty { "Otomatis" },
                        url = "https://pixeldrain.com/api/file/$pdId",
                        headers = mapOf("Referer" to "https://pixeldrain.com/"),
                        isEmbed = false,
                    )
                }
                href.contains("krakenfiles.com", ignoreCase = true) -> {
                    if (krakenCandidates.size < 6 && krakenCandidates.none { it.first == href }) {
                        krakenCandidates += href to detectQualityHint(a)
                    }
                }
            }
        }

        // Mirror AJAX (opsional; server VIP kadang sedang diperbaiki): PixelDrain & embed lain.
        val sources = runCatching { fetchSources(pageUrl, doc) }.getOrNull()
        if (sources != null) direct += pixelDrainStreams(sources)

        if (krakenCandidates.isNotEmpty()) {
            val kfStreams = coroutineScope {
                krakenCandidates.map { (kfHref, q) ->
                    async {
                        runCatching {
                            val kfDoc = SourceHttp.doc(kfHref, mapOf("Referer" to pageUrl))
                            val rawSrc = kfDoc.selectFirst("source[src*=krakencloud], source[type=video/mp4], video source[src], video[src]")
                                ?.attr("src")?.trim().orEmpty()
                            val videoUrl = fixUrl("https://krakenfiles.com", rawSrc)
                            if (videoUrl.startsWith("http", ignoreCase = true)) {
                                VideoStream(
                                    serverName = if (q.isNotEmpty()) "KrakenFiles $q" else "KrakenFiles",
                                    quality = q.ifEmpty { "Otomatis" },
                                    url = videoUrl,
                                    headers = mapOf("Referer" to kfHref),
                                    isEmbed = false,
                                )
                            } else {
                                null
                            }
                        }.getOrNull()
                    }
                }.awaitAll().filterNotNull()
            }
            direct += kfStreams
        }

        val sortedDirect = direct
            .distinctBy { it.url }
            .sortedByDescending { qualityRank(it.quality) }

        val embeds = sources?.let { embedStreams(it, pageUrl) }.orEmpty()

        val webFallback = VideoStream(
            serverName = "Kuronime Web",
            quality = "Otomatis",
            url = pageUrl,
            headers = mapOf("Referer" to "$mainUrl/"),
            isEmbed = true,
        )

        return sortedDirect + embeds + webFallback
    }
}
