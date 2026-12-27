package com.ninonime.app.data.source.tap2play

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
import com.ninonime.app.data.source.drama.DramaBackupLog
import com.ninonime.app.data.source.drama.DramaGenre
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.stableId
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.Locale

/**
 * Sumber utama Drama & Film baru: `tap2play.st` (kartu TMDB, pemutar KeepFast → Stella → lightserv edge, subtitle.opsional).
 * Hasilnya digabung ke facade [com.ninonime.app.data.source.drama.DramaSource] di depan IDLIX; judul yang tidak ada di
 * Tap2Play atau yang Tap2Play-nya gagal/lambat otomatis memakai IDLIX (lihat `Tap2PlayFirst`).
 *
 * Kunci judul (`Anime.sourceKey`) berawalan `tp|` supaya facade & cadangan mengetahui asalnya:
 * film `tp|movie|{id}` (film = 1 episode dengan kunci yang sama), seri `tp|tv|{id}`,
 * episode seri `tp|tv|{id}|{season}|{no}`. Id = `stableId(SourceRanges.TAP2PLAY, kunci)`.
 *
 * Halaman tonton kadang disandingkan "Quick check" (tandingan bot): cookie `hv=1; hv2=1` + token `hv3` per jalur
 * diulang sekali (cache memori per alamat). Stream langsung: data-api KeepFast → `{"src"}` (Stella) → `__LSV`
 * → `/lightserv/edge?h=&p=` → master `.m3u8`; gagal = server embed KeepFast lain (WebView, bebas iklan).
 * Domain dasar diatur Remote Config (`tap2play_base_url`), bawaan `https://tap2play.st`.
 */
object Tap2PlaySource : VideoSource {
    override val sourceId = "tap2play"
    override val name = "NinoNime Play"
    override val category = ContentCategory.DRAMA

    const val DEFAULT_BASE_URL = "https://tap2play.st"

    private const val ID_OFFSET = SourceRanges.TAP2PLAY
    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
    private const val BASE_COOKIE = "hv=1; hv2=1"
    private const val COOKIE_TTL_MS = 6 * 60 * 60_000L
    private const val STELLA_SERVER = "NinoNime Play"
    private const val EMBED_SERVER = "NinoNime Play (Web)"

    @Volatile private var baseUrl = DEFAULT_BASE_URL
    private val base: String get() = RemoteConfig.getUrl("tap2play_base_url", baseUrl).trimEnd('/')

    /** Ganti domain dasar dari Remote Config; kosong = kembali ke bawaan. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean
        else if (clean.isEmpty()) baseUrl = DEFAULT_BASE_URL
    }

    private val pageCache = GenreLogic.TtlLru<String, AnimePage>(64, 5 * 60_000L)
    private val detailCache = GenreLogic.TtlLru<String, ContentDetail>(48, 6 * 60 * 60_000L)
    private val htmlCache = GenreLogic.TtlLru<String, String>(24, 6 * 60 * 60_000L)
    private val streamCache = GenreLogic.TtlLru<String, List<VideoStream>>(48, 30 * 60_000L)

    /** Token `hv3` per alamat halaman (dari Set-Cookie `__hvtok`); kedaluwarsa dihapus saat menulis. */
    private val cookies = object : LinkedHashMap<String, Pair<Long, String>>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Pair<Long, String>>) = size > 32
    }

    private fun idOf(key: String): Int = stableId(ID_OFFSET, key)

    // ------------------------------------------------------------------------------------------------ jaringan

    private fun headers(referer: String, cookie: String? = null, accept: String = HTML_ACCEPT): Map<String, String> = buildMap {
        put("User-Agent", CHROME_UA)
        put("Accept", accept)
        put("Accept-Language", "en-US,en;q=0.9")
        put("Referer", referer)
        put("Sec-Fetch-Dest", "document")
        put("Sec-Fetch-Mode", "navigate")
        put("Sec-Fetch-Site", "same-origin")
        put("Upgrade-Insecure-Requests", "1")
        if (!cookie.isNullOrBlank()) put("Cookie", cookie)
    }

    private const val HTML_ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
    private const val JSON_ACCEPT = "application/json, text/plain, */*"

    /** GET halaman; bila balasannya "Quick check", ambil token `hv3` lalu ulangi sekali dengan cookie lengkap. */
    private suspend fun page(url: String): String {
        val referer = base + "/"
        val html = SourceHttp.get(url, headers(referer, BASE_COOKIE))
        if (!Tap2PlayParser.isQuickCheck(html)) return html
        val tok = hvToken(url) ?: return html
        return runCatching { SourceHttp.get(url, headers(referer, "$BASE_COOKIE; hv3=$tok")) }.getOrDefault(html)
    }

    /** Token `hv3` dari `GET <path>?__hvtok=1&nc=1&r=<acak>` (header Set-Cookie `hv3=`), di-cache per alamat. */
    private suspend fun hvToken(url: String): String? = withContext(Dispatchers.IO) {
        val now = System.currentTimeMillis()
        synchronized(cookies) {
            cookies.entries.removeAll { now - it.value.first >= COOKIE_TTL_MS }
            cookies[url]?.second?.let { return@withContext it }
        }
        val tok = runCatching {
            val sep = if ("?" in url) "&" else "?"
            val req = okhttp3.Request.Builder().url("$url${sep}__hvtok=1&nc=1&r=${(100_000..999_999).random()}")
                .header("User-Agent", CHROME_UA)
                .header("Accept", JSON_ACCEPT)
                .header("Cookie", BASE_COOKIE)
                .build()
            SourceHttp.await(SourceHttp.client.newCall(req)) { r ->
                r.headers("Set-Cookie").mapNotNull { c ->
                    val p = c.substringBefore(';').trim()
                    if (p.startsWith("hv3=")) p.removePrefix("hv3=").takeIf { it.isNotEmpty() } else null
                }.firstOrNull()
            }
        }.getOrNull()
        if (tok != null) synchronized(cookies) { cookies[url] = now to tok }
        tok
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    /** URL daftar: `$base$path` + query (halaman otomatis). */
    private fun url(path: String, vararg params: Pair<String, String>): String {
        val all = params.toList()
        val q = all.joinToString("&") { (k, v) -> "$k=${enc(v)}" }
        return if (q.isEmpty()) base + path else "$base$path?$q"
    }

    private suspend fun getOrThrow(url: String, what: String): String = try {
        page(url)
    } catch (e: kotlinx.coroutines.CancellationException) {
        throw e
    } catch (e: ApiError) {
        throw e
    } catch (e: Exception) {
        throw ApiError("Tidak bisa terhubung ke $name. Periksa koneksi internet.")
    }.let { html ->
        if (html.isBlank()) throw ApiError(what) else html
    }

    // ------------------------------------------------------------------------------------------------ katalog

    private fun toAnime(c: Tap2PlayParser.Card): Anime = Anime(
        id = idOf(c.key), title = c.title, cover = c.cover, score = c.score,
        eps = if (c.movie) 1 else null,
        status = if (c.movie) "Finished Airing" else "Currently Airing", airing = !c.movie,
        type = if (c.movie) "Movie" else "Series", year = c.year,
        category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = c.key,
    )

    /** Satu halaman daftar katalog; `next` dari paginasi situs (`Page N of M` / `Next`). */
    private suspend fun listPage(path: String, page: Int, tag: String, vararg params: Pair<String, String>): AnimePage {
        val p = page.coerceAtLeast(1)
        val ck = "$tag|$p"
        pageCache.get(ck)?.let { return it }
        val html = getOrThrow(url(path, *params, "page" to p.toString()), "Daftar $name kosong.")
        val items = Tap2PlayParser.cards(html, base).map(::toAnime)
        val result = AnimePage(items, Tap2PlayParser.nextPage(html))
        if (items.isNotEmpty()) pageCache.put(ck, result)
        return result
    }

    /** Rak Hub Drama → halaman situs Tap2Play. */
    suspend fun section(shelf: DramaShelf, page: Int): AnimePage = when (shelf) {
        DramaShelf.TRENDING -> listPage("/trending", page, "sec-trending")
        // Rak Top Jepang/Korea hanya seri TV dari negara itu (situs sudah menyaring jenisnya)
        DramaShelf.TOP_JAPAN -> countryPage("JP", page, "sec-jp")
        DramaShelf.TOP_KOREA -> countryPage("KR", page, "sec-kr")
        DramaShelf.BOX_MOVIES -> listPage("/movies", page, "sec-box")
        DramaShelf.LATEST_SERIES -> listPage("/new-releases", page, "sec-series", "type" to "tv")
        DramaShelf.LATEST_MOVIES -> listPage("/new-releases", page, "sec-movies", "type" to "movie")
    }

    /** Daftar per negara (ISO-2); kode tidak valid = kosong tanpa permintaan. */
    suspend fun byCountry(code: String, page: Int): AnimePage = countryPage(code, page, "country")

    private suspend fun countryPage(code: String, page: Int, tag: String): AnimePage {
        val c = DramaCountries.clean(code) ?: return AnimePage(emptyList(), false)
        return listPage("/country/${c.lowercase(Locale.ROOT)}", page, "$tag-$c", "type" to "tv")
    }

    /** Daftar per genre (nama tampil → slug); slug tak dikenal situs = kosong (pemanggil jatuh ke cadangan). */
    suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isBlank()) return AnimePage(emptyList(), false)
        return listPage("/genre/$slug", page, "genre-$slug", "type" to "tv")
    }

    override suspend fun getHot(): List<Anime> = section(DramaShelf.TRENDING, 1).items.take(10)
    override suspend fun latestPage(page: Int): AnimePage = listPage("/new-releases", page, "latest")
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun getCompleted(page: Int): List<Anime> = listPage("/tv", page, "completed").items
    override suspend fun getMovies(page: Int): List<Anime> = listPage("/movies", page, "movies").items
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    /** Genre untuk "Genre Pilihan" Hub (halaman `/genre` situs); kosong bila gagal. */
    suspend fun genres(): List<DramaGenre> {
        val html = runCatching { page(url("/genre")) }.getOrNull() ?: return emptyList()
        return Tap2PlayParser.genreTags(html, base)
            .map { DramaGenre(it.slug, it.name) }
            .filterNot { GenreLogic.isAdult(it.slug) || GenreLogic.isAdult(it.name) }
            .distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    // ------------------------------------------------------------------------------------------------ pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    /**
     * Pencarian: halaman 1 lewat API JSON situs (`/api/search`), halaman lanjutan lewat HTML `/search?q=&page=`.
     * Kata kosong = daftar film terpopuler (sama dengan kebiasaan facade).
     */
    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        val p = page.coerceAtLeast(1)
        if (q.isEmpty()) return listPage("/movies", p, "search-populer")
        if (p <= 1) {
            val raw = runCatching {
                SourceHttp.get(url("/api/search", "q" to q), headers(base + "/", BASE_COOKIE, JSON_ACCEPT))
            }.getOrNull()
            if (raw != null) {
                val items = Tap2PlayParser.search(raw).map(::toAnime)
                if (items.isNotEmpty()) return AnimePage(items, true)   // lanjutan lewat halaman HTML
            }
        }
        val html = runCatching { page(url("/search", "q" to q, "page" to p.toString())) }.getOrNull()
            ?: return AnimePage(emptyList(), false)
        val items = Tap2PlayParser.cards(html, base).map(::toAnime)
        return AnimePage(items, items.isNotEmpty() && Tap2PlayParser.nextPage(html))
    }

    // ------------------------------------------------------------------------------------------------ detail & episode

    private fun animeOf(d: Tap2PlayParser.Detail): Anime {
        val airing = !d.movie && (d.year == null || d.year >= java.time.Year.now().value)
        return Anime(
            id = idOf(d.key), title = d.title, cover = d.cover, backdrop = d.backdrop, score = d.score,
            eps = if (d.movie) 1 else d.seasons.size.takeIf { it > 0 },
            status = if (d.movie) "Finished Airing" else if (airing) "Currently Airing" else "Finished Airing",
            airing = airing, type = if (d.movie) "Movie" else "Series", year = d.year,
            duration = d.duration, genres = d.genres + d.countries, synopsis = d.synopsis,
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = d.key,
        )
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail {
        val k = Tap2PlayParser.parseKey(sourceKey) ?: throw ApiError("Judul drama tidak dikenali.")
        detailCache.get(sourceKey)?.let { return it }
        if (k.movie) {
            val html = getOrThrow("$base/movie/${k.id}", "Judul drama tidak ditemukan.")
            val d = Tap2PlayParser.detail(html, base, sourceKey) ?: throw ApiError("Judul drama tidak ditemukan.")
            htmlCache.put(sourceKey, html)
            val detail = ContentDetail(animeOf(d), listOf(epMovie(d.title, sourceKey)))
            detailCache.put(sourceKey, detail)
            return detail
        }
        // Seri: metadata dari halaman detail, daftar episode dari halaman tonton tiap season (paralel, galat per season ditelan)
        val html = getOrThrow("$base/tv/${k.id}", "Judul drama tidak ditemukan.")
        val d = Tap2PlayParser.detail(html, base, sourceKey) ?: throw ApiError("Judul drama tidak ditemukan.")
        htmlCache.put(sourceKey, html)
        val seasons = d.seasons.ifEmpty { listOf(1) }
        val eps = coroutineScope {
            seasons.map { s -> async { episodesOf(k.id, s) } }.awaitAll().flatten()
        }.sortedBy { EpCode.code(it.season, it.no) }
        if (eps.isEmpty()) throw ApiError("Daftar episode drama tidak ditemukan.")
        val detail = ContentDetail(animeOf(d).copy(eps = eps.size), eps)
        detailCache.put(sourceKey, detail)
        return detail
    }

    private fun epMovie(title: String, key: String) =
        EpInfo(n = 1, title = title, aired = "", filler = false, key = key, season = 0, no = 1)

    /** Daftar episode satu season dari halaman tonton `/watch/tv/{id}/{s}/1`; gagal = kosong. */
    private suspend fun episodesOf(id: String, season: Int): List<EpInfo> {
        val html = runCatching { page("$base/watch/tv/$id/$season/1") }.getOrNull() ?: return emptyList()
        val w = Tap2PlayParser.watch(html, base, Tap2PlayParser.epKeyOf(id, season, 1)) ?: return emptyList()
        return w.episodes.map { e ->
            EpInfo(
                n = EpCode.code(season, e.no), title = e.title, aired = e.aired, filler = false,
                key = Tap2PlayParser.epKeyOf(id, season, e.no), season = season, no = e.no,
            )
        }
    }

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = getDetail(sourceKey).episodes

    override suspend fun related(sourceKey: String): List<Anime> = runCatching {
        val html = htmlCache.get(sourceKey) ?: run {
            val k = Tap2PlayParser.parseKey(sourceKey) ?: return emptyList()
            runCatching { page(if (k.movie) "$base/movie/${k.id}" else "$base/tv/${k.id}") }.getOrNull() ?: return emptyList()
        }
        Tap2PlayParser.related(html, base, sourceKey).map(::toAnime).take(12)
    }.getOrDefault(emptyList())

    // ------------------------------------------------------------------------------------------------ pemutar

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val k = Tap2PlayParser.parseKey(episodeKey) ?: throw ApiError("Episode drama tidak dikenali.")
        streamCache.get(episodeKey)?.let { return it }
        val watchUrl = if (k.movie) "$base/watch/movie/${k.id}" else "$base/watch/tv/${k.id}/${k.season.coerceAtLeast(1)}/${k.no.coerceAtLeast(1)}"
        val html = getOrThrow(watchUrl, "Episode drama tidak ditemukan.")
        val w = Tap2PlayParser.watch(html, base, episodeKey)
            ?: throw ApiError("Pemutar $name sedang memeriksa pengunjung. Coba lagi sebentar.")
        DramaBackupLog.step("tap2play", episodeKey, "tonton ok · server=${w.srvMap.size} form=${w.form != null}")
        val out = ArrayList<VideoStream>()
        runCatching { direct(w) }.getOrNull()?.let { out += it }
        // Server embed (KeepFast & kawan-kawan) sebagai WebView: default paling depan, sisanya mengikuti urutan situs
        w.srvMap.entries.sortedByDescending { it.key == w.srvDef }.forEach { (srv, url) ->
            out += VideoStream("$EMBED_SERVER · ${serverLabel(srv)}", "Otomatis", url, isEmbed = true)
        }
        if (out.isEmpty()) throw ApiError("Belum ada server untuk episode ini.")
        streamCache.put(episodeKey, out)
        DramaBackupLog.items("tap2play", episodeKey, out)
        return out
    }

    /** Nama server embed yang rapi (`keepfast` → "KeepFast"). */
    private fun serverLabel(srv: String): String =
        srv.split(Regex("""[\s_-]+""")).joinToString(" ") { w ->
            w.lowercase().replaceFirstChar { c: Char -> if (c.isLowerCase()) c.uppercaseChar() else c }
        }

    /**
     * Stream langsung: halaman KeepFast (`iframe#pf[data-api]`) → balasan `{"src":…}` (Stella) → `window.__LSV`
     * → `<origin>/lightserv/edge?h=<hash>&p=<kunci>` → master `.m3u8` (varian pertama). Galat apa pun = null
     * (embed tetap tersedia).
     */
    private suspend fun direct(w: Tap2PlayParser.Watch): VideoStream? {
        val keepfast = w.srvMap[w.srvDef] ?: return null
        val api = withTimeoutOrNull(10_000) { keepfastApi(keepfast, w) } ?: return null
        val stella = withTimeoutOrNull(10_000) { stellaSrc(api, keepfast) } ?: return null
        val stellaHtml = withTimeoutOrNull(12_000) {
            runCatching { SourceHttp.get(stella, headers(keepfast)) }.getOrNull()
        } ?: return null
        val lsv = Tap2PlayParser.lsv(stellaHtml) ?: return null
        val origin = originOf(stella) ?: return null
        val master = lsv.variants.firstNotNullOfOrNull { v ->
            val hash = Tap2PlayParser.variantHash(v)
            val edge = Tap2PlayParser.edgeUrl(origin, hash, lsv.files[hash] ?: lsv.files.values.firstOrNull())
                ?: return@firstNotNullOfOrNull null
            val raw = withTimeoutOrNull(8_000) {
                runCatching { SourceHttp.get(edge, headers("$origin/", null, JSON_ACCEPT)) }.getOrNull()
            } ?: return@firstNotNullOfOrNull null
            Tap2PlayParser.edge(raw).firstOrNull { it.endsWith(".m3u8", true) || it.contains(".m3u8?", true) || it.endsWith(".mp4", true) }
        } ?: run {
            DramaBackupLog.step("tap2play", w.key, "edge tanpa master (varian=${lsv.variants.size})")
            return null
        }
        val mediaHeaders = mapOf(
            "User-Agent" to CHROME_UA,
            "Referer" to "$origin/",
            "Origin" to origin,
        )
        return VideoStream(STELLA_SERVER, lsv.variants.firstOrNull()?.label?.takeIf { it.isNotBlank() } ?: "Otomatis", master,
            headers = mediaHeaders, isEmbed = false, isHls = master.contains(".m3u8", true))
    }

    private fun watchReferer(): String = base + "/"

    /** `data-api` iframe KeepFast dari halamannya; form `/api/go` dipakai hanya sebagai cadangan alamat embed. */
    private suspend fun keepfastApi(keepfastUrl: String, w: Tap2PlayParser.Watch): String? {
        val html = runCatching { SourceHttp.get(keepfastUrl, headers(watchReferer())) }.getOrNull()
            ?: return null
        Tap2PlayParser.keepfastApi(html)?.let { return it }
        // cadangan: susun sendiri dari pola keepfast.st/embed/... → data.keepfast.st/embed/src
        val f = w.form ?: return null
        return "https://data.keepfast.st/embed/src?type=${f.kind.ifBlank { if (w.movie) "movie" else "tv" }}" +
            "&id=${f.id}" + (if (f.season > 0) "&s=${f.season}" else "") + (if (f.no > 0) "&e=${f.no}" else "")
    }

    /** Balasan `data-api` (`{"src":…}`) → halaman Stella; `busy` diulang sekali setelah jeda singkat. */
    private suspend fun stellaSrc(apiUrl: String, keepfastUrl: String): String? {
        val h = mapOf("User-Agent" to CHROME_UA, "Accept" to JSON_ACCEPT, "Referer" to keepfastUrl)
        for (attempt in 0..1) {
            val kf = runCatching { Tap2PlayParser.kf(SourceHttp.get("$apiUrl&bz=1", h)) }.getOrNull()
            val src = kf?.src
            if (!src.isNullOrBlank() && src.startsWith("http", true)) return src
            if (kf?.error?.equals("busy", true) == true && attempt == 0) {
                kotlinx.coroutines.delay(1_200)
                continue
            }
            if (kf != null) return null
            if (attempt == 0) kotlinx.coroutines.delay(800)   // galat jaringan: coba sekali lagi
        }
        return null
    }

    private fun originOf(url: String): String? = runCatching {
        val u = java.net.URI(url)
        "${u.scheme}://${u.host}" + (u.port.takeIf { it > 0 }?.let { ":$it" } ?: "")
    }.getOrNull()

    // ------------------------------------------------------------------------------------------------ cadangan

    /** Stream cadangan untuk facade [com.ninonime.app.data.source.drama.DramaSource] (sama dengan [getStreams], galat ditelan). */
    suspend fun backupStreams(episodeKey: String): List<VideoStream> =
        runCatching { getStreams(episodeKey) }.getOrDefault(emptyList())
}
