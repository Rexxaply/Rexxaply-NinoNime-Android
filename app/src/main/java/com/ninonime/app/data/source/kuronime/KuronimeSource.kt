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
import com.ninonime.app.data.source.TitleNorm
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.parseLooseDateIso
import com.ninonime.app.data.source.stableId
import com.ninonime.app.data.source.wibMapToDayOfWeek
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.OffsetDateTime
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Kuronime (situs baru, Inertia/Svelte): daftar/detail dibaca dari JSON `data-page` ([KuronimeJson]), stream dari
 * `POST /api/v1/episodes/<slug>/stream` yang balasannya terenkripsi ECDH+HKDF+AES-GCM ([KuronimeCrypto]).
 * Dipakai sebagai sumber PELENGKAP Anime (lihat SourceRegistry); kunci item tetap `/anime/<slug>/` agar Favorit/Riwayat lama terbuka.
 */
object KuronimeSource : VideoSource {
    override val sourceId = "kuronime"
    override val name = "Kuronime"
    override val category = ContentCategory.ANIME
    override val aliases = setOf("jikan", "demo")

    private const val ID_OFFSET = com.ninonime.app.data.source.SourceRanges.KURONIME
    private const val DEFAULT_MAIN_URL = "https://kuronime.sbs"
    private const val DETAIL_CACHE_MS = 5 * 60 * 1000L
    private const val HOME_CACHE_MS = 2 * 60 * 1000L
    private const val SCHEDULE_CACHE_MS = 5 * 60 * 1000L
    private val WIB = ZoneId.of("Asia/Jakarta")

    @Volatile private var mainUrl = DEFAULT_MAIN_URL

    /** Remote Config (data/config): domain dari server; kosong = kembali ke bawaan. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) mainUrl = clean
        else if (clean.isEmpty()) mainUrl = DEFAULT_MAIN_URL
    }

    private class CachedDetail(val at: Long, val detail: ContentDetail, val related: List<Anime>)
    private val detailCache = ConcurrentHashMap<String, CachedDetail>()

    private class CachedHome(val at: Long, val props: JsonObject)
    @Volatile private var home: CachedHome? = null
    private val homeLock = Mutex()

    private val scheduleLock = Mutex()
    @Volatile private var scheduleCachedAt = 0L
    @Volatile private var scheduleCached: Map<Int, List<ScheduleItem>>? = null

    private val EP_SLUG_TAIL_RE = Regex("""-episode-\d+.*$""", RegexOption.IGNORE_CASE)
    private val SUB_INDO_TAIL_RE = Regex("""-(?:subtitle-indonesia|sub-indo).*$""", RegexOption.IGNORE_CASE)
    private val EP_NO_RE = Regex("""-episode-(\d+)""", RegexOption.IGNORE_CASE)

    // ---------------------------------------------------------------- Pemetaan

    /** Normalisasi URL/slug seri atau episode (format lama maupun baru) ke `/anime/<slug>/`. */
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
        if (hadNonton || slug != withoutPrefix) slug = SUB_INDO_TAIL_RE.replace(slug, "")
        slug = slug.trim('-', '/').lowercase(Locale.ROOT)
        return if (slug.isEmpty()) "/anime/" else "/anime/$slug/"
    }

    private fun status(c: KuronimeJson.Card): Pair<String, Boolean> =
        if (c.ongoing) "Currently Airing" to true else "Finished Airing" to false

    private fun toAnime(c: KuronimeJson.Card, popRank: Int = -1, cover: String = c.poster): Anime {
        val path = c.seriesPath
        val (st, airing) = status(c)
        return Anime(
            id = stableId(ID_OFFSET, path), title = c.title, cover = cover, eps = c.total ?: c.released,
            status = st, airing = airing, type = normalizeType(c.type), year = c.year,
            members = if (popRank >= 0) (100_000L - popRank * 500L).coerceAtLeast(1L) else c.views,
            category = ContentCategory.ANIME, sourceId = sourceId, sourceKey = path,
        )
    }

    private fun normalizeType(raw: String): String {
        val t = raw.trim()
        return when {
            t.equals("Movie", true) -> "Movie"
            t.equals("OVA", true) -> "OVA"
            t.equals("ONA", true) -> "ONA"
            t.equals("Special", true) -> "Special"
            t.equals("BD", true) || t.contains("Blu-ray", true) || t.contains("Bluray", true) || t.contains("Blu ray", true) -> "BD"
            t.equals("TV", true) -> "TV"
            else -> t
        }
    }

    // ---------------------------------------------------------------- Pengambilan halaman

    private suspend fun fetchProps(pathAndQuery: String): JsonObject {
        val html = SourceHttp.get(mainUrl + pathAndQuery, mapOf("Referer" to "$mainUrl/", "Accept" to "text/html,application/xhtml+xml"))
        return KuronimeJson.props(html) ?: throw ApiError("Format halaman Kuronime berubah.")
    }

    private suspend fun homeProps(): JsonObject {
        home?.takeIf { System.currentTimeMillis() - it.at < HOME_CACHE_MS }?.let { return it.props }
        return homeLock.withLock {
            home?.takeIf { System.currentTimeMillis() - it.at < HOME_CACHE_MS }?.let { return@withLock it.props }
            val p = fetchProps("/")
            home = CachedHome(System.currentTimeMillis(), p)
            p
        }
    }

    /** Halaman lanjutan ada di jalurnya (`/anime/page/2?type=ova`); `?page=2` diabaikan server. */
    private fun paged(path: String, page: Int) = if (page <= 1) path else "${path.trimEnd('/')}/page/$page"

    /** Daftar berhalaman (`/anime`, `/genres/x`, `/movies`, …). Server yang mengembalikan halaman lain dari yang diminta dianggap habis. */
    private suspend fun listing(path: String, query: List<Pair<String, String>> = emptyList(), page: Int): Pair<List<KuronimeJson.Card>, Boolean> {
        val p = page.coerceAtLeast(1)
        val q = query
            .joinToString("&") { URLEncoder.encode(it.first, "UTF-8").replace("%5B", "[").replace("%5D", "]") + "=" + URLEncoder.encode(it.second, "UTF-8") }
        val props = try { fetchProps(paged(path, p) + if (q.isEmpty()) "" else "?$q") } catch (e: ApiError) {
            if (e.status == 404) return emptyList<KuronimeJson.Card>() to false else throw e
        }
        val pager = KuronimeJson.pager(props)
        if (p > 1 && pager != null && pager.page != p) return emptyList<KuronimeJson.Card>() to false
        val cards = KuronimeJson.cardsOf(props)
        val next = pager?.hasNext ?: (cards.size >= 24)
        return cards to (next && cards.isNotEmpty())
    }

    /** Daftar `/anime` dengan satu saringan; bentuk `key=v` dicoba dulu, lalu `key[]=v`, dipastikan lewat saringan yang dipantulkan server. */
    private suspend fun filtered(key: String, value: String, extra: List<Pair<String, String>>, page: Int): Pair<List<KuronimeJson.Card>, Boolean>? {
        var err: Exception? = null; var answered = false
        for (k in listOf(key, "$key[]")) {
            val q = extra + (k to value)
            val props = try {
                fetchProps(paged("/anime", page) + "?" + q.joinToString("&") { "${it.first}=${URLEncoder.encode(it.second, "UTF-8")}" })
            } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { err = e; continue }
            answered = true
            if (value !in KuronimeJson.filterEcho(props, key)) continue
            val pager = KuronimeJson.pager(props)
            if (page > 1 && pager != null && pager.page != page) return emptyList<KuronimeJson.Card>() to false
            val cards = KuronimeJson.cardsOf(props)
            return cards to (pager?.hasNext == true && cards.isNotEmpty())
        }
        // situsnya tidak menjawab sama sekali: galat, bukan "tidak ada", supaya sumber lain mengambil alih
        err?.let { if (!answered && (it as? ApiError)?.status != 404) throw it }
        return null
    }

    private fun toPage(cards: List<KuronimeJson.Card>, next: Boolean, ranked: Boolean = false) =
        AnimePage(cards.distinctBy { it.seriesPath }.mapIndexed { i, c -> toAnime(c, if (ranked) i else -1) }, next)

    // ---------------------------------------------------------------- Katalog

    override suspend fun getHot(): List<Anime> {
        val r = homeProps()["rankings"] as? JsonObject
        val arr = (r?.get("week") as? JsonArray) ?: (r?.get("day") as? JsonArray) ?: (r?.get("month") as? JsonArray)
        val cards = arr?.let { KuronimeJson.cards(it) }.orEmpty()
        return cards.distinctBy { it.seriesPath }.take(10).mapIndexed { i, c -> toAnime(c, i) }
    }

    /**
     * Halaman 1 = "Episode terbaru" Beranda (kartu episode → seri, thumbnail diabaikan, poster dipakai);
     * halaman berikutnya = katalog `/anime` (urutan bawaan server).
     */
    override suspend fun latestPage(page: Int): AnimePage {
        if (page <= 1) {
            val h = homeProps()
            val all = ((h["latest"] as? JsonObject)?.get("all") as? JsonArray)?.let { KuronimeJson.cards(it) }.orEmpty()
            val cards = all.ifEmpty { (h["newRelease"] as? JsonArray)?.let { KuronimeJson.cards(it) }.orEmpty() }
            return toPage(cards, next = true)
        }
        val (c, next) = listing("/anime", page = page)
        return toPage(c, next)
    }

    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items

    override suspend fun getCompleted(page: Int): List<Anime> = completedPage(page).items

    private suspend fun completedPage(page: Int): AnimePage {
        filtered("status", "completed", emptyList(), page)?.let { return toPage(it.first, it.second) }
        // saringan tak dikenal server: ambil katalog dan saring tamat di aplikasi
        val (c, next) = listing("/anime", page = page)
        return toPage(c.filter { !it.ongoing }, next)
    }

    override suspend fun getMovies(page: Int): List<Anime> = listing("/movies", page = page).let { toPage(it.first, it.second).items }

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    private suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isEmpty()) return AnimePage(emptyList(), false)
        val (c, next) = listing("/genres/$slug", page = page)
        return toPage(c, next)
    }

    override suspend fun browse(b: Browse, page: Int): AnimePage {
        val res = when {
            b.kind == "season" && b.sort == "new" && b.status.isEmpty() -> latestPage(page)
            b.kind == "genre" -> genrePage(GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty(), page)
            b.kind == "movie" -> listing("/movies", page = page).let { toPage(it.first, it.second) }
            b.kind == "end" || b.status == "done" -> completedPage(page)
            b.sort == "pop" || b.sort == "score" -> listing("/popular-anime", page = page).let { toPage(it.first, it.second, ranked = true) }
            b.kind == "season" || b.status == "on" -> listing("/ongoing-anime", page = page).let { toPage(it.first, it.second) }
            else -> listing("/anime", page = page).let { toPage(it.first, it.second) }
        }
        val items = res.items.filter { a ->
            (b.status != "on" || a.airing) && (b.minScore == 0 || (a.score ?: 0.0) >= b.minScore) && (b.year == 0 || a.year == null || a.year == b.year)
        }.let { if (b.sort == "az") it.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { a -> a.title }) else it }
        return AnimePage(items, res.next)
    }

    /** Katalog satu jenis (`/anime?type=ova`, nilainya huruf kecil), atau semua jenis bila [type] kosong; kosong bila server tidak mengenali saringannya. */
    suspend fun typePage(type: String, status: String, sort: String, page: Int): AnimePage {
        val extra = buildList {
            when (status) { "on" -> add("status" to "ongoing"); "done" -> add("status" to "completed") }
            if (sort == "popular") add("sort" to "most-viewed")
        }
        if (type.isEmpty()) return listing("/anime", extra, page).let { (c, next) ->
            toPage(c.filter { status.isEmpty() || it.ongoing == (status == "on") }, next)
        }
        val (cards, next) = filtered("type", type.lowercase(), extra, page) ?: return AnimePage(emptyList(), false)
        return toPage(cards, next)
    }

    // ---------------------------------------------------------------- Pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        val (cards, next) = listing("/anime", if (q.isEmpty()) emptyList() else listOf("q" to q), page)
        val items = toPage(cards, next).items.filter {
            TitleNorm.matchesType(type, it.type, it.title) || (type.isNotEmpty() && !type.equals("BD", true) && it.type.isEmpty())
        }
        return AnimePage(items, next)
    }

    // ---------------------------------------------------------------- Jadwal

    private suspend fun fetchFullSchedule(force: Boolean): Map<Int, List<ScheduleItem>> {
        if (!force) scheduleCached?.takeIf { System.currentTimeMillis() - scheduleCachedAt < SCHEDULE_CACHE_MS }?.let { return it }
        return scheduleLock.withLock {
            if (!force) scheduleCached?.takeIf { System.currentTimeMillis() - scheduleCachedAt < SCHEDULE_CACHE_MS }?.let { return@withLock it }
            if (force) home = null
            val h = homeProps()
            // jadwal tak membawa sampul: pinjam dari kartu lain di Beranda
            val covers = HashMap<String, String>()
            fun collect(e: Any?) {
                when (e) {
                    is JsonArray -> e.forEach { collect(it) }
                    is JsonObject -> { KuronimeJson.card(e)?.let { c -> if (c.poster.isNotEmpty()) covers.putIfAbsent(c.seriesPath, c.poster) }; e.values.forEach { collect(it) } }
                }
            }
            listOf("heroSlides", "latest", "newRelease", "newAdded", "justCompleted", "rankings").forEach { collect(h[it]) }

            val grouped = HashMap<Int, MutableList<ScheduleItem>>()
            for (d in 0..DITUNDA) grouped[d] = ArrayList()
            for (s in KuronimeJson.schedule(h)) {
                val at = runCatching { OffsetDateTime.parse(s.airsAt).atZoneSameInstant(WIB) }.getOrNull() ?: continue
                val day = at.dayOfWeek.value % 7
                val path = KuronimeJson.seriesPathOf(s.href)
                val anime = Anime(
                    id = stableId(ID_OFFSET, path), title = s.title, cover = covers[path].orEmpty(), status = "Currently Airing", airing = true,
                    category = ContentCategory.ANIME, sourceId = sourceId, sourceKey = path, bc = Broadcast(JP_DAYS[day], ""),
                )
                grouped.getValue(day).add(ScheduleItem(anime, "%02d:%02d".format(at.hour, at.minute), at.toInstant().toEpochMilli(), s.episode))
            }
            val result = LinkedHashMap<Int, List<ScheduleItem>>()
            for (d in 0..DITUNDA) result[d] = sortSchedule(grouped[d].orEmpty().distinctBy { it.anime.id })
            scheduleCached = result
            scheduleCachedAt = System.currentTimeMillis()
            result
        }
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = wibMapToDayOfWeek(fetchFullSchedule(force = false))

    override suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>> {
        val all = fetchFullSchedule(force)
        val out = LinkedHashMap<Int, List<ScheduleItem>>()
        for (d in order) { val l = all[d].orEmpty(); out[d] = l; onDay(d, l) }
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

    private suspend fun loadParsedDetail(sourceKey: String): CachedDetail {
        val key = if (sourceKey.isNotBlank() && sourceKey.trim().all { it.isDigit() }) resolveLegacyNumericKey(sourceKey) else sourceKey
        val seriesPath = episodeToAnimePath(key)
        if (seriesPath == "/anime/") throw ApiError("Anime tidak ditemukan di Kuronime.")
        detailCache[seriesPath]?.takeIf { System.currentTimeMillis() - it.at < DETAIL_CACHE_MS }?.let { return it }

        val props = try { fetchProps(seriesPath.trimEnd('/')) } catch (e: ApiError) {
            if (e.status == 404) throw ApiError("Anime tidak ditemukan di Kuronime.", 404) else throw e
        }
        val d = KuronimeJson.detail(props) ?: throw ApiError("Anime tidak ditemukan di Kuronime.")
        val eps = KuronimeJson.episodes(props).distinctBy { it.number }.sortedBy { it.number }

        val st = d.status.lowercase(Locale.ROOT)
        val airing = st.contains("ongoing") || st.contains("airing")
        val status = when { airing -> "Currently Airing"; st.contains("upcoming") -> "Not yet aired"; d.status.isNotEmpty() -> "Finished Airing"; else -> "" }
        val alt = listOf(d.english, d.japanese).plus(d.synonyms).filter { it.isNotBlank() && !it.equals(d.title, true) }.distinct().joinToString(", ")
        val anime = Anime(
            id = stableId(ID_OFFSET, seriesPath), title = d.title, alt = alt, cover = d.poster.ifEmpty { d.banner },
            score = d.score?.takeIf { it in 0.1..10.0 }, eps = eps.size.takeIf { it > 0 } ?: d.total ?: d.released,
            status = status, airing = airing, type = normalizeType(d.type).ifEmpty { "TV" }, year = d.year, season = d.premiered,
            duration = d.duration, studios = d.studios, genres = d.genres, synopsis = d.description,
            from = parseLooseDateIso(d.aired), backdrop = d.banner.takeIf { it.isNotEmpty() && it != d.poster }.orEmpty(),
            category = ContentCategory.ANIME, sourceId = sourceId, sourceKey = seriesPath,
        )
        val episodes = eps.map { e ->
            EpInfo(n = e.number, title = e.title.ifEmpty { "Episode ${e.number}" }, aired = "", filler = e.filler, key = e.href)
        }
        val related = ((props["recommended"] as? JsonArray)?.let { KuronimeJson.cards(it) }.orEmpty())
            .distinctBy { it.seriesPath }.filter { it.seriesPath != seriesPath }.take(12).map { toAnime(it) }
        val cached = CachedDetail(System.currentTimeMillis(), ContentDetail(anime, episodes), related)
        detailCache[seriesPath] = cached
        return cached
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail = loadParsedDetail(sourceKey).detail
    override suspend fun getInfo(sourceKey: String): Anime = loadParsedDetail(sourceKey).detail.anime
    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = loadParsedDetail(sourceKey).detail.episodes
    override suspend fun related(sourceKey: String): List<Anime> = loadParsedDetail(sourceKey).related

    // ---------------------------------------------------------------- Stream

    /** Jalur halaman episode `/<slug>-episode-N-subtitle-indonesia` dari kunci episode (baru, format lama `/nonton-…`, atau `demo|seri|n`). */
    private suspend fun resolveEpisodePath(episodeKey: String): String {
        if (episodeKey.contains('|')) {
            val parts = episodeKey.split('|')
            val seriesKey = parts.getOrNull(1).orEmpty()
            val epNum = parts.getOrNull(2)?.toIntOrNull() ?: 1
            val eps = getEpisodes(seriesKey)
            val m = eps.firstOrNull { it.n == epNum } ?: eps.getOrNull(epNum - 1) ?: throw ApiError("Episode $epNum belum tersedia di Kuronime.")
            return legacyToNew(m.key)
        }
        return legacyToNew(episodeKey)
    }

    private fun legacyToNew(key: String): String {
        val path = "/" + key.trim().substringBefore('#').substringBefore('?').replace(Regex("""^https?://[^/]+"""), "").trim('/')
        val last = path.substringAfterLast('/')
        if (!last.startsWith("nonton-", true)) return path
        val slug = last.substring(7)
        val n = EP_NO_RE.find(slug)?.groupValues?.get(1) ?: return path
        return "/" + EP_SLUG_TAIL_RE.replace(slug, "") + "-episode-$n-subtitle-indonesia"
    }

    /** Nama server di daftar "Pilih Server". */
    const val NAME_VIP = "NinoNime VIP"
    const val NAME_LOKAL = "NinoNime Lokalan"
    private const val TAG = "KuronimeSrc"
    private const val MAX_HOPS = 4
    private const val WAIT_TRIES = 5
    private const val WAIT_MS = 2000L
    /** Batas satu permintaan /mirror: di episode Samehadaku seluruh hasil Kuronime hanya ditunggu beberapa detik. */
    private const val MIRROR_MS = 2500L

    private class EpisodePage(val html: String, val cookies: Map<String, String>, val finalUrl: String)

    private fun logW(msg: String, e: Throwable? = null) {
        if (e == null) android.util.Log.w(TAG, msg) else android.util.Log.w(TAG, msg + " :: " + e.javaClass.simpleName + ": " + (e.message ?: ""))
    }

    private fun readCookies(r: okhttp3.Response, into: MutableMap<String, String>) {
        r.headers("Set-Cookie").forEach { sc ->
            val nv = sc.substringBefore(';')
            val i = nv.indexOf('=')
            if (i > 0) into[nv.substring(0, i).trim()] = nv.substring(i + 1).trim()
        }
    }

    /**
     * GET halaman episode lewat OkHttp langsung (SourceHttp.get hanya mengembalikan teks) untuk membaca cookie sesi & XSRF.
     * Alihan diikuti MANUAL supaya Set-Cookie dari tiap lompatan tidak hilang; cookie yang sudah ada ikut dikirim ke lompatan berikutnya.
     */
    private suspend fun fetchEpisodePage(url: String, seed: Map<String, String> = emptyMap(), noCache: Boolean = false): EpisodePage {
        val client = SourceHttp.client.newBuilder().followRedirects(false).followSslRedirects(false).build()
        val cookies = LinkedHashMap<String, String>(seed)
        var cur = url
        repeat(MAX_HOPS) {
            val b = Request.Builder().url(cur).header("User-Agent", SourceHttp.UA)
                .header("Accept", "text/html,application/xhtml+xml").header("Referer", "$mainUrl/")
            if (noCache) b.header("Cache-Control", "no-cache").header("Pragma", "no-cache")   // lewati salinan HTML di cache CDN (tanpa Set-Cookie)
            if (cookies.isNotEmpty() && cur.startsWith(mainUrl)) b.header("Cookie", cookies.entries.joinToString("; ") { "${it.key}=${it.value}" })
            val step = SourceHttp.await<Pair<String?, String?>>(client.newCall(b.build())) { r ->
                readCookies(r, cookies)
                val loc = r.header("Location")
                when {
                    r.isRedirect && loc != null -> r.request.url.resolve(loc)?.toString() to null
                    !r.isSuccessful -> throw ApiError("Halaman episode HTTP ${r.code}", r.code)
                    else -> null to with(SourceHttp) { r.textCapped() }
                }
            }
            if (step.second != null) {
                logW("episode GET ok url=$cur cookies=${cookies.keys}")
                return EpisodePage(step.second!!, cookies, cur)
            }
            cur = step.first ?: throw ApiError("Alihan halaman episode tidak valid.")
        }
        throw ApiError("Terlalu banyak alihan halaman episode.")
    }

    /** Cookie menurut nama berawalan situs; kalau tak ada, nama lain yang memuat [hint] (mis. XSRF-TOKEN bawaan Laravel). */
    private fun cookieNamed(cookies: Map<String, String>, exact: String, hint: String): Pair<String, String>? =
        cookies[exact]?.let { exact to it }
            ?: cookies.entries.firstOrNull { it.key.contains(hint, ignoreCase = true) }?.let { it.key to it.value }

    private fun originOf(url: String): String = Regex("""^(https?://[^/]+)""", RegexOption.IGNORE_CASE).find(url)?.groupValues?.get(1) ?: mainUrl

    /** Satu percobaan /stream. */
    private suspend fun requestOnce(
        origin: String, pageUrl: String, slug: String, ns: String, xsrf: String, cookie: String, jar: MutableMap<String, String>,
    ): KuronimeJson.StreamInfo {
        val plain = postSealed(origin, pageUrl, "$slug/stream", KuronimeCrypto.LABEL_STREAM, "", ns, xsrf, cookie, jar)
        return KuronimeJson.streamInfo(plain) ?: throw ApiError("isi stream tidak dikenali: ${plain.take(120)}")
    }

    /**
     * Kunci baru, POST ke `/api/v1/episodes/[path]` (body = [fields] + `k`), dekripsi dengan [label]; mengembalikan JSON polos.
     * Set-Cookie dari balasan APA PUN (termasuk 419) dimasukkan ke [jar].
     */
    private suspend fun postSealed(
        origin: String, pageUrl: String, path: String, label: String, fields: String, ns: String, xsrf: String, cookie: String,
        jar: MutableMap<String, String>,
    ): String {
        val key = KuronimeCrypto.newClientKey()
        val body = """{$fields"k":"${key.k}"}""".toRequestBody("application/json".toMediaType())
        val b = Request.Builder().url("$origin/api/v1/episodes/$path")
            .header("User-Agent", SourceHttp.UA).header("Accept", "application/json")
            .header("X-Requested-With", "XMLHttpRequest").header("Origin", origin).header("Referer", pageUrl)
        if (xsrf.isNotEmpty()) b.header("X-XSRF-TOKEN", xsrf)
        if (cookie.isNotEmpty()) b.header("Cookie", cookie)
        val text = SourceHttp.await(SourceHttp.client.newCall(b.post(body).build())) { r ->
            readCookies(r, jar)
            val t = with(SourceHttp) { runCatching { r.textCapped() }.getOrDefault("") }
            if (!r.isSuccessful) throw ApiError("HTTP ${r.code} sc=${r.headers("Set-Cookie").size} ${t.take(70).replace('\n', ' ')}", r.code)
            t
        }
        val (k, n, c) = KuronimeJson.envelope(text) ?: throw ApiError("balasan bukan amplop v1: ${text.take(120).replace('\n', ' ')}")
        return try { KuronimeCrypto.decrypt(key, ns, label, k, n, c) } catch (e: Exception) {
            throw ApiError("dekripsi gagal (ns=$ns): ${e.javaClass.simpleName}")
        }
    }

    /** GET tunggal (tanpa ikut alihan) hanya untuk memungut Set-Cookie ke [jar]; mengembalikan "status/jumlahSetCookie" atau galatnya. */
    private suspend fun probe(url: String, jar: MutableMap<String, String>, extra: Map<String, String>): String {
        val client = SourceHttp.client.newBuilder().followRedirects(false).followSslRedirects(false).build()
        return try {
            val b = Request.Builder().url(url).header("User-Agent", SourceHttp.UA)
                .header("Cache-Control", "no-cache").header("Pragma", "no-cache")
            extra.forEach { (k, v) -> b.header(k, v) }
            if (jar.isNotEmpty()) b.header("Cookie", jar.entries.joinToString("; ") { "${it.key}=${it.value}" })
            SourceHttp.await(client.newCall(b.build())) { r -> readCookies(r, jar); "${r.code}/${r.headers("Set-Cookie").size}" }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { e.javaClass.simpleName }
    }

    /** Hasil permintaan stream: info bila sukses, selain itu alasan singkat (untuk Logcat dan label build dev). */
    private class StreamResult(val info: KuronimeJson.StreamInfo?, val failure: String, val session: Session? = null)
    /** Bekal permintaan lanjutan (/mirror) setelah /stream berhasil; cookie ada di [jar]. */
    private class Session(val origin: String, val slug: String, val ns: String, val prefix: String, val jar: MutableMap<String, String>)

    /**
     * Cookie XSRF + sesi diambil dari endpoint resmi situs `GET /api/v1/csrf-token` (204, tidak di-cache CDN, Set-Cookie langsung),
     * BUKAN dari HTML episode (HTML bisa datang dari cache CDN tanpa Set-Cookie). Hasilnya dicatat di [trail].
     */
    private suspend fun fetchCsrf(origin: String, pageUrl: String, jar: MutableMap<String, String>, trail: MutableList<String>) {
        val headers = mapOf("Accept" to "application/json", "X-Requested-With" to "XMLHttpRequest", "Referer" to pageUrl)
        trail += "csrf:" + probe("$origin/api/v1/csrf-token", jar, headers)
        logW("csrf-token: $trail → ${jar.keys}")
    }

    private suspend fun requestStream(pageUrl: String, first: EpisodePage): StreamResult {
        val props = KuronimeJson.props(first.html) ?: return StreamResult(null, "halaman tanpa data-page").also { logW(it.failure) }
        val slug = KuronimeJson.episodeSlug(props).ifEmpty { return StreamResult(null, "slug episode kosong").also { logW(it.failure) } }
        val ns = KuronimeJson.keyNamespace(first.html)
        val prefix = KuronimeJson.cookiePrefix(first.html)
        val origin = originOf(first.finalUrl)
        val jar = LinkedHashMap(first.cookies)
        val trail = ArrayList<String>()
        fun diag(): String {
            val x = cookieNamed(jar, "$prefix-xsrf", "xsrf"); val sess = cookieNamed(jar, "$prefix-session", "session")
            return "xsrf=${if (x == null) "TIDAK" else "ada"} sesi=${if (sess == null) "TIDAK" else "ada"} cookie=${jar.size}" + if (trail.isEmpty()) "" else " | " + trail.joinToString(" ")
        }
        fun hasBoth() = cookieNamed(jar, "$prefix-xsrf", "xsrf") != null && cookieNamed(jar, "$prefix-session", "session") != null
        if (!hasBoth()) fetchCsrf(origin, pageUrl, jar, trail)   // sebelum POST pertama, bukan menunggu 419
        logW("stream slug=$slug ns=$ns ${diag()} origin=$origin")
        var failure = ""
        var csrfRetries = 0
        var attempt = 0
        while (attempt < WAIT_TRIES) {
            val x = cookieNamed(jar, "$prefix-xsrf", "xsrf")?.second?.let { KuronimeJson.percentDecode(it) }.orEmpty()
            val cookie = jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
            var info: KuronimeJson.StreamInfo? = null
            var csrf = false
            // situs mengulang sekali bila dekripsi gagal; galat jaringan/HTTP lain tidak diulang
            for (t in 0..1) {
                try { info = requestOnce(origin, pageUrl, slug, ns, x, cookie, jar); break
                } catch (e: kotlinx.coroutines.CancellationException) { throw e
                } catch (e: Exception) {
                    failure = (e.message ?: e.javaClass.simpleName)
                    logW("stream percobaan ${attempt + 1}.${t + 1} gagal", e)
                    if (e is ApiError && e.status == 419) { csrf = true; break }
                    if (!(e is ApiError && e.message?.startsWith("dekripsi") == true)) return StreamResult(null, "$failure [${diag()}]")
                }
            }
            if (csrf) {
                // 419: cookie dari balasan 419 itu sendiri sudah masuk jar; bila masih kurang, pungut dari /api/v1/csrf-token lalu ulangi
                val before = jar.entries.joinToString(";") { it.key + it.value }
                if (csrfRetries == 0) trail += "419#1"
                if (!hasBoth()) fetchCsrf(origin, pageUrl, jar, trail)
                val changed = jar.entries.joinToString(";") { it.key + it.value } != before
                if (++csrfRetries > 2 || (!changed && csrfRetries > 1)) return StreamResult(null, "$failure [${diag()}]")
                continue
            }
            val i = info ?: return StreamResult(null, "$failure [${diag()}]")
            val session = Session(origin, slug, ns, prefix, jar)
            if (i.url.isNotBlank()) return StreamResult(i, "", session)
            failure = if (i.waiting) "video masih disiapkan" else "tanpa url${if (i.reason.isNotEmpty()) " (${i.reason})" else ""}"
            logW("stream belum siap: $failure (percobaan ${attempt + 1})")
            // tanpa video VIP pun mirror PixelDrain tetap bisa dipakai sebagai cadangan
            if (!i.waiting) return StreamResult(i.takeIf { it.pixeldrain.isNotEmpty() }, failure, session)
            kotlinx.coroutines.delay(WAIT_MS)   // pemutar situs juga menunggu sampai siap
            attempt++
        }
        return StreamResult(null, failure)
    }

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val path = resolveEpisodePath(episodeKey)
        val pageUrl = mainUrl + path
        val res = try { requestStream(pageUrl, fetchEpisodePage(pageUrl)) } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { logW("halaman episode gagal ($pageUrl)", e); StreamResult(null, "halaman: " + (e.message ?: e.javaClass.simpleName)) }
        val info = res.info
        val vip = info?.url?.takeIf { it.isNotBlank() }?.let {
            VideoStream(
                serverName = NAME_VIP, quality = "Otomatis", url = it,
                headers = mapOf("Referer" to "$mainUrl/", "Origin" to mainUrl), isEmbed = false, isHls = true,
            )
        }
        val lokal = if (info != null && res.session != null) lokalanStreams(pageUrl, info.pixeldrain, res.session) else emptyList()
        // alasan teknisnya ada di Logcat (KuronimeSrc)
        return (listOfNotNull(vip) + lokal).ifEmpty { throw ApiError("Server NinoNime VIP belum tersedia. Coba lagi nanti.") }
    }

    /** Mirror PixelDrain: satu POST /mirror per label resolusi. Gagal/lambat hanya dicatat di Logcat, server VIP tetap tampil. */
    private suspend fun lokalanStreams(pageUrl: String, labels: List<String>, s: Session): List<VideoStream> = coroutineScope {
        labels.take(4).map { label ->
            async {
                try {
                    val xsrf = cookieNamed(s.jar, "${s.prefix}-xsrf", "xsrf")?.second?.let { KuronimeJson.percentDecode(it) }.orEmpty()
                    val cookie = s.jar.entries.joinToString("; ") { "${it.key}=${it.value}" }
                    val safe = label.filter { it.isLetterOrDigit() || it == ' ' }
                    val plain = withTimeoutOrNull(MIRROR_MS) {
                        postSealed(s.origin, pageUrl, "${s.slug}/mirror", "mirror", """"kind":"embed","host":"pixeldrain","label":"$safe",""",
                            s.ns, xsrf, cookie, java.util.concurrent.ConcurrentHashMap(s.jar))
                    }
                    val file = plain?.let { KuronimeJson.pixeldrainFile(it) }
                    if (file == null) logW("mirror pixeldrain $label: " + (plain?.take(120) ?: "melewati batas waktu"))
                    file?.let {
                        VideoStream(NAME_LOKAL, label, it, mapOf("Referer" to "https://pixeldrain.com/", "Origin" to "https://pixeldrain.com"), isEmbed = false)
                    }
                } catch (e: kotlinx.coroutines.CancellationException) { throw e
                } catch (e: Exception) { logW("mirror pixeldrain $label gagal", e); null }
            }
        }.awaitAll().filterNotNull()
    }
}
