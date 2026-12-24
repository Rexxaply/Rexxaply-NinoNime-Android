package com.ninonime.app.data.source.mynimeku

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.TitleNorm
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.stableId
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber Anime cadangan NinoNime 4 (MyNimeku). Kategori ANIME.
 * Hanya membaca HTML asli situs lewat [MyNimekuParser]; label server di UI memakai "NinoNime 4 - ...".
 */
object MyNimekuSource : VideoSource {
    override val sourceId = "nino4"
    override val name = "NinoNime 4"
    override val category = ContentCategory.ANIME

    const val BASE_URL = "https://www.mynimeku.com"
    private const val ID_OFFSET = SourceRanges.NINO4
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val IO_TIMEOUT_MS = 6_000L

    @Volatile private var baseUrl = BASE_URL

    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean
        else if (clean.isEmpty()) baseUrl = BASE_URL
    }

    private class CachedDetail(val at: Long, val detail: ContentDetail)
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private fun headers(): Map<String, String> = mapOf("Referer" to "$baseUrl/")

    private const val SEARCH_TIMEOUT_MS = 10_000L

    private suspend fun fetchDoc(url: String, timeoutMs: Long = IO_TIMEOUT_MS): org.jsoup.nodes.Document =
        withTimeoutOrNull(timeoutMs) { SourceHttp.doc(url, headers()) }
            ?: throw ApiError("NinoNime 4 tidak menjawab tepat waktu.")

    private fun toAnime(card: MyNimekuParser.Card): Anime {
        val path = card.path
        return Anime(
            id = stableId(ID_OFFSET, path, SourceRanges.NINO_SPAN),
            title = card.title,
            cover = card.cover,
            eps = card.eps,
            status = card.status,
            airing = card.status == "Currently Airing",
            type = card.type,
            category = ContentCategory.ANIME,
            sourceId = sourceId,
            sourceKey = path,
        )
    }

    private fun parseCards(doc: org.jsoup.nodes.Document): List<Anime> =
        MyNimekuParser.parseCards(doc, baseUrl).map { toAnime(it) }.distinctBy { it.id }

    private fun hasNext(doc: org.jsoup.nodes.Document): Boolean =
        doc.selectFirst("link[rel=next], a[rel=next], a.next.page-numbers") != null ||
            doc.select("a.mynimeku-mix-feed__page-link").any {
                it.text().trim().equals("Next", ignoreCase = true) || it.attr("rel").equals("next", ignoreCase = true)
            }

    override suspend fun getHot(): List<Anime> = getLatest(1).take(10)

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun latestPage(page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$baseUrl/" else "$baseUrl/page/$p/"
        val doc = fetchDoc(url)
        return AnimePage(parseCards(doc), hasNext(doc))
    }

    override suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    override suspend fun getCompleted(page: Int): List<Anime> = emptyList()

    override suspend fun getMovies(page: Int): List<Anime> = emptyList()

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = emptyList()

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    /** Katalog BD NinoNime 4: `/full-list/mix/t:BD/` (+ `/page/<n>/`). Dipakai chip filter BD saat kolom cari kosong. */
    suspend fun bdCatalogPage(page: Int): AnimePage = typePage("BD", "", "", page)

    /** Katalog satu jenis: `/full-list/mix/t:OVA~s:completed~o:popular/`. Judul bergenre Hentai di sana (cukup banyak di OVA) tidak diikutkan. */
    suspend fun typePage(type: String, status: String, sort: String, page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        val url = "$baseUrl/full-list/mix/${MyNimekuParser.mixPath(type, status, sort)}/" + if (p <= 1) "" else "page/$p/"
        val doc = try { fetchDoc(url, SEARCH_TIMEOUT_MS) } catch (e: ApiError) { if (e.status == 404) return AnimePage(emptyList(), false) else throw e }
        val items = MyNimekuParser.parseCards(doc, baseUrl).map { toAnime(it) }.distinctBy { it.id }
        return AnimePage(items.filter { TitleNorm.matchesType(type, it.type, it.title) }, hasNext(doc))
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage = when (b.kind) {
        "end", "movie" -> AnimePage(emptyList(), false)
        "bd", "BD" -> bdCatalogPage(page)
        else -> latestPage(page)
    }

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        val p = page.coerceAtLeast(1)
        val enc = URLEncoder.encode(q, "UTF-8").replace("%20", "+")
        val url = if (p <= 1) "$baseUrl/search/$enc/" else "$baseUrl/search/$enc/page/$p/"
        val doc = fetchDoc(url, SEARCH_TIMEOUT_MS)
        var items = parseCards(doc)
        if (type.isNotEmpty()) items = items.filter { TitleNorm.matchesType(type, it.type, it.title) }
        return AnimePage(items, hasNext(doc))
    }

    private fun seriesPathOf(raw: String): String {
        val clean = raw.trim()
        if (clean.startsWith("/series/") && clean.endsWith("/")) return clean
        val p = if (clean.startsWith("http://", true) || clean.startsWith("https://", true)) {
            MyNimekuParser.pathOf(baseUrl, clean)
        } else {
            val path = canonicalPath(clean)
            if (path.startsWith("/series/")) path else "/series/" + clean.trim('/') + "/"
        }
        return if (p.startsWith("/series/")) p else "/series/" + p.trim('/') + "/"
    }

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        val path = seriesPathOf(sourceKey)
        val now = System.currentTimeMillis()
        detailCache[path]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }
        val doc = fetchDoc("$baseUrl$path")
        val d = MyNimekuParser.parseDetail(doc, baseUrl, path)
        val title = d.title.ifBlank { throw ApiError("Judul anime tidak ditemukan di NinoNime 4.") }
        if (d.hentai) throw ApiError("Anime Hentai tidak ditampilkan di NinoNime 4.")
        val eps = d.episodes.map { e ->
            val epPath = MyNimekuParser.pathOf(baseUrl, e.href)
            EpInfo(
                n = e.number, title = e.title, aired = "", filler = false,
                key = epPath, noText = e.noText,
            )
        }
        val effectiveStatus = d.status.ifEmpty { if (d.airing) "Currently Airing" else "Finished Airing" }
        val anime = Anime(
            id = stableId(ID_OFFSET, path, SourceRanges.NINO_SPAN),
            title = title,
            alt = d.alt,
            cover = d.cover,
            score = d.score,
            eps = eps.size.takeIf { it > 0 },
            status = effectiveStatus,
            airing = d.airing,
            type = d.type.ifEmpty { "TV" },
            year = d.year,
            season = d.season,
            duration = d.duration,
            studios = d.studios,
            genres = d.genres,
            synopsis = d.synopsis,
            from = d.from,
            category = ContentCategory.ANIME,
            sourceId = sourceId,
            sourceKey = path,
        )
        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, eps))
        detailCache[path] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadParsedDetail(sourceKey).detail

    override suspend fun getInfo(sourceKey: String): Anime = loadParsedDetail(sourceKey).detail.anime

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadParsedDetail(sourceKey).detail.episodes

    private suspend fun resolveEpisodePath(episodeKey: String): String {
        val raw = episodeKey.trim()
        if (raw.contains('|')) {
            val parts = raw.split('|')
            val seriesKey = parts.getOrNull(1).orEmpty()
            val epNum = parts.getOrNull(2)?.toIntOrNull() ?: 1
            val eps = getEpisodes(seriesKey)
            val matched = eps.firstOrNull { it.n == epNum } ?: eps.getOrNull(epNum - 1)
                ?: throw ApiError("Episode $epNum belum tersedia di NinoNime 4.")
            return matched.key
        }
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
            return MyNimekuParser.pathOf(baseUrl, raw)
        }
        if (raw.startsWith("/")) return raw
        return "/$raw"
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val path = resolveEpisodePath(episodeKey)
        val pageUrl = if (path.startsWith("http://", true) || path.startsWith("https://", true)) path else "$baseUrl$path"
        val doc = fetchDoc(pageUrl)
        val ref = mapOf("Referer" to "$baseUrl/")
        return MyNimekuParser.parseStreamServers(doc, baseUrl).map { s ->
            VideoStream(
                serverName = s.serverName,
                quality = s.quality,
                url = s.url,
                headers = ref,
                isEmbed = false,
            )
        }.distinctBy { it.url }
    }
}
