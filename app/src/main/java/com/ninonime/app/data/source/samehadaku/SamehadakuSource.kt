package com.ninonime.app.data.source.samehadaku

import android.util.Base64
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Broadcast
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DITUNDA
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.GENRE_LIST
import com.ninonime.app.data.JP_DAYS
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.hhmm
import com.ninonime.app.data.sortSchedule
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.TitleNorm
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.canonicalPath
import com.ninonime.app.data.source.fixUrl
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.imgAttr
import com.ninonime.app.data.source.parseLooseDateIso
import com.ninonime.app.data.source.stableId
import com.ninonime.app.data.source.wibMapToDayOfWeek
import com.ninonime.app.data.wibDateOf
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import org.jsoup.nodes.Document
import org.jsoup.nodes.Element
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.ZoneOffset
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Sumber Anime dari Samehadaku (WordPress). Penyedia UTAMA kategori Anime; [com.ninonime.app.data.source.animasu.AnimasuSource]
 * dan Kuronime tetap terdaftar di belakangnya supaya Riwayat/Favorit lama (sourceId "animasu"/"kuronime") tetap terbuka.
 *
 * Kunci seri = path `/anime/<slug>/`; kunci episode = path episode `/<slug>-episode-N/`.
 * Server episode: `div#server ... [data-post][data-nume][data-type]` -> POST `wp-admin/admin-ajax.php` (`action=player_ajax`),
 * ditambah iframe langsung di halaman. Pola Direct-first + pairUrl sama dengan Animasu.
 *
 * Catatan verifikasi: selector Beranda (Top 10 & Latest Episode) dicocokkan ke HTML asli; selector daftar/detail/episode/jadwal/ajax
 * diturunkan dari tema Samehadaku (halaman itu terlindung Cloudflare saat disusun) dan SANGAT TOLERAN (banyak selector cadangan).
 */
object SamehadakuSource : VideoSource {
    override val sourceId = "samehadaku"
    override val name = "Samehadaku"
    override val category = ContentCategory.ANIME

    const val BASE_URL = "https://v2.samehadaku.how"

    private const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.SAMEHADAKU
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val SCHEDULE_CACHE_MS = 5 * 60 * 1000L

    @Volatile private var baseUrl = BASE_URL

    /** Disediakan untuk keseragaman dengan sumber lain; Samehadaku tidak butuh cache disk, jadi hanya menyimpan tanda siap. */
    fun init(context: android.content.Context) {
        if (posterPrefs != null) return
        val prefs = context.applicationContext.getSharedPreferences("samehadaku_posters", android.content.Context.MODE_PRIVATE)
        posterPrefs = prefs
        prefs.getString("m", null)?.lineSequence()?.forEach { line ->
            val i = line.indexOf('\t')
            if (i > 0 && i < line.length - 1) posterCache.putIfAbsent(line.substring(0, i), line.substring(i + 1))
        }
        _posterUpdates.value = HashMap(posterCache)
    }

    // ---------------------------------------------------------------- Cache poster vertikal (slug seri -> URL poster), permanen di disk

    private val posterCache = ConcurrentHashMap<String, String>()
    @Volatile private var posterPrefs: android.content.SharedPreferences? = null
    @Volatile private var posterDirty = false
    private val posterInflight = ConcurrentHashMap.newKeySet<String>()
    private val posterGate = Semaphore(3)
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var posterSeedAt = 0L
    private const val POSTER_MAX = 2500

    private fun rememberPoster(seriesPath: String, url: String) {
        if (seriesPath.isEmpty() || url.isBlank() || !url.startsWith("http")) return
        if (posterCache.put(seriesPath, url) != url) posterDirty = true
    }

    private val _posterUpdates = kotlinx.coroutines.flow.MutableStateFlow<Map<String, String>>(emptyMap())
    /** Cache poster vertikal (slug seri -> URL). Meng-emit tiap kali poster baru tersimpan, supaya kartu New Update langsung berganti dari cuplikan episode. */
    val posterUpdates: kotlinx.coroutines.flow.StateFlow<Map<String, String>> = _posterUpdates

    private fun publishPosters() { _posterUpdates.value = HashMap(posterCache) }

    private fun flushPosters() {
        if (!posterDirty) return
        publishPosters()
        val prefs = posterPrefs ?: return
        posterDirty = false
        val body = posterCache.entries.take(POSTER_MAX).joinToString("\n") { "${it.key}\t${it.value}" }
        prefs.edit().putString("m", body).apply()
    }

    /** Satu permintaan daftar anime (terbaru diupdate, poster vertikal) untuk mengisi cache awal; hasil parse otomatis tercatat. */
    private suspend fun seedPosters() {
        val now = System.currentTimeMillis()
        if (now - posterSeedAt < 10 * 60 * 1000L) return
        posterSeedAt = now
        runCatching {
            val doc = SourceHttp.doc("$baseUrl/daftar-anime-2/?title=&status=&type=&order=update", mapOf("Referer" to "$baseUrl/"))
            parseCards(doc)
        }
        flushPosters()
    }

    /** Item yang belum punya poster: ambil og:image halaman detail di latar belakang (maks 3 paralel), simpan ke cache. */
    private fun fetchMissingPosters(items: List<Anime>) {
        val missing = items.map { it.sourceKey }.filter { it.isNotEmpty() && !posterCache.containsKey(it) && posterInflight.add(it) }
        if (missing.isEmpty()) return
        bgScope.launch {
            missing.map { path ->
                async {
                    posterGate.withPermit {
                        runCatching {
                            val d = SourceHttp.doc("$baseUrl$path", mapOf("Referer" to "$baseUrl/"))
                            // poster vertikal utama (.infoanime / .thumb img) dulu, og:image cadangan
                            val main = imgAttr(d.selectFirst(".infoanime .thumb img, .infoanime img, .thumb img"), baseUrl)
                            val og = d.selectFirst("meta[property=og:image]")?.attr("content")?.trim().orEmpty()
                            val pick = main.ifBlank { if (og.isNotEmpty()) fixUrl(baseUrl, og) else "" }
                            if (pick.isNotEmpty()) { rememberPoster(path, pick); publishPosters() }
                        }
                        posterInflight.remove(path)
                    }
                }
            }.awaitAll()
            flushPosters()
        }
    }

    /** Dipakai tahap Remote Config nanti (domain berganti); abaikan nilai tidak valid. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean else if (clean.isEmpty()) baseUrl = BASE_URL
    }

    private class CachedDetail(val at: Long, val detail: ContentDetail, val related: List<Anime> = emptyList())
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()
    private val scheduleLock = Mutex()
    @Volatile private var scheduleCachedAt = 0L
    @Volatile private var scheduleCached: Map<Int, List<ScheduleItem>>? = null

    private val SCORE_RE = Regex("""\d+(?:[.,]\d+)?""")
    private val YEAR_RE = Regex("""\b(19\d{2}|20\d{2})\b""")
    private val EP_NUM_RE = Regex("""episode[\s-]*(\d+)""", RegexOption.IGNORE_CASE)
    private val EP_SLUG_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)
    private val QUALITY_RE = Regex("""\b(2160p|1440p|1080p|720p|480p|360p|240p)\b""", RegexOption.IGNORE_CASE)
    private val IFRAME_SRC_RE = Regex("""<iframe[^>]+src=["']?([^"'>\s]+)""", RegexOption.IGNORE_CASE)
    private val HTTP_URL_RE = Regex("""https?://[^\s"'<>]+""", RegexOption.IGNORE_CASE)
    private val CLOCK_RE = Regex("""\b([01]?\d|2[0-3])[:.]([0-5]\d)\b""")
    private val SH_URL_RE = Regex("""^https?://[^/]*samehadaku[^/]*(/.*)?$""", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- Utilitas

    private fun onCurrentDomain(url: String): String {
        val full = fixUrl(baseUrl, url)
        val m = SH_URL_RE.find(full) ?: return full
        return baseUrl + (m.groupValues[1].ifBlank { "/" })
    }

    private fun cleanTitle(raw: String): String = SearchLogic.cleanTitle(raw)

    /** Path seri `/anime/<slug>/` dari URL seri atau path telanjang; "" bila bukan halaman seri. */
    private fun seriesPathOf(raw: String): String = SearchLogic.seriesPathOfHref(raw)


    private fun normalizeType(raw: String): String {
        val t = raw.trim().lowercase(Locale.ROOT)
        return when {
            t.contains("movie") -> "Movie"
            t == "bd" || t.contains("blu-ray") || t.contains("bluray") || t.contains("blu ray") -> "BD"
            t == "tv" || t.contains("serial") -> "TV"
            t.contains("ova") || t.contains("oad") -> "OVA"
            t.contains("ona") -> "ONA"
            t.contains("special") -> "Special"
            t.contains("music") -> "Music"
            else -> ""
        }
    }

    private fun parseStatus(raw: String, default: Boolean): Pair<String, Boolean> {
        val s = raw.lowercase(Locale.ROOT)
        return when {
            s.contains("complete") || s.contains("selesai") || s.contains("tamat") || s.contains("finished") -> "Finished Airing" to false
            s.contains("upcoming") || s.contains("segera") || s.contains("not yet") -> "Not yet aired" to false
            s.contains("ongoing") || s.contains("tayang") || s.contains("airing") -> "Currently Airing" to true
            default -> "Currently Airing" to true
            else -> "" to false
        }
    }

    private fun qualityRank(q: String): Int = QUALITY_RE.find(q)?.groupValues?.get(1)?.dropLast(1)?.toIntOrNull() ?: 0
    private fun qualityOf(label: String): String = QUALITY_RE.findAll(label).map { it.groupValues[1].lowercase(Locale.ROOT) }
        .maxByOrNull { qualityRank(it) }.orEmpty()

    // ---------------------------------------------------------------- Kartu

    /**
     * Kartu seri. Mengenali tiga bentuk: grid `.animepost` (daftar/genre/cari), baris `li` Latest Episode (`h2.entry-title a` ke seri,
     * tautan gambar ke episode) dan kartu Top 10 (`a[href*=/anime/]` berisi gambar).
     */
    private fun parseCard(el: Element, forcedStatus: String? = null, forcedType: String? = null, popRank: Int = -1): Anime? {
        val link = el.selectFirst("h2 a[href*=/anime/], .title a[href*=/anime/], a[href*=/anime/]")
        val epHref = el.selectFirst("div.thumb a[href], a[href*=-episode-]")?.attr("href").orEmpty()
        // kartu seri (tautan /anime/ asli) atau postingan episode/batch (path seri TEBAKAN dari slug postingan; asal postingan dicatat
        // untuk pemulihan detail). Tebakan yang sudah terbukti salah diganti alias ke path seri asli.
        val cp = SearchLogic.cardPath(el) ?: return null
        pathIndex.note(cp)
        val seriesPath = pathIndex.aliasOf(cp.path).ifEmpty { cp.path }

        val titleRaw = el.selectFirst("h2.entry-title, .title h2, h2, .title, .entry-title")?.text()?.trim().orEmpty()
            .ifEmpty { link?.attr("title")?.trim().orEmpty() }
            .ifEmpty { el.selectFirst("img[alt]")?.attr("alt")?.trim().orEmpty() }
        val title = cleanTitle(titleRaw).ifEmpty { link?.attr("title")?.let(::cleanTitle).orEmpty() }.ifEmpty { return null }

        val rawCover = imgAttr(el.selectFirst("img"), baseUrl)
        // kartu poster (grid daftar/cari/jadwal, Top 10) = vertikal asli -> dicatat; baris Latest Episode = thumbnail episode 16:9 -> pakai poster dari cache
        // Hasil pencarian `/?s=` ikut memuat POST EPISODE: gambarnya cuplikan landscape `-300x170` -> bukan poster. Dulu ikut dicatat ke cache
        // poster permanen (mencemari Beranda juga); sekarang dilewati dan diganti poster vertikal seri dari cache / latar belakang.
        val isPosterCard = (!el.`is`("li") || el.selectFirst("a.series") != null) && !SearchLogic.isLandscapeThumb(rawCover)
        if (isPosterCard) rememberPoster(seriesPath, rawCover)
        val cover = if (isPosterCard) rawCover else posterCache[seriesPath] ?: rawCover

        val typeText = el.selectFirst(".type, .typez, .tipe")?.text()?.trim().orEmpty()
        val type = normalizeType(forcedType ?: typeText)
        val score = el.selectFirst(".score, .rating")?.text()?.let { SCORE_RE.find(it)?.value?.replace(',', '.')?.toDoubleOrNull() }
            ?.takeIf { it in 0.1..10.0 }
            ?: el.text().takeIf { it.contains('★') }?.let { SCORE_RE.find(it.substringAfter('★'))?.value?.replace(',', '.')?.toDoubleOrNull() }
                ?.takeIf { it in 0.1..10.0 }

        val epText = el.select("span").map { it.text() }.firstOrNull { EP_NUM_RE.containsMatchIn(it) }.orEmpty()
        val epNum = (EP_NUM_RE.find(epText) ?: EP_NUM_RE.find(epHref))?.groupValues?.getOrNull(1)?.toIntOrNull()

        val cardStatus = el.select(".data .type, .data .status").map { it.text().trim() }.firstOrNull { parseStatus(it, false).first.isNotEmpty() }
        val (status, airing) = when {
            forcedStatus != null -> parseStatus(forcedStatus, true)
            cardStatus != null -> parseStatus(cardStatus, true)
            type == "Movie" || TitleNorm.isBd(title) -> "Finished Airing" to false      // BD terbit sesudah tayangannya selesai
            else -> "Currently Airing" to true
        }

        return Anime(
            id = stableId(ID_OFFSET, seriesPath), title = title, cover = cover, score = score, eps = epNum,
            status = status, airing = airing, type = type,
            members = if (popRank >= 0) (100_000L - popRank * 500L).coerceAtLeast(1L) else 0L,
            genres = el.select(".stooltip .genres a[rel=tag], .genres a[rel=tag]").map { it.text().trim() }.filter { it.isNotEmpty() }.distinct(),
            category = ContentCategory.ANIME, sourceId = sourceId, sourceKey = seriesPath,
        )
    }

    private fun parseCards(
        doc: Document, forcedStatus: String? = null, forcedType: String? = null, ranked: Boolean = false, scope: String? = null,
    ): List<Anime> {
        val root: Element = scope?.let { doc.selectFirst(it) } ?: doc
        val els = root.select("div.animepost, article.animepost").ifEmpty { root.select("div.post-show ul li") }
            .ifEmpty { root.select("main li:has(h2 a[href*=/anime/])") }
            .ifEmpty { root.select("div.relat article, article") }
        return els.mapIndexedNotNull { i, el -> parseCard(el, forcedStatus, forcedType, if (ranked) i else -1) }.distinctBy { it.id }
    }

    /** Path seri yang terbukti HTTP 404 (hanya memori): disembunyikan dari hasil cari dan tidak dipilih saat deduplikasi judul. */
    private val deadSeries = SearchLogic.DeadSet()

    /** Path seri asli vs TEBAKAN dari postingan + alias tebakan -> seri asli (memori, dibatasi). */
    private val pathIndex = SearchLogic.PathIndex()

    private fun health(a: Anime): Int =
        SearchLogic.health(a.cover, a.eps, a.score, a.sourceKey, pathIndex.isGuess(a.sourceKey), deadSeries.contains(a.sourceKey))

    override fun searchRank(a: Anime): Int = health(a)
    override fun isDeadKey(key: String): Boolean = deadSeries.contains(key)

    /** Deduplikasi judul (abaikan tanda hubung/tanda baca/huruf besar) + buang entri 404; pilih entri bernilai tertinggi per judul. */
    private fun cleanResults(items: List<Anime>): List<Anime> = SearchLogic.dedupeByTitle(
        items.map(::withAlias), titleOf = { it.title }, keyOf = { it.sourceKey }, isDead = { deadSeries.contains(it) }, rank = ::health,
    )

    /** Kartu bertebakan yang aliasnya sudah diketahui -> path & id seri asli (kartu kembar lalu menyatu lewat id/judul). */
    private fun withAlias(a: Anime): Anime =
        pathIndex.aliasOf(a.sourceKey).takeIf { it.isNotEmpty() && it != a.sourceKey }?.let { a.copy(id = stableId(ID_OFFSET, it), sourceKey = it) } ?: a

    /** Paginasi tema + kartu < [SearchLogic.MIN_FULL_PAGE] = halaman terakhir (lihat [SearchLogic.hasNext]). */
    private fun hasNextPage(doc: Document, cardCount: Int, page: Int): Boolean = SearchLogic.hasNext(doc, cardCount, page)

    private fun pagePath(path: String, p: Int): String = if (p <= 1) path else "${path.trimEnd('/')}/page/$p/"

    // ---------------------------------------------------------------- Katalog

    /** Ambil widget Top 10 dari satu dokumen (halaman /top10/ atau Beranda; markup sama). Urutan DOM = peringkat TOP 1..10. */
    private fun parseTop10(d: Document): List<Anime> {
        // PENTING: jangan pakai `[class*=topten]` dalam satu selector grup: `selectFirst` mengembalikan elemen PERTAMA di dokumen,
        // dan tombol `button.topten-animesu-left` muncul sebelum `div.topten-animesu` (tanpa <li>) -> daftar kosong -> jatuh ke cadangan
        // "populer sepanjang masa" yang isinya beda dari Top 10 minggu ini. Cari berurutan dari yang paling spesifik.
        val scope = d.selectFirst("div.topten-animesu")
            ?: d.selectFirst("div.top10-section .widgetseries")
            ?: d.selectFirst("div[class*=topten]:has(li a[href*=/anime/])")
        return scope?.select("li:has(a[href*=/anime/])")?.mapIndexedNotNull { i, li -> parseCard(li, popRank = i) }?.distinctBy { it.id }.orEmpty()
    }

    /**
     * Hot/Populer: "Top 10 minggu ini". Sumber utama halaman resmi `/top10/` (daftar yang sama dengan tautan judul widget di Beranda,
     * tidak ikut cache Beranda); cadangan widget di Beranda, lalu daftar populer. Tidak diurutkan ulang, maksimal 10.
     */
    override suspend fun getHot(): List<Anime> {
        var top: List<Anime> = emptyList()
        for (path in listOf("/top10/", "/")) {
            top = runCatching { SourceHttp.doc("$baseUrl$path", mapOf("Referer" to "$baseUrl/")) }.getOrNull()?.let(::parseTop10).orEmpty()
            if (top.isNotEmpty()) break
        }
        flushPosters()
        if (top.isNotEmpty()) return top.take(10)
        return listPage("/daftar-anime-2/", 1, mapOf("order" to "popular"), ranked = true).items.take(10)
    }

    /**
     * Poster vertikal seri untuk daftar/hasil cari seperti Beranda: yang sudah ada di cache langsung dipakai, sisanya (mis. hasil cari berupa
     * cuplikan episode) diambil di LATAR BELAKANG (maks. 3 paralel, tanpa menahan hasil); layar mengganti sampul lewat [posterUpdates].
     */
    private fun withPosters(items: List<Anime>): List<Anime> {
        val out = items.map { a -> posterCache[a.sourceKey]?.takeIf { SearchLogic.isLandscapeThumb(a.cover) || a.cover.isBlank() }?.let { a.copy(cover = it) } ?: a }
        fetchMissingPosters(out.filter { SearchLogic.isLandscapeThumb(it.cover) || it.cover.isBlank() })
        return out
    }

    private suspend fun listPage(
        path: String, page: Int, query: Map<String, String> = emptyMap(), forcedStatus: String? = null, forcedType: String? = null,
        ranked: Boolean = false,
    ): AnimePage {
        val p = page.coerceAtLeast(1)
        val qs = query.entries.joinToString("&") { "${it.key}=${URLEncoder.encode(it.value, "UTF-8")}" }
        val url = "$baseUrl${pagePath(path, p)}" + if (qs.isNotEmpty()) "?$qs" else ""
        val doc = runCatching { SourceHttp.doc(url, mapOf("Referer" to "$baseUrl/")) }.getOrElse { err ->
            if (err is ApiError && err.status == 404) return AnimePage(emptyList(), false)
            throw err
        }
        val items = parseCards(doc, forcedStatus, forcedType, ranked)
        flushPosters()
        return AnimePage(withPosters(items), hasNextPage(doc, items.size, p))
    }

    override suspend fun latestPage(page: Int): AnimePage {
        // seed cache poster berjalan paralel dengan memuat New Update; tunggu paling lama 3,5 dtk supaya Beranda tidak tertahan
        val res = coroutineScope {
            val seed = if (page <= 1) async { withTimeoutOrNull(3500) { seedPosters() } } else null
            val r = listPage("/anime-terbaru/", page, forcedStatus = "Ongoing")
            seed?.await()
            r
        }
        // sampul dari cache poster (terisi oleh seed / daftar lain); sisanya diambil di latar belakang
        val items = res.items.map { a -> posterCache[a.sourceKey]?.let { a.copy(cover = it) } ?: a }
        fetchMissingPosters(items)
        return AnimePage(items, res.next)
    }
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    private fun listQuery(status: String, type: String, order: String, title: String = "") =
        linkedMapOf("title" to title, "status" to status, "type" to type, "order" to order)

    override suspend fun getCompleted(page: Int): List<Anime> =
        listPage("/daftar-anime-2/", page, listQuery("Finished Airing", "", "update"), forcedStatus = "Finished Airing").items

    override suspend fun getMovies(page: Int): List<Anime> =
        listPage("/daftar-anime-2/", page, listQuery("", "Movie", "title"), forcedType = "Movie").items

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    private suspend fun genrePage(genre: String, page: Int): AnimePage = genreBrowse(genre, page, "", "", "update")

    /**
     * Daftar per genre. Cara utama = filter katalog yang sama dengan Pencarian (`/daftar-anime-2/?genre[]=slug` + status/tipe/urutan),
     * jadi urutan & filter tetap bekerja DI ATAS genre. Hasil DIVERIFIKASI lewat genre di tooltip kartu: bila situs mengabaikan
     * parameter genre (daftar umum/terbaru yang kembali), dicoba arsip `/genre/slug/`; kartu yang jelas bukan genre ini dibuang,
     * sehingga daftar umum tidak pernah tampil sebagai hasil genre.
     */
    private suspend fun genreBrowse(genre: String, page: Int, status: String, type: String, order: String): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isEmpty()) return AnimePage(emptyList(), false)
        fun has(a: Anime) = a.genres.any { genreToSlug(it) == slug }
        fun verified(r: AnimePage): AnimePage? {
            val withG = r.items.filter { it.genres.isNotEmpty() }
            if (withG.isEmpty()) return null                         // tak bisa diperiksa
            return if (withG.count { has(it) } * 2 >= withG.size) AnimePage(r.items.filter { it.genres.isEmpty() || has(it) }, r.next) else null
        }
        val q = listQuery(status, type, order).apply { put("genre[]", slug) }
        val catalog = runCatching { listPage("/daftar-anime-2/", page, q) }
        val viaCatalog = catalog.getOrNull()
        if (viaCatalog != null && viaCatalog.items.isNotEmpty()) {
            verified(viaCatalog)?.let { return it }
            if (viaCatalog.items.none { it.genres.isNotEmpty() }) return viaCatalog   // tooltip genre tak ada: percaya filter server
        }
        val viaArchive = runCatching { listPage("/genre/$slug/", page) }.getOrNull()
        if (viaArchive != null) {
            verified(viaArchive)?.let { return it }
            if (viaArchive.items.none { it.genres.isNotEmpty() }) return viaArchive
        }
        // situsnya tidak menjawab: galat, bukan "tidak ada judul", supaya sumber lain mengambil alih
        if (viaCatalog == null && viaArchive == null) throw catalog.exceptionOrNull()!!
        // kedua jalur mengembalikan daftar umum: lebih baik kosong daripada menyesatkan
        return AnimePage(emptyList(), false)
    }

    private fun orderOf(sort: String) = when (sort) {
        "pop", "score", "popular" -> "popular"; "az", "title" -> "title"; "za", "titlereverse" -> "titlereverse"
        "new", "latest" -> "latest"; else -> "update"
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage {
        val order = orderOf(b.sort)
        val statusArg = when (b.status) { "on" -> "Currently Airing"; "done" -> "Finished Airing"; else -> "" }
        val page0 = when (b.kind) {
            "genre" -> genreBrowse(GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty(), page, statusArg, "", order)
            "movie" -> listPage("/daftar-anime-2/", page, listQuery(statusArg, "Movie", order), forcedType = "Movie")
            "end" -> listPage("/daftar-anime-2/", page, listQuery("Finished Airing", "", order), forcedStatus = "Finished Airing")
            else -> if (b.sort == "pop" || b.sort == "score" || b.sort == "az" || b.status.isNotEmpty())
                listPage("/daftar-anime-2/", page, listQuery(statusArg, "", order),
                    forcedStatus = when (b.status) { "done" -> "Finished Airing"; "on" -> "Ongoing"; else -> null }, ranked = b.sort == "pop")
            else latestPage(page)
        }
        var items = page0.items
        if (b.kind == "genre") items = when (b.status) {
            "on" -> items.filter { it.airing }
            "done" -> items.filter { !it.airing && it.status.contains("finished", true) }
            else -> items
        }
        items = items.filter { a ->
            (b.minScore == 0 || (a.score ?: 0.0) >= b.minScore) && (b.year == 0 || a.year == null || a.year == b.year)
        }.let { l -> if (b.sort == "score") l.sortedByDescending { it.score ?: 0.0 } else l }
        return AnimePage(items, page0.next)
    }

    // ---------------------------------------------------------------- Pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage = searchFiltered(query, type, "", "popular", page)

    /**
     * Status ("" | on | done) & urutan (update | latest | popular | title | titlereverse) -> `/daftar-anime-2/?title=&status=&type=&order=`
     * (form tema, juga mendukung `title` untuk kata kunci). Default (tanpa status, urut populer) + kata kunci tetap memakai `/?s=`.
     */
    override suspend fun searchFiltered(query: String, type: String, status: String, sort: String, page: Int): AnimePage {
        val q = query.trim()
        val p = page.coerceAtLeast(1)
        val order = orderOf(sort.ifEmpty { "popular" })
        val statusArg = when (status) { "on" -> "Currently Airing"; "done" -> "Finished Airing"; else -> "" }
        val plain = q.isNotEmpty() && statusArg.isEmpty() && order == "popular"
        if (!plain) {
            val serverType = if (type.equals("BD", true)) "" else type
            val res = listPage("/daftar-anime-2/", p, listQuery(statusArg, serverType, order, q), ranked = order == "popular" && q.isEmpty())
            val clean = if (q.isEmpty()) res.items.filterNot { deadSeries.contains(it.sourceKey) } else cleanResults(res.items)
            return if (type.isEmpty()) AnimePage(clean, res.next) else AnimePage(clean.filter { TitleNorm.matchesType(type, it.type, it.title) }, res.next)
        }
        val enc = URLEncoder.encode(q, "UTF-8")
        val url = if (p <= 1) "$baseUrl/?s=$enc" else "$baseUrl/page/$p/?s=$enc"
        val doc = runCatching { SourceHttp.doc(url, mapOf("Referer" to "$baseUrl/")) }.getOrElse { err ->
            if (err is ApiError && err.status == 404) return AnimePage(emptyList(), false)
            throw err
        }
        val items = parseCards(doc)
        flushPosters()
        val shown = withPosters(cleanResults(items))
        return AnimePage(if (type.isEmpty()) shown else shown.filter { TitleNorm.matchesType(type, it.type, it.title) }, hasNextPage(doc, items.size, p))
    }

    override suspend fun genreListPage(slug: String, type: String, status: String, sort: String, page: Int): AnimePage {
        val statusArg = when (status) { "on" -> "Currently Airing"; "done" -> "Finished Airing"; else -> "" }
        val res = genreBrowse(slug, page, statusArg, if (type.equals("BD", true)) "" else type, orderOf(sort.ifEmpty { "popular" }))
        return AnimePage(if (type.isEmpty()) res.items else res.items.filter { TitleNorm.matchesType(type, it.type, it.title) }, res.next)
    }

    override fun cleanGenreResults(items: List<Anime>): List<Anime> = cleanResults(items)

    // ---------------------------------------------------------------- Jadwal

    private val DAY_ARG = listOf("sunday", "monday", "tuesday", "wednesday", "thursday", "friday", "saturday")

    private fun scheduleItem(card: Element, day: Int): ScheduleItem? {
        val base = parseCard(card, forcedStatus = "Ongoing") ?: return null
        val anime = base.copy(bc = Broadcast(JP_DAYS[day], ""))
        // jam rilis (WIB) ada di `a.ltseps` ("00:00"); jangan cari di seluruh teks kartu karena skor "8.52" bisa terbaca sebagai jam
        val clock = card.selectFirst(".ltseps, .data_tw")?.text().orEmpty()
        val m = CLOCK_RE.find(clock)
        val air = m?.let {
            val min = it.groupValues[1].toInt() * 60 + it.groupValues[2].toInt()
            hhmm(min) to wibDateOf(day).atStartOfDay(ZoneOffset.ofHours(7)).plusMinutes(min.toLong()).toInstant().toEpochMilli()
        }
        return ScheduleItem(anime, air?.first, air?.second, null)
    }

    /**
     * `/jadwal-rilis/` adalah halaman statis: ketujuh hari sudah ada di satu HTML, tiap hari satu `div.result-schedule` dengan atribut
     * `x-show="activeDay === 'monday'"`; kartu `div.animepost` berisi `a.ltseps` (jam). Tak ada AJAX/REST.
     */
    private suspend fun fetchFullSchedule(force: Boolean): Map<Int, List<ScheduleItem>> {
        if (!force) scheduleCached?.takeIf { System.currentTimeMillis() - scheduleCachedAt < SCHEDULE_CACHE_MS }?.let { return it }
        return scheduleLock.withLock {
            if (!force) scheduleCached?.takeIf { System.currentTimeMillis() - scheduleCachedAt < SCHEDULE_CACHE_MS }?.let { return@withLock it }
            val doc = SourceHttp.doc("$baseUrl/jadwal-rilis/", mapOf("Referer" to "$baseUrl/"))
            val grouped = HashMap<Int, List<ScheduleItem>>()
            for (box in doc.select("div.result-schedule")) {
                val key = box.attr("x-show").lowercase(Locale.ROOT)
                val d = DAY_ARG.indexOfFirst { key.contains("'$it'") || key.contains("\"$it\"") }.takeIf { it >= 0 } ?: continue
                grouped[d] = box.select("div.animepost").mapNotNull { scheduleItem(it, d) }
            }
            flushPosters()
            val result = LinkedHashMap<Int, List<ScheduleItem>>()
            for (d in 0..DITUNDA) result[d] = sortSchedule(grouped[d].orEmpty().distinctBy { it.anime.id })
            if (result.values.all { it.isEmpty() }) throw ApiError("Jadwal Samehadaku belum bisa dimuat.")
            scheduleCached = result
            scheduleCachedAt = System.currentTimeMillis()
            result
        }
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = wibMapToDayOfWeek(fetchFullSchedule(false))

    override suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>> {
        val all = fetchFullSchedule(force)
        val out = LinkedHashMap<Int, List<ScheduleItem>>()
        for (d in order) { val l = all[d].orEmpty(); out[d] = l; onDay(d, l) }
        out[DITUNDA] = all[DITUNDA].orEmpty(); onDay(DITUNDA, out[DITUNDA]!!)
        return out
    }

    // ---------------------------------------------------------------- Detail & Episode

    /** Baris "Detail Anime": `div.grid > div` berisi dua `span` (label, nilai). */
    private fun infoValue(doc: Document, vararg labels: String): String {
        for (row in doc.select("div.grid > div")) {
            val sp = row.children().filter { it.tagName() == "span" }
            if (sp.size < 2) continue
            val label = sp[0].text().trim().trimEnd(':', '：').trim()
            if (labels.none { label.equals(it, true) }) continue
            val v = sp[1].text().trim()
            if (v.isNotEmpty()) return v
        }
        return ""
    }

    private fun synopsisOf(doc: Document): String {
        val ps = doc.select(".entry-content-single p").map { p ->
            val c = p.clone()
            c.select("br").forEach { it.replaceWith(org.jsoup.nodes.TextNode("\n")) }
            c.wholeText().lines().joinToString("\n") { it.trim() }.trim()
        }.filter { it.isNotEmpty() }
        return ps.joinToString("\n\n")
    }

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        var reqPath = seriesPathOf(sourceKey)
        if (reqPath.isEmpty()) {
            val raw = sourceKey.trim()
            if (raw.isNotEmpty() && raw.all { it.isDigit() }) throw ApiError("Anime lama ini perlu dicari ulang di Samehadaku.")
            reqPath = canonicalPath(raw).let { p -> if (p.contains("-episode-")) p else "/anime/${p.trim('/')}/" }
        }
        val now = System.currentTimeMillis()
        detailCache[reqPath]?.takeIf { now - it.at < DETAIL_CACHE_MS }?.let { return it }

        // path seri TEBAKAN (dari kartu postingan episode/batch) yang 404: pulihkan lewat halaman postingannya (tautan seri asli)
        var viaOrigin = false
        var doc = try { SourceHttp.doc("$baseUrl$reqPath", mapOf("Referer" to "$baseUrl/")) }
            catch (e: ApiError) {
                if (e.status != 404) throw e
                val origin = pathIndex.originOf(reqPath)
                if (origin.isEmpty()) { deadSeries.add(reqPath); throw e }   // 404 terbukti -> disembunyikan dari hasil cari berikutnya
                viaOrigin = true
                try { SourceHttp.doc("$baseUrl$origin", mapOf("Referer" to "$baseUrl/")) }
                catch (e2: ApiError) { if (e2.status == 404) deadSeries.add(reqPath); throw e2 }
            }
        var seriesPath = reqPath
        if (viaOrigin || !seriesPath.startsWith("/anime/")) { // dari halaman episode/batch: ikuti tautan seri
            val resolved = SearchLogic.seriesLinkOf(doc)
            if (viaOrigin && (resolved.isEmpty() || resolved == reqPath)) { deadSeries.add(reqPath); throw ApiError("Sumber membalas HTTP 404", 404) }
            if (resolved.isNotEmpty()) {
                seriesPath = resolved
                val series = try { SourceHttp.doc("$baseUrl$seriesPath", mapOf("Referer" to "$baseUrl/")) }
                    catch (e: kotlinx.coroutines.CancellationException) { throw e }
                    catch (e: Exception) { if (viaOrigin) throw e else null }
                series?.let { doc = it }
                if (viaOrigin) pathIndex.setAlias(reqPath, seriesPath)   // kartu tebakan berikutnya langsung memakai path seri asli
            }
        }

        val rawTitle = doc.selectFirst("h1")?.text()?.trim() ?: throw ApiError("Judul anime tidak ditemukan.")
        val title = cleanTitle(rawTitle).ifEmpty { rawTitle }
        val alt = infoValue(doc, "English", "Synonyms", "Japanese")

        val cover = doc.selectFirst("meta[property=og:image]")?.attr("content")?.trim()?.let { fixUrl(baseUrl, it) }.orEmpty()
            .ifEmpty { imgAttr(doc.selectFirst("div[class*=aspect-] img"), baseUrl) }

        rememberPoster(if (seriesPath.startsWith("/anime/")) seriesPath else reqPath, cover)

        val synopsis = synopsisOf(doc).ifEmpty { doc.selectFirst("meta[property=og:description]")?.attr("content")?.trim().orEmpty() }

        // genre di blok sinopsis saja (sidebar & rekomendasi juga punya tautan genre)
        val genres = (doc.selectFirst(".entry-content-single")?.parent() ?: doc).select("a[href*=/genre/]")
            .map { it.text().trim() }.filter { it.isNotBlank() }.distinct()

        val (status, airing) = parseStatus(infoValue(doc, "Status"), false)
        val type = normalizeType(infoValue(doc, "Type", "Tipe", "Jenis")).ifEmpty { "TV" }
        val duration = infoValue(doc, "Duration", "Durasi")
        val studios = infoValue(doc, "Studio", "Studios").split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val released = infoValue(doc, "Released", "Rilis", "Aired")
        val seasonRaw = infoValue(doc, "Season", "Musim")
        val year = YEAR_RE.find("$seasonRaw $released")?.groupValues?.getOrNull(1)?.toIntOrNull()
        val season = when {
            seasonRaw.contains("winter", true) -> "winter"; seasonRaw.contains("spring", true) -> "spring"
            seasonRaw.contains("summer", true) -> "summer"; seasonRaw.contains("fall", true) || seasonRaw.contains("autumn", true) -> "fall"
            else -> ""
        }
        val scoreRaw = doc.selectFirst("span.font-extrabold, [itemprop=ratingValue]")?.let { it.attr("content").ifEmpty { it.text() } }.orEmpty().replace(',', '.')
        val score = SCORE_RE.find(scoreRaw)?.value?.toDoubleOrNull()?.takeIf { it in 0.1..10.0 }

        class RawEp(val key: String, val num: Int?, val title: String, val date: String)
        val rawEps = doc.select("h4 a[href*=-episode-]").mapNotNull { a ->
            val href = fixUrl(baseUrl, a.attr("href"))
            val num = EP_NUM_RE.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: EP_NUM_RE.find(a.text())?.groupValues?.getOrNull(1)?.toIntOrNull()
            val date = a.parent()?.parent()?.selectFirst("span")?.text()?.trim().orEmpty()
            RawEp(canonicalPath(href), num, a.text().trim(), date)
        }.distinctBy { it.key }.ifEmpty {
            doc.select(".lstepsiode li, .listeps li, #episodelist li").mapNotNull { li ->
                val a = li.selectFirst("a[href*=-episode-]") ?: return@mapNotNull null
                val href = fixUrl(baseUrl, a.attr("href"))
                RawEp(canonicalPath(href), EP_NUM_RE.find(href)?.groupValues?.getOrNull(1)?.toIntOrNull(), a.text().trim(), "")
            }.distinctBy { it.key }
        }.ifEmpty {
            // Movie/OVA/BD: slug halaman tonton tidak memuat "-episode-" (mis. /tenki-no-ko-movie/), jadi semua selector di atas kosong.
            // Ambil tautan apa pun di blok daftar episode; bila blok kosong tapi halaman detail sendiri memuat unduhan/pemutar -> 1 entri ke halaman ini.
            EpisodeFallback.links(doc, baseUrl).map { RawEp(canonicalPath(it.href), null, it.text, it.date) }.ifEmpty {
                if (EpisodeFallback.hasWatchable(doc)) listOf(RawEp(canonicalPath(seriesPath), null, "", "")) else emptyList()
            }
        }

        val ordered = if (rawEps.any { it.num != null }) rawEps.sortedWith(compareBy(nullsLast()) { it.num }) else rawEps.asReversed()
        val cleanOneBased = ordered.isNotEmpty() && ordered.all { it.num != null && it.num >= 1 } &&
            ordered.map { it.num!! }.distinct().size == ordered.size && ordered.first().num == 1 && ordered.last().num == ordered.size
        val episodes = ordered.mapIndexed { idx, r ->
            val n = if (cleanOneBased) r.num!! else idx + 1
            val shown = when {
                !cleanOneBased && r.num != null && r.num != n -> "Ep. ${r.num}"
                r.num != null -> "Episode ${r.num}"
                rawEps.size == 1 && r.num == null && type == "Movie" -> "Movie"
                else -> "Episode $n"
            }
            EpInfo(n = n, title = shown, aired = parseLooseDateIso(r.date), filler = false, key = r.key)
        }

        val effStatus = status.ifEmpty { if (episodes.isNotEmpty() && type == "Movie") "Finished Airing" else "Currently Airing" }
        val effAiring = if (status.isEmpty()) effStatus == "Currently Airing" else airing
        val anime = Anime(
            id = stableId(ID_OFFSET, seriesPath), title = title, alt = alt, cover = cover, score = score, eps = episodes.size.takeIf { it > 0 },
            status = effStatus, airing = effAiring, type = type, year = year, season = season, duration = duration, studios = studios,
            genres = genres, synopsis = synopsis, from = parseLooseDateIso(released), category = ContentCategory.ANIME,
            sourceId = sourceId, sourceKey = seriesPath,
        )
        val related = doc.select(".recom-section article.animepost").mapNotNull { parseCard(it) }.distinctBy { it.id }.filter { it.id != anime.id }
        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, episodes), related)
        detailCache[seriesPath] = cached
        if (reqPath != seriesPath) detailCache[reqPath] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadParsedDetail(sourceKey).detail

    private val thumbCache = ConcurrentHashMap<String, Map<Int, String>>()

    /**
     * Thumbnail per episode dari blok "Tonton juga episode … lainnya" (`div.episode-lainnya .lstepsiode li`: `a[href*=-episode-]` + `img`)
     * di halaman tonton. Cukup SATU halaman (episode terbaru): blok itu memuat semua episode seri. Dipanggil async dari Info;
     * galat / blok tidak ada → kosong (daftar tetap memakai sampul anime).
     */
    override suspend fun episodeThumbs(sourceKey: String): Map<Int, String> {
        val eps = runCatching { getEpisodes(sourceKey) }.getOrDefault(emptyList())
        val sample = eps.maxByOrNull { it.n }?.takeIf { it.key.isNotEmpty() } ?: return emptyMap()
        thumbCache[sample.key]?.let { return it }
        val found = runCatching {
            val doc = SourceHttp.doc(onCurrentDomain(sample.key), mapOf("Referer" to "$baseUrl/"))
            val byPath = LinkedHashMap<String, String>()
            doc.select("div.episode-lainnya .lstepsiode li, .episode-lainnya li").forEach { li ->
                val a = li.selectFirst("a[href*=-episode-]") ?: return@forEach
                val src = imgAttr(li.selectFirst("img"), baseUrl).takeIf { it.isNotBlank() } ?: return@forEach
                byPath.putIfAbsent(canonicalPath(fixUrl(baseUrl, a.attr("href"))), src)
            }
            val out = HashMap<Int, String>()
            for (e in eps) {
                val t = byPath[canonicalPath(e.key)] ?: byPath.entries.firstOrNull { (k, _) -> EP_NUM_RE.find(k)?.groupValues?.getOrNull(1) == EP_NUM_RE.find(e.key)?.groupValues?.getOrNull(1) }?.value
                if (!t.isNullOrBlank()) out[e.n] = t
            }
            out as Map<Int, String>
        }.getOrDefault(emptyMap())
        if (found.isNotEmpty()) thumbCache[sample.key] = found
        return found
    }
    override suspend fun getInfo(sourceKey: String): Anime = loadParsedDetail(sourceKey).detail.anime
    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadParsedDetail(sourceKey).detail.episodes
    override suspend fun related(sourceKey: String): List<Anime> = loadParsedDetail(sourceKey).related

    // ---------------------------------------------------------------- Stream

    private suspend fun resolveEpisodeUrl(episodeKey: String): String {
        if (episodeKey.contains('|')) {
            val parts = episodeKey.split('|')
            val epNum = parts.getOrNull(2)?.toIntOrNull() ?: 1
            val eps = getEpisodes(parts.getOrNull(1).orEmpty())
            val m = eps.firstOrNull { it.n == epNum } ?: eps.getOrNull(epNum - 1) ?: throw ApiError("Episode $epNum belum tersedia di Samehadaku.")
            return onCurrentDomain(m.key)
        }
        val key = episodeKey.trim()
        if (key.isNotEmpty() && key.all { it.isDigit() }) throw ApiError("Episode lama ini perlu dicari ulang di Samehadaku.")
        return onCurrentDomain(key)
    }

    private fun unescapeHtml(raw: String) = raw.replace("&amp;", "&").replace("&#038;", "&").replace("&#39;", "'").replace("&#039;", "'").replace("&quot;", "\"")

    private fun fullEmbedUrl(raw: String): String {
        val u = unescapeHtml(raw.trim())
        return when {
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://", true) || u.startsWith("https://", true) -> u
            else -> fixUrl(baseUrl, u)
        }
    }

    /** `<iframe src=...>` / URL polos / base64 dari balasan ajax atau atribut `data-em`. */
    private fun embedFrom(raw: String): String? {
        val t = raw.trim()
        if (t.isEmpty()) return null
        IFRAME_SRC_RE.find(t)?.groupValues?.getOrNull(1)?.let { return fullEmbedUrl(it) }
        if (t.startsWith("http", true) || t.startsWith("//")) return fullEmbedUrl(t)
        val dec = runCatching { String(Base64.decode(t, Base64.DEFAULT), Charsets.UTF_8).trim() }.getOrNull() ?: return null
        return (IFRAME_SRC_RE.find(dec)?.groupValues?.getOrNull(1) ?: HTTP_URL_RE.find(dec)?.value)?.let(::fullEmbedUrl)
    }

    /**
     * Urutan: Filedon Direct (1080p->360p) -> PixelDrain Direct -> Blogger Direct -> MediaFire/Mega Direct -> Direct lain (Ok.ru, YourUpload,
     * Dailymotion) -> Filedon WEB -> Blogger WEB -> WEB lain -> Mega -> VidHide. Di satu server, H.264 mendahului x265 (lihat [orderStreams]).
     */
    private fun streamRank(s: VideoStream): Int {
        val n = s.serverName.lowercase(Locale.ROOT)
        val base = if (s.isEmbed) 10 else 0
        SameTv.rank(s.serverName)?.let { return it }
        return base + when {
            n.contains("vidhide") -> 9
            n.contains("filedon") -> 0
            n.contains("pixeldrain") -> if (s.isEmbed) 4 else 1
            n.contains("blogger") -> 2
            n.contains("mega") -> if (s.isEmbed) 8 else 3
            n.contains("mediafire") -> if (s.isEmbed) 5 else 3     // Direct MediaFire: di bawah Filedon/PixelDrain/Blogger, sejajar Mega Direct
            n.contains("krakenfiles") -> if (s.isEmbed) 5 else 3   // Direct Krakenfiles / Gofile: sejajar MediaFire
            n.contains("gofile") -> if (s.isEmbed) 6 else 3
            n.contains("acefile") -> if (s.isEmbed) 6 else 4       // Direct Acefile sedikit di bawahnya; Embed (WebView) cadangan
            n.contains("ok.ru") || n.contains("okru") -> 4
            n.contains("yourupload") -> 5
            n.contains("dailymotion") -> 6
            else -> if (s.isEmbed) 5 else 7
        }
    }

    private fun serverLabelFor(url: String): String {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("").removePrefix("www.")
        return when {
            host.contains("blogger", true) -> "Blogger"; host.contains("mega.nz", true) -> "Mega"
            host.contains("filedon", true) -> "Filedon"
            host.contains("vidhide", true) -> "VidHide"; host.contains("ok.ru", true) -> "Ok.ru"
            host.contains("dailymotion", true) -> "Dailymotion"; host.contains("yourupload", true) -> "YourUpload"
            host.contains("pixeldrain", true) -> "PixelDrain"; host.isBlank() -> "Mirror"
            else -> host.substringBefore('.').replaceFirstChar { it.titlecase(Locale.ROOT) }
        }
    }

    private val json = kotlinx.serialization.json.Json { ignoreUnknownKeys = true; isLenient = true }

    private suspend fun extractOkru(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$baseUrl/"))
        val opts = Regex("""data-options=["']([^"']+)["']""").find(html)?.groupValues?.getOrNull(1)?.replace("&quot;", "\"") ?: return emptyList()
        val root = json.parseToJsonElement(opts) as? kotlinx.serialization.json.JsonObject ?: return emptyList()
        val fv = root["flashvars"] as? kotlinx.serialization.json.JsonObject ?: return emptyList()
        val metaRaw = fv["metadata"] ?: return emptyList()
        val meta = (metaRaw as? kotlinx.serialization.json.JsonObject)
            ?: (metaRaw as? kotlinx.serialization.json.JsonPrimitive)?.content?.let { json.parseToJsonElement(it) as? kotlinx.serialization.json.JsonObject }
            ?: return emptyList()
        val out = ArrayList<Pair<Int, VideoStream>>()
        (meta["videos"] as? kotlinx.serialization.json.JsonArray)?.forEach { item ->
            val o = item as? kotlinx.serialization.json.JsonObject ?: return@forEach
            val nm = (o["name"] as? kotlinx.serialization.json.JsonPrimitive)?.content.orEmpty()
            val u = (o["url"] as? kotlinx.serialization.json.JsonPrimitive)?.content?.trim().orEmpty()
            if (!u.startsWith("http", true)) return@forEach
            val (q, r) = when (nm.lowercase(Locale.ROOT)) {
                "ultra" -> "2160p" to 2160; "quad" -> "1440p" to 1440; "full" -> "1080p" to 1080; "hd" -> "720p" to 720
                "sd" -> "480p" to 480; "low" -> "360p" to 360; "lowest", "mobile" -> "240p" to 240
                else -> nm.ifEmpty { "Otomatis" } to 400
            }
            out += r to VideoStream("Ok.ru", q, u, mapOf("Referer" to "https://ok.ru/", "Origin" to "https://ok.ru"), isEmbed = false)
        }
        out.sortedByDescending { it.first }.map { it.second }
    }.getOrDefault(emptyList())

    private suspend fun extractDailymotion(url: String): List<VideoStream> = runCatching {
        val id = Regex("""(?:video/|[?&]video=)([A-Za-z0-9]+)""").find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        val meta = SourceHttp.get("https://www.dailymotion.com/player/metadata/video/$id", mapOf("Referer" to url))
        val m3u8 = Regex(""""url"\s*:\s*"(https:[^"]+\.m3u8[^"]*)"""").find(meta)?.groupValues?.getOrNull(1)?.replace("\\/", "/") ?: return emptyList()
        listOf(VideoStream("Dailymotion", "Otomatis", m3u8, mapOf("Referer" to "https://www.dailymotion.com/", "Origin" to "https://www.dailymotion.com"), isEmbed = false))
    }.getOrDefault(emptyList())

    private suspend fun extractYourUpload(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "https://www.yourupload.com/"))
        val file = Regex("""(?:file|src)\s*[:=]\s*["'](https?://[^"']+?\.(?:mp4|m3u8)[^"']*)["']""", RegexOption.IGNORE_CASE)
            .find(html)?.groupValues?.getOrNull(1)?.replace("&amp;", "&") ?: return emptyList()
        listOf(VideoStream("YourUpload", "Direct", file, mapOf("Referer" to "https://www.yourupload.com/"), isEmbed = false))
    }.getOrDefault(emptyList())

    /**
     * Halaman `blogger.com/video.g?token=...` tak lagi punya `play_url`; URL video ada di atribut `data-p` pada `<c-wiz>` sebagai
     * `["https://rrN---sn-xxx.googlevideo.com/videoplayback?expire\u003d..\u0026...",[itag]]` (HTML-escaped + `\u0026`/`\u003d`),
     * serta salinan lain di dalam JSON `streamingData`. Kita hapus escape lalu ambil semua `googlevideo.com/videoplayback`, unik per itag.
     * URL terikat IP peminta dan kedaluwarsa (`expire`), jadi diambil segar tiap kali.
     */
    private suspend fun extractBlogger(url: String): List<VideoStream> = runCatching {
        val html = SourceHttp.get(url, mapOf("Referer" to "$baseUrl/"))
        val text = html.replace("&quot;", "\"").replace("&amp;", "&").replace("&#39;", "'")
            .replace("\\u0026", "&").replace("\\u003d", "=").replace("\\u003D", "=").replace("\\/", "/")
        val byItag = LinkedHashMap<Int, String>()
        BLOGGER_URL_RE.findAll(text).forEach { m ->
            val u = m.value.trimEnd('\\', ',', ']')
            val itag = Regex("""[?&]itag=(\d+)""").find(u)?.groupValues?.getOrNull(1)?.toIntOrNull() ?: return@forEach
            byItag.putIfAbsent(itag, u)
        }
        byItag.entries.map { (itag, u) ->
            val q = when (itag) { 37, 137, 299 -> "1080p"; 22, 136, 298 -> "720p"; 59, 135, 44 -> "480p"; 18, 43, 134 -> "360p"; 17 -> "144p"; else -> "Direct" }
            q to VideoStream("Blogger", q, u, mapOf("User-Agent" to SourceHttp.UA), isEmbed = false)
        }.sortedByDescending { qualityRank(it.first) }.map { it.second }
    }.getOrDefault(emptyList())

    private val BLOGGER_URL_RE = Regex("""https://[^"\\\s<>]+?googlevideo\.com/videoplayback[^"\\\s<>]+""")

    /**
     * Filedon: `https://filedon.co/embed/<slug>` hanya mau dibuka dengan `Referer: https://v2.samehadaku.how/` (domain_whitelist).
     * Halaman Inertia: `<div id="app" data-page="{json}">`; `props.url` = link R2 presigned (berlaku 1 jam), `props.files.name` memuat
     * resolusi, `props.media.hls_url` bila ada HLS. Stream Direct tidak boleh membawa Referer (presigned), cukup User-Agent.
     */
    private suspend fun extractFiledon(url: String): List<VideoStream> = runCatching {
        val slug = Regex("""filedon\.co/(?:embed|view)/([A-Za-z0-9_-]+)""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        val doc = SourceHttp.doc("https://filedon.co/embed/$slug", mapOf("Referer" to "$baseUrl/"))
        val raw = doc.selectFirst("#app")?.attr("data-page").orEmpty()
        if (raw.isEmpty()) return emptyList()
        val props = (json.parseToJsonElement(raw) as? kotlinx.serialization.json.JsonObject)?.get("props") as? kotlinx.serialization.json.JsonObject ?: return emptyList()
        fun str(e: kotlinx.serialization.json.JsonElement?): String =
            (e as? kotlinx.serialization.json.JsonPrimitive)?.takeIf { it.isString }?.content?.trim().orEmpty()
        val fileUrl = str(props["url"])
        val name = str((props["files"] as? kotlinx.serialization.json.JsonObject)?.get("name"))
        val hls = str((props["media"] as? kotlinx.serialization.json.JsonObject)?.get("hls_url"))
        val quality = qualityOf(name).ifEmpty { "Direct" }
        val hdr = mapOf("User-Agent" to SourceHttp.UA)
        buildList {
            if (fileUrl.startsWith("http", true)) add(VideoStream("Filedon", quality, fileUrl, hdr, isEmbed = false))
            if (hls.startsWith("http", true)) add(VideoStream("Filedon", "HLS", hls, hdr, isEmbed = false))
        }
    }.getOrDefault(emptyList())

    private fun extractSameTv(url: String, label: String): List<VideoStream> {
        val hash = SameTv.hash(url) ?: return emptyList()
        return listOf(VideoStream(SameTv.name(label), qualityOf(label).ifEmpty { "Original" }, SameTv.mediaUrl(hash), mapOf("Referer" to SameTv.REFERER), isEmbed = false))
    }

    private fun extractPixelDrain(url: String): List<VideoStream> {
        val id = Regex("""pixeldrain\.com/(?:u|api/file)/([A-Za-z0-9_-]+)""").find(url)?.groupValues?.getOrNull(1) ?: return emptyList()
        return listOf(VideoStream("PixelDrain", "Direct", "https://pixeldrain.com/api/file/$id", mapOf("Referer" to "https://pixeldrain.com/", "Origin" to "https://pixeldrain.com"), isEmbed = false))
    }

    private fun mp4Quality(label: String): String? = when (label.trim().uppercase(Locale.ROOT)) {
        "FULLHD", "FULL HD", "1080P" -> "1080p"
        "MP4HD", "HD", "720P" -> "720p"
        "480P" -> "480p"; "360P" -> "360p"
        else -> null
    }

    /**
     * Blok unduhan `div.download-eps` yang judulnya `<p><b>MP4</b></p>` (MKV / x265 diabaikan): `ul > li` = `strong` (resolusi) +
     * `.download-eps-links a`. Link bercoret (`line-through`, `<s>`, `<del>`) dilewati. Per baris diambil Filedon (lewat [extractFiledon],
     * paralel terbatas) dan Pixeldrain (`/api/file/{id}`, tanpa request). Gofile/Krakenfiles/Acefile -> [hostedStreams]; MediaFire -> [mediafireStreams].
     */
    private suspend fun mp4DownloadStreams(doc: Document): List<VideoStream> {
        val block = doc.select("div.download-eps").firstOrNull { it.selectFirst("p b")?.text()?.trim().equals("MP4", true) } ?: return emptyList()
        fun struck(a: Element): Boolean = a.parents().plus(a).any { e ->
            e.tagName() in setOf("s", "del", "strike") || e.attr("style").contains("line-through", true) || e.className().contains("line-through", true)
        }
        val filedon = ArrayList<Pair<String, String>>(); val pixel = ArrayList<Pair<String, String>>()
        for (li in block.select("ul > li")) {
            val q = mp4Quality(li.selectFirst("strong")?.text().orEmpty()) ?: continue
            for (a in li.select(".download-eps-links a[href]")) {
                if (struck(a)) continue
                val href = a.absUrl("href").ifEmpty { a.attr("href") }.trim()
                when {
                    href.contains("filedon.co/", true) -> filedon += q to href
                    href.contains("pixeldrain.com/", true) -> pixel += q to href
                }
            }
        }
        val gate = Semaphore(3)
        val fd = coroutineScope {
            filedon.distinctBy { it.second }.map { (q, u) ->
                async {
                    gate.withPermit {
                        withTimeoutOrNull(8_000) { extractFiledon(u) }.orEmpty().firstOrNull { !it.url.contains(".m3u8", true) && it.quality != "HLS" }
                            ?.copy(quality = q)
                    }
                }
            }.awaitAll().filterNotNull()
        }
        val px = pixel.distinctBy { it.second }.mapNotNull { (q, u) -> extractPixelDrain(u).firstOrNull()?.copy(quality = q) }
        return fd + px
    }

    /**
     * MediaFire sebagai Direct Server. Tautan dibaca dari SEMUA blok `div.download-eps` (MP4, MKV, x265) lewat [MediaFire.parseLinks];
     * tautan shortener / folder / berlabel (RAR|ZIP|7Z) dilewati. Tiap halaman MediaFire diambil paralel dengan batas 5 detik per tautan
     * (maks. 7 tautan: 4 H.264 + 3 x265, urut MP4 -> MKV lalu resolusi tertinggi) sehingga tidak memperlambat daftar server. Hasil hanya bila halaman
     * punya `a#downloadButton` (atau `data-scrambled-url` Base64) ke `download*.mediafire.com` dan nama file .mp4/.mkv; file mati
     * (HTTP 404, tanpa tombol) atau arsip dilewati diam-diam.
     */
    private suspend fun mediafireStreams(doc: Document, emit: (List<VideoStream>) -> Unit) {
        val links = MediaFire.pick(MediaFire.parseLinks(doc))      // H.264 maks. 4 + x265 maks. 3, dicoba bersamaan
        if (links.isEmpty()) return
        val hdr = mapOf("User-Agent" to SourceHttp.UA, "Referer" to "https://www.mediafire.com/")
        coroutineScope {
            links.map { l ->
                async {
                    // [emit] dipanggil begitu SATU tautan selesai, supaya batas waktu total [fallbackStreams] tidak membuang yang sudah jadi
                    withTimeoutOrNull(5_000) {
                        try {
                            val html = if (l.direct) null else SourceHttp.get(l.url, mapOf("Referer" to "https://www.mediafire.com/"))
                            MediaFire.resolve(l, html)
                        } catch (e: kotlinx.coroutines.CancellationException) { throw e }   // batas waktu / pembatalan tidak ditelan
                        catch (e: Exception) { null }                                       // 404 / galat jaringan = tautan dilewati
                    }?.let { emit(listOf(VideoStream("MediaFire", it.quality, it.url, hdr, isEmbed = false))) }
                }
            }.awaitAll()
        }
    }

    /**
     * Klien sesi untuk ekstraktor Gofile/Krakenfiles/Acefile: klien bersama [SourceHttp.client] (DoH, timeout) ditambah penyimpan cookie
     * di memori (Krakenfiles mengikat token form ke cookie sesi). Satu sesi per pemuatan daftar server; tidak ada yang disimpan ke disk.
     */
    private fun sessionNet(): DirectHosts.Net {
        val jar = object : okhttp3.CookieJar {
            private val store = java.util.concurrent.ConcurrentHashMap<String, List<okhttp3.Cookie>>()
            override fun saveFromResponse(url: okhttp3.HttpUrl, cookies: List<okhttp3.Cookie>) {
                val old = store[url.host].orEmpty().filter { o -> cookies.none { it.name == o.name } }
                store[url.host] = old + cookies
            }
            override fun loadForRequest(url: okhttp3.HttpUrl): List<okhttp3.Cookie> = store[url.host].orEmpty()
        }
        val client = SourceHttp.client.newBuilder().cookieJar(jar).build()
        // lewat SourceHttp.await: batas waktu pemanggil (withTimeoutOrNull) benar-benar memutus sambungan yang macet
        suspend fun exec(b: okhttp3.Request.Builder, headers: Map<String, String>): String {
            if (headers.keys.none { it.equals("User-Agent", true) }) b.header("User-Agent", SourceHttp.UA)
            headers.forEach { (k, v) -> b.header(k, v) }
            return SourceHttp.await(client.newCall(b.build())) { r ->
                if (!r.isSuccessful) throw ApiError("Sumber membalas HTTP ${r.code}", r.code)
                with(SourceHttp) { r.textCapped() }
            }
        }
        return object : DirectHosts.Net {
            override suspend fun get(url: String, headers: Map<String, String>) = exec(okhttp3.Request.Builder().url(url), headers)
            override suspend fun postForm(url: String, fields: Map<String, String>, headers: Map<String, String>): String {
                val body = okhttp3.FormBody.Builder().also { f -> fields.forEach { (k, v) -> f.add(k, v) } }.build()
                return exec(okhttp3.Request.Builder().url(url).post(body), headers)
            }
        }
    }

    /**
     * Gofile, Krakenfiles, Acefile sebagai Direct Server dari blok unduhan (semua episode & Movie, semua blok MP4/MKV/x265; lihat
     * [DirectHosts]). Per host maks. 3 tautan H.264 + 1 x265; semua dijalankan paralel (maks. 6 sekaligus) dengan batas waktu 5 detik
     * per tautan (Gofile 6 detik: token tamu + daftar isi). Gagal/mati/butuh login/CAPTCHA = dilewati diam-diam. Acefile yang tak punya
     * URL video tapi halaman pemutarnya valid jadi Embed (`isEmbed = true`); bila Direct berhasil, halaman pemutarnya jadi pasangan WEB.
     */
    private suspend fun hostedStreams(doc: Document, emit: (List<VideoStream>) -> Unit) {
        val items = DirectHosts.pick(DirectHosts.parse(doc))
        if (items.isEmpty()) return
        val net = sessionNet()
        val gofile = DirectHosts.Gofile(net)
        val gate = Semaphore(10)   // Acefile kini dicoba hingga 11 berkas; berkas tanpa mirror selesai dalam 1 permintaan
        coroutineScope {
            items.map { it ->
                async {
                    gate.withPermit {
                        val limit = if (it.host == DirectHosts.Host.GOFILE) 6_000L else 5_000L
                        val res = withTimeoutOrNull(limit) {
                            try { DirectHosts.extract(it, net, gofile) }
                            catch (e: kotlinx.coroutines.CancellationException) { throw e }
                            catch (e: Exception) { emptyList() }
                        }.orEmpty()
                            .map { o -> VideoStream(it.host.label, o.quality, o.url, o.headers, o.isEmbed, o.pairUrl) }
                        if (res.isNotEmpty()) emit(res)
                    }
                }
            }.awaitAll()
        }
    }

    /** Jalankan [block]; galat biasa -> daftar kosong, tetapi pembatalan coroutine (batas waktu / induk dibatalkan) TIDAK ditelan. */
    private suspend inline fun <T> safeList(block: () -> List<T>): List<T> = DirectHosts.guarded(block)

    private const val MEDIAFIRE_CAP_MS = 5_800L

    /** MediaFire selalu dicoba (jalur utama): hasil tiap tautan dikumpulkan begitu selesai, batas total [MEDIAFIRE_CAP_MS]. */
    private suspend fun mediafireAll(doc: Document): List<VideoStream> {
        val sink = java.util.concurrent.CopyOnWriteArrayList<VideoStream>()
        withTimeoutOrNull(MEDIAFIRE_CAP_MS) { safeList { mediafireStreams(doc) { sink.addAll(it) }; emptyList<VideoStream>() } }
        return sink.toList()
    }

    /** Batas total jalur cadangan (Gofile/Krakenfiles/Acefile; MediaFire kini jalur utama). Lewat batas ini yang sudah jadi tetap dipakai, sisanya dibuang. */
    private const val FALLBACK_CAP_MS = 5_800L

    /**
     * Jalur CADANGAN: hanya dipanggil bila jalur utama (embed + blok MP4 Filedon/PixelDrain/...) belum menghasilkan satu pun Direct.
     * Host-host [DirectHosts] jalan paralel di bawah satu batas [FALLBACK_CAP_MS]; hasil tiap tautan dikumpulkan begitu selesai,
     * jadi saat batas waktu tercapai yang sudah selesai tetap dikembalikan.
     */
    private suspend fun fallbackStreams(doc: Document): List<VideoStream> {
        val sink = java.util.concurrent.CopyOnWriteArrayList<VideoStream>()
        withTimeoutOrNull(FALLBACK_CAP_MS) {
            coroutineScope {
                launch { safeList { hostedStreams(doc) { sink.addAll(it) }; emptyList<VideoStream>() } }
            }
        }
        return sink.toList()
    }

    /** Embed Krakenfiles (`/embed-video/{hash}`) -> Direct lewat ekstraktor blok unduhan; kosong bila bukan id valid / file sudah dihapus. */
    private suspend fun extractKraken(url: String, label: String): List<VideoStream> {
        val item = DirectHosts.classify(url)?.takeIf { it.first == DirectHosts.Host.KRAKEN }
            ?.let { DirectHosts.Item(it.first, it.second, qualityOf(label), false, false) } ?: return emptyList()
        val net = sessionNet()
        return DirectHosts.extract(item, net, DirectHosts.Gofile(net))
            .map { o -> VideoStream(item.host.label, o.quality, o.url, o.headers, o.isEmbed, o.pairUrl) }
    }

    private suspend fun extractOrEmbed(url: String, label: String): List<VideoStream> {
        val host = runCatching { java.net.URI(url).host.orEmpty() }.getOrDefault("")
        val direct = kotlinx.coroutines.withTimeoutOrNull(6_000) {
            // satu embed yang gagal (mis. Krakenfiles 404 = file dihapus) tidak boleh membatalkan server lain: galat -> kosong -> tetap tampil sebagai WEB
            DirectHosts.guarded {
                when {
                    host.endsWith("krakenfiles.com", true) -> extractKraken(url, label)
                    host.contains("ok.ru", true) -> extractOkru(url)
                    host.contains("dailymotion", true) -> extractDailymotion(url)
                    host.contains("yourupload", true) -> extractYourUpload(url)
                    host.contains("blogger", true) -> extractBlogger(url)
                    host.contains("pixeldrain", true) -> extractPixelDrain(url)
                    host.contains("filedon", true) -> extractFiledon(url)
                    SameTv.hash(url) != null -> extractSameTv(url, label)
                    else -> emptyList()
                }
            }
        }.orEmpty()
        val web = VideoStream(serverLabelFor(url), qualityOf(label).ifEmpty { "Web" }, url, mapOf("Referer" to "$baseUrl/"), isEmbed = true)
        return if (direct.isNotEmpty()) direct.map { it.copy(pairUrl = url) } + web else listOf(web)
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val pageUrl = resolveEpisodeUrl(episodeKey)
        val hdr = mapOf("Referer" to "$baseUrl/")
        val doc = SourceHttp.doc(pageUrl, hdr)

        val embeds = LinkedHashMap<String, String>() // URL -> label
        // 1) iframe langsung di halaman (pemutar bawaan)
        doc.select("#embed_holder iframe, #pembed iframe, #player-frame-wrapper iframe").forEach { f ->
            val src = f.attr("src").trim().ifEmpty { f.attr("data-src").trim() }
            if (src.isNotEmpty() && !src.startsWith("about:", true) && !src.contains("disqus", true) && !src.contains("facebook", true)) {
                embeds.putIfAbsent(fullEmbedUrl(src), "player")
            }
        }
        // 2) pilihan server: atribut data-em (base64/iframe) atau ajax player_ajax
        val opts = doc.select("div#server .east_player_option, .east_player_option[data-post], [data-post][data-nume]")
        val endpoint = "$baseUrl/wp-admin/admin-ajax.php"
        val fromAjax = coroutineScope {
            opts.map { o ->
                async {
                    val label = o.text().trim().ifEmpty { "Mirror" }
                    // Halaman asli: `data-embed` berisi `<iframe src=...>` langsung (tanpa ajax); `data-url` / `data-em` cadangan
                    val em = o.attr("data-embed").trim().ifEmpty { o.attr("data-url").trim() }.ifEmpty { o.attr("data-em").trim() }
                    val url = if (em.isNotEmpty()) embedFrom(em) else runCatching {
                        val body = SourceHttp.postForm(endpoint, mapOf(
                            "action" to "player_ajax", "post" to o.attr("data-post"),
                            "nume" to o.attr("data-nume"), "type" to o.attr("data-type").ifEmpty { "schtml" },
                        ), mapOf("Referer" to pageUrl, "Origin" to baseUrl))
                        embedFrom(body)
                    }.getOrNull()
                    url?.let { it to label }
                }
            }.awaitAll().filterNotNull()
        }
        fromAjax.forEach { (u, l) ->
            val ex = embeds[u]
            if (ex == null || (ex == "player" && l.isNotEmpty())) embeds[u] = l
        }

        if (embeds.isEmpty()) {
            // Movie / episode yang server embed-nya tidak terdeteksi: pakai tautan blok unduhan (Filedon, PixelDrain, MediaFire, Gofile, Krakenfiles, Acefile) bila ada;
            // halaman Samehadaku (Web) tetap jadi cadangan terakhir.
            val web = VideoStream("Samehadaku Web", "Web", pageUrl, hdr, isEmbed = true)
            // Fast Path: blok MP4 (Filedon/PixelDrain) sudah memberi Direct -> selesai; kalau tidak, jalur cadangan (MediaFire + host lain) dengan batas waktu total
            val (main, mf) = coroutineScope {
                val m = async { safeList { mp4DownloadStreams(doc) } }
                val f = async { mediafireAll(doc) }
                m.await() to f.await()
            }
            val dl = (if (main.any { !it.isEmbed }) main else main + fallbackStreams(doc)) + mf
            return if (dl.isEmpty()) listOf(web) else orderStreams(dl) + web
        }
        // Fast Path: jalur utama = embed + blok MP4. Bila sudah ada >= 1 Direct (isEmbed == false) dari keduanya, MediaFire / Gofile / Krakenfiles /
        // Acefile TIDAK dijalankan sama sekali (waktu muat episode biasa kembali ke detik, bukan puluhan detik).
        val (results, main, mf) = coroutineScope {
            val dl = async { safeList { mp4DownloadStreams(doc) } }
            val mfd = async { mediafireAll(doc) }   // murah: tautan arsip (.rar/.zip/.7z) disaring tanpa jaringan; hanya MP4/MKV sungguhan yang diambil
            val em = SameTv.collapse(embeds).entries.map { (u, l) -> async { extractOrEmbed(u, l) } }.awaitAll().flatten()
            Triple(em, dl.await(), mfd.await())
        }
        // alamat SameTV disusun tanpa permintaan jaringan (belum tentu hidup): tidak dihitung, supaya jalur cadangan tetap jalan bila hanya itu Direct-nya
        val mp4 = (if (main.any { !it.isEmbed } || results.any { !it.isEmbed && SameTv.rank(it.serverName) == null }) main else main + fallbackStreams(doc)) + mf
        // Direct dari blok unduhan didahulukan; Direct turunan embed dengan server+resolusi sama dibuang (URL presigned selalu beda)
        val dlKeys = mp4.map { "${it.serverName.lowercase(Locale.ROOT)}|${it.quality}" }.toHashSet()
        val merged = mp4 + results.filterNot { !it.isEmbed && "${it.serverName.lowercase(Locale.ROOT)}|${it.quality}" in dlKeys }
        return orderStreams(merged)
    }

    /** Hapus URL kembar, urutkan (server -> H.264 sebelum x265 -> resolusi tinggi dulu), beri nomor "#2" pada server+resolusi kembar. */
    private fun orderStreams(all: List<VideoStream>): List<VideoStream> {
        val seen = HashMap<String, Int>()
        return all.distinctBy { it.url }
            .sortedWith(compareBy({ streamRank(it) }, { if (it.quality.contains("x265", true)) 1 else 0 }, { -qualityRank(it.quality) }))
            .map { s ->
                val k = "${s.serverName}|${s.quality}"
                val c = (seen[k] ?: 0) + 1
                seen[k] = c
                if (c == 1) s else s.copy(serverName = "${s.serverName} #$c")
            }
    }
}

/**
 * Cadangan daftar episode untuk Movie/OVA/BD yang slug halaman tontonnya tanpa "-episode-" (mis. `/tenki-no-ko-movie/`).
 * Hanya bergantung pada Jsoup agar bisa diuji di JVM.
 */
internal object EpisodeFallback {
    class Link(val href: String, val text: String, val date: String)

    /** Tema lama: satu `li` per episode. */
    private val BLOCKS = ".lstepsiode li, .listeps li, #episodelist li"
    /** Wadah daftar episode di tema lain: semua tautan di dalamnya dipakai. */
    private val CONTAINERS = ".lstepsiode, .listeps, #episodelist, .epsright, .lchx, .epsleft"
    /** Awalan path yang jelas bukan halaman tonton. */
    private val SKIP = listOf("/anime/", "/genre/", "/category/", "/tag/", "/page/", "/wp-", "/daftar-anime", "/jadwal", "/feed", "/author/", "/season/", "/studio/", "/producer/")
    private val HEADING = Regex("""^\s*(list|daftar)\s+episode""", RegexOption.IGNORE_CASE)

    /**
     * Tautan halaman tonton dari daftar episode, urutan DOM, satu per path. Sumber (berurutan, hasil digabung tanpa duplikat):
     * `li` tema lama, wadah [CONTAINERS], dan kartu bertajuk "List Episode …" / "Daftar Episode …" (tema Tailwind baru: `h4 a`).
     * Host Samehadaku lain (mis. samehadaku.how vs v2.samehadaku.how) TIDAK dibuang: path-nya dipindah ke [baseUrl].
     */
    fun links(doc: org.jsoup.nodes.Document, baseUrl: String): List<Link> {
        val host = hostOf(baseUrl)
        val out = LinkedHashMap<String, Link>()
        fun add(a: org.jsoup.nodes.Element, scope: org.jsoup.nodes.Element, text: String, date: String) {
            val href = rewrite(fixUrl(baseUrl, a.attr("href")), baseUrl, host) ?: return
            val key = canonicalPath(href)
            val old = out[key]
            if (old == null) out[key] = Link(href, text, date)
            else if (text.length > old.text.length || (old.date.isEmpty() && date.isNotEmpty()))
                out[key] = Link(old.href, if (text.length > old.text.length) text else old.text, old.date.ifEmpty { date })
        }
        // 1) tema lama: satu li = satu episode
        for (li in doc.select(BLOCKS)) {
            val a = li.select("a[href]").firstOrNull { rewrite(fixUrl(baseUrl, it.attr("href")), baseUrl, host) != null } ?: continue
            val text = li.select("a[href]").map { it.text().trim() }.maxByOrNull { it.length } ?: a.text().trim()
            add(a, li, text, li.selectFirst(".date, span.date")?.text()?.trim().orEmpty())
        }
        // 2) wadah daftar episode + 3) kartu "List Episode ..." (heading h2-h4 lalu elemen induknya)
        val scopes = doc.select(CONTAINERS).toList() + doc.select("h2, h3, h4").filter { HEADING.containsMatchIn(it.text()) }.mapNotNull { it.parent() }
        for (sc in scopes) for (a in sc.select("a[href]")) {
            val text = a.text().trim()
            if (text.isEmpty()) continue
            // tanggal: span terdekat di baris/kartu episode ini (naik maks. 3 tingkat)
            var date = ""
            var n: org.jsoup.nodes.Element? = a.parent()
            var up = 0
            while (n != null && n !== sc && up < 3 && date.isEmpty()) { date = n.selectFirst("span.date, .date, span")?.text()?.trim().orEmpty(); n = n.parent(); up++ }
            add(a, sc, text, date)
        }
        return out.values.toList()
    }

    private fun hostOf(url: String) = url.substringAfter("://", "").substringBefore('/').removePrefix("www.").lowercase()

    /** URL halaman tonton di [baseUrl]; null bila bukan tautan episode (kosong, javascript, host asing, arsip/genre, beranda). */
    private fun rewrite(url: String, baseUrl: String, host: String): String? {
        if (url.isEmpty() || url.startsWith("javascript", true)) return null
        val h = hostOf(url)
        val path = canonicalPath(url)
        if (path == "/" || SKIP.any { path.startsWith(it) }) return null
        if (h == host) return url
        // domain/subdomain Samehadaku lain: tulis ulang host ke baseUrl
        if (h.contains("samehadaku")) return baseUrl.trimEnd('/') + path
        return null
    }

    /** Halaman ini sendiri sudah memuat blok unduhan atau pemutar (Movie yang detail dan tontonnya satu halaman). */
    fun hasWatchable(doc: org.jsoup.nodes.Document): Boolean =
        doc.selectFirst("div.download-eps, div.player-embed, .east_player_option, #embed_holder iframe, #pembed iframe, #player-frame-wrapper iframe") != null
}
