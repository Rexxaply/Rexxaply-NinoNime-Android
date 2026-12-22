package com.ninonime.app.data.source.drama

import com.ninonime.app.BuildConfig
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
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.canonicalSlug
import com.ninonime.app.data.source.fixUrl
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.imgAttr
import com.ninonime.app.data.source.stableId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.security.MessageDigest
import java.time.DayOfWeek
import java.util.Base64
import java.util.Locale
import javax.crypto.Cipher
import javax.crypto.spec.IvParameterSpec
import javax.crypto.spec.SecretKeySpec

/**
 * Sumber Drama & Film dari BlurayUFR (HTML WordPress), diporting dari ekstensi CloudStream `BlurayUFR.kt`.
 *
 * Discovery (rak Hub, Cari, genre, negara) dipanggil oleh [DramaSource] lalu digabung dengan IDLIX/MovieBox; judul yang
 * sama tampil sekali. Item di sini membawa `sourceId = "blurayufr"`, `category = DRAMA`, dan `sourceKey = path` situs,
 * jadi Detail & Pemutar selalu kembali ke sumber ini lewat `SourceRegistry.byId`.
 *
 * Stream: halaman episode diurai menjadi iframe pemutar; Abyss/Hydrax/Abysscdn didekripsi menjadi Direct (satu server
 * dengan varian resolusi 1080p→360p + subtitle Indonesia lebih dulu), sisanya dibuka sebagai WebView cadangan.
 */
object BlurayUfrSource : VideoSource {
    override val sourceId = "blurayufr"
    override val name = "BlurayUFR"
    override val category = ContentCategory.DRAMA

    private const val DEFAULT_BASE_URL = "https://blurayufr.site"
    private const val ID_OFFSET = SourceRanges.BLURAYUFR
    private const val CHROME_UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
    private const val ABYSS_REFERER = "https://abyssplayer.com"
    private const val SUBTITLE_CDN = "https://cdn.iamcdn.net/subtitle"
    private const val DEC_API = "https://enc-dec.app/api/dec-abyss"
    /**
     * Uji kecepatan host Abyss: [PROBE_HOSTS] kandidat ACAK (tidak selalu terjebak di host depan yang lambat). Setiap host
     * lebih dulu melewati [PROBE_SKIP_BYTES] byte — burst awal tunnel bisa jauh lebih kencang dari laju sesungguhnya — baru
     * laju bacanya diukur sampai [PROBE_MEASURE_BYTES], dengan anggaran total [PROBE_BUDGET_MS] dan batas [PROBE_TIMEOUT_MS].
     * Begitu satu host tembus [FAST_ENOUGH_BPS] langsung dipakai dan probe lain dibatalkan (hemat kuota & cepat).
     * Pemenang hanya di-cache bila mencapai [CACHE_MIN_BPS]; di bawah itu tidak disimpan agar percobaan berikutnya mencari lagi.
     */
    private const val PROBE_BUDGET_MS = 1_500L
    private const val PROBE_TIMEOUT_MS = 2_500L
    private const val PROBE_SKIP_BYTES = 256L * 1024L
    private const val PROBE_MEASURE_BYTES = 1_000_000L
    private const val PROBE_HOSTS = 6
    private const val FAST_ENOUGH_BPS = 2_000_000L
    private const val CACHE_MIN_BPS = 1_200_000L
    /** Host tercepat disimpan [HOST_CACHE_TTL_MS] (kunci = himpunan host) agar tidak diukur ulang di setiap episode. */
    private const val HOST_CACHE_TTL_MS = 10 * 60_000L
    private const val HOST_CACHE_MAX = 8
    private val hostCache = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, String>>()

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Alamat dasar berlaku: kunci `blurayufr_base_url` dari Remote Config bila valid, selain itu bawaan. */
    private val base: String get() = RemoteConfig.getUrl("blurayufr_base_url", DEFAULT_BASE_URL).trimEnd('/')

    private fun headers(referer: String = "$base/"): Map<String, String> =
        mapOf("User-Agent" to CHROME_UA, "Referer" to referer)

    // ------------------------------------------------------------------------------------------------ Katalog & rak

    private fun idOf(key: String): Int = stableId(ID_OFFSET, canonicalSlug(key))

    private fun cleanTitle(raw: String): String = raw
        .replace(Regex("""^Permalink to:\s*""", RegexOption.IGNORE_CASE), "")
        .replace(Regex("""\s*Sub(?:title)?\s*Indo(?:nesia)?.*$""", RegexOption.IGNORE_CASE), "")
        .trim()

    /** Buang akhiran ukuran thumbnail WordPress (`-300x450`, `-185x278`) supaya sampul memakai ukuran asli. */
    private fun cleanPoster(url: String?): String =
        url?.trim().orEmpty().replace(Regex("""-\d+x\d+(?=\.(?:jpg|jpeg|png|webp)(?:[?#]|$))""", RegexOption.IGNORE_CASE), "")

    private fun isSeriesHref(href: String, el: Element): Boolean =
        href.contains("/tv/", true) || href.contains("/eps/", true) || el.selectFirst(".gmr-numbeps") != null

    /**
     * Genre/tag dari kartu daftar bila ada: tautan kategori (`.gmr-movie-on`, `rel=tag`) dan kelas WordPress `category-*` / `genre-*`.
     * Kosong bila tema tidak menyertakannya; dipakai menyaring anime dari rak Top Jepang/Korea ([DramaScore.hasAnimeGenre]).
     */
    private fun genresOf(el: Element): List<String> {
        val links = el.select(".gmr-movie-on a, a[rel*=tag], a[href*='/genre/']").map { it.text().trim() }
        val classes = el.classNames().filter { it.startsWith("category-") || it.startsWith("genre-") }
            .map { it.substringAfter('-').replace('-', ' ') }.filter { it != "uncategorized" }
        return (links + classes).filter { it.isNotBlank() }.distinct()
    }

    private fun card(el: Element): Anime? {
        val link = el.selectFirst("h2.entry-title a, .content-thumbnail a, a[href]") ?: return null
        val href = fixUrl(base, link.attr("href")).ifBlank { return null }
        val path = canonicalPath(href)
        if (path == "/") return null

        val rawTitle = el.selectFirst("h2.entry-title a, h2.entry-title")?.text()?.trim()?.ifBlank { null }
            ?: link.attr("title").trim().ifBlank { null }
            ?: return null
        val title = cleanTitle(rawTitle).ifBlank { rawTitle }
        if (title.isBlank()) return null

        val poster = cleanPoster(imgAttr(el.selectFirst(".content-thumbnail img, img"), base))
        val score = el.selectFirst(".gmr-rating-item")?.text()?.trim()?.replace(',', '.')?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }
        val year = Regex("""\((\d{4})\)""").find(rawTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val series = isSeriesHref(href, el)
        val genres = genresOf(el)

        return Anime(
            id = idOf(path), title = title, cover = poster, score = score, genres = genres,
            eps = if (series) null else 1, status = if (series) "Currently Airing" else "Finished Airing",
            airing = series, type = if (series) "Series" else "Movie", year = year,
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = path,
        )
    }

    private fun parseCatalog(doc: Document): List<Anime> =
        doc.select("article.item-infinite, article.item").mapNotNull { card(it) }.distinctBy { it.id }

    private fun hasNext(doc: Document, count: Int): Boolean {
        if (doc.selectFirst("a.next.page-numbers, .pagination a.next, .nav-links a.next") != null) return true
        if (doc.selectFirst(".pagination, .page-numbers, .nav-links") != null) return false
        return count >= 12
    }

    private suspend fun doc(url: String, referer: String? = null): Document = withContext(Dispatchers.IO) {
        try {
            SourceHttp.doc(url, headers(referer ?: "$base/"))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            throw ApiError("Tidak bisa terhubung ke BlurayUFR. Periksa koneksi internet.")
        }
    }

    /** Alamat daftar [path] untuk halaman [page]; halaman >1 memakai `/page/<n>/`. */
    private fun listUrl(path: String, page: Int): String {
        val p = page.coerceAtLeast(1)
        val clean = path.trim()
        val full = when {
            clean.startsWith("http://", true) || clean.startsWith("https://", true) -> clean
            clean.startsWith("/") -> base + clean
            else -> "$base/$clean"
        }
        return if (p <= 1) full else full.trimEnd('/') + "/page/$p/"
    }

    private fun searchUrl(query: String, page: Int): String {
        val enc = URLEncoder.encode(query.trim(), "UTF-8")
        val p = page.coerceAtLeast(1)
        return if (p <= 1) "$base/?s=$enc" else "$base/page/$p/?s=$enc"
    }

    /** Judul animasi menurut arsip `/genre/animation` BlurayUFR (id kartu + judul ternormalisasi), untuk menyaring rak Top Jepang/Korea. */
    private class AnimeSet(val ids: Set<Int>, val titles: Set<String>) {
        fun has(a: Anime): Boolean = a.id in ids || MovieBoxMatch.norm(a.title).let { it.isNotEmpty() && it in titles }
    }

    private const val ANIME_PAGES = 3
    private const val ANIME_WAIT_MS = 2_500L
    private const val ANIME_TTL_MS = 30 * 60_000L
    private val animeCache = GenreLogic.TtlLru<String, AnimeSet>(1, ANIME_TTL_MS)
    private val animeScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var animeJob: Deferred<AnimeSet>? = null

    private suspend fun loadAnimeSet(): AnimeSet = coroutineScope {
        val items = (1..ANIME_PAGES).map { p ->
            async { runCatching { parseCatalog(doc(listUrl("/genre/animation", p))) }.getOrDefault(emptyList()) }
        }.awaitAll().flatten()
        AnimeSet(items.map { it.id }.toSet(), items.mapNotNull { MovieBoxMatch.norm(it.title).takeIf { n -> n.isNotEmpty() } }.toSet())
    }

    /**
     * Himpunan animasi dari cache 30 menit. Bila belum ada, satu pemuatan di latar belakang dipakai bersama (berjalan terus
     * walau penunggu menyerah) dan pemanggil menunggu paling lama [ANIME_WAIT_MS]; null = belum siap, jangan menyaring.
     */
    private suspend fun animeSet(): AnimeSet? {
        animeCache.get("animation")?.let { return it }
        val job = synchronized(animeScope) {
            animeJob?.takeIf { it.isActive } ?: animeScope.async {
                loadAnimeSet().also { if (it.ids.isNotEmpty()) animeCache.put("animation", it) }
            }.also { animeJob = it }
        }
        return withTimeoutOrNull(ANIME_WAIT_MS) { job.await() }?.takeIf { it.ids.isNotEmpty() }
    }

    /**
     * Satu rak Hub Drama versi BlurayUFR. Filter jenis disamakan dengan aturan [DramaParse.section]: rak film hanya film,
     * rak series hanya series, Top Jepang/Korea hanya series dengan label negaranya. Galat jaringan dilempar ke pemanggil.
     */
    suspend fun section(shelf: DramaShelf, page: Int = 1): AnimePage {
        val (path, country) = when (shelf) {
            DramaShelf.TRENDING -> "/" to null
            DramaShelf.TOP_JAPAN -> "/country/japan" to "Jepang"
            DramaShelf.TOP_KOREA -> "/country/korea" to "Korea"
            DramaShelf.BOX_MOVIES -> "/genre/box-office" to null
            DramaShelf.LATEST_SERIES -> "/tv" to null
            DramaShelf.LATEST_MOVIES -> "/" to null
        }
        val top = shelf == DramaShelf.TOP_JAPAN || shelf == DramaShelf.TOP_KOREA
        // himpunan judul animasi dimuat PARALEL dengan halaman daftar (maks. ANIME_WAIT_MS); bila belum siap, rak tampil tanpa saringan itu
        val (doc, anime) = coroutineScope {
            val a = if (top) async { animeSet() } else null
            val d = doc(listUrl(path, page))
            d to a?.await()
        }
        var items = parseCatalog(doc)
        items = when (shelf) {
            DramaShelf.TOP_JAPAN, DramaShelf.TOP_KOREA -> items
                .filter { it.type != "Movie" && !DramaScore.hasAnimeGenre(it.genres) && anime?.has(it) != true }
                .map { a -> a.copy(score = DramaScore.trusted(a.score, null)) }
                .map { a -> country?.let { c -> a.copy(genres = (a.genres + c).distinct()) } ?: a }
            DramaShelf.BOX_MOVIES, DramaShelf.LATEST_MOVIES -> items.filter { it.type == "Movie" }
            DramaShelf.LATEST_SERIES -> items.filter { it.type != "Movie" }
            else -> items
        }
        return AnimePage(items, items.isNotEmpty() && hasNext(doc, items.size))
    }

    override suspend fun getHot(): List<Anime> = section(DramaShelf.TRENDING, 1).items.take(10)

    override suspend fun latestPage(page: Int): AnimePage = section(DramaShelf.TRENDING, page)

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun getCompleted(page: Int): List<Anime> = section(DramaShelf.LATEST_SERIES, page).items

    override suspend fun getMovies(page: Int): List<Anime> = section(DramaShelf.LATEST_MOVIES, page).items

    suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isBlank()) return AnimePage(emptyList(), false)
        val doc = doc(listUrl("/genre/$slug", page))
        val items = parseCatalog(doc)
        return AnimePage(items, items.isNotEmpty() && hasNext(doc, items.size))
    }

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    /** Daftar judul dari satu negara (ISO-2). Kode yang tidak dikenal = halaman kosong tanpa permintaan. */
    suspend fun byCountry(code: String, page: Int): AnimePage {
        val slug = COUNTRY_SLUGS[DramaCountries.clean(code)] ?: return AnimePage(emptyList(), false)
        val doc = doc(listUrl("/country/$slug", page))
        val items = parseCatalog(doc)
        return AnimePage(items, items.isNotEmpty() && hasNext(doc, items.size))
    }

    /** Genre dari menu tautan `/genre/` di beranda; kosong = Hub memakai daftar bawaannya. */
    suspend fun genres(): List<DramaGenre> {
        val doc = runCatching { doc("$base/") }.getOrNull() ?: return emptyList()
        return doc.select("a[href*='/genre/']").mapNotNull { a ->
            val slug = canonicalPath(a.attr("href")).substringAfter("/genre/").trim('/')
            val name = a.text().trim()
            if (slug.isBlank() || name.isBlank()) null else DramaGenre(slug, name)
        }.filterNot { GenreLogic.isAdult(it.slug) || GenreLogic.isAdult(it.name) }
            .distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    // ------------------------------------------------------------------------------------------------ Pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        if (q.isEmpty()) return latestPage(page)
        val doc = doc(searchUrl(q, page))
        val all = parseCatalog(doc)
        val filtered = when {
            type.isBlank() -> all
            type.equals("Movie", true) -> all.filter { it.type == "Movie" }
            type.equals("Series", true) -> all.filter { it.type == "Series" }
            else -> all.filter { it.type.equals(type, true) }
        }
        return AnimePage(filtered, all.isNotEmpty() && hasNext(doc, all.size))
    }

    // ------------------------------------------------------------------------------------------------ Detail & episode

    override suspend fun getDetail(sourceKey: String): ContentDetail {
        val path = canonicalPath(sourceKey)
        val url = if (path.startsWith("http://", true) || path.startsWith("https://", true)) path else base + path
        val doc = doc(url)
        return parseDetail(doc, path)
    }

    private fun parseDetail(doc: Document, path: String): ContentDetail {
        val rawTitle = doc.selectFirst("h1.entry-title, h1")?.text()?.trim().orEmpty()
        val title = cleanTitle(rawTitle).ifBlank { "BlurayUFR" }
        val ogImage = doc.selectFirst("meta[property='og:image']")?.attr("content").orEmpty()
        val poster = cleanPoster(imgAttr(doc.selectFirst("figure.pull-left img, .gmr-movie-data img"), base))
            .ifBlank { cleanPoster(ogImage) }
        val backdrop = cleanPoster(ogImage)
        val plot = doc.select(".entry-content p").map { it.text().trim() }
            .firstOrNull { it.isNotBlank() && !it.startsWith("Download ", true) }
            ?: doc.selectFirst("meta[property='og:description']")?.attr("content")?.trim().orEmpty()
        val score = doc.selectFirst("[itemprop='ratingValue']")?.text()?.trim()?.replace(',', '.')
            ?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }
        val year = doc.selectFirst(".gmr-moviedata time, .gmr-moviedata a[href*='/year/']")?.text()?.let {
            Regex("""(\d{4})""").find(it)?.groupValues?.getOrNull(1)?.toIntOrNull()
        } ?: Regex("""\((\d{4})\)""").find(rawTitle)?.groupValues?.getOrNull(1)?.toIntOrNull()
        val tags = doc.select(".gmr-moviedata a[href*='/genre/']").map { it.text().trim() }
            .filter { it.isNotBlank() }.distinct()

        val epEls = doc.select(".gmr-listseries a[href*='/eps/']")
        val series = path.contains("/tv/", true) || path.contains("/eps/", true) || epEls.isNotEmpty()
        val episodes = if (series) {
            epEls.mapIndexedNotNull { idx, el ->
                val epUrl = fixUrl(base, el.attr("href")).ifBlank { return@mapIndexedNotNull null }
                val epPath = canonicalPath(epUrl)
                val rawName = el.text().trim()
                val epName = cleanTitle(rawName).ifBlank { "Episode ${idx + 1}" }
                val sMatch = Regex("""S(\d+)\s*Eps?\s*(\d+)""", RegexOption.IGNORE_CASE).find(rawName)
                val eMatch = Regex("""Eps(?:isode)?\s*(\d+)""", RegexOption.IGNORE_CASE).find(rawName)
                val urlMatch = Regex("""season-(\d+)-episode-(\d+)""", RegexOption.IGNORE_CASE).find(epUrl)
                val season = sMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: urlMatch?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 1
                val no = sMatch?.groupValues?.getOrNull(2)?.toIntOrNull()
                    ?: eMatch?.groupValues?.getOrNull(1)?.toIntOrNull()
                    ?: urlMatch?.groupValues?.getOrNull(2)?.toIntOrNull() ?: (idx + 1)
                EpInfo(n = EpCode.code(season, no), title = epName, aired = "", filler = false, key = epPath, season = season, no = no)
            }.distinctBy { it.n }.sortedBy { it.n }
        } else {
            emptyList()
        }
        val effectiveEpisodes = if (series) {
            episodes.ifEmpty { listOf(EpInfo(n = 1, title = "Episode 1", aired = "", filler = false, key = path, season = 0, no = 1)) }
        } else {
            listOf(EpInfo(n = 1, title = title, aired = "", filler = false, key = path, season = 0, no = 1))
        }

        val anime = Anime(
            id = idOf(path), title = title, cover = poster, backdrop = backdrop, score = score, eps = effectiveEpisodes.size,
            status = if (series) "Currently Airing" else "Finished Airing", airing = series,
            type = if (series) "Series" else "Movie", year = year, genres = tags, synopsis = plot,
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = path,
        )
        return ContentDetail(anime, effectiveEpisodes)
    }

    // ------------------------------------------------------------------------------------------------ Pemutar

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val key = episodeKey.trim()
        val url = if (key.startsWith("http://", true) || key.startsWith("https://", true)) key
        else base + (if (key.startsWith("/")) key else "/$key")
        val doc = doc(url)

        val embeds = LinkedHashSet<String>()
        fun collect(d: Document) {
            d.select(".gmr-embed-responsive iframe, iframe[src*='abyss'], iframe[src*='hydrax']").forEach { iframe ->
                val src = iframe.attr("src").ifBlank { iframe.attr("data-src") }.trim()
                if (src.isNotEmpty() && !src.startsWith("about:", true)) {
                    fixUrl(base, src).takeIf { it.isNotBlank() }?.let { embeds += it }
                }
            }
        }
        collect(doc)

        val tabLinks = doc.select(".muvipro-player-tabs a[href*='player=']").mapNotNull { el ->
            fixUrl(url, el.attr("href")).takeIf { it.isNotBlank() && it != url }
        }.distinct()
        if (tabLinks.isNotEmpty()) {
            coroutineScope {
                tabLinks.map { tab -> async { runCatching { doc(tab) }.getOrNull() } }.mapNotNull { it.await() }
            }.forEach { collect(it) }
        }

        val out = ArrayList<VideoStream>()
        val seen = HashSet<String>()
        for (embed in embeds) {
            val low = embed.lowercase(Locale.ROOT)
            if (low.contains("abyssplayer") || low.contains("hydrax") || low.contains("abysscdn")) {
                val direct = runCatching { extractAbyss(embed, url) }.getOrDefault(emptyList())
                if (direct.isNotEmpty()) {
                    for (s in direct) if (seen.add(s.url)) out += s
                    continue
                }
            }
            if (seen.add(embed)) out += VideoStream("BlurayUFR Web", "Web", embed, headers("$base/"), isEmbed = true)
        }
        return out
    }

    /** Dekripsi payload Abyss menjadi satu stream Direct dengan varian resolusi + subtitle. */
    private suspend fun extractAbyss(embedUrl: String, refererUrl: String): List<VideoStream> {
        val html = SourceHttp.get(embedUrl, mapOf("User-Agent" to CHROME_UA, "Referer" to refererUrl))
        val enc = Regex("""const\s+datas\s*=\s*"([^"]*)"""").find(html)?.groupValues?.getOrNull(1) ?: return emptyList()
        val subtitles = abyssSubtitles(enc)
        val sources = abyssSources(enc) ?: return emptyList()

        val qualities = sources.mapNotNull { obj ->
            if (!isEnabled(obj)) return@mapNotNull null
            // URL yang benar-benar bisa diputar punya jalur (mis. `/sora/<size>/<token>`). Dekripsi lokal hanya memberi
            // host saja (`https://xxxx.sssrr.org`) tanpa token, jadi entri itu dilewati agar tidak jadi server rusak.
            val srcUrl = obj.str("url")?.takeIf { u ->
                u.startsWith("http", true) && runCatching { java.net.URI(u).rawPath.orEmpty() }.getOrDefault("")
                    .let { it.isNotBlank() && it != "/" }
            } ?: return@mapNotNull null
            // API enc-dec memakai `type`; dekripsi lokal memakai `label`. Keduanya dibaca supaya UI tak pernah menampilkan
            // "Auto" hanya karena kunci labelnya berbeda.
            val rawLabel = listOfNotNull(obj.str("type"), obj.str("label"), obj.str("quality"), obj.str("name"))
                .firstOrNull { it.isNotBlank() }
            val height = qualityHeight(rawLabel) ?: heightFromResId(obj.str("res_id"))
            val label = when {
                height > 0 -> "${height}p"
                !rawLabel.isNullOrBlank() -> rawLabel
                else -> "Video"
            }
            AbyssQuality(label, height, srcUrl, obj.str("codec").orEmpty())
        }.let { list ->
            // Satu resolusi cukup sekali: bila ada dua entri setinggi sama (mis. 1080p h264 + 1080p av1), utamakan h264
            // karena lebih didukung dekoder perangkat. Entri tanpa resolusi dikenali dibiarkan apa adanya.
            list.groupBy { it.height }.values.flatMap { same ->
                if (same.size <= 1 || same.first().height == 0) same
                else listOf(same.firstOrNull { it.codec.equals("h264", true) } ?: same.first())
            }
        }.distinctBy { it.url }.sortedByDescending { it.height }
        if (qualities.isEmpty()) return emptyList()

        // Tunnel Abyss berganti-ganti per host (sssrr.org → trycloudflare) dan kecepatannya sangat berbeda: pada uji 9 Des 2026
        // jalur /sora/ yang SAMA bisa ±0,4 MB/s di satu host dan 8–24 MB/s di host lain, sedangkan tokennya berlaku di semua
        // host `mp4.domains`. Kandidat acak diuji (laju diukur SETELAH burst awal), host pertama yang kencang langsung dipakai
        // dan probe lain dibatalkan; hanya pemenang ≥ CACHE_MIN_BPS yang disimpan 10 menit. Gagal/timeout = URL asli apa adanya.
        val host = runCatching { fastestHost(qualities, abyssDomains(enc), refererUrl) }.getOrNull()
        val fixed = if (host == null) qualities else qualities.map { q -> q.copy(url = onHost(q.url, host)) }

        // Default pemutaran: 720p, lalu 480p, baru yang tertinggi. 720p punya ruang buffer paling lega; 1080p tetap ada di
        // daftar varians untuk dipilih manual.
        val preferred = fixed.firstOrNull { it.height == 720 }
            ?: fixed.firstOrNull { it.height == 480 }
            ?: fixed.first()
        val headers = abyssHeaders(embedUrl)
        val variants = fixed.map { VideoVariant(it.label, it.height, it.url, isHls = false, headers = headers) }
        if (BuildConfig.DEV) {
            android.util.Log.d("NinoBluray", "Abyss ${embedUrl.substringAfterLast('/')}: ${fixed.map { "${it.label}/${it.codec}" }} host=${host ?: "asli"} default=${preferred.label}")
        }
        return listOf(
            VideoStream(
                serverName = "NinoNime HD", quality = preferred.label, url = preferred.url,
                headers = headers, isEmbed = false, variants = variants, subtitles = subtitles,
            ),
        )
    }

    private data class AbyssQuality(val label: String, val height: Int, val url: String, val codec: String)

    /** Host depan Abyss (`mp4.domains`) yang SAH: diurai lewat URI lalu cocokkan akhiran host, bukan `contains` mentah. */
    private fun abyssDomains(enc: String): List<String> =
        ((abyssMedia(enc)?.get("mp4") as? JsonObject)?.get("domains") as? JsonArray)
            ?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }
            ?.mapNotNull { raw ->
                runCatching { java.net.URI(if (raw.contains("://")) raw else "https://$raw").host }.getOrNull()
            }
            ?.filter { h -> h.equals("sssrr.org", true) || h.endsWith(".sssrr.org", true) }
            .orEmpty()

    /**
     * Host tercepat di antara [domains] untuk jalur `/sora/` milik [qualities] (sampel 720p). [PROBE_HOSTS] kandidat dipilih ACAK
     * dan diuji bersamaan; hasil diproses begitu tiap probe selesai, jadi host pertama yang mencapai [FAST_ENOUGH_BPS] langsung
     * menang dan sisa probe dibatalkan. Pemenang hanya disimpan [HOST_CACHE_TTL_MS] bila lajunya ≥ [CACHE_MIN_BPS] — host lambat
     * tidak di-cache supaya episode berikutnya bisa menemukan host yang lebih baik. null = tak ada yang menjawab / hanya satu host.
     */
    @OptIn(kotlinx.coroutines.ExperimentalCoroutinesApi::class)
    private suspend fun fastestHost(qualities: List<AbyssQuality>, domains: List<String>, referer: String): String? {
        val sample = qualities.firstOrNull { it.height == 720 } ?: qualities.firstOrNull() ?: return null
        val uri = runCatching { java.net.URI(sample.url) }.getOrNull() ?: return null
        val path = (uri.rawPath ?: return null) + (uri.rawQuery?.let { "?$it" } ?: "")
        val hosts = domains.distinct()
        if (hosts.size < 2) return null
        val cacheKey = hosts.sorted().joinToString(",")
        hostCache[cacheKey]?.let { (at, h) -> if (System.currentTimeMillis() - at < HOST_CACHE_TTL_MS && h in hosts) return h }
        var winner: String? = null
        var bestSpeed = 0L
        coroutineScope {
            val jobs = hosts.shuffled().take(PROBE_HOSTS)
                .map { h -> async { h to runCatching { probeSpeed("https://$h$path", referer) }.getOrDefault(-1L) } }
            val pending = jobs.toMutableList()
            while (pending.isNotEmpty()) {
                val (host, speed) = select<Pair<String, Long>> { pending.forEach { d -> d.onAwait { it } } }
                pending.removeAll { it.isCompleted }
                if (speed > bestSpeed) { bestSpeed = speed; winner = host }
                if (speed >= FAST_ENOUGH_BPS) break     // sudah jauh di atas kebutuhan 1080p: hentikan sisanya
            }
            jobs.forEach { it.cancel() }                // coroutineScope menunggu anak-anaknya; probe yang kalah dibatalkan di sini
        }
        val host = winner ?: return null
        if (bestSpeed < CACHE_MIN_BPS) return host      // pakai yang terbaik dari yang ada, tetapi jangan disimpan
        hostCache.entries.removeIf { System.currentTimeMillis() - it.value.first >= HOST_CACHE_TTL_MS }
        if (hostCache.size >= HOST_CACHE_MAX) hostCache.clear()
        hostCache[cacheKey] = System.currentTimeMillis() to host
        return host
    }

    /**
     * Laju baca (byte/detik) SETELAH melewati [PROBE_SKIP_BYTES] byte pertama (mengabaikan burst awal), diukur sampai
     * [PROBE_MEASURE_BYTES] atau anggaran habis; -1 bila gagal/belum sempat terukur. Dibatalkan [PROBE_TIMEOUT_MS].
     */
    private suspend fun probeSpeed(url: String, referer: String): Long = withTimeoutOrNull(PROBE_TIMEOUT_MS) {
        val req = okhttp3.Request.Builder().url(url)
            .header("User-Agent", CHROME_UA).header("Referer", referer)
            .header("Range", "bytes=0-${PROBE_SKIP_BYTES + PROBE_MEASURE_BYTES - 1}").build()
        SourceHttp.await(SourceHttp.client.newCall(req)) { r ->
            val src = r.body?.source() ?: return@await -1L
            if (!r.isSuccessful) return@await -1L
            val start = android.os.SystemClock.elapsedRealtime()
            var skipped = 0L
            val buf = ByteArray(32 * 1024)
            while (skipped < PROBE_SKIP_BYTES && android.os.SystemClock.elapsedRealtime() - start < PROBE_BUDGET_MS) {
                val n = src.read(buf)
                if (n < 0) break
                skipped += n
            }
            if (skipped < PROBE_SKIP_BYTES) return@await -1L      // terlalu lambat bahkan untuk melewati burst awal
            val measureStart = android.os.SystemClock.elapsedRealtime()
            var read = 0L
            while (read < PROBE_MEASURE_BYTES && android.os.SystemClock.elapsedRealtime() - start < PROBE_BUDGET_MS) {
                val n = src.read(buf)
                if (n < 0) break
                read += n
            }
            // Jendela ukur minimal 200 ms: satu chunk yang sudah duduk di buffer soket tidak boleh tampak sebagai host kencang
            // (memicu early-exit / tersimpan di cache). Host yang benar-benar cepat tetap terukur apa adanya.
            val ms = (android.os.SystemClock.elapsedRealtime() - measureStart).coerceAtLeast(200L)
            if (read <= 0) -1L else read * 1000 / ms
        }
    } ?: -1L

    /** URL [url] dengan host diganti [host] (host Abyss saling menggantikan; jalur/token tetap). */
    private fun onHost(url: String, host: String): String = runCatching {
        val uri = java.net.URI(url)
        "https://$host${uri.rawPath}${uri.rawQuery?.let { "?$it" } ?: ""}"
    }.getOrDefault(url)

    /** Tinggi piksel dari label kualitas ("1080p", "FHD", "720p", "HD", …); null bila tak dikenali. */
    private fun qualityHeight(raw: String?): Int? {
        val s = raw?.lowercase(Locale.ROOT) ?: return null
        return when {
            s.contains("2160") || s.contains("4k") -> 2160
            s.contains("1440") -> 1440
            s.contains("1080") || s.contains("fhd") -> 1080
            s.contains("720") -> 720
            s.contains("480") -> 480
            s.contains("360") -> 360
            s.contains("240") -> 240
            s.contains("hd") -> 720          // "HD" polos = 720p
            s.contains("sd") -> 480          // "SD" polos = 480p
            else -> null
        }
    }

    /**
     * Cadangan saat label kualitas tidak ada di balasan: `res_id` Abyss memetakan 2/3/4/5/6 → 360p/480p/720p/1080p/2160p
     * (diukur 9 Des 2026 pada daftar sumber `mp4.sources`).
     */
    private fun heightFromResId(raw: String?): Int = when (raw?.trim()?.toIntOrNull()) {
        2 -> 360
        3 -> 480
        4 -> 720
        5 -> 1080
        6 -> 2160
        else -> 0
    }

    /**
     * Header permintaan media Abyss: User-Agent Chrome + `Referer` halaman pemutarnya. `abyssplayer.com` dipakai untuk embed
     * Abyss/Abysscdn; bila embed-nya host pemutar lain (mis. `playhydrax.com`), host itu yang dipakai apa adanya.
     *
     * Tanpa `Referer` CDN membalas 403; tetapi header `Origin` HARUS tidak dikirim — server media Abyss (`sssrr.org`) membalas
     * 404 bila permintaan membawa `Origin` (diuji 9 Des 2026: Referer saja = 302 → 206, Referer + Origin = 404). Sejalan dengan
     * CloudStream yang juga hanya mengirim `Referer`.
     */
    private fun abyssHeaders(embedUrl: String): Map<String, String> {
        val host = runCatching { java.net.URI(embedUrl).host }.getOrNull()?.takeIf { it.isNotBlank() }
        val referer = if (host == null || host.contains("abyss", true)) "$ABYSS_REFERER/" else "https://$host/"
        return mapOf("User-Agent" to CHROME_UA, "Referer" to referer)
    }

    /** Sumber dari balasan enc-dec; bila gagal, didekripsi sendiri dari `media` (AES/CTR) agar tetap bisa diputar. */
    private suspend fun abyssSources(enc: String): List<JsonObject>? {
        val remote = decAbyss(enc)?.let { it["sources"] as? JsonArray }?.mapNotNull { it as? JsonObject }
        if (!remote.isNullOrEmpty()) return remote
        return directAbyssSources(enc)
    }

    private suspend fun decAbyss(text: String): JsonObject? {
        val payload = buildJsonObject { put("text", text) }.toString()
        val raw = runCatching {
            SourceHttp.postJson(
                DEC_API, payload,
                mapOf("Origin" to "https://playhydrax.com", "Referer" to "https://playhydrax.com/"),
            )
        }.getOrNull() ?: return null
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return null
        val status = (root["status"] as? JsonPrimitive)?.let { it.intOrNull ?: it.contentOrNull?.toIntOrNull() }
        if (status != null && status != 200) return null
        return root["result"] as? JsonObject
    }

    /** Dekripsi langsung payload Abyss: `key = md5("user_id:slug:md5_id")`, `iv = key[0..15]`, AES/CTR. */
    private fun directAbyssSources(enc: String): List<JsonObject>? =
        ((abyssMedia(enc)?.get("mp4") as? JsonObject)?.get("sources") as? JsonArray)?.mapNotNull { it as? JsonObject }

    /** Objek `media` Abyss hasil dekripsi AES/CTR sendiri (berisi `mp4.sources`, `mp4.domains`, `mp4.fristDatas`). */
    private fun abyssMedia(enc: String): JsonObject? = runCatching {
        val root = base64Decode(enc)?.let { String(it, Charsets.ISO_8859_1) }
            ?.let { json.parseToJsonElement(it) as? JsonObject } ?: return null
        val userId = root.str("user_id") ?: return null
        val slug = root.str("slug") ?: return null
        val md5Id = root.str("md5_id") ?: return null
        val media = root.str("media") ?: return null

        val keyStr = "$userId:$slug:$md5Id"
        val md5Hex = MessageDigest.getInstance("MD5").digest(keyStr.toByteArray(Charsets.UTF_8))
            .joinToString("") { "%02x".format(it) }
        val keyBytes = md5Hex.toByteArray(Charsets.UTF_8)
        val cipher = Cipher.getInstance("AES/CTR/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, SecretKeySpec(keyBytes, "AES"), IvParameterSpec(keyBytes.copyOfRange(0, 16)))
        val decrypted = cipher.doFinal(ByteArray(media.length) { media[it].code.toByte() })
        json.parseToJsonElement(String(decrypted, Charsets.UTF_8)) as? JsonObject
    }.getOrNull()

    private fun abyssSubtitles(enc: String): List<VideoSubtitle> {
        val root = base64Decode(enc)?.let { String(it, Charsets.ISO_8859_1) }
            ?.let { runCatching { json.parseToJsonElement(it) as? JsonObject }.getOrNull() } ?: return emptyList()
        val md5Id = root.str("md5_id") ?: return emptyList()
        val subs = (root["config"] as? JsonObject)?.get("subtitles") as? JsonArray ?: return emptyList()
        return subs.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val subSlug = o.str("slug") ?: return@mapNotNull null
            val type = o.str("type")?.ifBlank { "srt" } ?: "srt"
            val rawLang = o.str("lang") ?: "id"
            val language = langCode(rawLang)
            VideoSubtitle(
                label = langLabel(rawLang), url = "$SUBTITLE_CDN/$md5Id/$subSlug.$type",
                language = language, default = language == "id",
            )
        }.distinctBy { it.url }.sortedByDescending { it.language == "id" }   // subtitle Indonesia lebih dulu
    }

    private fun base64Decode(text: String): ByteArray? =
        runCatching { Base64.getDecoder().decode(text) }.getOrNull()
            ?: runCatching { Base64.getUrlDecoder().decode(text) }.getOrNull()
            ?: runCatching { Base64.getMimeDecoder().decode(text) }.getOrNull()

    private fun isEnabled(obj: JsonObject): Boolean {
        val p = obj["status"] as? JsonPrimitive ?: return true
        if (p is JsonNull) return true
        return p.booleanOrNull ?: (p.contentOrNull?.equals("false", true) != true)
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun langCode(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
        "id", "ind", "indonesian", "indonesia", "indo" -> "id"
        "en", "eng", "english" -> "en"
        "ms", "may", "malay" -> "ms"
        else -> raw.trim().lowercase(Locale.ROOT).take(2)
    }

    private fun langLabel(raw: String): String = when (langCode(raw)) {
        "id" -> "Indonesia"
        "en" -> "English"
        "ms" -> "Melayu"
        else -> raw.trim().ifBlank { "Subtitle" }
    }

    private val COUNTRY_SLUGS = mapOf(
        "ID" to "indonesia", "KR" to "korea", "JP" to "japan", "US" to "usa", "IN" to "india",
        "CN" to "china", "TH" to "thailand", "PH" to "philippines", "AU" to "australia", "CA" to "canada",
        "GB" to "united-kingdom", "NZ" to "new-zealand", "IE" to "ireland",
    )
}
