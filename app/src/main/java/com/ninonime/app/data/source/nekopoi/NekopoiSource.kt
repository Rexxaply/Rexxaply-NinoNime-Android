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
import com.ninonime.app.data.source.alqanime.AlqanimeAdult
import com.ninonime.app.data.source.alqanime.AlqanimeSource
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
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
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
    private const val TAG = "NekopoiSource"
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
    // Domain mirror DoodStream yang dipakai Playmogo/My3cloud/ds2play/d000*d/dll.
    private val DOOD_HOST_TOKENS = listOf(
        "dood", "ds2play", "ds2video", "dsvplay", "myvidplay", "vidply", "doply", "playmogo", "my3cloud",
    )
    private val DOOD_D0_RE = Regex("""(?:^|\.)d0+d\.""")
    private val DOOD_EMBED_PATH_RE = Regex("""^/e/[A-Za-z0-9]+/?$""")
    private val NON_DOOD_EMBED_HOSTS = listOf("streamtape", "filemoon", "mixdrop", "vidara", "ok.ru", "dailymotion")
    private val JUNK_EMBED_RE = Regex(
        """(?:a-ads\.com|discord(?:app)?\.com|chatango\.com|doubleclick\.net|googlesyndication\.com|tsyndicate\.com|histats\.com)""",
        RegexOption.IGNORE_CASE,
    )
    private val PAGE_QUALITY_RE = Regex("""\[(\d+)[Pp]\]""")
    private val URL_QUALITY_RE = Regex("""\b(2160|1440|1080|720|480|360|240)\b""")
    private val GENRE_SPLIT_RE = Regex("""[,|/•\n\r]+""")
    private val GENERIC_GENRES = setOf("genre", "genres", "daftar genre")

    private const val OUO_CACHE_MS = 30 * 60 * 1000L
    private const val OUO_TIMEOUT_MS = 8_000L
    private const val ALQ_PREFIX = "alqanime|"
    private const val ALQ_TIMEOUT_MS = 7_000L
    private const val ALQ_STREAM_TIMEOUT_MS = 18_000L

    private val alqTitleMap = ConcurrentHashMap<String, String>()
    private val alqEpisodeByNekoKey = ConcurrentHashMap<String, String>()
    private val alqSeriesPathByNekoKey = ConcurrentHashMap<String, String>()
    private val EP_GENERIC_RE = Regex("""^episode\s+\d+$""", RegexOption.IGNORE_CASE)
    private val EP_WORD_SPLIT_RE = Regex("""[^a-z0-9]+""")

    private class CachedDetail(val at: Long, val detail: ContentDetail, val thumbs: Map<Int, String>)
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private class CachedOuo(val at: Long, val dest: String)
    private val ouoCache = ConcurrentHashMap<String, CachedOuo>()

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
            .let(MatureGuard::filterGenres)      // tag sensitif disembunyikan; judulnya tetap ada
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

    // ---------------------------------------------------------------- backup silang Alqanime (Hentong)

    private fun isAlqKey(key: String): Boolean = key.startsWith(ALQ_PREFIX, ignoreCase = true)

    private fun stripAlqPrefix(key: String): String =
        if (isAlqKey(key)) key.substring(ALQ_PREFIX.length) else key

    private fun toNekopoiAlqCard(a: Anime): Anime? {
        val path = when {
            isAlqKey(a.sourceKey) -> stripAlqPrefix(a.sourceKey)
            a.sourceId == AlqanimeSource.sourceId && a.sourceKey.isNotBlank() -> a.sourceKey
            else -> return null
        }
        val clean = canonicalPath(path)
        if (clean == "/") return null
        val key = "$ALQ_PREFIX$clean"
        return Anime(
            id = stableId(ID_OFFSET, key),
            title = cleanTitle(a.title),
            alt = a.alt,
            cover = a.cover,
            score = a.score,
            eps = a.eps,
            status = a.status,
            airing = a.airing,
            type = a.type.ifEmpty { "Hentai" },
            year = a.year,
            season = a.season,
            duration = a.duration,
            studios = a.studios,
            genres = MatureGuard.filterGenres(a.genres),
            synopsis = a.synopsis,
            from = a.from,
            rating = "18+",
            category = ContentCategory.MATURE,
            sourceId = sourceId,
            sourceKey = key,
        )
    }

    /**
     * Gabungkan kartu Nekopoi dengan kartu Hentong Alqanime. Judul yang sama (normalisasi [AlqanimeAdult.dedupeTitle])
     * tetap tampil satu kali sebagai kartu Nekopoi; kartu Alqanime-only ikut tampil dengan kunci berawalan `alqanime|`.
     * Peta judul → path Alqanime disimpan untuk backup stream di detail Nekopoi.
     */
    private fun mergeHentong(neko: List<Anime>, alq: List<Anime>): List<Anime> {
        if (alq.isEmpty()) return neko
        val seen = HashSet<String>()
        val outKeys = HashSet<String>()
        for (a in neko) {
            val d = AlqanimeAdult.dedupeTitle(a.title)
            if (d.isNotEmpty()) seen += d
            outKeys += a.sourceKey
        }
        val out = ArrayList<Anime>(neko)
        for (a in alq) {
            val path = when {
                isAlqKey(a.sourceKey) -> stripAlqPrefix(a.sourceKey)
                a.sourceId == AlqanimeSource.sourceId && a.sourceKey.isNotBlank() -> a.sourceKey
                else -> continue
            }
            val d = AlqanimeAdult.dedupeTitle(a.title)
            val cleanPath = canonicalPath(path)
            if (d.isNotEmpty()) alqTitleMap.putIfAbsent(d, cleanPath)
            if (d.isNotEmpty() && d in seen) continue
            val card = toNekopoiAlqCard(a) ?: continue
            if (!outKeys.add(card.sourceKey)) continue
            out += card
            if (d.isNotEmpty()) seen += d
        }
        return out
    }

    private fun episodeTitleTokens(raw: String): String =
        EP_WORD_SPLIT_RE.replace(raw.lowercase(Locale.ROOT), " ").trim()

    private fun episodeTitlesMatch(a: EpInfo, b: EpInfo): Boolean {
        val ta = episodeTitleTokens(a.title)
        val tb = episodeTitleTokens(b.title)
        if (ta.isEmpty() || tb.isEmpty()) return false
        if (ta == tb) return true
        if (EP_GENERIC_RE.matches(a.title.trim()) || EP_GENERIC_RE.matches(b.title.trim())) return false
        if (ta.length < 4 || tb.length < 4) return false
        return ta.contains(tb) || tb.contains(ta)
    }

    private suspend fun alqPathForTitle(title: String, allowSearch: Boolean = true): String? {
        val d = AlqanimeAdult.dedupeTitle(title)
        if (d.isEmpty()) return null
        alqTitleMap[d]?.takeIf { it.isNotBlank() }?.let { return it }
        if (!allowSearch || !AlqanimeSource.isEnabled()) return null
        val res = try {
            withTimeoutOrNull(ALQ_TIMEOUT_MS) { AlqanimeSource.hentongSearch(title, 1) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }.orEmpty()
        for (a in res) {
            val da = AlqanimeAdult.dedupeTitle(a.title)
            if (da.isNotEmpty()) alqTitleMap.putIfAbsent(da, a.sourceKey)
            if (da == d) return a.sourceKey
        }
        return null
    }

    // ---------------------------------------------------------------- katalog

    private suspend fun fetchLatest(page: Int): Pair<List<Anime>, Boolean> {
        val p = page.coerceAtLeast(1)
        // Halaman 1 = beranda (tanpa /page/1/ yang di-redirect 301).
        val url = if (p <= 1) "$MAIN_URL/" else "$MAIN_URL/page/$p/"
        val doc = runCatching { SourceHttp.doc(url, HEADERS) }.getOrNull()
        val dated = ArrayList<Pair<String, Anime>>()   // (tanggal ISO, anime)
        val undated = ArrayList<Anime>()                // tanpa tanggal: ikut urutan situs
        if (doc != null) {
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
        }
        val nekoRaw = dated.sortedByDescending { it.first }.map { it.second } + undated
        val neko = nekoRaw.distinctBy { it.id }
        val nekoNext = doc != null && neko.isNotEmpty() && hasNextPage(doc)
        val alq = if (AlqanimeSource.isEnabled()) {
            try {
                withTimeoutOrNull(ALQ_TIMEOUT_MS + 3_000L) { AlqanimeSource.hentongPage(p) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }
        } else null
        val merged = mergeHentong(neko, alq?.items.orEmpty())
        val next = merged.isNotEmpty() && (nekoNext || alq?.next == true)
        return merged to next
    }

    override suspend fun getLatest(page: Int): List<Anime> = fetchLatest(page).first

    private fun hasNextPage(doc: Element): Boolean =
        doc.selectFirst("a.next.page-numbers, nav.pagination a.next, .navigation a.next") != null

    override suspend fun latestPage(page: Int): AnimePage {
        val (items, next) = fetchLatest(page)
        return AnimePage(items, items.isNotEmpty() && next)
    }

    override suspend fun getHot(): List<Anime> {
        val doc = runCatching { SourceHttp.doc("$MAIN_URL/", HEADERS) }.getOrNull()
        val recommended = doc?.select("div.nk-ticker ul li a.nk-series-link[href]")?.mapNotNull { a ->
            val raw = a.attr("original-title")
            val coverRaw = IMG_SRC_RE.find(raw)?.groupValues?.getOrNull(1).orEmpty()
            val title = a.text().trim()
            makeAnime(a.attr("href"), title, fixUrl(MAIN_URL, coverRaw), "Hentai", "Finished Airing", true, null)
        }.orEmpty().distinctBy { it.id }.take(10)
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
        val baseUrl = "$MAIN_URL/category/$s/"
        val url = if (p <= 1) baseUrl else "$baseUrl/page/$p/"
        val forced = when {
            s.contains("jav", true) -> "JAV"
            s.contains("hentai", true) || s.contains("animation", true) -> "Hentai"
            else -> ""
        }
        if (forced == "JAV") return archivePage(url) { items -> items.map { it.copy(type = forced) } }
        val basePage = archivePage(url) { items -> if (forced.isEmpty()) items else items.map { it.copy(type = forced) } }
        return if (forced == "Hentai") mergeAlqPage(basePage, p, forceHentai = true) else basePage
    }

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePageInfo(genre, page).items

    /** Seperti [getByGenre], tetapi sekaligus membawa penanda halaman berikutnya untuk tombol "Muat lagi". */
    suspend fun genrePageInfo(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isEmpty()) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val url = if (p <= 1) "$MAIN_URL/genres/$slug/" else "$MAIN_URL/genres/$slug/page/$p/"
        val base = archivePage(url)
        val merge = slug.contains("hentai", true) || slug.contains("hentong", true)
        return if (merge) mergeAlqPage(base, p, forceHentai = true) else base
    }

    /** Satu halaman arsip berbentuk kartu pencarian + penanda `next` dari navigasi halaman. */
    private suspend fun archivePage(url: String, map: (List<Anime>) -> List<Anime> = { it }): AnimePage {
        val doc = runCatching { SourceHttp.doc(url, HEADERS) }.getOrNull() ?: return AnimePage(emptyList(), false)
        val items = map(parseSearchItems(doc))
        return AnimePage(items, items.isNotEmpty() && hasNextPage(doc))
    }

    /** Gabungkan satu halaman katalog Nekopoi dengan Hentong Alqanime (bila sumber NinoNime 5 aktif). */
    private suspend fun mergeAlqPage(base: AnimePage, page: Int, forceHentai: Boolean = false): AnimePage {
        if (!AlqanimeSource.isEnabled()) return base
        val alq = try {
            withTimeoutOrNull(ALQ_TIMEOUT_MS + 3_000L) { AlqanimeSource.hentongPage(page) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        } ?: return base
        val alqItems = if (forceHentai) alq.items.map { it.copy(type = "Hentai") } else alq.items
        val items = mergeHentong(base.items, alqItems).distinctBy { it.id }
        return AnimePage(items, items.isNotEmpty() && (base.next || alq.next))
    }

    override suspend fun search(query: String, page: Int): List<Anime> {
        val q = query.trim()
        if (q.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(q, "UTF-8")
        val p = page.coerceAtLeast(1)
        val doc = runCatching { SourceHttp.doc("$MAIN_URL/search/$encoded/page/$p/", HEADERS) }.getOrNull()
        val neko = if (doc != null) parseSearchItems(doc) else emptyList()
        val alq = if (AlqanimeSource.isEnabled()) {
            try {
                withTimeoutOrNull(ALQ_TIMEOUT_MS + 3_000L) { AlqanimeSource.hentongSearch(q, p) }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                null
            }.orEmpty()
        } else emptyList()
        return mergeHentong(neko, alq).distinctBy { it.id }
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
    }.distinctBy { it.id }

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
     * Halaman seri baru meninggalkan `div.nk-episode-grid ul` kosong (daftar episode diisi lewat JS yang tidak jalan
     * di HTML mentah). Cari episode seri lewat pencarian situs: kata kunci harus berspasi (plus), bukan slug berstrip.
     */
    private suspend fun searchEpisodeCards(seriesPath: String): List<Pair<EpInfo, String>> {
        val seriesSlug = canonicalPath(seriesPath).trim('/').substringAfterLast('/')
        if (seriesSlug.isEmpty()) return emptyList()
        val query = seriesSlug.replace('-', ' ').trim()
        if (query.isEmpty()) return emptyList()
        val encoded = URLEncoder.encode(query, "UTF-8")
        val doc = runCatching { SourceHttp.doc("$MAIN_URL/search/$encoded/", HEADERS) }.getOrNull() ?: return emptyList()
        val found = ArrayList<Pair<EpInfo, String>>()
        doc.select("a.nk-search-item[href]").forEach { a ->
            val href = a.attr("href").trim()
            if (href.isEmpty()) return@forEach
            val path = canonicalPath(fixUrl(MAIN_URL, href))
            if (!isEpisodeSlugOf(path, seriesSlug)) return@forEach
            val slug = path.trim('/').substringAfterLast('/')
            val rawTitle = a.selectFirst("div.nk-search-info h2")?.text()?.trim().orEmpty()
            val n = episodeNumber(rawTitle) ?: episodeNumber(slug) ?: return@forEach
            val thumb = styleImage(a.selectFirst("div.nk-search-thumb"))
            val ep = EpInfo(
                n = n,
                title = cleanTitle(rawTitle).ifEmpty { "Episode $n" },
                aired = "",
                filler = false,
                key = path,
            )
            found += ep to thumb
        }
        // Utamakan versi tanpa prefiks RAW (raw-..., dan varian uncensored/4k/hd/uncut/batch bila ada episode non-awalan).
        val grouped = found.groupBy { it.first.n }
        return grouped.toSortedMap().values.map { list ->
            list.sortedWith(compareBy({ slugIsRaw(it.first.key) }, { it.first.key.length })).first()
        }
    }

    private fun slugIsRaw(key: String): Int {
        val slug = key.trim('/').substringAfterLast('/').lowercase(Locale.ROOT)
        return if (slug.startsWith("raw-")) 1 else 0
    }

    /** Slug episode milik seri, mis. `sakura-saku-chiru-hanabira-episode-1-subtitle-indonesia` (boleh berawalan raw-/uncensored-/dsb.). */
    private fun isEpisodeSlugOf(candidatePath: String, seriesSlug: String): Boolean {
        val s = seriesSlug.trim('/').substringAfterLast('/').lowercase(Locale.ROOT)
        if (s.isEmpty()) return false
        var c = candidatePath.trim('/').substringAfterLast('/').lowercase(Locale.ROOT)
        for (p in listOf("raw-", "uncensored-", "4k-", "hd-", "uncut-", "batch-")) {
            if (c.startsWith(p)) { c = c.substring(p.length); break }
        }
        return c.startsWith("$s-episode-") || c.startsWith("$s-ep-")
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

    private suspend fun loadAlqDetail(sourceKey: String): CachedDetail {
        val now = System.currentTimeMillis()
        val cacheKey = sourceKey.trim()
        detailCache[cacheKey]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }
        val path = canonicalPath(stripAlqPrefix(cacheKey))
        val d = AlqanimeSource.getDetail(path)
        val anime = d.anime.copy(
            id = stableId(ID_OFFSET, cacheKey),
            category = ContentCategory.MATURE,
            sourceId = sourceId,
            sourceKey = cacheKey,
            rating = "18+",
        )
        val eps = d.episodes.map { ep ->
            ep.copy(
                key = "$ALQ_PREFIX${ep.key}",
                originSourceId = AlqanimeSource.sourceId,
                originSourceKey = path,
            )
        }
        val detail = ContentDetail(anime, eps)
        val cached = CachedDetail(System.currentTimeMillis(), detail, emptyMap())
        detailCache[cacheKey] = cached
        detailCache["$ALQ_PREFIX$path"] = cached
        return cached
    }

    /**
     * Untuk seri Nekopoi (bukan JAV): cari judul yang sama di Alqanime, petakan tiap episode Nekopoi ke episode
     * Alqanime (untuk backup stream), dan tambahkan episode yang hanya ada di Alqanime dengan kunci berawalan `alqanime|`.
     */
    private suspend fun mergeAlqDetail(base: ContentDetail, seriesPath: String, episodes: List<EpInfo>): ContentDetail {
        if (!AlqanimeSource.isEnabled()) return base
        if (seriesPath.startsWith("/jav", true) || base.anime.type.equals("JAV", true)) return base
        val alqPath = alqPathForTitle(base.anime.title) ?: return base
        if (alqPath.isBlank()) return base
        alqSeriesPathByNekoKey[seriesPath] = alqPath
        val alqDetail = try {
            withTimeoutOrNull(ALQ_TIMEOUT_MS + 5_000L) { AlqanimeSource.getDetail(alqPath) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        } ?: return base
        val alqEps = alqDetail.episodes
        if (alqEps.isEmpty()) return base
        val matched = HashSet<String>()
        for (nekoEp in episodes) {
            val alqEp = alqEps.firstOrNull { it.n == nekoEp.n && it.key !in matched }
                ?: alqEps.firstOrNull { episodeTitlesMatch(nekoEp, it) && it.key !in matched }
            if (alqEp != null) {
                matched += alqEp.key
                if (nekoEp.key.isNotBlank()) alqEpisodeByNekoKey[canonicalPath(nekoEp.key)] = alqEp.key
            }
        }
        val extra = alqEps.filter { it.key !in matched }.map { ep ->
            ep.copy(
                key = "$ALQ_PREFIX${ep.key}",
                originSourceId = AlqanimeSource.sourceId,
                originSourceKey = alqPath,
            )
        }
        if (extra.isEmpty()) return base
        val combined = (episodes + extra).distinctBy { it.key }.sortedBy { it.n }
        val anime = base.anime.copy(eps = combined.size.takeIf { it > 0 } ?: base.anime.eps)
        return base.copy(anime = anime, episodes = combined)
    }

    private suspend fun loadDetail(sourceKey: String): CachedDetail {
        if (isAlqKey(sourceKey)) return loadAlqDetail(sourceKey)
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
                val candPath = canonicalPath(candidate)
                if (candPath == reqPath) continue
                val seriesPage = runCatching { SourceHttp.doc(candidate, HEADERS) }.getOrNull() ?: continue
                val parsed = parseEpisodeCards(seriesPage)
                if (parsed.isNotEmpty()) {
                    seriesDoc = seriesPage
                    seriesPath = candPath
                    episodePairs = parsed
                    break
                }
                // Daftar episode seri kosong di HTML (diisi JS): cari lewat pencarian situs.
                val searched = searchEpisodeCards(candPath)
                if (searched.isNotEmpty()) {
                    seriesDoc = seriesPage
                    seriesPath = candPath
                    episodePairs = searched
                    break
                }
            }
        }

        if (episodePairs.isEmpty() && !reqPath.contains("-episode-", true) && !reqPath.contains("-ep-", true)) {
            // Halaman seri yang daftar episodenya tidak dirender di HTML: cari episode seri ini di situs.
            episodePairs = searchEpisodeCards(reqPath)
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

        val detail = mergeAlqDetail(buildDetail(seriesDoc, seriesPath, episodes), seriesPath, episodes)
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

    private fun isDoodHost(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).removePrefix("www.")
        if (h.isEmpty()) return false
        if (DOOD_D0_RE.containsMatchIn(h)) return true
        return DOOD_HOST_TOKENS.any { h == it || h.startsWith("$it.") || h.contains(".$it.") || h.endsWith(".$it") }
    }

    private fun isJunkEmbed(url: String): Boolean = JUNK_EMBED_RE.containsMatchIn(url)

    private fun iframeUrl(iframe: Element): String {
        for (attr in listOf("src", "data-src", "data-lazy-src", "data-url")) {
            val value = iframe.attr(attr).trim()
            if (value.isNotEmpty() && !value.startsWith("about:", true) && !value.startsWith("javascript:", true)) return value
        }
        return ""
    }

    private fun originOfUrl(url: String): String? {
        val u = url.trim()
        if (!u.startsWith("http://", true) && !u.startsWith("https://", true)) return null
        return com.ninonime.app.data.source.originOf(u).takeIf { it.startsWith("http", true) && it.length > 8 }
    }

    private fun whyFailed(e: Throwable): String = when (e) {
        is com.ninonime.app.data.ApiError -> if (e.status > 0) "HTTP ${e.status}" else e.message.orEmpty()
        else -> e.javaClass.simpleName + (e.message?.takeIf { it.isNotBlank() }?.let { ": $it" } ?: "")
    }.take(160)

    private fun doodFail(stage: String, embedUrl: String, reason: String) {
        android.util.Log.w(TAG, "Dood gagal [$stage] ${hostOf(embedUrl).ifEmpty { embedUrl }}: ${reason.take(160)}")
    }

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
            host.contains("dood") || isDoodHost(host) -> "Doodstream"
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
     * (berakhiran `~`) → tempel 10 huruf acak + `?token=<b>&expiry=…` = alamat video langsung untuk ExoPlayer.
     * Stream dijaga Referer/Origin/User-Agent host embed (CDN Dood menolak tanpa itu).
     * Setiap kegagalan dicatat (tahap + kode HTTP/alasan) agar mudah dilacak sebelum jatuh ke WebView.
     */
    private suspend fun extractDood(embedUrl: String, serverName: String): List<VideoStream> {
        val origin = originOfUrl(embedUrl)
        if (origin == null) {
            doodFail("url", embedUrl, "URL embed tidak valid")
            return emptyList()
        }
        val html = try {
            SourceHttp.get(embedUrl, HEADERS + mapOf("Referer" to "$MAIN_URL/"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            doodFail("halaman", embedUrl, whyFailed(e))
            return emptyList()
        }
        val texts = listOfNotNull(unpackJs(html), html)
        val passMd5 = texts.firstNotNullOfOrNull { PASS_MD5_RE.find(it.replace("\\/", "/")) }
        if (passMd5 == null) {
            doodFail("pass_md5", embedUrl, "pola /pass_md5/ tidak ada (${html.length} byte)")
            return emptyList()
        }
        val token = passMd5.groupValues[2]
        val passUrl = if (passMd5.value.startsWith("http", true)) passMd5.value else "$origin${passMd5.value}"

        var videoBase = ""
        var lastReason = ""
        for (referer in listOf(embedUrl, "$origin/").distinct()) {
            val body = try {
                SourceHttp.get(passUrl, HEADERS + mapOf("Referer" to referer, "Origin" to origin))
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                lastReason = whyFailed(e)
                continue
            }
            val candidate = body.trim().replace("\\/", "/")
            if (candidate.startsWith("http://", true) || candidate.startsWith("https://", true)) {
                videoBase = candidate
                break
            }
            lastReason = "respons bukan URL (${candidate.take(60)})"
        }
        if (videoBase.isEmpty()) {
            doodFail("pass_md5", embedUrl, lastReason.ifEmpty { "respons kosong" })
            return emptyList()
        }

        val expiry = System.currentTimeMillis() + 86_400_000L
        val videoUrl = if (videoBase.endsWith("~")) {
            val rand = java.util.UUID.randomUUID().toString().replace("-", "").take(10)
            "$videoBase$rand?token=$token&expiry=$expiry"
        } else videoBase
        if (!videoUrl.startsWith("http", ignoreCase = true)) {
            doodFail("susun", embedUrl, "URL stream tidak valid: ${videoUrl.take(80)}")
            return emptyList()
        }

        val pageQuality = PAGE_QUALITY_RE.find(html)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: 0
        val quality = if (pageQuality > 0) "${pageQuality}p"
        else URL_QUALITY_RE.find(videoUrl)?.value?.let { "${it}p" } ?: "Otomatis"

        return listOf(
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
    }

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
        val path = embedUrl.trim().toHttpUrlOrNull()?.encodedPath.orEmpty()
        val nonDood = NON_DOOD_EMBED_HOSTS.any { host.contains(it) }
        val isDood = when {
            host.contains("playmogo") || host.contains("my3cloud") || host.contains("dood") -> true
            host.contains("streampoi") || host.contains("streamasia") -> false
            nonDood -> false
            isDoodHost(host) -> true
            else -> DOOD_EMBED_PATH_RE.matches(path)
        }
        val direct = when {
            host.contains("streampoi") -> extractStreampoi(embedUrl)
            host.contains("streamasia") -> extractStreamasia(embedUrl)
            isDood -> extractDood(embedUrl, hostLabel(embedUrl))
            else -> emptyList()
        }
        return direct.ifEmpty { listOf(fallbackStream(embedUrl, pageUrl)) }
    }

    /**
     * Blok unduhan `div.nk-download-row`: nama baris `.nk-download-name` membawa resolusi (mis. "[4K]", "[720p]"),
     * tautannya di `.nk-download-links a[href]`. Tautan Pixeldrain langsung dipakai apa adanya; tautan Pixeldrain
     * yang dibungkus `ouo.io` di-bypass ([OuoBypass]) supaya menjadi berkas Direct `/api/file/{id}`. Hasil hanya di RAM
     * (tanpa tulis disk) dan ditaruh paling atas oleh pengurutan di [getStreams].
     */
    private suspend fun pixelDrainStreams(doc: Document): List<VideoStream> {
        val links = NekopoiDownloads.parse(doc)
        if (links.isEmpty()) return emptyList()
        val out = coroutineScope {
            links.map { link ->
                async {
                    val id = when {
                        link.directId != null -> link.directId
                        link.ouoUrl != null -> {
                            val dest = resolveOuo(link.ouoUrl) ?: return@async null
                            val pd = NekopoiDownloads.pixelDrainId(dest)
                            if (pd == null) android.util.Log.w(TAG, "ouo ${link.ouoUrl} -> bukan Pixeldrain: ${dest.take(120)}")
                            pd
                        }
                        else -> null
                    } ?: return@async null
                    VideoStream(
                        serverName = "PixelDrain",
                        quality = link.quality,
                        url = "https://pixeldrain.com/api/file/$id",
                        headers = mapOf("Referer" to "https://pixeldrain.com/", "Origin" to "https://pixeldrain.com"),
                        isEmbed = false,
                    )
                }
            }.awaitAll().filterNotNull()
        }
        return out.distinctBy { it.url }
    }

    private suspend fun resolveOuo(url: String): String? {
        val now = System.currentTimeMillis()
        ouoCache[url]?.let {
            if (now - it.at < OUO_CACHE_MS) return it.dest
            ouoCache.remove(url)
        }
        val dest = try {
            withTimeoutOrNull(OUO_TIMEOUT_MS) { OuoBypass.resolve(url, OuoNet) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: OuoBypass.Failure) {
            android.util.Log.w(TAG, "ouo gagal ${e.stage} (HTTP ${e.status}) $url: ${e.message?.take(140)}")
            return null
        } catch (e: Throwable) {
            android.util.Log.w(TAG, "ouo gagal jaringan $url: ${whyFailed(e)}")
            return null
        }
        if (dest == null) {
            android.util.Log.w(TAG, "ouo timeout ${OUO_TIMEOUT_MS / 1000} dtk: $url")
            return null
        }
        if (ouoCache.size > 64) ouoCache.clear()
        ouoCache[url] = CachedOuo(now, dest)
        return dest
    }

    /** Kunci episode Alqanime untuk episode Nekopoi [episodeKey] (lewat peta detail atau pencarian judul cadangan). */
    private suspend fun alqEpisodeKeyFor(episodeKey: String): String? {
        if (!AlqanimeSource.isEnabled()) return null
        val ck = canonicalPath(episodeKey)
        alqEpisodeByNekoKey[ck]?.takeIf { it.isNotBlank() }?.let { return it }
        if (ck.startsWith("/jav/")) return null
        val cached = try {
            withTimeoutOrNull(ALQ_TIMEOUT_MS) { loadDetail(episodeKey) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        }
        alqEpisodeByNekoKey[ck]?.takeIf { it.isNotBlank() }?.let { return it }
        val detail = cached?.detail ?: return null
        if (detail.anime.type.equals("JAV", true) || canonicalPath(detail.anime.sourceKey).startsWith("/jav")) return null
        val nekoEp = detail.episodes.firstOrNull { it.key == episodeKey || canonicalPath(it.key) == ck } ?: return null
        val seriesKey = canonicalPath(detail.anime.sourceKey)
        val alqPath = alqSeriesPathByNekoKey[seriesKey]?.takeIf { it.isNotBlank() }
            ?: alqPathForTitle(detail.anime.title)
            ?: return null
        val alqDetail = try {
            withTimeoutOrNull(ALQ_TIMEOUT_MS + 5_000L) { AlqanimeSource.getDetail(alqPath) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            null
        } ?: return null
        val alqEp = alqDetail.episodes.firstOrNull { it.n == nekoEp.n }
            ?: alqDetail.episodes.firstOrNull { episodeTitlesMatch(nekoEp, it) }
            ?: return null
        alqEpisodeByNekoKey[ck] = alqEp.key
        alqSeriesPathByNekoKey[seriesKey] = alqPath
        return alqEp.key
    }

    /** Stream cadangan Alqanime (server NinoNime 5) untuk episode Nekopoi; kosong bila sumber mati/tak cocok. */
    private suspend fun alqBackupStreams(episodeKey: String): List<VideoStream> {
        if (!AlqanimeSource.isEnabled()) return emptyList()
        val alqEpKey = alqEpisodeKeyFor(episodeKey) ?: return emptyList()
        return try {
            withTimeoutOrNull(ALQ_STREAM_TIMEOUT_MS) { AlqanimeSource.getStreams(alqEpKey) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w(TAG, "Backup Alqanime gagal untuk $episodeKey: ${whyFailed(e)}")
            null
        }.orEmpty()
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        if (legacyDemo(episodeKey) != null) return DemoStreams.list
        if (isAlqKey(episodeKey)) {
            val alqKey = stripAlqPrefix(episodeKey)
            return try {
                AlqanimeSource.getStreams(alqKey)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                android.util.Log.w(TAG, "Alqanime gagal untuk $episodeKey: ${whyFailed(e)}")
                emptyList()
            }
        }
        val pageUrl = fixUrl(MAIN_URL, episodeKey)
        val doc = try {
            SourceHttp.doc(pageUrl, HEADERS + mapOf("Referer" to "$MAIN_URL/"))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            android.util.Log.w(TAG, "Gagal memuat halaman episode $pageUrl: ${whyFailed(e)}")
            val backup = alqBackupStreams(episodeKey)
            if (backup.isNotEmpty()) return backup.sortedBy { it.isEmbed }
            return listOf(fallbackStream(pageUrl, pageUrl))
        }

        val embeds = LinkedHashMap<String, String>()
        fun addIframe(iframe: Element) {
            val raw = iframeUrl(iframe)
            val url = fullEmbedUrl(raw)
            if (url.isEmpty() || isJunkEmbed(url)) return
            embeds.putIfAbsent(url, hostLabel(url))
        }
        // Utamakan iframe di area pemutar (tab stream/mirror); kalau tidak ada, semua iframe yang bukan iklan/Discord.
        doc.select("div.nk-player-frame iframe, #nk-player iframe, #nk-player-tabs iframe, div.player-embed iframe, div.tab-content iframe")
            .forEach { addIframe(it) }
        if (embeds.isEmpty()) doc.select("iframe").forEach { addIframe(it) }
        if (embeds.isEmpty()) {
            // Tautan redirect/embed di area pemutar (beberapa tema menaruh server sebagai <a href>).
            doc.select("div.nk-player-frame a[href], #nk-player a[href], div.player-embed a[href], div.nk-player-tabs a[href]")
                .forEach { a ->
                    val url = fullEmbedUrl(a.attr("href"))
                    if (url.isNotEmpty() && url != pageUrl && !isJunkEmbed(url)) embeds.putIfAbsent(url, hostLabel(url))
                }
        }
        if (embeds.isEmpty()) android.util.Log.w(TAG, "Tidak ada server embed di $pageUrl")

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

        val (backup, extracted, pixel) = coroutineScope {
            val backupJob = async { alqBackupStreams(episodeKey) }
            val pixelJob = async { pixelDrainStreams(doc) }
            val embedList = if (embeds.isEmpty()) emptyList() else {
                embeds.keys.map { async { extractEmbed(it, pageUrl) } }.awaitAll().flatten()
            }
            Triple(backupJob.await(), embedList, pixelJob.await())
        }

        val results = (backup + pixel + direct + extracted)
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
