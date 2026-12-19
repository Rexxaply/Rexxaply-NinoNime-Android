package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.fixUrl
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.imgAttr
import com.ninonime.app.data.source.stableId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.Locale

/**
 * Sumber Film (LK21) & Series (Nontondrama) untuk kategori Drama, memakai jaringan HP dengan header Chrome lengkap.
 *
 * Katalog: LK21 memberi kartu film (`article.card a.pk` → `/nonton/…` atau `/film/…`) dari `/populer/`, `/rating-tertinggi/`,
 * `/bioskop/`, `/genre/<slug>/`, `/country/<slug>/`; Nontondrama memberi kartu series dari `/release/` dan `/series/asian`.
 * Halaman pencarian kedua situs sering kosong, jadi pencarian mengarungi daftar di atas lalu menyaring judul di HP.
 *
 * Alamat disimpan di [Anime.sourceKey] berawalan `m:` (film, dasar `vip_base_url`) atau `s:` (series, dasar
 * `vip_series_base_url`); episode series memakai alamat halaman episodenya. Dasar series selalu dicoba pada domain bawaan
 * juga ([SeriesBasePolicy]) dan halaman diterima hanya bila memuat tautan episode/iframe, jadi domain film yang salah
 * diisi untuk `vip_series` tidak lagi membuat halaman judul terbuka sebagai "pemutar". Untuk stream, iframe `hydrax` diurai
 * lewat `abyssplayer.com` + `enc-dec.app/api/dec-abyss` menjadi MP4 langsung (720p/1080p); `p2p`/`cast` dan halaman
 * sumbernya dibuka sebagai WebView cadangan. Judul membawa `sourceId = "vip"`, hasilnya digabung ke facade [DramaSource]
 * dan dipakai sebagai server cadangan.
 */
object VipDramaSource : VideoSource {
    override val sourceId = "vip"
    override val name = "NinoNime VIP"
    override val category = ContentCategory.DRAMA

    const val DEFAULT_MOVIE_BASE = "https://tv13.lk21official.cc"
    const val DEFAULT_SERIES_BASE = "https://tv1.nontondrama.vip"

    private const val ID_OFFSET = SourceRanges.VIP
    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
    private const val DEC_API = "https://enc-dec.app/api/dec-abyss"
    private const val ABYSS_REFERER = "https://abyssplayer.com/"
    private const val DIRECT_SERVER = "NinoNime VIP"
    private const val EP = """-season-?(\d+)-episode-?(\d+)"""
    /** API pencarian situs bila atribut `data-search_url` halaman utama tak terbaca. */
    private const val SEARCH_FALLBACK = "https://gudangvape.com/"
    private const val SEARCH_API_TTL_MS = 10 * 60_000L

    private val movieBase: String get() = RemoteConfig.getUrl("vip_base_url", DEFAULT_MOVIE_BASE).trimEnd('/')
    private val seriesBase: String get() = RemoteConfig.getUrl("vip_series_base_url", DEFAULT_SERIES_BASE).trimEnd('/')

    /** Dasar halaman series yang dicoba berurutan: config dulu, lalu bawaan (lihat [SeriesBasePolicy]). */
    private val seriesBases: List<String> get() = SeriesBasePolicy.bases(seriesBase, DEFAULT_SERIES_BASE)

    /** Dasar series terakhir yang berhasil memuat episode/iframe (lihat [loadSeries]); dibersihkan saat dasar di config berubah. */
    @Volatile private var seriesBaseKnown: String? = null

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val pageCache = GenreLogic.TtlLru<String, AnimePage>(64, 5 * 60_000L)
    private val detailCache = GenreLogic.TtlLru<String, ContentDetail>(64, 12 * 60 * 60_000L)
    private val crawlCache = GenreLogic.TtlLru<String, List<Anime>>(4, 10 * 60_000L)
    private val matchCache = GenreLogic.TtlLru<String, ContentDetail>(64, 5 * 60_000L)

    /** Alamat API pencarian situs: `endpoint` (`…/search.php`s=`) dan awalan host poster (lihat [searchApi]). */
    private data class SearchApi(val endpoint: String, val thumbs: String)
    private var searchApiCache: Pair<Long, SearchApi>? = null

    /** Header Chrome lengkap untuk situs: banyak CDN/Cloudflare menolak permintaan tanpa `Sec-Fetch-*` + Referer. */
    private fun headers(referer: String): Map<String, String> = mapOf(
        "User-Agent" to CHROME_UA,
        "Accept" to "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8",
        "Accept-Language" to "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7",
        "Referer" to referer,
        "Sec-Fetch-Dest" to "document",
        "Sec-Fetch-Mode" to "navigate",
        "Sec-Fetch-Site" to "same-origin",
        "Upgrade-Insecure-Requests" to "1",
    )

    private fun idOf(key: String): Int = stableId(ID_OFFSET, key)

    private fun parseKey(sourceKey: String): Pair<Boolean, String> {
        val k = sourceKey.trim()
        if (k.startsWith("m:")) return true to k.substring(2).trim()
        if (k.startsWith("s:")) return false to k.substring(2).trim()
        val movie = k.contains("/nonton/", true) || k.contains("/film/", true)
        return movie to k
    }

    private fun baseOf(movie: Boolean): String = if (movie) movieBase else seriesBase

    private fun urlFor(baseUrl: String, path: String): String {
        val p = path.trim()
        return if (p.startsWith("http://", true) || p.startsWith("https://", true)) p
        else baseUrl + (if (p.startsWith("/")) p else "/$p")
    }

    /**
     * Alamat halaman situs tanpa garis miring akhir. Halaman Nontondrama/LK21 membalas 301 (`https` → `http`) untuk
     * alamat bergaris miring lalu 200 pada alamat tanpa garis miring, jadi bentuk ini menghemat satu hop di setiap muat.
     */
    private fun plainUrl(baseUrl: String, path: String): String = urlFor(baseUrl, path).trimEnd('/')

    /** Varian alamat halaman untuk percobaan ulang: tanpa garis miring, bergaris miring, lalu `http` bila dasar `https`. */
    private fun pageVariants(baseUrl: String, path: String): List<String> {
        val base = baseUrl.trimEnd('/')
        val p = if (path.startsWith("/")) path else "/$path"
        val bare = base + p
        val http = if (base.startsWith("https://", true)) "http://" + base.substring(8) + p else bare
        return listOf(bare.trimEnd('/'), bare, http.trimEnd('/')).distinct()
    }

    // ------------------------------------------------------------------------------------------------ Katalog

    private fun cleanTitle(raw: String): String = raw
        .replace(Regex("""\s*Sub(?:title)?\s*Indo(?:nesia)?.*$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*-\s*Series\s*$""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*\((?:19|20)\d{2}\)\s*$"""), "")
        .trim()

    private fun yearOf(raw: String): Int? = Regex("""(?:(?:19|20)\d{2})""").find(raw)?.value?.toIntOrNull()

    private fun card(el: Element, baseUrl: String, series: Boolean): Anime? {
        val link = el.selectFirst("figure > a[href], a.pk[href], h3 a[href], h2 a[href], a[href]") ?: return null
        val href = fixUrl(baseUrl, link.attr("href")).ifBlank { return null }
        val path = canonicalPath(href)
        if (path == "/") return null
        val rawTitle = el.selectFirst("h3.poster-title, h3 a, h2 a, h3, h2")?.text()?.trim()?.ifBlank { null }
            ?: link.attr("title").trim().ifBlank { null }
            ?: return null
        val title = cleanTitle(rawTitle).ifBlank { return null }
        val poster = imgAttr(el.selectFirst("img"), baseUrl)
        val meta = el.selectFirst(".meta, .info, time")?.text().orEmpty()
        val year = yearOf(meta) ?: yearOf(href)
        val genres = el.select("div.genre a, .tag-list a[href*='/genre/']").map { it.text().trim() }.filter { it.isNotBlank() }
        return Anime(
            id = idOf(VipKeys.of(series, path)), title = title, cover = poster, genres = genres,
            eps = if (series) null else 1, status = if (series) "Currently Airing" else "Finished Airing",
            airing = series, type = if (series) "Series" else "Movie", year = year,
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = VipKeys.of(series, path),
        )
    }

    private fun parseCatalog(doc: Document, baseUrl: String, series: Boolean): List<Anime> =
        doc.select("article").mapNotNull { card(it, baseUrl, series) }.distinctBy { it.id }

    private suspend fun doc(url: String, referer: String): Document = withContext(Dispatchers.IO) {
        try {
            SourceHttp.doc(url, headers(referer))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            throw ApiError("Tidak bisa terhubung ke NinoNime VIP. Periksa koneksi internet.")
        }
    }

    private fun listPath(shelf: DramaShelf): Pair<String, Boolean> = when (shelf) {
        DramaShelf.TRENDING -> "/populer/" to true
        DramaShelf.TOP_JAPAN -> "/series/asian" to false
        DramaShelf.TOP_KOREA -> "/series/asian" to false
        DramaShelf.BOX_MOVIES -> "/bioskop/" to true
        DramaShelf.LATEST_SERIES -> "/release/" to false
        DramaShelf.LATEST_MOVIES -> "/" to true
    }

    suspend fun section(shelf: DramaShelf, page: Int): AnimePage {
        val (path, series) = listPath(shelf)
        val baseUrl = baseOf(!series)
        val key = "sec|${shelf.key}|$page"
        pageCache.get(key)?.let { return it }
        val items = parseCatalog(doc(urlFor(baseUrl, path), "$baseUrl/"), baseUrl, series)
        val result = AnimePage(items, false)      // paginasi situs belum dikonfirmasi: satu halaman
        if (items.isNotEmpty()) pageCache.put(key, result)
        return result
    }

    override suspend fun getHot(): List<Anime> = section(DramaShelf.TRENDING, 1).items.take(10)
    override suspend fun latestPage(page: Int): AnimePage = section(DramaShelf.LATEST_MOVIES, page)
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun getCompleted(page: Int): List<Anime> = section(DramaShelf.LATEST_SERIES, page).items
    override suspend fun getMovies(page: Int): List<Anime> = section(DramaShelf.LATEST_MOVIES, page).items

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isBlank()) return AnimePage(emptyList(), false)
        val key = "genre|$slug|$page"
        pageCache.get(key)?.let { return it }
        val items = parseCatalog(doc(urlFor(seriesBase, "/genre/$slug/"), "$seriesBase/"), seriesBase, true)
        val result = AnimePage(items, false)
        if (items.isNotEmpty()) pageCache.put(key, result)
        return result
    }

    /** Halaman dari satu negara (ISO-2) pada situs film; kode tak dikenal = kosong tanpa permintaan. */
    suspend fun byCountry(code: String, page: Int): AnimePage {
        val slug = COUNTRY_SLUGS[DramaCountries.clean(code)] ?: return AnimePage(emptyList(), false)
        val key = "country|$slug|$page"
        pageCache.get(key)?.let { return it }
        val items = parseCatalog(doc(urlFor(seriesBase, "/country/$slug/"), "$seriesBase/"), seriesBase, true)
        val result = AnimePage(items, false)
        if (items.isNotEmpty()) pageCache.put(key, result)
        return result
    }

    suspend fun genres(): List<DramaGenre> {
        val doc = runCatching { doc("$movieBase/", "$movieBase/") }.getOrNull() ?: return emptyList()
        return doc.select("a[href*='/genre/']").mapNotNull { a ->
            val slug = canonicalPath(a.attr("href")).substringAfter("/genre/").trim('/')
            val name = a.text().trim()
            if (slug.isBlank() || name.isBlank()) null else DramaGenre(slug, name)
        }.filterNot { GenreLogic.isAdult(it.slug) || GenreLogic.isAdult(it.name) }
            .distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    // ------------------------------------------------------------------------------------------------ Pencarian

    /**
     * Halaman daftar yang diarungi sebagai cadangan bila API pencarian kosong/gagal (hanya memuat judul terbaru/populer,
     * jadi judul lama seperti "Blind" (2022) harus lewat API).
     */
    private suspend fun crawl(movie: Boolean): List<Anime> {
        val key = if (movie) "m" else "s"
        crawlCache.get(key)?.let { return it }
        val baseUrl = baseOf(movie)
        val paths = if (movie) listOf("/populer/", "/rating-tertinggi/") else listOf("/release/", "/series/asian")
        val items = coroutineScope {
            paths.map { p -> async { runCatching { parseCatalog(doc(urlFor(baseUrl, p), "$baseUrl/"), baseUrl, !movie) }.getOrDefault(emptyList()) } }
                .awaitAll().flatten()
        }.distinctBy { it.id }
        if (items.isNotEmpty()) crawlCache.put(key, items)
        return items
    }

    /**
     * Alamat API pencarian yang dipakai skrip situs sendiri (`search.php?s=`), beserta host poster. Keduanya dibaca dari
     * atribut `data-search_url`/`data-thumbnail_url` halaman utama supaya ikut bila situs memindahkan host API.
     * Di-cache [SEARCH_API_TTL_MS]; gagal membaca → [SEARCH_FALLBACK] (host API yang dikenal).
     */
    private suspend fun searchApi(baseUrl: String): SearchApi = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        searchApiCache?.let { (t, api) -> if (now - t < SEARCH_API_TTL_MS) return@withContext api }
        val home = runCatching { SourceHttp.get("$baseUrl/", headers("$baseUrl/")) }.getOrNull().orEmpty()
        fun attr(re: Regex): String? = re.find(home)?.groupValues?.getOrNull(1)?.trim()?.takeIf { it.startsWith("http", true) }
        val api = SearchApi(
            endpoint = ((attr(Regex("""data-search_url=['"]([^'"]+)['"]""")) ?: SEARCH_FALLBACK).trimEnd('/')) + "/",
            thumbs = attr(Regex("""data-thumbnail_url=['"]([^'"]+)['"]""")).orEmpty().trimEnd('/') + "/",
        )
        searchApiCache = now to api
        api
    }

    /** Kartu dari satu baris API pencarian (`type`: `movie`/`series`, `slug` tanpa garis miring awal). */
    private fun searchCard(o: JsonObject, thumbs: String): Anime? {
        val slug = o.str("slug")?.trim()?.trim('/')?.ifBlank { null } ?: return null
        val rawTitle = o.str("title").orEmpty()
        val series = VipKeys.isSeriesCard(o.str("type"), rawTitle)
        val title = cleanTitle(rawTitle).ifBlank { return null }
        val poster = o.str("poster").orEmpty().let { if (it.startsWith("http", true)) it else thumbs + it }
        return Anime(
            id = idOf(VipKeys.of(series, "/$slug")), title = title, cover = poster,
            eps = if (series) o.int("episode")?.takeIf { it > 0 } else 1,
            status = if (series) "Currently Airing" else "Finished Airing", airing = series,
            type = if (series) "Series" else "Movie", year = o.int("year")?.takeIf { it > 1800 },
            genres = o.str("genre").orEmpty().split(',', '·').map { it.trim() }.filter { it.isNotBlank() },
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = VipKeys.of(series, "/$slug"),
        )
    }

    /** Hasil API pencarian situs (semua jenis; penyaringan jenis dilakukan pemanggil). */
    private suspend fun apiSearch(query: String, page: Int): List<Anime> {
        val baseUrl = movieBase
        val api = searchApi(baseUrl)
        val url = api.endpoint + "search.php?s=" + URLEncoder.encode(query, "UTF-8") + "&page=" + page.coerceAtLeast(1)
        val raw = SourceHttp.get(url, headers("$baseUrl/"))
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return emptyList()
        val arr = root["data"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let { o -> searchCard(o, api.thumbs) } }.distinctBy { it.id }
    }

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        if (q.isEmpty()) return latestPage(page)
        // API pencarian dulu (menjangkau katalog penuh), daftar halaman sebagai tambahan; keduanya berjalan bersama.
        val (api, movies, series) = coroutineScope {
            val a = async { runCatching { apiSearch(q, page) }.getOrDefault(emptyList()) }
            val m = async { runCatching { crawl(true) }.getOrDefault(emptyList()) }
            val s = async { runCatching { crawl(false) }.getOrDefault(emptyList()) }
            Triple(a.await(), m.await(), s.await())
        }
        val all = (api + movies + series).filter { GenreLogic.titleMatches(it.title, q) }.distinctBy { it.id }
        val typed = when {
            type.isBlank() -> all
            type.equals("Movie", true) -> all.filter { it.type == "Movie" }
            type.equals("Series", true) -> all.filter { it.type == "Series" }
            else -> all.filter { it.type.equals(type, true) }
        }
        return AnimePage(typed, false)
    }

    // ------------------------------------------------------------------------------------------------ Detail & episode

    /**
     * Halaman series yang benar-benar memuat daftar episode atau iframe pemutar: dasar-dasar di [seriesBases] dicoba
     * berurutan dan hasil pertama yang "hidup" dipakai. Bila semuanya kosong, hasil percobaan pertama tetap dikembalikan
     * supaya pemanggil masih punya halaman untuk dibuka sebagai WebView. null = tidak satu pun dasar bisa dihubungi.
     */
    private suspend fun loadSeries(path: String): Pair<Document, String>? {
        var first: Pair<Document, String>? = null
        // Dasar yang terakhir berhasil dipakai lebih dulu: config yang salah tidak perlu diprobe ulang tiap kali.
        val known = seriesBaseKnown
        val bases = if (known == null) seriesBases else listOf(known) + seriesBases.filterNot { it == known }
        for (b in bases) {
            val d = runCatching { doc(plainUrl(b, path), "$b/") }.getOrNull() ?: continue
            val pair = d to b
            if (first == null) first = pair
            if (parseEpisodes(d, b).isNotEmpty() || VipEmbeds.extract(d.html(), plainUrl(b, path)).isNotEmpty()) {
                seriesBaseKnown = b
                return pair
            }
        }
        return first
    }

    /** Halaman pengalihan LK21 → Nontondrama: slug itu sebenarnya Series walau berkunci `m:` (mis. kunci lama). */
    private fun Document.isNontondramaRedirect(): Boolean =
        selectFirst("h1")?.text()?.contains("nontondrama", true) == true ||
            selectFirst("title")?.text()?.contains("nontondrama", true) == true

    override suspend fun getDetail(sourceKey: String): ContentDetail {
        val (movieKey, path) = parseKey(sourceKey)
        val canon = canonicalPath(path)
        detailCache.get(VipKeys.of(!movieKey, canon))?.let { return it }
        // Halaman film yang ternyata hanya mengalihkan ke Nontondrama diperlakukan sebagai series (kunci lama `m:`).
        var pair: Pair<Document, String>? = null
        if (movieKey) {
            val d = doc(urlFor(movieBase, path), "$movieBase/")
            if (d.isNontondramaRedirect()) {
                DramaBackupLog.step("vip", sourceKey, "pengalihan ke Nontondrama → jalur series")
                pair = loadSeries(path) ?: (d to movieBase)
            } else pair = d to movieBase
        } else pair = loadSeries(path)
        val (doc, baseUrl) = pair ?: missing()
        val movie = movieKey && !doc.isNontondramaRedirect()
        val key = VipKeys.of(!movie, canon)
        detailCache.get(key)?.let { return it }
        if (!movie) DramaBackupLog.step("vip", sourceKey, "detail series lewat $baseUrl")
        val rawTitle = doc.selectFirst("h1, h2.title, .title")?.text()?.trim().orEmpty()
        val title = cleanTitle(rawTitle).ifBlank { return missing() }
        val ogImage = doc.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        val poster = imgAttr(doc.selectFirst("figure img, .poster img, .cover img"), baseUrl).ifBlank { ogImage }
        val synopsis = doc.selectFirst("meta[property='og:description']")?.attr("content")?.trim()
            ?: doc.select(".synopsis, .entry-content p").map { it.text().trim() }.firstOrNull { it.isNotBlank() }.orEmpty()
        val genres = doc.select(".tag-list a[href*='/genre/'], a[href*='/genre/']").map { it.text().trim() }.filter { it.isNotBlank() }.distinct()
        val country = doc.selectFirst(".tag-list a[href*='/country/']")?.text()?.trim()
        val year = doc.selectFirst("time, .meta")?.text()?.let(::yearOf) ?: yearOf(rawTitle)

        val episodes = if (movie) {
            listOf(EpInfo(n = 1, title = title, aired = "", filler = false, key = key, season = 0, no = 1))
        } else {
            parseEpisodes(doc, baseUrl).ifEmpty {
                DramaBackupLog.step("vip", sourceKey, "halaman $baseUrl memuat 0 episode")
                listOf(EpInfo(n = 1, title = title, aired = "", filler = false, key = key, season = 0, no = 1))
            }
        }
        val allGenres = buildList { addAll(genres); country?.takeIf { it.isNotBlank() }?.let { add(it) } }
        val anime = Anime(
            id = idOf(key), title = title, cover = poster, backdrop = ogImage, score = null, eps = episodes.size,
            status = if (movie) "Finished Airing" else "Currently Airing", airing = !movie, type = if (movie) "Movie" else "Series",
            year = year, genres = allGenres, synopsis = synopsis,
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = key,
        )
        val detail = ContentDetail(anime, episodes)
        detailCache.put(key, detail)
        return detail
    }

    /** Episode series dari `<script id="season-data">` (seluruh season) + tautan/dropdown HTML, urut `(season, no)`. */
    private fun parseEpisodes(doc: Document, baseUrl: String): List<EpInfo> =
        VipEpisodes.parseAll(doc.html(), baseUrl).map { ep ->
            EpInfo(
                n = EpCode.code(ep.season, ep.no),
                title = ep.title,
                aired = "",
                filler = false,
                key = VipKeys.of(true, ep.path),
                season = ep.season,
                no = ep.no,
            )
        }

    private fun missing(): Nothing = throw ApiError("Judul drama ini tidak ditemukan di NinoNime VIP.")

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = getDetail(sourceKey).episodes

    override suspend fun related(sourceKey: String): List<Anime> = runCatching {
        val key = getDetail(sourceKey).anime.title.split(' ').take(2).joinToString(" ")
        search(key, 1).filter { it.sourceKey != sourceKey }.take(10)
    }.getOrDefault(emptyList())

    // ------------------------------------------------------------------------------------------------ Pemutar

    /** Satu percobaan memuat halaman; [status]/[error] dicatat ke log bila halamannya ternyata tanpa pemutar. */
    private data class PageTry(val url: String, val status: Int?, val error: String?, val html: String?)

    /** GET halaman dengan header situs; tidak pernah melempar (batal pun ditelan agar halaman terakhir tetap dipakai). */
    private suspend fun tryPage(url: String, referer: String): PageTry = try {
        PageTry(url, 200, null, SourceHttp.get(url, headers(referer)))
    } catch (e: kotlinx.coroutines.CancellationException) {
        PageTry(url, null, "dibatalkan", null)
    } catch (e: ApiError) {
        PageTry(url, e.status, e.message, null)
    } catch (e: Exception) {
        PageTry(url, null, e.message ?: e.javaClass.simpleName, null)
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val (movieKey, path) = parseKey(episodeKey)
        val isEpisode = Regex(EP, RegexOption.IGNORE_CASE).containsMatchIn(path)
        var baseUrl = baseOf(movieKey)
        var pageUrl = plainUrl(baseUrl, path)
        var loaded: Document? = null
        // Halaman film yang ternyata pengalihan ke Nontondrama (kunci lama `m:`) tetap dilayani lewat jalur series.
        val asSeries = !movieKey || run {
            loaded = runCatching { doc(pageUrl, "$baseUrl/") }.getOrNull()
            val redirect = loaded?.isNontondramaRedirect() == true
            if (redirect) DramaBackupLog.step("vip", episodeKey, "pengalihan ke Nontondrama → jalur series")
            redirect
        }
        if (asSeries) {
            // Kunci series selalu dicari di dasar yang benar-benar memuat daftar episode, bukan dasar dari config apa adanya.
            val hit = loadSeries(path)
            if (hit != null) { baseUrl = hit.second; pageUrl = plainUrl(baseUrl, path); loaded = hit.first }
        }
        // Kunci yang menunjuk halaman judul series (bukan halaman episode) tak punya iframe: buka episode pertamanya,
        // supaya WebView menerima halaman pemutar yang ringan (iframe p2p/hydrax) dengan Referer domain series.
        if (loaded != null && asSeries && !isEpisode) {
            val first = parseEpisodes(loaded, baseUrl).firstOrNull()?.let { parseKey(it.key).second }
            if (first != null) {
                pageUrl = plainUrl(baseUrl, first)
                loaded = runCatching { doc(pageUrl, "$baseUrl/") }.getOrNull()
            }
        }
        DramaBackupLog.step("vip", episodeKey, "halaman ${pageUrl.take(90)} (dasar $baseUrl)")
        // Pemutar halaman episode ada di satu iframe `#main-player` (server p2p/cast/hydrax di tautan `data-url`). Halaman yang
        // dimuat loadSeries bisa berupa halaman lain (blokir/redirect), jadi bila tak satu pun ada, varian alamat dicoba lagi.
        var embeds = VipEmbeds.extract(loaded?.html().orEmpty(), pageUrl)
        DramaBackupLog.step(
            "vip", episodeKey,
            "iframe=${embeds.size} html=${loaded?.html()?.length ?: 0}${if (loaded == null) " · halaman gagal dimuat" else ""}",
        )
        if (embeds.isEmpty()) {
            for (variant in pageVariants(baseUrl, path)) {
                if (variant == pageUrl) continue
                val t = tryPage(variant, "$baseUrl/")
                DramaBackupLog.step(
                    "vip", episodeKey,
                    "ulang ${t.url.take(90)} · ${t.status ?: "gagal"} · ${t.html?.length ?: 0} byte ${t.error.orEmpty()}".trim(),
                )
                val found = VipEmbeds.extract(t.html ?: continue, t.url)
                if (found.isNotEmpty()) { pageUrl = t.url; embeds = found; break }
            }
        }
        // Hybrid: utamakan Direct (ExoPlayer) dari p2p/hydrax; bila semua Direct gagal (mis. proteksi MSE/blob Hydrax),
        // jatuhkan ke WebView dengan pemblokir iklan ketat agar server NinoNime VIP tetap bisa diputar.
        val directOut = ArrayList<VideoStream>()
        val embedFallback = ArrayList<VideoStream>()
        val seen = HashSet<String>()
        for (embed in embeds) {
            val res = runCatching { withTimeoutOrNull(7_000) { resolveStreams(embed, pageUrl) } }.getOrNull().orEmpty()
            for (s in res) {
                if (!seen.add(s.url)) continue
                if (s.isEmbed) embedFallback += s else directOut += s
            }
        }
        val out = if (directOut.isNotEmpty()) directOut else embedFallback.take(1)
        if (out.isEmpty()) DramaBackupLog.step("vip", episodeKey, "tak ada stream dari ${embeds.size} iframe")
        return out
    }

    /**
     * Stream hybrid dari satu alamat pemutar:
     * 1. Selesaikan pembungkus `…/iframe3/<server>/<id>` lewat `/api.php`.
     * 2. Coba ambil stream Direct ExoPlayer (`playcdn` HLS atau `hydrax`/`abyss`/`short.icu` MP4/HLS).
     * 3. Bila Direct gagal pada pemutar Hydrax/Abyss/Short.icu atau pemutar Web lain, kembalikan fallback WebView bersih.
     */
    private suspend fun resolveStreams(embedUrl: String, pageUrl: String): List<VideoStream> {
        val target = resolveEmbed(embedUrl) ?: embedUrl.takeUnless { it.contains("/iframe3/") } ?: return emptyList()
        return when (VipEmbeds.rank(target)) {
            0 -> playCdnStreams(target).ifEmpty { listOf(embedStream(target, pageUrl)) }
            2 -> hydraxStreams(target, pageUrl)
            else -> if (VipEmbeds.isPlayer(target)) listOf(embedStream(target, pageUrl)) else emptyList()
        }
    }

    private fun embedStream(targetUrl: String, referer: String): VideoStream {
        val ref = runCatching {
            val u = java.net.URI(referer)
            "${u.scheme}://${u.host}/"
        }.getOrDefault(referer)
        return VideoStream(
            DIRECT_SERVER,
            "Web",
            targetUrl,
            headers = mapOf("User-Agent" to CHROME_UA, "Referer" to ref),
            isEmbed = true,
        )
    }

    /** Alamat pemutar sebenarnya dari pembungkus `…/iframe3/<server>/<id>`: POST `/api.php` (`host`, `id`) → `embedUrl`. */
    private suspend fun resolveEmbed(embedUrl: String): String? {
        val m = Regex("""/iframe3/([a-z0-9]+)/([A-Za-z0-9_-]+)""").find(embedUrl) ?: return null
        val api = "https://${java.net.URI(embedUrl).host}/api.php"
        val raw = runCatching {
            SourceHttp.postForm(api, mapOf("host" to m.groupValues[1], "id" to m.groupValues[2]), headers(embedUrl))
        }.getOrNull() ?: return null
        val target = runCatching { (json.parseToJsonElement(raw) as? JsonObject)?.str("embedUrl") }.getOrNull()
        if (target.isNullOrBlank() || !target.startsWith("http", true)) return null
        DramaBackupLog.step("vip", embedUrl, "pemutar ${target.take(80)}")
        return target
    }

    /**
     * Playlist HLS PlayCDN (`/verify/<slug>` → `fileUrl`, segmen MPEG-TS `*.pict`), dimainkan ExoPlayer tanpa iklan.
     * Nama berkas playlist ("480.m3u8") tidak mencerminkan resolusi asli, jadi label dibiarkan "Auto" dan teks kualitas
     * mengikuti resolusi yang benar-benar terdeteksi pemutar.
     */
    private suspend fun playCdnStreams(playerUrl: String): List<VideoStream> {
        val u = runCatching { java.net.URI(playerUrl) }.getOrNull() ?: return emptyList()
        val slug = u.path.orEmpty().trim('/').substringAfterLast('/').ifBlank { return emptyList() }
        val raw = runCatching { SourceHttp.get("${u.scheme}://${u.host}/verify/$slug", headers(playerUrl)) }.getOrNull()
            ?: return emptyList()
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return emptyList()
        if (!root.str("status").equals("success", true)) return emptyList()
        val file = root.str("fileUrl")?.takeIf { it.startsWith("http", true) } ?: return emptyList()
        val headers = mapOf("User-Agent" to CHROME_UA, "Referer" to playerUrl)
        // fileUrl bisa playlist satu resolusi; pemutar web P2P menawarkan 480p/720p/1080p. Cari master, atau varian terpisah
        // gaya playcdn, supaya ExoPlayer/lembar "Pilih Resolusi" berisi semuanya.
        // Seluruh pencarian dibatasi 3,5 dtk (jatah satu server 7 dtk termasuk api.php & verify): habis → putar fileUrl apa adanya.
        val probe = probeHeaders(playerUrl)
        var master: Pair<String, List<Int>>? = null
        val variants = withTimeoutOrNull(3_500) {
            master = findMaster(file, raw, probe)
            if (master == null) splitVariants(file, probe, headers) else emptyList()
        }
        master?.let { m ->
            DramaBackupLog.step("vip", playerUrl, "playcdn master ${m.first.take(90)} · varian=${m.second}")
            return listOf(VideoStream(DIRECT_SERVER, "Auto", m.first, headers, isHls = true, isEmbed = false))
        }
        DramaBackupLog.step("vip", playerUrl, "playcdn verify keys=${root.keys.joinToString(",")} · fileUrl=${file.take(90)} · master=- · varian=${variants?.map { it.height } ?: "batas waktu"}")
        if (variants != null && variants.size >= 2) {
            val top = variants.first()
            return listOf(VideoStream(DIRECT_SERVER, top.quality, top.url, headers, isHls = true, isEmbed = false, variants = variants))
        }
        return listOf(VideoStream(DIRECT_SERVER, "Auto", file, headers, isHls = true, isEmbed = false))
    }

    /** Header seperti permintaan XHR hls.js di halaman pemutar: Referer & Origin = asal pemutar (mis. https://playcdn.de/). */
    private fun probeHeaders(playerUrl: String): Map<String, String> {
        val origin = runCatching { java.net.URI(playerUrl).let { "${it.scheme}://${it.host}" } }.getOrDefault("https://playcdn.de")
        return mapOf("User-Agent" to CHROME_UA, "Referer" to "$origin/", "Origin" to origin, "Accept" to "*/*")
    }

    /** GET ringan (maks [maxBytes], opsional Range) → (kode HTTP, isi). Gagal/timeout → kode 0. Kode bukan 2xx dicatat di log. */
    private suspend fun fetchSmall(url: String, hdrs: Map<String, String>, maxBytes: Int = 256 * 1024, range: Boolean = false): Pair<Int, ByteArray> {
        val res = withTimeoutOrNull(2_000) {
            runCatching {
                val b = okhttp3.Request.Builder().url(url)
                hdrs.forEach { (k, v) -> b.header(k, v) }
                if (range) b.header("Range", "bytes=0-${maxBytes - 1}")
                SourceHttp.await(SourceHttp.client.newCall(b.build())) { r ->
                    val body = if (r.isSuccessful) r.body?.source()?.let { src -> src.request(maxBytes.toLong()); val n = minOf(src.buffer.size, maxBytes.toLong()); src.buffer.readByteArray(n) } else null
                    r.code to (body ?: ByteArray(0))
                }
            }.getOrNull()
        } ?: (0 to ByteArray(0))
        if (res.first !in 200..299) DramaBackupLog.step("vip", url.take(120), "playcdn probe HTTP ${res.first}")
        return res
    }

    /**
     * Master playlist (alamat + tinggi variannya) untuk [file]: [file] sendiri bila sudah master, lalu alamat `.m3u8` lain di
     * respons verify [verifyRaw], lalu nama master lazim di folder yang sama dan satu folder di atasnya. null = tidak ada master.
     */
    private suspend fun findMaster(file: String, verifyRaw: String, hdrs: Map<String, String>): Pair<String, List<Int>>? {
        suspend fun read(u: String): String? = fetchSmall(u, hdrs).let { (c, b) -> if (c in 200..299) String(b) else null }
        val first = read(file)
        if (first != null && HlsMaster.isMaster(first)) return file to HlsMaster.variantHeights(first)
        val cands = (HlsMaster.m3u8Urls(verifyRaw) + HlsMaster.masterCandidates(file)).filter { it != file }.distinct().take(8)
        return coroutineScope {
            cands.map { u -> async { read(u)?.takeIf { HlsMaster.isMaster(it) }?.let { u to HlsMaster.variantHeights(it) } } }.awaitAll()
                .filterNotNull().maxByOrNull { it.second.size }
        }
    }

    /**
     * Tanpa master: varian terpisah gaya playcdn (`/playlist/<hash>/<N>/480.m3u8`, atau 720/1080.m3u8 di folder sama).
     * Tinggi dibaca dari SPS H.264 di awal segmen pertama (Range 128 KB per varian, lewat jaringan HP); bila tak terbaca
     * (segmen dibungkus/HEVC) dipakai nama berkas (`720.m3u8` → 720p). Playlist yang segmennya tak terjangkau dibuang;
     * duplikat = segmen pertama sama ([HlsMaster.pickVariants]). Kurang dari dua → kosong.
     */
    private suspend fun splitVariants(file: String, probe: Map<String, String>, playHeaders: Map<String, String>): List<VideoVariant> = coroutineScope {
        val urls = listOf(file) + HlsMaster.siblingCandidates(file)
        val found = urls.map { u ->
            async {
                val (c, b) = fetchSmall(u, probe)
                val text = if (c in 200..299) String(b) else return@async null
                if (!HlsMaster.isMediaPlaylist(text) || HlsMaster.isEncrypted(text)) return@async null
                val seg = HlsMaster.firstSegment(text, u) ?: return@async null
                val (sc, sb) = fetchSmall(seg, probe, maxBytes = 128 * 1024, range = true)
                // segmen harus terjangkau (200/206); SPS tak terbaca (mis. segmen .pict dibungkus) → tinggi dari nama berkas
                if (sc !in 200..299) return@async null
                val h = HlsMaster.h264Height(sb)
                if (h == null) DramaBackupLog.step("vip", u.take(120), "playcdn SPS tak terbaca (HTTP $sc) → label dari nama: ${HlsMaster.heightFromName(u)?.let { "${it}p" } ?: "-"}")
                HlsMaster.Probe(u, seg, h)
            }
        }.awaitAll().filterNotNull()
        HlsMaster.pickVariants(found)
            .map { VideoVariant("${it.height}p", it.height, it.url, isHls = true, headers = playHeaders) }
            .takeIf { it.size >= 2 } ?: emptyList()
    }

    private val HYDRAX_INNER_RE = Regex("""https?://(?:[\w.-]*\.)?(?:abyssplayer\.com|abysscdn\.com|abyss\.to|playhydrax\.com|hydrax\.net|short\.icu)/[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val DIRECT_M3U8_RE = Regex("""https?://[^\s"'<>\\]+\.m3u8(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)
    private val DIRECT_MP4_RE = Regex("""https?://[^\s"'<>\\]+\.mp4(?:\?[^\s"'<>\\]*)?""", RegexOption.IGNORE_CASE)

    /**
     * Pendekatan hybrid HYDRAX / Abyss / Short.icu:
     * 1. Prioritas ExoPlayer: ikuti redirect (`short.icu` → `abyssplayer`/`abysscdn`), coba dekripsi `datas` via `dec-abyss`
     *    atau ambil URL `.m3u8`/`.mp4` langsung beserta header wajib (`Referer`, `User-Agent`).
     * 2. Fallback WebView: bila Hydrax memakai proteksi MSE/blob custom yang tidak kompatibel ExoPlayer, kembalikan stream
     *    `isEmbed = true` agar diputar lewat WebView dengan ad-block ketat (`EmbedGuard`).
     */
    private suspend fun hydraxStreams(iframeUrl: String, pageUrl: String): List<VideoStream> {
        val probe = runCatching { SourceHttp.probe(iframeUrl, 5) }.getOrNull()
        var playerUrl = probe?.finalUrl?.takeIf { it.startsWith("http", true) } ?: iframeUrl
        var playerHtml = probe?.body.orEmpty()
        if (playerHtml.isEmpty()) {
            playerHtml = runCatching { SourceHttp.get(playerUrl, headers(pageUrl)) }.getOrNull().orEmpty()
        }
        val innerUrl = HYDRAX_INNER_RE.find(playerHtml)?.value?.takeIf { !it.equals(playerUrl, true) }
        if (innerUrl != null) {
            val innerHtml = runCatching { SourceHttp.get(innerUrl, headers(playerUrl)) }.getOrNull()
            if (!innerHtml.isNullOrBlank()) {
                playerUrl = innerUrl
                playerHtml = innerHtml
            }
        }
        val playerOrigin = runCatching {
            val u = java.net.URI(playerUrl)
            "${u.scheme}://${u.host}/"
        }.getOrDefault(ABYSS_REFERER)

        // 1a. Dekripsi payload `datas` (Abyss/Hydrax)
        val enc = Regex("""(?:const\s+|var\s+|let\s+)?datas\s*=\s*["']([^"']+)["']""").find(playerHtml)?.groupValues?.getOrNull(1)
        val sources = enc?.let { decAbyss(it) }
        if (!sources.isNullOrEmpty()) {
            val qualities = sources.mapNotNull { obj ->
                if (!isEnabled(obj)) return@mapNotNull null
                val srcUrl = obj.str("url")?.takeIf { u ->
                    u.startsWith("http", true) && runCatching { java.net.URI(u).rawPath.orEmpty() }.getOrDefault("").let { it.isNotBlank() && it != "/" }
                } ?: return@mapNotNull null
                val label = listOfNotNull(obj.str("type"), obj.str("label"), obj.str("quality")).firstOrNull { it.isNotBlank() }
                val height = qualityHeight(label) ?: heightFromResId(obj.str("res_id"))
                AbyssQuality(if (height > 0) "${height}p" else (label ?: "Video"), height, srcUrl, obj.str("codec").orEmpty())
            }.groupBy { it.height }.values.flatMap { same ->
                if (same.size <= 1 || same.first().height == 0) same
                else listOf(same.firstOrNull { it.codec.equals("h264", true) } ?: same.first())
            }.distinctBy { it.url }.sortedByDescending { it.height }
            if (qualities.isNotEmpty()) {
                val preferred = qualities.firstOrNull { it.height == 720 } ?: qualities.firstOrNull { it.height == 1080 } ?: qualities.first()
                val hdrs = mapOf("User-Agent" to CHROME_UA, "Referer" to playerOrigin)
                val isHls = preferred.url.contains(".m3u8", true)
                val variants = qualities.map { VideoVariant(it.label, it.height, it.url, isHls = it.url.contains(".m3u8", true), headers = hdrs) }
                return listOf(VideoStream(DIRECT_SERVER, preferred.label, preferred.url, hdrs, isHls = isHls, isEmbed = false, variants = variants))
            }
        }

        // 1b. URL .m3u8 / .mp4 langsung di skrip halaman pemutar (abaikan iklan/preview)
        val directHls = DIRECT_M3U8_RE.find(playerHtml)?.value?.takeIf { !it.contains("mux.dev", true) }
        if (directHls != null) {
            val hdrs = mapOf("User-Agent" to CHROME_UA, "Referer" to playerOrigin)
            // sama dengan playcdn: utamakan master supaya semua resolusi tampil di "Pilih Resolusi"
            val master = withTimeoutOrNull(2_500) { findMaster(directHls, playerHtml, probeHeaders(playerUrl)) }?.first
            return listOf(VideoStream(DIRECT_SERVER, "Auto", master ?: directHls, hdrs, isHls = true, isEmbed = false))
        }
        val directMp4 = DIRECT_MP4_RE.findAll(playerHtml).map { it.value }
            .firstOrNull { u -> !u.contains("preview", true) && !u.contains("thumb", true) && !u.contains("ads", true) }
        if (directMp4 != null) {
            val hdrs = mapOf("User-Agent" to CHROME_UA, "Referer" to playerOrigin)
            return listOf(VideoStream(DIRECT_SERVER, "Auto", directMp4, hdrs, isHls = false, isEmbed = false))
        }

        // 2. Fallback WebView + ad-block ketat (MSE / blob / proteksi Hydrax custom)
        DramaBackupLog.step("vip", playerUrl, "Hydrax fallback WebView (proteksi MSE/blob atau dekripsi gagal)")
        return listOf(embedStream(playerUrl, pageUrl))
    }

    private data class AbyssQuality(val label: String, val height: Int, val url: String, val codec: String)

    private suspend fun decAbyss(text: String): List<JsonObject>? {
        val payload = buildJsonObject { put("text", text) }.toString()
        val raw = runCatching {
            SourceHttp.postJson(DEC_API, payload, mapOf("Origin" to "https://playhydrax.com", "Referer" to "https://playhydrax.com/"))
        }.getOrNull() ?: return null
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val status = (root["status"] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
        if (status != null && status != 200) return null
        val arr = (root["result"] as? JsonObject)?.get("sources") as? JsonArray ?: return null
        return arr.mapNotNull { it as? JsonObject }.takeIf { it.isNotEmpty() }
    }

    private fun qualityHeight(raw: String?): Int? {
        val s = raw?.lowercase(Locale.ROOT) ?: return null
        return when {
            s.contains("2160") || s.contains("4k") -> 2160
            s.contains("1440") -> 1440
            s.contains("1080") || s.contains("fhd") -> 1080
            s.contains("720") -> 720
            s.contains("480") -> 480
            s.contains("360") -> 360
            s.contains("hd") -> 720
            s.contains("sd") -> 480
            else -> null
        }
    }

    private fun heightFromResId(raw: String?): Int = when (raw?.trim()?.toIntOrNull()) {
        2 -> 360; 3 -> 480; 4 -> 720; 5 -> 1080; 6 -> 2160; else -> 0
    }

    private fun isEnabled(obj: JsonObject): Boolean {
        val p = obj["status"] as? JsonPrimitive ?: return true
        if (p is JsonNull) return true
        return p.contentOrNull?.equals("false", true) != true
    }

    /**
     * Cari dan muat detail judul yang cocok di LK21/Nontondrama untuk [title]/[year]/[movie] (dipakai oleh penggabungan
     * episode di [DramaSource.getDetail] dan server cadangan [backupStreams]). Di-cache singkat di [matchCache].
     */
    suspend fun matchDetail(title: String, year: Int?, movie: Boolean, season: Int = 0): ContentDetail? {
        val baseTitle = VipEpisodes.stripSeason(title).ifBlank { title.trim() }
        val cacheKey = "${MovieBoxMatch.norm(baseTitle)}|${year ?: 0}|$movie"
        matchCache.get(cacheKey)?.let { return it }

        val wanted = if (movie) "Movie" else "Series"
        val queries = VipEpisodes.searchQueries(title)
        var hits = emptyList<Anime>()
        for (q in queries) {
            hits = runCatching { searchPage(q, wanted, 1).items }.getOrDefault(emptyList())
            if (hits.isEmpty()) hits = runCatching { searchPage(q, "", 1).items }.getOrDefault(emptyList())
            if (hits.isNotEmpty()) break
        }
        if (!movie && hits.isNotEmpty()) hits = hits.filter { it.type == "Series" }.ifEmpty { hits }
        DramaBackupLog.step("vip", cacheKey, "cari \"$baseTitle\" ($wanted): ${hits.size} hasil")
        if (hits.isEmpty()) return null

        val cands = hits.map { MbCandidate(it.title, it.sourceKey, it.year, it.type == "Movie", true) }
        val picked = VipEpisodes.pickCandidate(cands, title, year, movie, season) ?: run {
            DramaBackupLog.step("vip", cacheKey, "tidak ada kandidat cocok dari ${hits.size} hasil")
            return null
        }
        val best = hits.firstOrNull { it.sourceKey == picked.detailPath } ?: return null
        val keys = buildList {
            val forced = VipKeys.forceSeries(best.sourceKey, !movie)
            if (forced != best.sourceKey) add("$baseTitle → series" to forced)
            add(baseTitle to best.sourceKey)
        }
        DramaBackupLog.step("vip", cacheKey, "kandidat \"${best.title}\" ${best.sourceKey}")
        for ((label, key) in keys) {
            val d = runCatching { getDetail(key) }.getOrNull()
            if (d == null) { DramaBackupLog.step("vip", cacheKey, "detail $label ($key) gagal"); continue }
            if (movie || d.episodes.size > 1 || key.startsWith(VipKeys.SERIES)) {
                matchCache.put(cacheKey, d)
                return d
            }
            DramaBackupLog.step("vip", cacheKey, "detail $label ($key) hanya ${d.episodes.size} episode")
        }
        return null
    }

    /**
     * Stream cadangan untuk episode sumber Drama lain: cari judul lewat [matchDetail] → episode dengan `(season, no)` sama →
     * stream hybrid (Direct ExoPlayer dulu, WebView ad-block cadangan bila proteksi MSE/blob).
     */
    suspend fun backupStreams(episodeKey: String): List<VideoStream> {
        val ref = DramaBackupRefs.of(episodeKey) ?: run {
            DramaBackupLog.step("vip", episodeKey, "penanda judul tak dikenali")
            return emptyList()
        }
        val resolved = matchDetail(ref.title, ref.year, ref.movie, ref.season) ?: run {
            DramaBackupLog.step("vip", episodeKey, "padanan \"${ref.title}\" tidak ditemukan")
            return emptyList()
        }
        val idx = DramaBackupRefs.episodeIndex(resolved.episodes, ref, { it.season }, { it.no }) ?: run {
            DramaBackupLog.step("vip", episodeKey, "episode S${ref.season}E${ref.no} tidak ada (${resolved.episodes.size} episode)")
            return emptyList()
        }
        val out = runCatching { getStreams(resolved.episodes[idx].key) }.getOrElse { e ->
            DramaBackupLog.step("vip", episodeKey, "gagal memuat episode: ${e.message}")
            emptyList()
        }
        if (out.isEmpty()) DramaBackupLog.step("vip", episodeKey, "tanpa stream tersedia")
        DramaBackupLog.items("vip", episodeKey, out)
        return out
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }

    private val COUNTRY_SLUGS = mapOf(
        "ID" to "indonesia", "KR" to "korea", "JP" to "japan", "US" to "usa", "IN" to "india",
        "CN" to "china", "TH" to "thailand", "PH" to "philippines", "AU" to "australia", "CA" to "canada",
        "GB" to "united-kingdom", "NZ" to "new-zealand", "IE" to "ireland",
    )
}
