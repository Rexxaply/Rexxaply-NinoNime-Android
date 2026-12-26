package com.ninonime.app.data.source.alqanime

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
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.fixUrl
import com.ninonime.app.data.source.nekopoi.OuoBypass
import com.ninonime.app.data.source.nekopoi.OuoNet
import com.ninonime.app.data.source.samehadaku.MediaFire
import com.ninonime.app.data.source.stableId
import com.ninonime.app.data.source.unpackJs
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber Anime Alqanime (`https://alqanime.net`) dengan nama tampilan **NinoNime 5**. Kategori ANIME.
 *
 * Halaman detail memuat blok unduhan per episode/blok rentang. Semua tautan disimpan mentah (termasuk ouo.io yang tetap
 * dibuka lewat [OuoBypass]) dan baru diselesaikan saat episode diputar. Hoster dipilih per resolusi dengan prioritas
 * MediaFire → PixelDrain → GoFile → AceFile → Krakenfiles. Genre Hentong/Hentai tidak pernah tampil di katalog reguler;
 * judul Erotica/Ecchi tetap tampil normal.
 */
object AlqanimeSource : VideoSource {
    override val sourceId = "alqanime"
    override val name = AlqanimeHosters.SERVER_NAME
    override val category = ContentCategory.ANIME

    const val DEFAULT_BASE_URL = "https://alqanime.net"
    const val BASE_URL = DEFAULT_BASE_URL
    private const val ID_OFFSET = SourceRanges.ALQANIME
    private const val MF_API = "https://www.mediafire.com/api/1.5/folder/get_content.php"
    private const val PIXELDRAIN_LIST_API = "https://pixeldrain.com/api/list/"
    private const val GOFILE_ACCOUNTS_API = "https://api.gofile.io/accounts"
    private const val GOFILE_CONTENTS_API = "https://api.gofile.io/contents/"

    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val FOLDER_CACHE_MS = 5 * 60 * 1000L
    private const val DIRECT_CACHE_MS = 10 * 60 * 1000L
    private const val OUO_CACHE_MS = 30 * 60 * 1000L
    private const val HENTONG_CACHE_MS = 10 * 60 * 1000L
    private const val IO_TIMEOUT_MS = 10_000L
    private const val MF_TIMEOUT_MS = 8_000L
    private const val OUO_TIMEOUT_MS = 12_000L
    private const val MAX_FOLDER_CHUNKS = 30
    private const val HENTONG_MAX_PAGES = 12
    // Halaman MediaFire harus diminta dengan UA desktop: UA Android mendapat halaman mobile yang tombol unduhnya
    // (a#downloadButton) hanya menunjuk ke halaman file www.mediafire.com, bukan ke host download*.mediafire.com.
    private const val MF_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"

    @Volatile private var baseUrl = DEFAULT_BASE_URL
    @Volatile private var enabled = true

    private val hentongMutex = Mutex()
    private val goFileMutex = Mutex()
    @Volatile private var hentongAt = 0L
    @Volatile private var hentongSet: Set<String> = emptySet()
    private val hentongExtra = ConcurrentHashMap.newKeySet<String>()
    @Volatile private var goFileTokenValue: String = ""

    private val pageHeaders get() = mapOf("Referer" to "$baseUrl/")
    private val mfHeaders = mapOf("User-Agent" to MF_UA, "Referer" to "https://www.mediafire.com/")
    private val pixelDrainHeaders = mapOf(
        "User-Agent" to SourceHttp.UA,
        "Referer" to "https://pixeldrain.com/",
        "Origin" to "https://pixeldrain.com",
    )
    private val gdriveHeaders get() = AlqanimeHosters.gdriveHeaders

    private class CachedDetail(val at: Long, val detail: ContentDetail, val parsed: AlqanimeParser.Detail)
    private class CachedFolder(val at: Long, val files: List<AlqanimeParser.FolderFile>)
    private class CachedRemoteFiles(val at: Long, val files: List<AlqanimeHosters.RemoteFile>)
    private class CachedDirect(val at: Long, val url: String)
    private class CachedOuo(val at: Long, val url: String)

    private data class Resolved(
        val quality: String,
        val url: String,
        val fileName: String = "",
        val isHls: Boolean = false,
        val headers: Map<String, String> = emptyMap(),
        val hoster: AlqanimeHosters.Hoster,
        val embedUrl: String = "",
    )

    private data class EmbedFallback(
        val url: String,
        val quality: String,
        val headers: Map<String, String>,
        val hoster: AlqanimeHosters.Hoster,
    )

    private data class Resolution(
        val direct: List<Resolved>,
        val embeds: List<EmbedFallback>,
        val errors: List<String> = emptyList(),
    )

    private data class ExpandResult(val target: AlqanimeParser.Target?, val error: String = "")
    private data class FolderLoad(val files: List<AlqanimeParser.FolderFile>, val ok: Boolean)
    private data class BatchResolve(val files: List<BatchFile>, val error: String = "")

    /** Satu berkas arsip Batch yang siap diunduh langsung (alamat + header + nama). */
    data class BatchFile(
        val quality: String,
        val hoster: AlqanimeHosters.Hoster,
        val name: String,
        val url: String,
        val headers: Map<String, String> = emptyMap(),
        val size: Long = 0L,
        val block: Int = 0,
    )

    private val detailCache = ConcurrentHashMap<String, CachedDetail>()
    private val folderCache = ConcurrentHashMap<String, CachedFolder>()
    private val pixelDrainCache = ConcurrentHashMap<String, CachedRemoteFiles>()
    private val goFileCache = ConcurrentHashMap<String, CachedRemoteFiles>()
    private val directCache = ConcurrentHashMap<String, CachedDirect>()
    private val ouoCache = ConcurrentHashMap<String, CachedOuo>()

    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean
        else if (clean.isEmpty()) baseUrl = DEFAULT_BASE_URL
    }

    fun useEnabled(on: Boolean) {
        enabled = on
    }

    fun isEnabled(): Boolean = enabled

    private fun requireEnabled() {
        if (!enabled) throw ApiError("Sumber NinoNime 5 sedang dimatikan.")
    }

    private suspend fun fetchDoc(url: String, timeoutMs: Long = IO_TIMEOUT_MS): org.jsoup.nodes.Document =
        withTimeoutOrNull(timeoutMs) { SourceHttp.doc(url, pageHeaders) }
            ?: throw ApiError("NinoNime 5 tidak menjawab tepat waktu.")

    private suspend fun fetchText(
        url: String,
        headers: Map<String, String> = pageHeaders,
        timeoutMs: Long = MF_TIMEOUT_MS,
    ): String? = try {
        withTimeoutOrNull(timeoutMs) { SourceHttp.get(url, headers) }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        null
    }

    private fun toAnime(card: AlqanimeParser.Card): Anime = Anime(
        id = stableId(ID_OFFSET, card.path, SourceRanges.ALQANIME_SPAN),
        title = card.title,
        cover = card.cover,
        score = card.score,
        eps = card.eps,
        status = card.status,
        airing = card.status == "Currently Airing",
        type = card.type,
        category = ContentCategory.ANIME,
        sourceId = sourceId,
        sourceKey = card.path,
    )

    private fun toAnime(list: List<AlqanimeParser.Card>): List<Anime> =
        list.map(::toAnime).distinctBy { it.id }

    private fun latestUrl(page: Int): String {
        val p = page.coerceAtLeast(1)
        return if (p <= 1) "$baseUrl/" else "$baseUrl/page/$p/"
    }

    // ---------------------------------------------------------------- isolasi Hentong/Hentai

    private fun isHentongPath(path: String, slugs: Set<String>): Boolean {
        val slug = AlqanimeAdult.slugOf(path)
        if (slug.isEmpty()) return false
        return AlqanimeAdult.isHentongPath(path, slugs) || slug in hentongExtra
    }

    private fun filterHentong(items: List<Anime>, slugs: Set<String>): List<Anime> =
        if (slugs.isEmpty() && hentongExtra.isEmpty()) items
        else items.filterNot { isHentongPath(it.sourceKey, slugs) }

    /** Himpunan slug artikel di `/tag/hentong/` (semua halaman), di-cache. Gagal jaringan → himpunan kosong. */
    private suspend fun hentongSlugs(): Set<String> {
        if (!enabled) return emptySet()
        val now = System.currentTimeMillis()
        if (hentongAt > 0 && now - hentongAt < HENTONG_CACHE_MS) return hentongSet
        return hentongMutex.withLock {
            val now2 = System.currentTimeMillis()
            if (hentongAt > 0 && now2 - hentongAt < HENTONG_CACHE_MS) return@withLock hentongSet
            val out = HashSet<String>()
            var anyOk = false
            var page = 1
            while (page <= HENTONG_MAX_PAGES) {
                val url = if (page <= 1) "$baseUrl/tag/hentong/" else "$baseUrl/tag/hentong/page/$page/"
                val doc = try {
                    fetchDoc(url)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    null
                } ?: break
                anyOk = true
                val cards = AlqanimeParser.parseCards(doc, baseUrl)
                if (cards.isNotEmpty()) {
                    cards.forEach { out += AlqanimeAdult.slugOf(it.path) }
                } else {
                    doc.select("article.bs a[href], article a[href]").forEach { a ->
                        val abs = a.absUrl("href")
                        if (abs.isNotBlank()) {
                            val path = canonicalPath(abs)
                            val slug = AlqanimeAdult.slugOf(path)
                            if (slug.isNotEmpty() && !slug.startsWith("tag/") && !slug.startsWith("page/")) out += slug
                        }
                    }
                }
                if (!AlqanimeParser.hasNext(doc)) break
                page++
            }
            if (anyOk) {
                hentongSet = out
                hentongAt = System.currentTimeMillis()
            }
            out
        }
    }

    private suspend fun filteredCards(cards: List<AlqanimeParser.Card>): List<AlqanimeParser.Card> {
        if (cards.isEmpty()) return cards
        val slugs = hentongSlugs()
        return cards.filterNot { isHentongPath(it.path, slugs) }
    }

    // ---------------------------------------------------------------- katalog reguler

    override suspend fun getHot(): List<Anime> = getLatest(1).take(10)

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun latestPage(page: Int): AnimePage {
        if (!enabled) return AnimePage(emptyList(), false)
        val doc = fetchDoc(latestUrl(page))
        val slugs = hentongSlugs()
        val cards = AlqanimeParser.parseCards(doc, baseUrl).filterNot { isHentongPath(it.path, slugs) }
        return AnimePage(toAnime(cards), AlqanimeParser.hasNext(doc))
    }

    override suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    override suspend fun getCompleted(page: Int): List<Anime> = emptyList()

    override suspend fun getMovies(page: Int): List<Anime> = emptyList()

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> {
        if (!enabled) return emptyList()
        val slug = genre.trim().lowercase(Locale.ROOT).replace(Regex("""\s+"""), "-")
        if (slug.isEmpty()) return emptyList()
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$baseUrl/tag/$slug/" else "$baseUrl/tag/$slug/page/$p/"
        val doc = try {
            fetchDoc(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: ApiError) {
            if (p > 1 && e.status == 404) return emptyList()
            throw e
        }
        val slugs = hentongSlugs()
        return toAnime(AlqanimeParser.parseCards(doc, baseUrl).filterNot { isHentongPath(it.path, slugs) })
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    /** Katalog BD Alqanime: `advanced-search` dengan `type[]=bd` + urutan update. */
    suspend fun bdCatalogPage(page: Int): AnimePage {
        if (!enabled) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) {
            "$baseUrl/advanced-search/?type%5B%5D=bd&order=update"
        } else {
            "$baseUrl/advanced-search/page/$p/?type%5B0%5D=bd&order=update"
        }
        val doc = try {
            fetchDoc(url)
        } catch (e: ApiError) {
            if (p > 1 && e.status == 404) return AnimePage(emptyList(), false)
            throw e
        }
        val slugs = hentongSlugs()
        val items = AlqanimeParser.parseCards(doc, baseUrl)
            .filter { TitleNorm.matchesType("BD", it.type, it.title) }
            .filterNot { isHentongPath(it.path, slugs) }
            .map(::toAnime)
            .distinctBy { it.id }
        return AnimePage(items, AlqanimeParser.hasNext(doc))
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage = when (b.kind) {
        "end", "movie" -> AnimePage(emptyList(), false)
        "bd", "BD" -> bdCatalogPage(page)
        else -> latestPage(page)
    }

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    private suspend fun searchPageRaw(query: String, type: String, page: Int): AnimePage {
        if (!enabled) return AnimePage(emptyList(), false)
        val q = query.trim()
        if (q.isEmpty()) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val enc = URLEncoder.encode(q, "UTF-8").replace("+", "%20")
        val url = if (p <= 1) "$baseUrl/?s=$enc" else "$baseUrl/page/$p/?s=$enc"
        val doc = fetchDoc(url)
        var items = toAnime(AlqanimeParser.parseCards(doc, baseUrl))
        if (type.isNotEmpty()) items = items.filter { TitleNorm.matchesType(type, it.type, it.title) }
        return AnimePage(items, AlqanimeParser.hasNext(doc))
    }

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val raw = searchPageRaw(query, type, page)
        if (raw.items.isEmpty()) return raw
        val slugs = hentongSlugs()
        val items = filterHentong(raw.items, slugs)
        return AnimePage(items, raw.next && items.isNotEmpty())
    }

    /** Cadangan server reguler: hasil cari disaring memakai daftar Hentong yang sudah ada tanpa memindai `/tag/hentong/`. */
    override suspend fun searchRegular(query: String, page: Int): List<Anime> {
        val raw = searchPageRaw(query, "", page)
        if (raw.items.isEmpty()) return emptyList()
        return filterHentong(raw.items, hentongSet)
    }

    /** Tolak artikel Hentong/Hentai (genre Erotica/Ecchi tetap boleh); galat memuat detail dianggap layak supaya dicoba lagi. */
    override suspend fun isRegularForBackup(sourceKey: String): Boolean {
        val path = seriesPathOf(sourceKey)
        val slug = AlqanimeAdult.slugOf(path)
        if (slug.isNotEmpty() && (slug in hentongExtra || AlqanimeAdult.isHentongPath(path, hentongSet))) return false
        return try {
            !AlqanimeAdult.isHentongGenres(loadDetail(path).parsed.genres)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            true
        }
    }

    /**
     * Kartu pencarian Alqanime kadang tidak membawa tipe/judul BD walau halaman detail, folder, atau nama filenya BD
     * (mis. folder `Alqanime_KJnY_BD_1080p`). Baca detail hanya bila kartu tidak menyebut BD.
     */
    override suspend fun isBdForBackup(sourceKey: String, title: String, type: String): Boolean {
        if (TitleNorm.matchesType("BD", type, title)) return true
        return try {
            AlqanimeParser.detailIsBd(loadDetail(seriesPathOf(sourceKey)).parsed)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            false
        }
    }

    /** Katalog Hentong Alqanime untuk jalur 18+ (Nekopoi): halaman `/tag/hentong/`. */
    suspend fun hentongPage(page: Int): AnimePage {
        if (!enabled) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$baseUrl/tag/hentong/" else "$baseUrl/tag/hentong/page/$p/"
        val doc = try {
            fetchDoc(url)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return AnimePage(emptyList(), false)
        }
        return AnimePage(toAnime(AlqanimeParser.parseCards(doc, baseUrl)), AlqanimeParser.hasNext(doc))
    }

    /** Pencarian khusus Hentong Alqanime (hasil disaring ke artikel `/tag/hentong/`). */
    suspend fun hentongSearch(query: String, page: Int = 1): List<Anime> {
        val raw = try {
            searchPageRaw(query, "", page)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return emptyList()
        }
        if (raw.items.isEmpty()) return emptyList()
        val slugs = hentongSlugs()
        if (slugs.isEmpty()) return emptyList()
        return raw.items.filter { isHentongPath(it.sourceKey, slugs) }
    }

    // ---------------------------------------------------------------- detail & episode

    private fun seriesPathOf(raw: String): String {
        val p = canonicalPath(raw)
        return if (p == "/") "/" else p
    }

    private fun episodeKey(path: String, ep: AlqanimeParser.Episode): String = "$path|ep|${ep.noText}"

    private suspend fun loadDetail(sourceKey: String): CachedDetail {
        requireEnabled()
        val path = seriesPathOf(sourceKey)
        val now = System.currentTimeMillis()
        detailCache[path]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }
        val doc = fetchDoc("$baseUrl$path")
        val d = AlqanimeParser.parseDetail(doc, baseUrl, path)
        val title = d.title.ifBlank { throw ApiError("Judul anime tidak ditemukan di NinoNime 5.") }
        if (AlqanimeAdult.isHentongGenres(d.genres)) {
            val slug = AlqanimeAdult.slugOf(path)
            if (slug.isNotEmpty()) hentongExtra += slug
        }
        val eps = d.episodes.map { e ->
            EpInfo(
                n = e.number,
                title = e.label.ifEmpty { "Episode ${e.noText}" },
                aired = "",
                filler = false,
                key = episodeKey(path, e),
                noText = e.noText,
            )
        }
        val effectiveStatus = d.status.ifEmpty { if (d.airing) "Currently Airing" else "Finished Airing" }
        val anime = Anime(
            id = stableId(ID_OFFSET, path, SourceRanges.ALQANIME_SPAN),
            title = title,
            alt = d.alt,
            cover = d.cover,
            score = d.score,
            eps = eps.size.takeIf { it > 0 } ?: d.episodeCount,
            status = effectiveStatus,
            airing = d.airing,
            type = d.type.ifEmpty { if (TitleNorm.isBd(title)) "BD" else "TV" },
            year = d.year,
            season = d.season,
            duration = d.duration,
            studios = d.studios,
            genres = d.genres,
            synopsis = d.synopsis,
            category = ContentCategory.ANIME,
            sourceId = sourceId,
            sourceKey = path,
        )
        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, eps), d)
        detailCache[path] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadDetail(sourceKey).detail

    override suspend fun getInfo(sourceKey: String): Anime = loadDetail(sourceKey).detail.anime

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadDetail(sourceKey).detail.episodes

    /** Kunci episode `/slug/|ep|N` (atau `/slug/|ep|12.5`, cadangan `alqanime|/slug/|N`) → (path seri, nomor episode). */
    private fun splitEpisodeKey(episodeKey: String): Pair<String, String> {
        val raw = episodeKey.trim()
        val marker = "|ep|"
        val idx = raw.indexOf(marker)
        if (idx > 0) {
            val seriesRaw = raw.substring(0, idx).let {
                if (it.startsWith("$sourceId|", true)) it.substring(sourceId.length + 1) else it
            }
            val noRaw = raw.substring(idx + marker.length).substringBefore('|').trim()
            val no = AlqanimeParser.normalizeEpisodeNo(noRaw) ?: noRaw
            return seriesPathOf(seriesRaw) to no
        }
        val parts = raw.split('|').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.size >= 2 && AlqanimeParser.normalizeEpisodeNo(parts.last()) != null) {
            var seriesParts = parts.dropLast(1)
            if (seriesParts.firstOrNull().equals(sourceId, true)) seriesParts = seriesParts.drop(1)
            val seriesRaw = seriesParts.joinToString("|").ifEmpty { raw }
            val no = AlqanimeParser.normalizeEpisodeNo(parts.last()) ?: parts.last()
            return seriesPathOf(seriesRaw) to no
        }
        return seriesPathOf(raw) to "1"
    }

    // ---------------------------------------------------------------- hoster & resolver (on-demand)

    private suspend fun unwrapOuo(url: String): String? {
        val now = System.currentTimeMillis()
        ouoCache[url]?.takeIf { now - it.at < OUO_CACHE_MS }?.let { return it.url }
        val resolved = try {
            withTimeoutOrNull(OUO_TIMEOUT_MS) { OuoBypass.resolve(url, OuoNet) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return null
        ouoCache[url] = CachedOuo(System.currentTimeMillis(), resolved)
        return resolved
    }

    /** Buka ouo.io (bila perlu) lalu klasifikasikan ulang tautan menjadi target hoster konkret. */
    private suspend fun expandTarget(target: AlqanimeParser.Target): ExpandResult {
        var current = target
        var hops = 0
        while (current.kind == AlqanimeParser.TargetKind.OPAQUE && hops < 2) {
            val dest = unwrapOuo(current.url)
                ?: return ExpandResult(null, "Tautan ouo.io ${current.url} gagal dibuka.")
            current = AlqanimeParser.classifyLink(dest, current.quality)
                ?: return ExpandResult(null, "Tujuan ouo.io tidak dikenali: $dest")
            hops++
        }
        if (current.kind == AlqanimeParser.TargetKind.OPAQUE) {
            return ExpandResult(null, "Tautan ouo.io ${current.url} belum terbuka.")
        }
        return ExpandResult(current)
    }

    /** Daftar isi folder MediaFire (semua potongan/chunk), di-cache sebentar. [FolderLoad.ok] false bila API gagal. */
    private suspend fun folderFiles(key: String): FolderLoad {
        val now = System.currentTimeMillis()
        folderCache[key]?.takeIf { now - it.at < FOLDER_CACHE_MS }?.let { return FolderLoad(it.files, true) }
        val out = ArrayList<AlqanimeParser.FolderFile>()
        var anyOk = false
        var chunk = 1
        while (chunk <= MAX_FOLDER_CHUNKS) {
            val url = "$MF_API?r=utga&content_type=files&filter=files&folder_key=${URLEncoder.encode(key, "UTF-8")}" +
                "&chunk=$chunk&response_format=json"
            val text = fetchText(url, mfHeaders) ?: break
            val page = AlqanimeParser.parseFolderJson(text)
            if (!page.ok) break
            anyOk = true
            out += page.files
            if (!page.more) break
            chunk++
        }
        if (anyOk) folderCache[key] = CachedFolder(System.currentTimeMillis(), out)
        return FolderLoad(out, anyOk)
    }

    private suspend fun pixelDrainFiles(key: String): List<AlqanimeHosters.RemoteFile> {
        val now = System.currentTimeMillis()
        pixelDrainCache[key]?.takeIf { now - it.at < FOLDER_CACHE_MS }?.let { return it.files }
        val text = fetchText("$PIXELDRAIN_LIST_API${URLEncoder.encode(key, "UTF-8")}", pixelDrainHeaders) ?: return emptyList()
        val files = parsePixelDrainList(text)
        if (files.isNotEmpty()) pixelDrainCache[key] = CachedRemoteFiles(System.currentTimeMillis(), files)
        return files
    }

    private suspend fun goFileToken(): String? {
        if (goFileTokenValue.isNotEmpty()) return goFileTokenValue
        return goFileMutex.withLock {
            if (goFileTokenValue.isNotEmpty()) return@withLock goFileTokenValue
            val text = try {
                withTimeoutOrNull(IO_TIMEOUT_MS) {
                    SourceHttp.postJson(GOFILE_ACCOUNTS_API, "{}", mapOf("Accept" to "application/json"))
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                null
            }
            val token = text?.let(::parseGoFileToken)
            if (!token.isNullOrEmpty()) goFileTokenValue = token
            token
        }
    }

    private fun goFileHeaders(token: String): Map<String, String> = mapOf(
        "Cookie" to "accountToken=$token",
        "User-Agent" to SourceHttp.UA,
        "Referer" to "https://gofile.io/",
        "Origin" to "https://gofile.io",
    )

    private suspend fun goFileFiles(id: String): List<AlqanimeHosters.RemoteFile> {
        val now = System.currentTimeMillis()
        goFileCache[id]?.takeIf { now - it.at < FOLDER_CACHE_MS }?.let { return it.files }
        val token = goFileToken() ?: return emptyList()
        val text = try {
            withTimeoutOrNull(IO_TIMEOUT_MS) {
                SourceHttp.get(
                    "$GOFILE_CONTENTS_API${URLEncoder.encode(id, "UTF-8")}",
                    mapOf(
                        "Cookie" to "accountToken=$token",
                        "Authorization" to "Bearer $token",
                        "Accept" to "application/json",
                        "User-Agent" to SourceHttp.UA,
                        "Referer" to "https://gofile.io/",
                    ),
                )
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null
        } ?: return emptyList()
        val files = parseGoFileContents(text)
        if (files.isNotEmpty()) goFileCache[id] = CachedRemoteFiles(System.currentTimeMillis(), files)
        return files
    }

    private fun isPlayableName(name: String, url: String): Boolean {
        if (AlqanimeHosters.isArchiveName(name)) return false
        val ext = name.substringBefore('?').substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (ext in setOf("mp4", "mkv", "webm", "m3u8")) return true
        val pathExt = url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.ROOT)
        if (pathExt in setOf("mp4", "mkv", "webm", "m3u8")) return true
        return ext.isEmpty()
    }

    private fun directResolved(
        url: String,
        quality: String,
        hoster: AlqanimeHosters.Hoster,
        headers: Map<String, String>,
        embedUrl: String = "",
        nameHint: String = "",
    ): Resolved? {
        val name = nameHint.ifEmpty { MediaFire.fileName(url) }.ifEmpty { url.substringBefore('?').substringAfterLast('/') }
        if (hoster == AlqanimeHosters.Hoster.MEDIAFIRE && !MediaFire.accepts(name)) return null
        if (!isPlayableName(name, url)) return null
        val q = quality.ifEmpty { AlqanimeParser.qualityOfName(name) }.ifEmpty { "Direct" }
        return Resolved(
            quality = q,
            url = url,
            fileName = name,
            isHls = AlqanimeHosters.isHlsUrl(url) || name.substringBefore('?').endsWith(".m3u8", true),
            headers = headers,
            hoster = hoster,
            embedUrl = embedUrl,
        )
    }

    private fun isDirectMfUrl(url: String): Boolean =
        Regex("""^https?://download\d*\.mediafire\.com/""", RegexOption.IGNORE_CASE).containsMatchIn(url.trim())

    /** Ambil alamat file langsung dari halaman file MediaFire; cache TTL singkat supaya tautan tidak kedaluwarsa. */
    private fun failure(message: String) = Resolution(emptyList(), emptyList(), listOf(message))

    private suspend fun resolveMfFile(filePageUrl: String, rowQuality: String): Resolution {
        if (isDirectMfUrl(filePageUrl)) {
            val name = MediaFire.fileName(filePageUrl)
            if (!MediaFire.accepts(name)) return failure("Berkas MediaFire bukan video: $name")
            val q = rowQuality.ifEmpty { AlqanimeParser.qualityOfName(name) }.ifEmpty { "Direct" }
            return Resolution(
                listOf(Resolved(q, filePageUrl.trim(), name, false, mfHeaders, AlqanimeHosters.Hoster.MEDIAFIRE, filePageUrl)),
                emptyList(),
            )
        }
        val now = System.currentTimeMillis()
        directCache[filePageUrl]?.takeIf { now - it.at < DIRECT_CACHE_MS }?.let { c ->
            return Resolution(
                listOfNotNull(directResolved(c.url, rowQuality, AlqanimeHosters.Hoster.MEDIAFIRE, mfHeaders, embedUrl = filePageUrl)),
                emptyList(),
            )
        }
        val html = fetchText(filePageUrl, mfHeaders) ?: return failure("Halaman file MediaFire gagal dimuat: $filePageUrl")
        val direct = AlqanimeParser.directFromHtml(html)
            ?: return failure("Tombol unduh MediaFire tidak ditemukan: $filePageUrl")
        val name = MediaFire.fileName(direct, html)
        if (!MediaFire.accepts(name)) return failure("Berkas MediaFire bukan video: $name")
        directCache[filePageUrl] = CachedDirect(System.currentTimeMillis(), direct)
        val q = rowQuality.ifEmpty { AlqanimeParser.qualityOfName(name) }.ifEmpty { "Direct" }
        return Resolution(
            listOfNotNull(Resolved(q, direct, name, false, mfHeaders, AlqanimeHosters.Hoster.MEDIAFIRE, filePageUrl)),
            emptyList(),
        )
    }

    private fun aceDirectHeaders(playerUrl: String): Map<String, String> = mapOf(
        "User-Agent" to SourceHttp.UA,
        "Referer" to playerUrl,
        "Origin" to "https://acefile.co",
    )

    private fun krakenHeaders(embedUrl: String): Map<String, String> = mapOf(
        "User-Agent" to SourceHttp.UA,
        "Referer" to embedUrl,
        "Origin" to "https://krakenfiles.com",
    )

    private suspend fun resolveEmbedPage(
        target: AlqanimeParser.Target,
        hoster: AlqanimeHosters.Hoster,
    ): Resolution {
        val cacheKey = "${hoster.name}|${target.url}"
        val now = System.currentTimeMillis()
        directCache[cacheKey]?.takeIf { now - it.at < DIRECT_CACHE_MS }?.let { c ->
            val headers = if (hoster == AlqanimeHosters.Hoster.ACEFILE) aceDirectHeaders(target.url) else krakenHeaders(target.url)
            return Resolution(
                listOfNotNull(directResolved(c.url, target.quality, hoster, headers, embedUrl = target.url)),
                emptyList(),
            )
        }
        val headers = if (hoster == AlqanimeHosters.Hoster.ACEFILE) {
            mapOf("User-Agent" to SourceHttp.UA, "Referer" to "$baseUrl/")
        } else {
            mapOf("User-Agent" to SourceHttp.UA, "Referer" to "$baseUrl/")
        }
        val html = fetchText(target.url, headers, IO_TIMEOUT_MS)
        if (html != null) {
            val texts = listOfNotNull(runCatching { unpackJs(html) }.getOrNull(), html)
            val raw = texts.firstNotNullOfOrNull { text ->
                val direct = if (hoster == AlqanimeHosters.Hoster.ACEFILE) extractAceDirect(text) else extractKrakenDirect(text)
                direct ?: extractRelativeMediaUrl(text)
            }
            if (!raw.isNullOrBlank()) {
                val full = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else fixUrl(target.url, raw)
                if (full.startsWith("http://", true) || full.startsWith("https://", true)) {
                    directCache[cacheKey] = CachedDirect(System.currentTimeMillis(), full)
                    val directHeaders = if (hoster == AlqanimeHosters.Hoster.ACEFILE) aceDirectHeaders(target.url) else krakenHeaders(target.url)
                    return Resolution(
                        listOfNotNull(directResolved(full, target.quality, hoster, directHeaders, embedUrl = target.url)),
                        emptyList(),
                    )
                }
            }
        }
        val embed = EmbedFallback(target.url, target.quality.ifEmpty { "Web" }, pageHeaders, hoster)
        return Resolution(emptyList(), listOf(embed))
    }

    private fun <T> matchEpisodeFiles(files: List<T>, ep: AlqanimeParser.Episode, nameOf: (T) -> String): List<T> {
        val numbered = files.filter { AlqanimeParser.extractEpisode(nameOf(it)) == ep.number }
        if (numbered.isNotEmpty()) return numbered
        if (!ep.range) {
            val noNumber = files.filter { AlqanimeParser.extractEpisode(nameOf(it)) == null }
            if (noNumber.isNotEmpty()) return noNumber
            if (files.size == 1) return files
        }
        return emptyList()
    }

    private suspend fun resolveTarget(target: AlqanimeParser.Target, ep: AlqanimeParser.Episode): Resolution {
        val hoster = target.hoster ?: return Resolution(emptyList(), emptyList())
        return when (target.kind) {
            AlqanimeParser.TargetKind.FILE -> when (hoster) {
                AlqanimeHosters.Hoster.MEDIAFIRE -> {
                    if (target.direct) {
                        val r = directResolved(target.url, target.quality, hoster, mfHeaders)
                        Resolution(listOfNotNull(r), emptyList())
                    } else resolveMfFile(target.url, target.quality)
                }
                AlqanimeHosters.Hoster.PIXELDRAIN -> {
                    val r = directResolved(target.url, target.quality, hoster, pixelDrainHeaders)
                    Resolution(listOfNotNull(r), emptyList())
                }
                AlqanimeHosters.Hoster.ACEFILE, AlqanimeHosters.Hoster.KRAKENFILES -> resolveEmbedPage(target, hoster)
                AlqanimeHosters.Hoster.GOFILE -> {
                    val r = directResolved(target.url, target.quality, hoster, pageHeaders)
                    Resolution(listOfNotNull(r), emptyList())
                }
                AlqanimeHosters.Hoster.GDRIVE -> {
                    val r = directResolved(target.url, target.quality, hoster, gdriveHeaders)
                    Resolution(listOfNotNull(r), emptyList())
                }
            }
            AlqanimeParser.TargetKind.FOLDER -> when (hoster) {
                AlqanimeHosters.Hoster.MEDIAFIRE -> {
                    val loaded = folderFiles(target.folderKey)
                    if (!loaded.ok) return failure("Isi folder MediaFire ${target.folderKey} gagal dimuat.")
                    val mapped = AlqanimeParser.mapFolderFiles(loaded.files, target.quality)
                    val selected = matchEpisodeFiles(mapped, ep) { it.file.name }
                    if (selected.isEmpty()) {
                        return failure("Episode ${ep.noText} tidak ditemukan di folder MediaFire ${target.folderKey}.")
                    }
                    val parts = coroutineScope {
                        selected.map { m -> async { resolveMfFile(m.file.url, m.quality) } }.awaitAll()
                    }
                    val direct = parts.flatMap { it.direct }
                    val errors = parts.flatMap { it.errors }
                    Resolution(
                        direct,
                        parts.flatMap { it.embeds },
                        if (direct.isEmpty()) errors.ifEmpty { listOf("Folder MediaFire ${target.folderKey} tidak menghasilkan tautan video.") } else emptyList(),
                    )
                }
                AlqanimeHosters.Hoster.PIXELDRAIN -> {
                    val files = pixelDrainFiles(target.folderKey)
                    val selected = matchEpisodeFiles(files, ep) { it.name }
                    if (selected.isEmpty()) {
                        return failure("Episode ${ep.noText} tidak ditemukan di folder PixelDrain ${target.folderKey}.")
                    }
                    val direct = selected.mapNotNull { f ->
                        val q = AlqanimeParser.qualityOfName(f.name).ifEmpty { target.quality }.ifEmpty { "Direct" }
                        directResolved(f.url, q, hoster, pixelDrainHeaders, nameHint = f.name)
                    }
                    Resolution(direct, emptyList(), if (direct.isEmpty()) listOf("Folder PixelDrain ${target.folderKey} tidak menghasilkan tautan video.") else emptyList())
                }
                AlqanimeHosters.Hoster.GOFILE -> {
                    val files = goFileFiles(target.folderKey)
                    val token = goFileToken().orEmpty()
                    val headers = if (token.isNotEmpty()) goFileHeaders(token) else mapOf("User-Agent" to SourceHttp.UA)
                    val selected = matchEpisodeFiles(files, ep) { it.name }
                    val direct = selected.mapNotNull { f ->
                        val q = AlqanimeParser.qualityOfName(f.name).ifEmpty { target.quality }.ifEmpty { "Direct" }
                        directResolved(f.url, q, hoster, headers, nameHint = f.name)
                    }
                    if (direct.isEmpty()) {
                        // API isi folder GoFile bisa menolak akun tamu: buka halaman folder GoFile di WebView
                        val embed = EmbedFallback(target.url, target.quality.ifEmpty { "Web" }, pageHeaders, hoster)
                        Resolution(emptyList(), listOf(embed))
                    } else Resolution(direct, emptyList())
                }
                else -> Resolution(emptyList(), emptyList())
            }
            AlqanimeParser.TargetKind.OPAQUE -> Resolution(emptyList(), emptyList())
        }
    }

    private suspend fun resolveEpisode(ep: AlqanimeParser.Episode): Resolution {
        if (ep.targets.isEmpty()) throw ApiError("Episode ${ep.noText} belum punya tautan di NinoNime 5.")
        val expandResults = coroutineScope {
            ep.targets.map { t -> async { expandTarget(t) } }.awaitAll()
        }
        val errors = expandResults.mapNotNull { it.error.takeIf(String::isNotEmpty) }.toMutableList()
        val expanded = expandResults.mapNotNull { it.target }
        val chosen = LinkedHashMap<String, Resolved>()
        val embeds = LinkedHashMap<String, EmbedFallback>()
        val priorities = AlqanimeHosters.Hoster.entries.sortedBy { it.priority }
        for (hoster in priorities) {
            val tasks = expanded.filter { t ->
                t.hoster == hoster && (t.quality.isEmpty() || t.quality !in chosen)
            }
            if (tasks.isEmpty()) continue
            val resolved = coroutineScope {
                tasks.map { t -> async { resolveTarget(t, ep) } }.awaitAll()
            }
            for (res in resolved) {
                errors += res.errors
                for (r in res.direct) {
                    val q = r.quality.ifEmpty { "Direct" }
                    if (!chosen.containsKey(q)) chosen[q] = r.copy(quality = q)
                }
                for (e in res.embeds) {
                    embeds.putIfAbsent(e.url, e)
                }
            }
        }
        val byUrl = chosen.values
            .sortedWith(compareByDescending<Resolved> { AlqanimeParser.heightOf(it.quality) }.thenBy { it.hoster.priority })
            .distinctBy { it.url }
        val sorted = byUrl.sortedWith(
            compareByDescending<Resolved> { AlqanimeParser.heightOf(it.quality) }
                .thenBy { it.quality.lowercase(Locale.ROOT) }
                .thenBy { it.hoster.priority },
        )
        val distinctErrors = errors.distinct()
        if (sorted.isEmpty() && embeds.isEmpty()) {
            val detail = distinctErrors.joinToString(" ").ifEmpty { "Tautan episode ${ep.noText} belum tersedia di NinoNime 5." }
            throw ApiError(detail)
        }
        return Resolution(sorted, embeds.values.toList(), distinctErrors)
    }

    // ---------------------------------------------------------------- Batch Offline (.zip/.rar)

    /** Resolusi Batch yang tersedia di halaman detail (mis. 1080p/720p/480p/360p), tinggi dulu. */
    suspend fun batchQualities(sourceKey: String): List<String> {
        val parsed = loadDetail(sourceKey).parsed
        return parsed.batch
            .map { it.quality.ifBlank { "Batch" } }
            .distinct()
            .sortedWith(compareByDescending<String> { AlqanimeParser.heightOf(it) }.thenBy { it.lowercase(Locale.ROOT) })
    }

    /** Sama dengan [expandTarget], tetapi tujuan ouo.io boleh berupa arsip (.zip/.rar/.7z). */
    private suspend fun expandBatchTarget(target: AlqanimeParser.Target): ExpandResult {
        var current = target
        var hops = 0
        while (current.kind == AlqanimeParser.TargetKind.OPAQUE && hops < 2) {
            val dest = unwrapOuo(current.url)
                ?: return ExpandResult(null, "Tautan ouo.io ${current.url} gagal dibuka.")
            current = AlqanimeParser.classifyBatchLink(dest, current.quality)
                ?: return ExpandResult(null, "Tujuan ouo.io tidak dikenali: $dest")
            hops++
        }
        if (current.kind == AlqanimeParser.TargetKind.OPAQUE) {
            return ExpandResult(null, "Tautan ouo.io ${current.url} belum terbuka.")
        }
        return ExpandResult(current)
    }

    private fun batchFileName(url: String, hint: String = ""): String =
        AlqanimeParser.fileNameFromUrl(url).ifBlank { hint }.ifBlank { "batch.zip" }

    private suspend fun resolveMfArchive(filePageUrl: String, quality: String, nameHint: String = ""): BatchResolve {
        if (isDirectMfUrl(filePageUrl)) {
            val name = nameHint.ifBlank { MediaFire.fileName(filePageUrl) }
            return BatchResolve(listOf(BatchFile(quality, AlqanimeHosters.Hoster.MEDIAFIRE, name, filePageUrl.trim(), mfHeaders)))
        }
        val now = System.currentTimeMillis()
        directCache[filePageUrl]?.takeIf { now - it.at < DIRECT_CACHE_MS }?.let { c ->
            return BatchResolve(listOf(BatchFile(quality, AlqanimeHosters.Hoster.MEDIAFIRE, batchFileName(c.url, nameHint), c.url, mfHeaders)))
        }
        val html = fetchText(filePageUrl, mfHeaders)
            ?: return BatchResolve(emptyList(), "Halaman file MediaFire gagal dimuat: $filePageUrl")
        val direct = AlqanimeParser.directFromHtml(html)
            ?: return BatchResolve(emptyList(), "Tombol unduh MediaFire tidak ditemukan: $filePageUrl")
        directCache[filePageUrl] = CachedDirect(System.currentTimeMillis(), direct)
        val name = MediaFire.fileName(direct, html).ifBlank { nameHint }
        return BatchResolve(listOf(BatchFile(quality, AlqanimeHosters.Hoster.MEDIAFIRE, name, direct, mfHeaders)))
    }

    private suspend fun resolveEmbedArchive(target: AlqanimeParser.Target, hoster: AlqanimeHosters.Hoster): BatchResolve {
        val cacheKey = "batch|${hoster.name}|${target.url}"
        val now = System.currentTimeMillis()
        directCache[cacheKey]?.takeIf { now - it.at < DIRECT_CACHE_MS }?.let { c ->
            val headers = if (hoster == AlqanimeHosters.Hoster.ACEFILE) aceDirectHeaders(target.url) else krakenHeaders(target.url)
            return BatchResolve(listOf(BatchFile(target.quality, hoster, batchFileName(c.url), c.url, headers)))
        }
        val html = fetchText(target.url, mapOf("User-Agent" to SourceHttp.UA, "Referer" to "$baseUrl/"), IO_TIMEOUT_MS)
            ?: return BatchResolve(emptyList(), "${hoster.label} ${target.url} gagal dimuat.")
        val texts = listOfNotNull(runCatching { unpackJs(html) }.getOrNull(), html)
        val raw = texts.firstNotNullOfOrNull { text -> extractArchiveDirect(text) }
            ?: return BatchResolve(emptyList(), "Arsip di ${hoster.label} ${target.url} tidak ditemukan.")
        val full = if (raw.startsWith("http://", true) || raw.startsWith("https://", true)) raw else fixUrl(target.url, raw)
        directCache[cacheKey] = CachedDirect(System.currentTimeMillis(), full)
        val headers = if (hoster == AlqanimeHosters.Hoster.ACEFILE) aceDirectHeaders(target.url) else krakenHeaders(target.url)
        return BatchResolve(listOf(BatchFile(target.quality, hoster, batchFileName(full), full, headers)))
    }

    private suspend fun resolveBatchTarget(target: AlqanimeParser.Target, hoster: AlqanimeHosters.Hoster): BatchResolve {
        val q = target.quality
        return when (target.kind) {
            AlqanimeParser.TargetKind.FILE -> when (hoster) {
                AlqanimeHosters.Hoster.MEDIAFIRE -> resolveMfArchive(target.url, q, target.id)
                AlqanimeHosters.Hoster.PIXELDRAIN ->
                    BatchResolve(listOf(BatchFile(q, hoster, batchFileName(target.url, target.id), target.url, pixelDrainHeaders)))
                AlqanimeHosters.Hoster.GOFILE ->
                    BatchResolve(listOf(BatchFile(q, hoster, batchFileName(target.url, target.id), target.url, pageHeaders)))
                AlqanimeHosters.Hoster.ACEFILE, AlqanimeHosters.Hoster.KRAKENFILES -> resolveEmbedArchive(target, hoster)
                AlqanimeHosters.Hoster.GDRIVE -> {
                    val id = target.id.ifEmpty { AlqanimeHosters.gdriveId(target.url).orEmpty() }
                    BatchResolve(listOf(BatchFile(q, hoster, if (id.isNotEmpty()) "gdrive-$id.rar" else "gdrive-batch.rar", target.url, gdriveHeaders)))
                }
            }
            AlqanimeParser.TargetKind.FOLDER -> when (hoster) {
                AlqanimeHosters.Hoster.MEDIAFIRE -> {
                    val loaded = folderFiles(target.folderKey)
                    if (!loaded.ok) return BatchResolve(emptyList(), "Isi folder MediaFire ${target.folderKey} gagal dimuat.")
                    val files = loaded.files.filter { AlqanimeHosters.isArchiveName(it.name) || MediaFire.accepts(it.name) }
                    if (files.isEmpty()) return BatchResolve(emptyList(), "Folder MediaFire ${target.folderKey} tidak berisi arsip/video.")
                    val parts = coroutineScope { files.map { f -> async { resolveMfArchive(f.url, q, f.name) } }.awaitAll() }
                    BatchResolve(parts.flatMap { it.files }, parts.mapNotNull { it.error.takeIf(String::isNotEmpty) }.joinToString(" "))
                }
                AlqanimeHosters.Hoster.PIXELDRAIN -> {
                    val files = pixelDrainFiles(target.folderKey).filter { AlqanimeHosters.isArchiveName(it.name) || isPlayableName(it.name, it.url) }
                    val out = files.map { f ->
                        BatchFile(q.ifBlank { AlqanimeParser.qualityOfName(f.name) }, hoster, f.name, f.url, pixelDrainHeaders, f.size)
                    }
                    BatchResolve(out, if (out.isEmpty()) "Folder PixelDrain ${target.folderKey} tidak berisi arsip/video." else "")
                }
                AlqanimeHosters.Hoster.GOFILE -> {
                    val files = goFileFiles(target.folderKey).filter { AlqanimeHosters.isArchiveName(it.name) || isPlayableName(it.name, it.url) }
                    val token = goFileToken().orEmpty()
                    val headers = if (token.isNotEmpty()) goFileHeaders(token) else mapOf("User-Agent" to SourceHttp.UA)
                    val out = files.map { f ->
                        BatchFile(q.ifBlank { AlqanimeParser.qualityOfName(f.name) }, hoster, f.name, f.url, headers, f.size)
                    }
                    BatchResolve(out, if (out.isEmpty()) "Folder GoFile ${target.folderKey} tidak berisi arsip/video." else "")
                }
                else -> BatchResolve(emptyList())
            }
            AlqanimeParser.TargetKind.OPAQUE -> BatchResolve(emptyList())
        }
    }

    /**
     * Daftar berkas arsip Batch untuk satu resolusi, sudah dibuka lewat ouo.io (bila perlu) dan diurutkan menurut
     * prioritas hoster MediaFire → PixelDrain → GoFile → Krakenfiles → AceFile. Melempar [ApiError] bila tak ada yang bisa dipakai.
     */
    suspend fun batchFiles(sourceKey: String, quality: String): List<BatchFile> {
        requireEnabled()
        val parsed = loadDetail(sourceKey).parsed
        val want = if (quality.equals("Batch", true)) "" else AlqanimeParser.normalizeQuality(quality)
        val targets = parsed.batch.filter { it.quality == want }.ifEmpty {
            if (want.isEmpty()) parsed.batch else emptyList()
        }
        if (targets.isEmpty()) throw ApiError("Batch ${quality.ifBlank { "" }} belum tersedia di NinoNime 5.")
        val expandResults = coroutineScope { targets.map { t -> async { expandBatchTarget(t) } }.awaitAll() }
        val errors = expandResults.mapNotNull { it.error.takeIf(String::isNotEmpty) }.toMutableList()
        val expanded = expandResults.mapNotNull { it.target }
        val out = ArrayList<BatchFile>()
        val hosters = AlqanimeHosters.Hoster.entries.sortedBy { AlqanimeHosters.batchPriority(it) }
        for (hoster in hosters) {
            val tasks = expanded.filter { it.hoster == hoster }
            if (tasks.isEmpty()) continue
            val resolved = coroutineScope { tasks.map { t -> async { t to resolveBatchTarget(t, hoster) } }.awaitAll() }
            for ((t, r) in resolved) {
                r.error.takeIf(String::isNotEmpty)?.let { errors += it }
                out += r.files.map { it.copy(block = t.block) }
            }
        }
        if (out.isEmpty()) {
            val detail = errors.distinct().joinToString(" ").ifEmpty { "Tautan batch $quality belum tersedia di NinoNime 5." }
            throw ApiError(detail)
        }
        return out.distinctBy { "${it.block}|${it.hoster}|${it.url}" }
            .sortedWith(compareBy<BatchFile> { it.block }.thenBy { AlqanimeHosters.batchPriority(it.hoster) })
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        requireEnabled()
        val (path, no) = splitEpisodeKey(episodeKey)
        val cached = loadDetail(path)
        val want = AlqanimeParser.normalizeEpisodeNo(no) ?: no.trim()
        val whole = want.substringBefore('.').toIntOrNull()
        val ep = cached.parsed.episodes.firstOrNull { it.noText == want }
            ?: (if (want.contains('.')) null else cached.parsed.episodes.firstOrNull { it.number == whole })
            ?: throw ApiError("Episode $no belum tersedia di NinoNime 5.")
        val resolution = resolveEpisode(ep)
        if (resolution.direct.isNotEmpty()) {
            val direct = resolution.direct
            val top = direct.first()
            val variants = if (direct.size > 1) {
                direct.map { r ->
                    VideoVariant(
                        quality = r.quality,
                        height = AlqanimeParser.heightOf(r.quality),
                        url = r.url,
                        isHls = r.isHls,
                        headers = r.headers,
                    )
                }
            } else emptyList()
            return listOf(
                VideoStream(
                    serverName = AlqanimeHosters.SERVER_NAME,
                    quality = top.quality,
                    url = top.url,
                    headers = top.headers,
                    isEmbed = false,
                    pairUrl = top.embedUrl,
                    isHls = top.isHls,
                    variants = variants,
                ),
            )
        }
        if (resolution.embeds.isEmpty()) {
            throw ApiError(resolution.errors.firstOrNull() ?: "Episode $no belum bisa diputar di NinoNime 5.")
        }
        return resolution.embeds.map { e ->
            VideoStream(
                serverName = AlqanimeHosters.SERVER_NAME,
                quality = e.quality.ifEmpty { "Web" },
                url = e.url,
                headers = e.headers,
                isEmbed = true,
            )
        }
    }
}
