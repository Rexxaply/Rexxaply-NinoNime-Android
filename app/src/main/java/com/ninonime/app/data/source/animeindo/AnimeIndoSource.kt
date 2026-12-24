package com.ninonime.app.data.source.animeindo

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
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber Anime cadangan NinoNime 3 (AnimeIndo). Kategori ANIME.
 * Hanya membaca HTML asli situs lewat [AnimeIndoParser]; label server di UI memakai "NinoNime 3 - ...".
 */
object AnimeIndoSource : VideoSource {
    override val sourceId = "nino3"
    override val name = "NinoNime 3"
    override val category = ContentCategory.ANIME

    const val BASE_URL = "https://anime-indo.lol"
    private const val ID_OFFSET = SourceRanges.NINO3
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

    private suspend fun fetchDoc(url: String): org.jsoup.nodes.Document =
        withTimeoutOrNull(IO_TIMEOUT_MS) { SourceHttp.doc(url, headers()) }
            ?: throw ApiError("NinoNime 3 tidak menjawab tepat waktu.")

    private suspend fun fetchDocQuiet(url: String): org.jsoup.nodes.Document? =
        runCatching { withTimeoutOrNull(IO_TIMEOUT_MS) { SourceHttp.doc(url, headers()) } }.getOrNull()

    private fun seriesPathFor(raw: String): String {
        val p = canonicalPath(raw)
        return if (p.startsWith("/anime/")) p else AnimeIndoParser.episodeToAnimePath(p)
    }

    private fun toAnime(card: AnimeIndoParser.Card): Anime {
        val path = seriesPathFor(card.path)
        return Anime(
            id = stableId(ID_OFFSET, path, SourceRanges.NINO_SPAN),
            title = card.title,
            cover = card.cover,
            eps = card.eps,
            type = "TV",
            category = ContentCategory.ANIME,
            sourceId = sourceId,
            sourceKey = path,
        )
    }

    override suspend fun getHot(): List<Anime> = getLatest(1).take(10)

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun latestPage(page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$baseUrl/" else "$baseUrl/page/$p/"
        val doc = fetchDoc(url)
        val items = AnimeIndoParser.parseHome(doc, baseUrl).map { toAnime(it) }.distinctBy { it.id }
        return AnimePage(items, items.isNotEmpty())
    }

    override suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    override suspend fun getCompleted(page: Int): List<Anime> = emptyList()

    override suspend fun getMovies(page: Int): List<Anime> {
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$baseUrl/movie/" else "$baseUrl/movie/page/$p/"
        val doc = fetchDocQuiet(url) ?: return emptyList()
        return AnimeIndoParser.parseMovies(doc, baseUrl).map { toAnime(it) }.distinctBy { it.id }
    }

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = emptyList()

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    override suspend fun browse(b: Browse, page: Int): AnimePage = when (b.kind) {
        "end" -> AnimePage(emptyList(), false)
        "movie" -> AnimePage(getMovies(page), false)
        else -> latestPage(page)
    }

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        if (q.isEmpty() || page > 1) return AnimePage(emptyList(), false)
        val enc = URLEncoder.encode(q, "UTF-8")
        val doc = fetchDoc("$baseUrl/search.php?q=$enc")
        var items = AnimeIndoParser.parseSearch(doc, baseUrl).map { toAnime(it) }.distinctBy { it.id }
        if (type.isNotEmpty()) items = items.filter { TitleNorm.matchesType(type, it.type, it.title) }
        return AnimePage(items, false)
    }

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        val path = seriesPathFor(sourceKey)
        val now = System.currentTimeMillis()
        detailCache[path]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }
        val doc = fetchDoc("$baseUrl$path")
        val d = AnimeIndoParser.parseDetail(doc, baseUrl, path)
        val title = d.title.ifBlank { throw ApiError("Judul anime tidak ditemukan di NinoNime 3.") }
        val eps = d.episodes.map { e ->
            val epPath = AnimeIndoParser.pathOf(baseUrl, e.href)
            EpInfo(
                n = e.number, title = e.title, aired = "", filler = false,
                key = epPath, noText = e.noText,
            )
        }
        val anime = Anime(
            id = stableId(ID_OFFSET, path, SourceRanges.NINO_SPAN),
            title = title,
            cover = d.cover,
            eps = eps.size.takeIf { it > 0 },
            status = if (eps.isNotEmpty()) "Currently Airing" else "",
            airing = eps.isNotEmpty(),
            type = "TV",
            genres = d.genres,
            synopsis = d.synopsis,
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
                ?: throw ApiError("Episode $epNum belum tersedia di NinoNime 3.")
            return matched.key
        }
        if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) {
            return AnimeIndoParser.pathOf(baseUrl, raw)
        }
        if (raw.startsWith("/")) return raw
        return "/$raw"
    }

    private fun qualityRank(q: String): Int = when (q.lowercase(java.util.Locale.ROOT)) {
        "2160p" -> 2160; "1440p" -> 1440; "1080p" -> 1080; "720p" -> 720
        "480p" -> 480; "360p" -> 360; "240p" -> 240; else -> 0
    }

    private suspend fun extractServer(server: AnimeIndoParser.Server): List<VideoStream> {
        val serverName = AnimeIndoParser.displayLabel(server.label)
        val url = server.url
        val directHost = AnimeIndoParser.isXtwap(url) || AnimeIndoParser.isMp4Upload(url)
        if (!directHost) {
            return listOf(VideoStream(serverName, "Web", url, mapOf("Referer" to "$baseUrl/"), isEmbed = true))
        }
        val html = withTimeoutOrNull(5_000) {
            SourceHttp.get(url, mapOf("Referer" to "$baseUrl/"))
        }.orEmpty()
        val origin = AnimeIndoParser.originOf(url)
        val streamHeaders = if (origin.isNotEmpty()) mapOf("Referer" to "$origin/") else mapOf("Referer" to "$baseUrl/")
        if (!AnimeIndoParser.isMp4Upload(url)) {
            val hls = AnimeIndoParser.xtwapHls(html, url)
            if (hls != null) {
                return listOf(VideoStream(serverName, "Auto", hls, streamHeaders, isEmbed = false, isHls = true))
            }
        }
        val mp4 = AnimeIndoParser.xtwapMp4(html)
        if (mp4 != null) {
            return listOf(
                VideoStream(serverName, AnimeIndoParser.qualityFromItag(mp4), mp4, streamHeaders, isEmbed = false),
            )
        }
        return listOf(VideoStream(serverName, "Web", url, mapOf("Referer" to "$baseUrl/"), isEmbed = true))
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val path = resolveEpisodePath(episodeKey)
        val pageUrl = if (path.startsWith("http://", true) || path.startsWith("https://", true)) path else "$baseUrl$path"
        val doc = fetchDoc(pageUrl)
        val servers = AnimeIndoParser.parseServers(doc, baseUrl)
        if (servers.isEmpty()) {
            return listOf(
                VideoStream("NinoNime 3 - Web", "Web", pageUrl, mapOf("Referer" to "$baseUrl/"), isEmbed = true),
            )
        }
        val list = coroutineScope {
            servers.map { s -> async { extractServer(s) } }.awaitAll().flatten()
        }
        return list.distinctBy { it.url }
            .sortedWith(compareBy({ it.isEmbed }, { -qualityRank(it.quality) }))
    }
}
