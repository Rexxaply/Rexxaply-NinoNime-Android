package com.ninonime.app.data.source.nekopoi

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.MatureGuard
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.DemoStreams
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.canonicalSlug
import com.ninonime.app.data.source.fixUrl
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.imgAttr
import com.ninonime.app.data.source.parseLooseDateIso
import com.ninonime.app.data.source.stableId
import com.ninonime.app.data.source.unpackJs
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber 18+ produksi dari Nekopoi (hentai 2D/3D + JAV). JANGAN dipanggil langsung: hanya lewat [SourceRegistry],
 * yang menolak semua panggilan selama [com.ninonime.app.data.MatureMode.show] mati (tidak ada permintaan jaringan sama sekali).
 *
 * Semua permintaan memakai [SourceHttp] (DoH Cloudflare) + `Accept-Language: id-ID,id;q=0.9`, jadi tembus blokir DNS ISP.
 * Alamat kanonis judul/episode disimpan di [Anime.sourceKey] / [EpInfo.key]; [Anime.id] = [stableId] atas slug kanonis itu.
 */
object NekopoiSource : VideoSource {
    override val sourceId = "nekopoi"
    override val name = "Nekopoi"
    override val category = ContentCategory.MATURE
    override val aliases = setOf("demo-mature")

    private const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.NEKOPOI
    private const val DEFAULT_MAIN_URL = "https://nekopoi.care"
    /** Domain dari Remote Config (`nekopoi_base_url`, tabel `app_remote_config`); bawaan di kode bila kosong / tidak valid. */
    private val MAIN_URL: String get() = com.ninonime.app.data.config.RemoteConfig.getUrl("nekopoi_base_url", DEFAULT_MAIN_URL)
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L

    private val HEADERS = mapOf("Accept-Language" to "id-ID,id;q=0.9")

    private val STYLE_URL_RE = Regex("""url\(\s*['"]?([^'")]+)['"]?\s*\)""", RegexOption.IGNORE_CASE)
    private val DOC_TITLE_SUFFIX_RE = Regex("""\s*[-–—]\s*NekoPoi\s*$""", RegexOption.IGNORE_CASE)
    private val EP_TAG_PREFIX_RE = Regex("""^\s*\[[^\]]*]\s*""")
    private val SUB_INDO_SUFFIX_RE = Regex("""\s+Subtitle\s+Indonesia\s*$""", RegexOption.IGNORE_CASE)
    private val EP_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)
    private val EP_NUMBER_RE = Regex("""(?:Episode|Ep)\s*(\d+)""", RegexOption.IGNORE_CASE)
    private val URL_EP_NUMBER_RE = Regex("""-episode-(\d+)""", RegexOption.IGNORE_CASE)
    private val DIGIT_RE = Regex("""(\d+)""")
    private val HOST_RE = Regex("""^https?://([^/?#]+)""", RegexOption.IGNORE_CASE)
    private val IMG_SRC_RE = Regex("""<img[^>]+src=["']([^"']+)""", RegexOption.IGNORE_CASE)

    private val JW_SOURCE_RE = Regex("""sources\s*:\s*\[\s*\{\s*["']?file["']?\s*:\s*["']([^"']+)["']""")
    private val M3U8_FILE_RE = Regex("""["']?file["']?\s*:\s*["'](https?://[^"']+\.m3u8[^"']*)["']""")
    private val PASS_MD5_RE = Regex("""/pass_md5/([^/]+)/([^/\s"')]+)""")
    private val PAGE_QUALITY_RE = Regex("""\[(\d+)[Pp]\]""")
    private val URL_QUALITY_RE = Regex("""\b(2160|1440|1080|720|480|360|240)\b""")
    private val PIXELDRAIN_RE = Regex("""pixeldrain\.com/(?:u|api/file)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE)
    private val DOWNLOAD_QUALITY_RE = Regex("""\[(2160|1440|1080|720|480|360|240)[Pp]\]""", RegexOption.IGNORE_CASE)
    private val GENRE_SPLIT_RE = Regex("""[,|/•\n\r]+""")
    private val GENERIC_GENRES = setOf("genre", "genres", "daftar genre")

    private class CachedDetail(val at: Long, val detail: ContentDetail, val thumbs: Map<Int, String>)
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    // ---------------------------------------------------------------- utilitas kartu

    /** Genre dari pil `<a>`/`<span>` (dipertahankan per tag) atau teks yang dipisah koma/garis miring/bullet. */
    private fun parseGenres(node: Element?): List<String> {
        if (node == null) return emptyList()
        // Utamakan tag: setiap <a>/<span> = satu genre (pil terpisah di Info).
        val tags = node.select("a, span").map { it.text().trim() }.filter { it.isNotEmpty() }
        val raw = tags.ifEmpty {
            // Teks polos: buang label "Genre:" lalu pecah pada pemisah yang lazim.
            node.text().substringAfter(':', node.text()).split(GENRE_SPLIT_RE)
        }
        return raw.flatMap { it.split(GENRE_SPLIT_RE) }
            .map { it.trim().trim(',', '|', '/', '•', '-') }
            .filter { it.isNotEmpty() && it.lowercase(Locale.ROOT) !in GENERIC_GENRES }
            .distinct()
    }

    /** Baris "Genre" pada daftar meta seri (agar studio/tanggal tidak ikut terbaca sebagai genre). */
    private fun genreRow(doc: Element): Element? {
        for (li in doc.select(".nk-series-meta-list li")) {
            val label = li.selectFirst("b")?.text()?.trim()?.trimEnd(':', '：') ?: continue
            if (label.equals("Genre", true) || label.equals("Genres", true)) return li
        }
        return null
    }

    /** Item lama ber-sourceId "demo-mature" (id numerik 920001+) tidak punya halaman di Nekopoi. */
    private fun legacyDemo(key: String): Anime? {
        val id = key.trim().toIntOrNull()
            ?: key.split('|').lastOrNull()?.trim()?.toIntOrNull()
        return id?.let { MatureMode.byId(it) }
    }

    private fun styleImage(el: Element?): String {
        val style = el?.attr("style").orEmpty()
        val raw = STYLE_URL_RE.find(style)?.groupValues?.getOrNull(1)?.trim().orEmpty()
        return if (raw.isEmpty()) "" else fixUrl(MAIN_URL, raw)
    }

    private fun cleanTitle(raw: String): String = raw
        .replace(DOC_TITLE_SUFFIX_RE, "")
        .replace(EP_TAG_PREFIX_RE, "")
        .replace(SUB_INDO_SUFFIX_RE, "")
        .trim()

    private fun episodeNumber(raw: String): Int? =
        EP_NUMBER_RE.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()
            ?: URL_EP_NUMBER_RE.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()

    private fun makeAnime(
        href: String,
        title: String,
        cover: String,
        type: String,
        status: String,
        airing: Boolean,
        eps: Int?,
        genres: List<String> = emptyList(),
        synopsis: String = "",
    ): Anime? {
        if (href.isBlank()) return null
        val path = canonicalPath(fixUrl(MAIN_URL, href))
        val slug = canonicalSlug(path)
        if (slug.isEmpty() || path == "/") return null
        val clean = cleanTitle(title)
        if (clean.isEmpty()) return null
        return Anime(
            id = stableId(ID_OFFSET, slug),
            title = clean,
            cover = cover,
            eps = eps,
            status = status,
            airing = airing,
            type = type,
            genres = genres,
            synopsis = synopsis,
            rating = "18+",
            category = ContentCategory.MATURE,
            sourceId = sourceId,
            sourceKey = path,
        )
    }

    // ---------------------------------------------------------------- katalog

    /** Lihat [MatureGuard]: berlaku untuk semua daftar, pencarian, dan halaman Info dari sumber ini. */
    private fun Anime.barred() = MatureGuard.blocked(MatureGuard.AnimeText(title, alt, genres, synopsis)) || MatureGuard.blocked(sourceKey)

    private suspend fun fetchLatest(page: Int): Pair<List<Anime>, Document> {
        val p = page.coerceAtLeast(1)
        // Halaman 1 = beranda (tanpa /page/1/ yang di-redirect 301).
        val url = if (p <= 1) "$MAIN_URL/" else "$MAIN_URL/page/$p/"
        val doc = runCatching { SourceHttp.doc(url, HEADERS) }.getOrNull()
            ?: return emptyList<Anime>() to org.jsoup.Jsoup.parse("<html></html>")
        val dated = ArrayList<Pair<String, Anime>>()   // (tanggal ISO, anime)
        val undated = ArrayList<Anime>()                // tanpa tanggal: ikut urutan situs

        // Hentai terbaru (2D/3D): kartu seri. Grid beranda sudah tersusun terbaru dulu; tanpa tanggal → urutan situs.
        doc.select("div.nk-hentai-grid ul li").forEach { li ->
            val a = li.selectFirst("a.nk-series-link[href]") ?: return@forEach
            val title = a.selectFirst("div.title")?.text()?.trim().orEmpty().ifBlank { a.attr("title") }
            val cover = styleImage(a.selectFirst("div.nk-hentai-thumb"))
            makeAnime(a.attr("href"), title, cover, "Hentai", "Currently Airing", true, null)?.let(undated::add)
        }

        // Episode terbaru: kartu episode; tautan judul memakai halaman seri bila ada.
        doc.select("#nk-episode-grid div.nk-post-card").forEach { card ->
            val a = card.selectFirst("div.nk-post-meta h2 a[href]") ?: return@forEach
            val rawTitle = a.text().trim()
            val seriesA = card.selectFirst("div.nk-post-meta span a[href*=hentai]")
            val href = seriesA?.attr("href")?.takeIf { it.isNotBlank() } ?: a.attr("href")
            val path = canonicalPath(fixUrl(MAIN_URL, href))
            val hentai = seriesA != null || path.startsWith("/hentai/")
            val title = seriesA?.text()?.trim()?.takeIf { it.isNotBlank() } ?: rawTitle
            val cover = styleImage(card.selectFirst("div.nk-thumb-crop"))
            val ep = episodeNumber(rawTitle)
            val anime = makeAnime(
                href = href, title = title, cover = cover,
                type = if (hentai) "Hentai" else "JAV",
                status = if (hentai) "Currently Airing" else "Finished Airing",
                airing = true, eps = if (hentai) ep else 1,
            ) ?: return@forEach
            // Tanggal di div.nk-post-meta span ("Minggu, 6 Desember 2026"): episode terbaru tampil paling atas.
            val date = parseLooseDateIso(card.selectFirst("div.nk-post-meta span")?.text().orEmpty())
            if (date.isEmpty()) undated += anime else dated += date to anime
        }

        // JAV terbaru: satu halaman per judul (urutan situs).
        doc.select("div.nk-jav-grid ul li").forEach { li ->
            val a = li.selectFirst("a[href]") ?: return@forEach
            val title = li.selectFirst("div.nk-jav-meta h2")?.text()?.trim().orEmpty().ifBlank { a.attr("title") }
            val cover = styleImage(li.selectFirst("div.nk-grid-thumb"))
            makeAnime(a.attr("href"), title, cover, "JAV", "Finished Airing", true, 1)?.let(undated::add)
        }

        val out = dated.sortedByDescending { it.first }.map { it.second } + undated
        return out.distinctBy { it.id }.filterNot { it.barred() } to doc
    }

    override suspend fun getLatest(page: Int): List<Anime> = fetchLatest(page).first

    private fun hasNextPage(doc: Element): Boolean =
        doc.selectFirst("a.next.page-numbers, nav.pagination a.next, .navigation a.next") != null

    override suspend fun latestPage(page: Int): AnimePage {
        val (items, doc) = fetchLatest(page)
        return AnimePage(items, hasNextPage(doc))
    }

    override suspend fun getHot(): List<Anime> {
        val doc = runCatching { SourceHttp.doc("$MAIN_URL/", HEADERS) }.getOrNull() ?: return emptyList()
        val recommended = doc.select("div.nk-ticker ul li a.nk-series-link[href]").mapNotNull { a ->
            val raw = a.attr("original-title")
            val coverRaw = IMG_SRC_RE.find(raw)?.groupValues?.getOrNull(1).orEmpty()
            val title = a.text().trim()
            makeAnime(a.attr("href"), title, fixUrl(MAIN_URL, coverRaw), "Hentai", "Finished Airing", true, null)
        }.distinctBy { it.id }.filterNot { it.barred() }.take(10)
        return recommended.ifEmpty { getLatest(1).take(10) }
    }

    /** Nekopoi tidak punya arsip "tamat" terpisah; aman mengembalikan kosong. */
    override suspend fun getCompleted(page: Int): List<Anime> = emptyList()

    /** JAV berperilaku sebagai film sekali tayang (arsip kategori JAV, berhalaman). */
    override suspend fun getMovies(page: Int): List<Anime> = categoryPage("jav", page)

    /**
     * Halaman kategori (mis. "hentai", "jav", "jav-cosplay", "2d-animation", "3d-hentai").
     * Kategori memakai kartu pencarian yang sama (`a.nk-search-item`), jadi parseSearchItems dipakai lagi.
     */
    suspend fun categoryPage(slug: String, page: Int): List<Anime> = categoryPageInfo(slug, page).items

    /** Seperti [categoryPage], tetapi sekaligus membawa penanda halaman berikutnya untuk tombol "Muat lagi". */
    suspend fun categoryPageInfo(slug: String, page: Int): AnimePage {
        val s = slug.trim().trim('/')
        if (s.isEmpty()) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val base = "$MAIN_URL/category/$s/"
        val url = if (p <= 1) base else "$base/page/$p/"
        val forced = when {
            s.contains("jav", true) -> "JAV"
            s.contains("hentai", true) || s.contains("animation", true) -> "Hentai"
            else -> ""
        }
        return archivePage(url) { items -> if (forced.isEmpty()) items else items.map { it.copy(type = forced) } }
    }

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePageInfo(genre, page).items

    /** Seperti [getByGenre], tetapi sekaligus membawa penanda halaman berikutnya untuk tombol "Muat lagi". */
    suspend fun genrePageInfo(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isEmpty() || MatureGuard.blocked(genre)) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$MAIN_URL/genres/$slug/" else "$MAIN_URL/genres/$slug/page/$p/"
        return archivePage(url)
    }

    /** Satu halaman arsip berbentuk kartu pencarian + penanda `next` dari navigasi halaman. */
    private suspend fun archivePage(url: String, map: (List<Anime>) -> List<Anime> = { it }): AnimePage {
        val doc = runCatching { SourceHttp.doc(url, HEADERS) }.getOrNull() ?: return AnimePage(emptyList(), false)
        val items = map(parseSearchItems(doc))
        return AnimePage(items, hasNextPage(doc))      // satu halaman bisa habis disaring; halaman berikutnya tetap ada
    }

    override suspend fun search(query: String, page: Int): List<Anime> {
        val q = query.trim()
        if (q.isEmpty() || MatureGuard.blocked(q)) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val p = page.coerceAtLeast(1)
        val doc = runCatching { SourceHttp.doc("$MAIN_URL/search/$encoded/page/$p/", HEADERS) }.getOrNull()
            ?: return emptyList()
        return parseSearchItems(doc)
    }

    private fun parseSearchItems(doc: Element): List<Anime> = doc.select("a.nk-search-item[href]").mapNotNull { a ->
        val href = a.attr("href").trim()
        if (href.isEmpty()) return@mapNotNull null
        val title = a.selectFirst("div.nk-search-info h2")?.text()?.trim().orEmpty()
        if (title.isEmpty()) return@mapNotNull null
        val cover = styleImage(a.selectFirst("div.nk-search-thumb"))
        val path = canonicalPath(fixUrl(MAIN_URL, href))
        val type = if (path.startsWith("/hentai/")) "Hentai" else ""
        val genres = parseGenres(a.selectFirst(".nk-search-genres"))
        val synopsis = a.selectFirst(".nk-search-desc")?.text()?.trim().orEmpty()
        makeAnime(href, title, cover, type, "Currently Airing", true, episodeNumber(title), genres, synopsis)
    }.distinctBy { it.id }.filterNot { it.barred() }

    /** 18+ tidak pernah masuk Jadwal. */
    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    // ---------------------------------------------------------------- detail & episode

    private fun parseEpisodeCards(doc: Element): List<Pair<EpInfo, String>> =
        doc.select("div.nk-episode-grid ul li a.nk-episode-card").mapIndexedNotNull { idx, a ->
            val href = a.attr("href").trim()
            if (href.isEmpty()) return@mapIndexedNotNull null
            val rawTitle = a.selectFirst(".nk-episode-card-title")?.text()?.trim().orEmpty()
                .ifBlank { a.selectFirst("span.nk-episode-badge")?.text()?.trim().orEmpty() }
            val key = canonicalPath(fixUrl(MAIN_URL, href))
            val n = episodeNumber(rawTitle)
                ?: episodeNumber(key)
                ?: (idx + 1)
            val aired = parseLooseDateIso(a.selectFirst(".nk-episode-card-date")?.text().orEmpty())
            val thumb = styleImage(a.selectFirst(".nk-episode-card-thumb"))
            EpInfo(n = n, title = cleanTitle(rawTitle).ifEmpty { "Episode $n" }, aired = aired, filler = false, key = key) to thumb
        }

    /**
     * Kandidat URL seri dari URL episode: buang `-episode-N...` lalu kupas prefiks `uncensored-`, `4k-`, `hd-`, `uncut-`, `batch-`.
     * Dipakai saat halaman episode tidak memuat daftar episode.
     */
    private fun deriveSeriesUrls(episodeUrl: String): List<String> {
        val slug = episodeUrl.trim().substringBefore('#').substringBefore('?').trimEnd('/').substringAfterLast('/')
        val match = EP_TAIL_RE.find(slug) ?: return emptyList()
        val candidates = ArrayList<String>()
        var base = slug.substring(0, match.range.first)
        candidates.add(base)
        while (true) {
            val prefix = listOf("uncensored-", "4k-", "hd-", "uncut-", "batch-")
                .firstOrNull { base.startsWith(it, ignoreCase = true) } ?: break
            base = base.substring(prefix.length)
            candidates.add(base)
        }
        return candidates.filter { it.isNotBlank() }.distinct().map { "$MAIN_URL/$it/" }
    }

    private fun metaValue(doc: Document, vararg keys: String): String {
        for (li in doc.select(".nk-series-meta-list li")) {
            val label = li.selectFirst("b")?.text()?.trim()?.trimEnd(':') ?: continue
            if (keys.any { label.equals(it, ignoreCase = true) }) {
                val text = li.text().trim()
                return if (text.contains(':')) text.substringAfter(':').trim() else ""
            }
        }
        return ""
    }

    private fun detailTitle(doc: Document): String {
        doc.selectFirst(".nk-series-synopsis b")?.text()?.trim()?.takeIf { it.isNotEmpty() }?.let { return cleanTitle(it) }
        doc.selectFirst("h1")?.text()?.trim()?.takeIf { it.isNotEmpty() && !it.startsWith("Informasi Anime", true) }
            ?.let { return cleanTitle(it) }
        return cleanTitle(doc.title())
    }

    private fun buildDetail(
        doc: Document,
        seriesPath: String,
        episodes: List<EpInfo>,
    ): ContentDetail {
        val title = detailTitle(doc)
        val alt = metaValue(doc, "Judul Jepang", "Japanese Title")

        val cover = styleImage(doc.selectFirst(".nk-series-poster"))
            .ifEmpty { imgAttr(doc.selectFirst("div.nk-featured-img img"), MAIN_URL) }
            .ifEmpty {
                doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()
                    ?.takeIf { it.isNotEmpty() }?.let { fixUrl(MAIN_URL, it) }.orEmpty()
            }

        val synopsisParagraphs = doc.select(".nk-series-synopsis p").map { it.text().trim() }.filter { it.isNotEmpty() }
        val synopsis = if (synopsisParagraphs.isNotEmpty()) synopsisParagraphs.joinToString("\n\n")
        else doc.selectFirst("div.nk-post-body div.konten, div.nk-post-body p")?.text()?.trim().orEmpty()

        val genres = parseGenres(genreRow(doc) ?: doc.selectFirst(".nk-genre-pills, .nk-genres"))

        val statusRaw = metaValue(doc, "Status")
        val finished = listOf("completed", "tamat", "finished", "end").any { statusRaw.contains(it, true) }
        val upcoming = listOf("upcoming", "not yet", "segera", "hiatus").any { statusRaw.contains(it, true) }
        val status = when {
            finished -> "Finished Airing"
            upcoming -> "Not yet aired"
            statusRaw.isNotEmpty() -> "Currently Airing"
            episodes.size > 1 -> "Currently Airing"
            else -> "Finished Airing"
        }
        val airing = status == "Currently Airing"

        val type = metaValue(doc, "Jenis", "Tipe", "Type")
            .ifEmpty { if (seriesPath.startsWith("/hentai/")) "Hentai" else "JAV" }

        val airedRaw = metaValue(doc, "Tayang", "Released", "Tanggal rilis")
        val fromIso = parseLooseDateIso(airedRaw)
        val year = Regex("""\b(19\d{2}|20\d{2})\b""").find(airedRaw)?.value?.toIntOrNull()

        val studios = metaValue(doc, "Produser", "Studio").split(',')
            .map { it.trim() }.filter { it.isNotEmpty() }

        val duration = metaValue(doc, "Durasi", "Duration")
        val score = Regex("""\d+(?:\.\d+)?""").find(metaValue(doc, "Skor", "Score").replace(',', '.'))
            ?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }
        val plannedEps = DIGIT_RE.find(metaValue(doc, "Episode", "Episodes"))?.value?.toIntOrNull()

        val anime = Anime(
            id = stableId(ID_OFFSET, seriesPath),
            title = title,
            alt = alt,
            cover = cover,
            score = score,
            eps = episodes.size.takeIf { it > 0 } ?: plannedEps,
            status = status,
            airing = airing,
            type = type,
            year = year,
            rating = "18+",
            duration = duration,
            studios = studios,
            genres = genres,
            synopsis = synopsis,
            from = fromIso,
            category = ContentCategory.MATURE,
            sourceId = sourceId,
            sourceKey = seriesPath,
        )
        return ContentDetail(anime, episodes)
    }

    private suspend fun loadDetail(sourceKey: String): CachedDetail {
        val now = System.currentTimeMillis()
        legacyDemo(sourceKey)?.let { demo ->
            val key = sourceKey.trim().ifEmpty { demo.id.toString() }
            val detail = ContentDetail(demo, listOf(EpInfo(1, demo.title, "", false, key)))
            return CachedDetail(now, detail, emptyMap())
        }

        val reqPath = canonicalPath(sourceKey)
        detailCache[reqPath]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }

        val pageUrl = fixUrl(MAIN_URL, sourceKey)
        val doc = runCatching { SourceHttp.doc(pageUrl, HEADERS) }.getOrNull()
            ?: throw com.ninonime.app.data.ApiError("Halaman Nekopoi belum bisa dimuat.")

        var seriesDoc = doc
        var seriesPath = reqPath
        var episodePairs = parseEpisodeCards(doc)

        if (episodePairs.isEmpty()) {
            val candidates = LinkedHashSet<String>()
            doc.selectFirst("a.nk-player-series[href]")?.attr("href")?.trim()?.takeIf { it.isNotEmpty() }
                ?.let { candidates += fixUrl(MAIN_URL, it) }
            candidates += deriveSeriesUrls(pageUrl)
            candidates -= pageUrl
            for (candidate in candidates) {
                if (canonicalPath(candidate) == reqPath) continue
                val seriesPage = runCatching { SourceHttp.doc(candidate, HEADERS) }.getOrNull() ?: continue
                val parsed = parseEpisodeCards(seriesPage)
                if (parsed.isNotEmpty()) {
                    seriesDoc = seriesPage
                    seriesPath = canonicalPath(candidate)
                    episodePairs = parsed
                    break
                }
            }
        }

        if (episodePairs.isEmpty()) {
            // Judul JAV / film satu halaman: satu "episode" yang menunjuk halaman itu sendiri.
            val title = detailTitle(doc)
            episodePairs = listOf(EpInfo(1, title, "", false, reqPath) to "")
        }

        val ordered = if (episodePairs.map { it.first.n }.distinct().size == episodePairs.size) {
            episodePairs.sortedBy { it.first.n }
        } else {
            episodePairs
        }
        val episodes = ordered.map { it.first }.distinctBy { it.key }
        val thumbs = HashMap<Int, String>()
        ordered.forEach { (ep, thumb) -> if (thumb.isNotEmpty() && ep.n !in thumbs) thumbs[ep.n] = thumb }

        val detail = buildDetail(seriesDoc, seriesPath, episodes)
        if (detail.anime.barred()) throw com.ninonime.app.data.ApiError("Judul ini tidak tersedia.")
        val cached = CachedDetail(now, detail, thumbs)
        detailCache[reqPath] = cached
        if (seriesPath != reqPath) detailCache[seriesPath] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadDetail(sourceKey).detail

    override suspend fun getInfo(sourceKey: String): Anime = loadDetail(sourceKey).detail.anime

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadDetail(sourceKey).detail.episodes

    override suspend fun episodeThumbs(sourceKey: String): Map<Int, String> = loadDetail(sourceKey).thumbs

    // ---------------------------------------------------------------- stream & extractor

    private fun fullEmbedUrl(raw: String): String {
        val u = raw.trim()
        return when {
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://", true) || u.startsWith("https://", true) -> u
            u.isEmpty() -> ""
            else -> fixUrl(MAIN_URL, u)
        }
    }

    private fun hostOf(url: String): String =
        HOST_RE.find(url)?.groupValues?.getOrNull(1)?.lowercase(Locale.ROOT).orEmpty()

    private fun hostLabel(url: String): String {
        val host = hostOf(url).removePrefix("www.")
        val label = when {
            host.contains("vidara") -> "Vidara"
            host.contains("playmogo") -> "Playmogo"
            host.contains("my3cloud") -> "My3cloud"
            host.contains("streamasia") -> "Streamasia"
            host.contains("streampoi") -> "Streampoi"
            host.contains("dood") -> "Doodstream"
            host.contains("filemoon") -> "Filemoon"
            host.contains("streamtape") -> "Streamtape"
            host.contains("mixdrop") -> "MixDrop"
            host.contains("ok.ru") -> "Ok.ru"
            else -> host.substringBefore('.').replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
        return label.ifBlank { "Web" }
    }

    /**
     * DoodStream & tiruannya (Playmogo, My3cloud): halaman embed → `/pass_md5/<a>/<b>` di host embed → alamat dasar
     * (berakhiran `~`) → tempel token + `?token=…&expiry=…` = alamat video langsung untuk ExoPlayer.
     * Stream dijaga Referer/Origin/User-Agent host embed (CDN Dood menolak tanpa itu).
     */
    private suspend fun extractDood(embedUrl: String, serverName: String): List<VideoStream> = runCatching {
        val origin = hostOf(embedUrl).let { if (it.isEmpty()) return emptyList() else "https://$it" }
        val html = SourceHttp.get(embedUrl, HEADERS + mapOf("Referer" to "$MAIN_URL/"))
        val passMd5 = PASS_MD5_RE.find(html) ?: return emptyList()
        val videoBase = runCatching {
            SourceHttp.get("$origin${passMd5.value}", HEADERS + mapOf("Referer" to embedUrl, "Origin" to origin)).trim()
        }.getOrNull()?.takeIf { it.startsWith("http", ignoreCase = true) }
            ?: return emptyList()

        val token = passMd5.groupValues[2]
        val expiry = (System.currentTimeMillis() + 86_400_000L).toString()
        val videoUrl = if (videoBase.endsWith("~")) "$videoBase$token?token=$token&expiry=$expiry" else videoBase
        if (!videoUrl.startsWith("http", ignoreCase = true)) return emptyList()

        val pageQuality = PAGE_QUALITY_RE.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val quality = if (pageQuality > 0) "${pageQuality}p"
        else URL_QUALITY_RE.find(videoUrl)?.value?.let { "${it}p" } ?: "Otomatis"

        listOf(
            VideoStream(
                serverName = serverName,
                quality = quality,
                url = videoUrl,
                headers = mapOf(
                    "Referer" to "$origin/",
                    "Origin" to origin,
                    "User-Agent" to SourceHttp.UA,
                ),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    /**
     * Streamasia: halaman embed hanya berisi iframe `/player/?…&src=%2Fapi%2Ftg-stream…`. Parameter `src` (setelah
     * di-decode) adalah playlist HLS-nya sendiri (`#EXTM3U`, varian & segmen relatif ke origin yang sama), jadi bisa
     * langsung diputar ExoPlayer. Bila bukan playlist, kembali kosong agar jalur WebView tetap dipakai.
     */
    private suspend fun extractStreamasia(embedUrl: String): List<VideoStream> = runCatching {
        val origin = hostOf(embedUrl).let { if (it.isEmpty()) return emptyList() else "https://$it" }
        val html = SourceHttp.get(embedUrl, HEADERS + mapOf("Referer" to "$MAIN_URL/"))
        val iframeSrc = org.jsoup.Jsoup.parse(html, embedUrl).selectFirst("iframe[src]")?.attr("src").orEmpty()
        if (iframeSrc.isEmpty()) return emptyList()
        val playerUrl = fixUrl(embedUrl, iframeSrc)
        val srcParam = runCatching { playerUrl.toHttpUrlOrNull()?.queryParameter("src") }.getOrNull().orEmpty()
        if (srcParam.isEmpty()) return emptyList()
        val streamUrl = fixUrl(playerUrl, srcParam)
        val body = runCatching {
            SourceHttp.get(streamUrl, HEADERS + mapOf("Referer" to embedUrl, "Origin" to origin))
        }.getOrNull().orEmpty()
        if (!body.trimStart().startsWith("#EXTM3U")) return emptyList()

        val quality = PAGE_QUALITY_RE.find(html)?.groupValues?.getOrNull(1)?.let { "${it}p" } ?: "HLS"
        listOf(
            VideoStream(
                serverName = "Streamasia",
                quality = quality,
                url = streamUrl,
                headers = mapOf(
                    "Referer" to "$origin/",
                    "Origin" to origin,
                    "User-Agent" to SourceHttp.UA,
                ),
                isEmbed = false,
                isHls = true,
            ),
        )
    }.getOrDefault(emptyList())

    /** Streampoi/XFileSharing: `sources: [{file: "...m3u8"}]` di HTML mentah atau JS terpaket. */
    private suspend fun extractStreampoi(embedUrl: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(embedUrl, HEADERS + mapOf("Referer" to "$MAIN_URL/"))
        val texts = listOfNotNull(unpackJs(html), html)
        val fileUrl = texts.firstNotNullOfOrNull { text ->
            val t = text.replace("\\/", "/")
            JW_SOURCE_RE.find(t)?.groupValues?.getOrNull(1)
                ?: M3U8_FILE_RE.find(t)?.groupValues?.getOrNull(1)
        } ?: return emptyList()

        val full = fixUrl(embedUrl, fileUrl.replace("\\/", "/"))
        if (!full.startsWith("http", ignoreCase = true)) return emptyList()

        listOf(
            VideoStream(
                serverName = "Streampoi",
                quality = "HLS",
                url = full,
                headers = mapOf("Referer" to embedUrl, "Origin" to "https://streampoi.com"),
                isEmbed = false,
            ),
        )
    }.getOrDefault(emptyList())

    private fun fallbackStream(embedUrl: String, pageUrl: String): VideoStream = VideoStream(
        serverName = hostLabel(embedUrl),
        quality = "Web",
        url = embedUrl,
        headers = mapOf("Referer" to pageUrl),
        isEmbed = true,
    )

    private suspend fun extractEmbed(embedUrl: String, pageUrl: String): List<VideoStream> {
        val host = hostOf(embedUrl)
        val direct = when {
            host.contains("playmogo") || host.contains("dood") || host.contains("my3cloud") ->
                extractDood(embedUrl, hostLabel(embedUrl))
            host.contains("streampoi") -> extractStreampoi(embedUrl)
            host.contains("streamasia") -> extractStreamasia(embedUrl)
            else -> emptyList()
        }
        return direct.ifEmpty { listOf(fallbackStream(embedUrl, pageUrl)) }
    }

    /**
     * Blok unduhan `div.nk-download-row`: nama baris `.nk-download-name` membawa resolusi (mis. "... [720p]"),
     * tautannya di `.nk-download-links a[href]`. Hanya Pixeldrain LANGSUNG (`pixeldrain.com/u/{id}` atau
     * `/api/file/{id}`) yang diambil; shortener ber-CAPTCHA (`ouo.io`, safelink) dilewati. Hasil hanya di RAM
     * (tanpa tulis disk/cache) dan berupa stream Direct untuk ExoPlayer.
     */
    private fun pixelDrainStreams(doc: Document): List<VideoStream> {
        val out = ArrayList<VideoStream>()
        val anchors = doc.select("div.nk-download-row a[href], div.nk-download-section a[href], a[href*=pixeldrain]")
        for (a in anchors) {
            val href = a.absUrl("href").ifEmpty { a.attr("href") }.trim()
            val id = PIXELDRAIN_RE.find(href)?.groupValues?.getOrNull(1) ?: continue
            val name = a.parents().firstOrNull { it.hasClass("nk-download-row") }
                ?.selectFirst(".nk-download-name")?.text().orEmpty()
            val quality = DOWNLOAD_QUALITY_RE.find(name)?.groupValues?.getOrNull(1)?.let { "${it}p" } ?: "Direct"
            out += VideoStream(
                serverName = "PixelDrain",
                quality = quality,
                url = "https://pixeldrain.com/api/file/$id",
                headers = mapOf("Referer" to "https://pixeldrain.com/", "Origin" to "https://pixeldrain.com"),
                isEmbed = false,
            )
        }
        return out.distinctBy { it.url }
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        if (MatureGuard.blocked(episodeKey)) throw com.ninonime.app.data.ApiError("Judul ini tidak tersedia.")
        if (legacyDemo(episodeKey) != null) return DemoStreams.list
        val pageUrl = fixUrl(MAIN_URL, episodeKey)
        val doc = runCatching { SourceHttp.doc(pageUrl, HEADERS + mapOf("Referer" to "$MAIN_URL/")) }.getOrNull()
            ?: return listOf(fallbackStream(pageUrl, pageUrl))

        val embeds = LinkedHashMap<String, String>()
        doc.select("div.nk-player-frame iframe, div.player-embed iframe, div.tab-content iframe, iframe[src]").forEach { iframe ->
            val raw = iframe.attr("src").trim().takeIf { it.isNotEmpty() && !it.startsWith("about:", true) }
                ?: iframe.attr("data-src").trim()
            val url = fullEmbedUrl(raw)
            if (url.isEmpty() || url.contains("discord.com") || url.contains("discordapp.com")) return@forEach
            embeds.putIfAbsent(url, hostLabel(url))
        }

        val direct = doc.select("video source[src]").mapNotNull { source ->
            val src = fullEmbedUrl(source.attr("src"))
            if (src.isEmpty()) null else VideoStream(
                serverName = name,
                quality = URL_QUALITY_RE.find(src)?.value?.let { "${it}p" } ?: "Video",
                url = src,
                headers = mapOf("Referer" to "$MAIN_URL/"),
                isEmbed = false,
            )
        }

        val extracted = if (embeds.isEmpty()) emptyList() else coroutineScope {
            embeds.keys.map { async { extractEmbed(it, pageUrl) } }.awaitAll().flatten()
        }

        val pixel = pixelDrainStreams(doc)

        val results = (pixel + direct + extracted)
            .distinctBy { it.url }
            .sortedWith(
                compareBy<VideoStream> {
                    when {
                        it.serverName == "PixelDrain" && !it.isEmbed -> 0   // Direct PixelDrain selalu paling atas
                        !it.isEmbed -> 1
                        else -> 2
                    }
                },
            )

        if (results.isEmpty()) return listOf(fallbackStream(pageUrl, pageUrl))

        val seenNames = HashMap<String, Int>()
        return results.map { s ->
            val count = (seenNames[s.serverName] ?: 0) + 1
            seenNames[s.serverName] = count
            if (count == 1) s else s.copy(serverName = "${s.serverName} #$count")
        }
    }
}
