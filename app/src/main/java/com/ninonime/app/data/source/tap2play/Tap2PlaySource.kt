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
import com.ninonime.app.data.source.drama.DramaBackupRef
import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.drama.DramaGenre
import com.ninonime.app.data.source.drama.DramaPriority
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.data.source.drama.MbCandidate
import com.ninonime.app.data.source.drama.MovieBoxMatch
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.stableId
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull
import java.net.URLEncoder
import java.time.DayOfWeek
import java.time.Year
import java.util.Locale

/**
 * Sumber kedua Drama & Film: `tap2play.st` (kartu TMDB; stream Direct Vip/KeepFast/VidAPI).
 * Hasilnya digabung ke facade [com.ninonime.app.data.source.drama.DramaSource] di belakang IDLIX (melengkapi
 * judul yang belum ada) dan menggantikannya bila IDLIX kosong, gagal, atau lambat (lihat `DramaPriority.CATALOG`).
 *
 * Kunci judul (`Anime.sourceKey`) berawalan `tp|` supaya facade & cadangan mengetahui asalnya:
 * film `tp|movie|{id}` (film = 1 episode dengan kunci yang sama), seri `tp|tv|{id}`,
 * episode seri `tp|tv|{id}|{season}|{no}`. Id = `stableId(SourceRanges.TAP2PLAY, kunci)`.
 *
 * Halaman tonton kadang disandingkan "Quick check" (tandingan bot): cookie `hv=1; hv2=1` + token `hv3` per jalur
 * diulang sekali (cache memori per alamat). Stream langsung maksimal 3 server, urutan Vip → KeepFast → VidAPI
 * (lihat [getStreams]); semuanya gagal = beberapa server embed situs (WebView).
 * Domain dasar diatur Remote Config (`tap2play_base_url`), bawaan `https://tap2play.st`.
 */
object Tap2PlaySource : VideoSource {
    override val sourceId = "tap2play"
    override val name = "NinoNime Play"
    override val category = ContentCategory.DRAMA

    const val DEFAULT_BASE_URL = "https://tap2play.st"

    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
    private const val BASE_COOKIE = "hv=1; hv2=1"
    private const val HTML_ACCEPT = "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"
    private const val JSON_ACCEPT = "application/json, text/plain, */*"
    private const val HOUR_MS = 60 * 60_000L
    /** Batas satu rantai server Direct, semua langkahnya. */
    private const val DIRECT_TIMEOUT_MS = 25_000L

    @Volatile private var baseUrl = DEFAULT_BASE_URL
    private val base: String get() = RemoteConfig.getUrl("tap2play_base_url", baseUrl).trimEnd('/')

    /** Ganti domain dasar dari Remote Config; kosong = kembali ke bawaan. */
    fun useBaseUrl(url: String) {
        val clean = url.trim().trimEnd('/')
        if (clean.startsWith("https://", true)) baseUrl = clean
        else if (clean.isEmpty()) baseUrl = DEFAULT_BASE_URL
    }

    private val pageCache = GenreLogic.TtlLru<String, AnimePage>(64, 5 * 60_000L)
    private val detailCache = GenreLogic.TtlLru<String, ContentDetail>(48, 6 * HOUR_MS)
    private val relatedCache = GenreLogic.TtlLru<String, List<Anime>>(48, 6 * HOUR_MS)
    private val streamCache = GenreLogic.TtlLru<String, List<VideoStream>>(48, HOUR_MS / 2)
    /** Token `generate.php` per host playlist (JWT terikat IP, berumur beberapa jam). */
    private val hostTokens = GenreLogic.TtlLru<String, String>(16, HOUR_MS)
    /** Token `hv3` per alamat halaman (dari Set-Cookie `__hvtok`). */
    private val hvTokens = GenreLogic.TtlLru<String, String>(32, 6 * HOUR_MS)

    // ------------------------------------------------------------------------------------------------ jaringan

    private fun headers(referer: String, accept: String): Map<String, String> = mapOf(
        "User-Agent" to CHROME_UA, "Accept" to accept, "Accept-Language" to "en-US,en;q=0.9", "Referer" to referer,
    )

    /** Header untuk situsnya sendiri: seperti browser membuka halaman, dengan cookie pemeriksa pengunjung. */
    private fun siteHeaders(cookie: String = BASE_COOKIE, accept: String = HTML_ACCEPT): Map<String, String> = headers("$base/", accept) + mapOf(
        "Sec-Fetch-Dest" to "document", "Sec-Fetch-Mode" to "navigate", "Sec-Fetch-Site" to "same-origin",
        "Upgrade-Insecure-Requests" to "1", "Cookie" to cookie,
    )

    /** GET halaman; bila balasannya "Quick check", ulangi sekali dengan token `hv3`. Token yang ternyata ditolak tidak disimpan. */
    private suspend fun page(url: String): String {
        val html = SourceHttp.get(url, siteHeaders())
        if (!Tap2PlayParser.isQuickCheck(html)) return html
        val tok = hvTokens.get(url) ?: hvToken(url) ?: return html
        val again = DramaPriority.quiet { SourceHttp.get(url, siteHeaders("$BASE_COOKIE; hv3=$tok")) } ?: return html
        if (Tap2PlayParser.isQuickCheck(again)) hvTokens.remove(url) else hvTokens.put(url, tok)
        return again
    }

    /** Token `hv3` dari `GET <path>?__hvtok=1&nc=1&r=<acak>` (header Set-Cookie `hv3=`). */
    private suspend fun hvToken(url: String): String? = DramaPriority.quiet {
        val sep = if ("?" in url) "&" else "?"
        val req = okhttp3.Request.Builder().url("$url${sep}__hvtok=1&nc=1&r=${(100_000..999_999).random()}")
            .header("User-Agent", CHROME_UA).header("Accept", JSON_ACCEPT).header("Cookie", BASE_COOKIE).build()
        SourceHttp.await(SourceHttp.client.newCall(req)) { r ->
            r.headers("Set-Cookie").map { it.substringBefore(';').trim() }.firstOrNull { it.startsWith("hv3=") }?.removePrefix("hv3=")
        }?.ifEmpty { null }
    }

    /** URL situs: `$base$path` + query. */
    private fun url(path: String, vararg params: Pair<String, String>): String =
        base + path + params.joinToString("&", if (params.isEmpty()) "" else "?") { (k, v) -> "$k=${URLEncoder.encode(v, "UTF-8")}" }

    private suspend fun getOrThrow(url: String, what: String): String {
        val html = try { page(url) } catch (e: CancellationException) { throw e } catch (e: ApiError) { throw e } catch (e: Exception) {
            throw ApiError("Tidak bisa terhubung ke $name. Periksa koneksi internet.")
        }
        return html.ifBlank { throw ApiError(what) }
    }

    // ------------------------------------------------------------------------------------------------ katalog

    private fun toAnime(c: Tap2PlayParser.Card): Anime = Anime(
        id = stableId(SourceRanges.TAP2PLAY, c.key), title = c.title, cover = c.cover, score = c.score,
        eps = if (c.movie) 1 else null,
        status = if (c.movie) "Finished Airing" else "Currently Airing", airing = !c.movie,
        type = if (c.movie) "Movie" else "Series", year = c.year,
        category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = c.key,
    )

    /** Satu halaman daftar katalog, diingat per alamat; `next` dari paginasi situs (`Page N of M` / `Next`). */
    private suspend fun listPage(path: String, page: Int, vararg params: Pair<String, String>): AnimePage {
        val u = url(path, *params, "page" to page.coerceAtLeast(1).toString())
        pageCache.get(u)?.let { return it }
        val result = cardPage(getOrThrow(u, "Daftar $name kosong."))
        if (result.items.isNotEmpty()) pageCache.put(u, result)
        return result
    }

    private fun cardPage(html: String) = AnimePage(Tap2PlayParser.cards(html, base).map(::toAnime), Tap2PlayParser.nextPage(html))

    /** Rak Hub Drama → halaman situs Tap2Play. */
    suspend fun section(shelf: DramaShelf, page: Int): AnimePage = when (shelf) {
        DramaShelf.TRENDING -> listPage("/trending", page)
        DramaShelf.TOP_JAPAN -> byCountry("JP", page)
        DramaShelf.TOP_KOREA -> byCountry("KR", page)
        DramaShelf.BOX_MOVIES -> listPage("/movies", page)
        DramaShelf.LATEST_SERIES -> listPage("/new-releases", page, "type" to "tv")
        DramaShelf.LATEST_MOVIES -> listPage("/new-releases", page, "type" to "movie")
    }

    /** Seri TV per negara (ISO-2); kode tidak valid = kosong tanpa permintaan. */
    suspend fun byCountry(code: String, page: Int): AnimePage {
        val c = DramaCountries.clean(code) ?: return AnimePage(emptyList(), false)
        return listPage("/country/${c.lowercase(Locale.ROOT)}", page, "type" to "tv")
    }

    /** Daftar per genre (nama tampil → slug); slug tak dikenal situs = kosong (pemanggil jatuh ke cadangan). */
    suspend fun genrePage(genre: String, page: Int): AnimePage {
        val slug = genreToSlug(genre)
        if (slug.isBlank()) return AnimePage(emptyList(), false)
        return listPage("/genre/$slug", page, "type" to "tv")
    }

    override suspend fun getHot(): List<Anime> = section(DramaShelf.TRENDING, 1).items.take(10)
    override suspend fun latestPage(page: Int): AnimePage = listPage("/new-releases", page)
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun getCompleted(page: Int): List<Anime> = listPage("/tv", page).items
    override suspend fun getMovies(page: Int): List<Anime> = listPage("/movies", page).items
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    /** Genre untuk "Genre Pilihan" Hub (halaman `/genre` situs); kosong bila gagal. */
    suspend fun genres(): List<DramaGenre> {
        val html = DramaPriority.quiet { page(url("/genre")) } ?: return emptyList()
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
     * Kata kosong = daftar terpopuler: film, atau seri bila [type] = Series. Situs tidak menjawab = galat, bukan daftar kosong.
     */
    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        val p = page.coerceAtLeast(1)
        if (q.isEmpty()) return listPage(if (type.equals("Series", true)) "/tv" else "/movies", p)
        if (p == 1) {
            val raw = DramaPriority.quiet { SourceHttp.get(url("/api/search", "q" to q), siteHeaders(accept = JSON_ACCEPT)) }
            val items = Tap2PlayParser.search(raw.orEmpty()).map(::toAnime)
            if (items.isNotEmpty()) return AnimePage(items, true)   // lanjutan lewat halaman HTML
        }
        val r = cardPage(getOrThrow(url("/search", "q" to q, "page" to p.toString()), "Pencarian $name kosong."))
        return r.copy(next = r.next && r.items.isNotEmpty())
    }

    // ------------------------------------------------------------------------------------------------ detail & episode

    private fun animeOf(d: Tap2PlayParser.Detail, eps: Int): Anime {
        val airing = !d.card.movie && (d.card.year == null || d.card.year >= Year.now().value)
        return toAnime(d.card).copy(
            backdrop = d.backdrop, eps = eps, airing = airing, status = if (airing) "Currently Airing" else "Finished Airing",
            duration = d.duration, genres = d.genres + d.countries, synopsis = d.synopsis,
        )
    }

    private fun detailUrl(k: Tap2PlayParser.ParsedKey) = "$base/${if (k.movie) "movie" else "tv"}/${k.id}"

    /**
     * Metadata dari halaman detail; episode seri dari halaman tonton tiap season (paralel). Season yang gagal dilewati, dan hasil yang
     * kurang itu tidak diingat supaya dicoba lagi saat judulnya dibuka berikutnya.
     */
    override suspend fun getDetail(sourceKey: String): ContentDetail {
        val k = Tap2PlayParser.parseKey(sourceKey) ?: throw ApiError("Judul drama tidak dikenali.")
        detailCache.get(sourceKey)?.let { return it }
        val html = getOrThrow(detailUrl(k), "Judul drama tidak ditemukan.")
        val d = Tap2PlayParser.detail(html, base, sourceKey) ?: throw ApiError("Judul drama tidak ditemukan.")
        relatedCache.put(sourceKey, d.related.take(RELATED_MAX).map(::toAnime))
        val seasons: List<List<EpInfo>?> =
            if (k.movie) listOf(listOf(EpInfo(n = 1, title = d.card.title, aired = "", filler = false, key = sourceKey, season = 0, no = 1)))
            else coroutineScope { d.seasons.ifEmpty { listOf(1) }.map { s -> async { episodesOf(k.id, s) } }.awaitAll() }
        val eps = seasons.filterNotNull().flatten().sortedBy { it.n }
        if (eps.isEmpty()) throw ApiError("Daftar episode drama tidak ditemukan.")
        return ContentDetail(animeOf(d, eps.size), eps).also { if (null !in seasons) detailCache.put(sourceKey, it) }
    }

    /** Daftar episode satu season dari halaman tonton `/watch/tv/{id}/{s}/1`; gagal = null. */
    private suspend fun episodesOf(id: String, season: Int): List<EpInfo>? {
        val html = DramaPriority.quiet { page("$base/watch/tv/$id/$season/1") } ?: return null
        val w = Tap2PlayParser.watch(html, base) ?: return null
        return w.episodes.map { e ->
            EpInfo(
                n = EpCode.code(season, e.no), title = e.title, aired = e.aired, filler = false,
                key = Tap2PlayParser.epKeyOf(id, season, e.no), season = season, no = e.no,
            )
        }
    }

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = getDetail(sourceKey).episodes

    private const val RELATED_MAX = 12

    override suspend fun related(sourceKey: String): List<Anime> {
        relatedCache.get(sourceKey)?.let { return it }
        val k = Tap2PlayParser.parseKey(sourceKey) ?: return emptyList()
        val html = DramaPriority.quiet { page(detailUrl(k)) } ?: return emptyList()
        return Tap2PlayParser.cards(html, base).filter { it.key != sourceKey }.take(RELATED_MAX).map(::toAnime)
    }

    // ------------------------------------------------------------------------------------------------ pemutar

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val k = Tap2PlayParser.parseKey(episodeKey) ?: throw ApiError("Episode drama tidak dikenali.")
        streamCache.get(episodeKey)?.let { return it }
        val watchUrl = if (k.movie) "$base/watch/movie/${k.id}" else "$base/watch/tv/${k.id}/${k.season.coerceAtLeast(1)}/${k.no.coerceAtLeast(1)}"
        val html = getOrThrow(watchUrl, "Episode drama tidak ditemukan.")
        val w = Tap2PlayParser.watch(html, base) ?: throw ApiError("Pemutar $name sedang memeriksa pengunjung. Coba lagi sebentar.")
        DramaBackupLog.step("tap2play", episodeKey, "tonton ok · server=${w.srvMap.size} form=${w.form != null}")
        // Serempak supaya satu server lambat tidak menunda yang lain; urutan prioritas tetap (lihat Tap2PlayParser.directServers).
        val direct = coroutineScope {
            Tap2PlayParser.directServers(w.srvMap).map { srv ->
                async { DramaPriority.quiet { withTimeoutOrNull(DIRECT_TIMEOUT_MS) { directOf(srv, w.srvMap.getValue(srv), w.form, k) } }
                    .also { if (it == null) DramaBackupLog.step("tap2play", episodeKey, "$srv tanpa playlist") } }
            }.awaitAll().filterNotNull()
        }
        // Semua Direct gagal: beberapa server embed utama saja sebagai WebView, tanpa diingat supaya Direct dicoba lagi berikutnya
        val out = direct.ifEmpty {
            Tap2PlayParser.embedServers(w.srvMap, w.srvDef).map { srv ->
                VideoStream("$name (Web) · ${serverLabel(srv)}", "Otomatis", w.srvMap.getValue(srv), isEmbed = true)
            }
        }
        if (out.isEmpty()) throw ApiError("Belum ada server untuk episode ini.")
        if (direct.isNotEmpty()) streamCache.put(episodeKey, out)
        DramaBackupLog.items("tap2play", episodeKey, out)
        return out
    }

    /** Nama server embed yang rapi (`embed_bandit` → "Embed Bandit"). */
    private fun serverLabel(srv: String): String =
        srv.lowercase().split(Regex("""[\s_-]+""")).joinToString(" ") { w -> w.replaceFirstChar { it.uppercaseChar() } }

    /** Alamat master satu server Direct beserta halaman pemutarnya (jadi Referer dan Origin media). */
    private class Master(val url: String, val player: String)

    /** Stream Direct dari server [srv] dengan halaman embed [embed]; langkah mana pun yang gagal = null. */
    private suspend fun directOf(srv: String, embed: String, form: Tap2PlayParser.Form?, k: Tap2PlayParser.ParsedKey): VideoStream? {
        val (label, m) = when (srv) {
            "vip" -> "Vip" to vipMaster(embed, k)
            "vidapiru" -> "VidAPI" to vidapiMaster(embed, k)
            else -> "KeepFast" to keepfastMaster(embed, form)
        }
        return if (m == null) null else VideoStream(
            "$name · $label", "Otomatis", m.url, pairUrl = embed, isHls = m.url.contains(".m3u8", true),
            headers = mapOf("User-Agent" to CHROME_UA, "Referer" to m.player, "Origin" to (originOf(m.player) ?: m.player)),
        )
    }

    /** KeepFast: `data-api` → halaman Stella → `window.__LSV` → `/lightserv/edge?h=<hash>&p=<kunci>` → master. */
    private suspend fun keepfastMaster(embed: String, form: Tap2PlayParser.Form?): Master? {
        val api = keepfastApi(embed, form) ?: return null
        val stella = withTimeoutOrNull(10_000) { stellaSrc("$api&bz=1", embed) } ?: return null
        val html = getBody(stella, embed, HTML_ACCEPT) ?: return null
        val origin = originOf(stella) ?: return null
        return Tap2PlayParser.edgeRefs(html).firstNotNullOfOrNull { ref ->
            Tap2PlayParser.edge(getBody(Tap2PlayParser.edgeUrl(origin, ref), "$origin/", timeoutMs = 8_000).orEmpty())
                .firstOrNull { it.endsWith(".m3u8", true) || it.contains(".m3u8?", true) || it.endsWith(".mp4", true) }
        }?.let { Master(it, "$origin/") }
    }

    /** Alamat `data-api` KeepFast: disusun dari form tonton (pola tetap); halaman embed hanya diminta bila form tidak ada. */
    private suspend fun keepfastApi(embed: String, f: Tap2PlayParser.Form?): String? {
        if (f == null || f.kind != "movie" && f.kind != "tv") return embedApi(embed, 10_000)
        return "https://data.keepfast.st/embed/src?type=${f.kind}&id=${f.id}" +
            (if (f.season > 0) "&s=${f.season}" else "") + (if (f.no > 0) "&e=${f.no}" else "")
    }

    /** Vip: halaman Stella `window.CFG` → halaman pemutar `window.CONFIG` → API `&stream_urls` → [plMaster]. */
    private suspend fun vipMaster(embed: String, k: Tap2PlayParser.ParsedKey): Master? {
        val (src, landing) = landing(embed) ?: return null
        val player = absolutize(src, Tap2PlayParser.vsCfg(landing)) ?: return null
        val cfg = Tap2PlayParser.vsConfig(getBody(player, src, HTML_ACCEPT) ?: return null) ?: return null
        return plMaster(if (k.movie) cfg.api else cfg.streamBase + episodeQuery(k), cfg.apiToken, player)
    }

    /** VidAPI: halaman Stella-va `const CONFIG` → API datanya sendiri → [plMaster]. */
    private suspend fun vidapiMaster(embed: String, k: Tap2PlayParser.ParsedKey): Master? {
        val (src, landing) = landing(embed) ?: return null
        val cfg = Tap2PlayParser.vaConfig(landing) ?: return null
        val q = "?tmdb=${cfg.id}&type=" + if (cfg.movie) "movie" else "tv" + episodeQuery(k)
        return plMaster(cfg.apiUrl + q, cfg.apiToken, src)
    }

    private fun episodeQuery(k: Tap2PlayParser.ParsedKey) = "&season=${k.season.coerceAtLeast(1)}&episode=${k.no.coerceAtLeast(1)}"

    /** Awal bersama Vip & VidAPI: embed → `data-api` → halaman Stella (alamat dan isinya). */
    private suspend fun landing(embed: String): Pair<String, String>? {
        val src = stellaSrc(embedApi(embed) ?: return null, embed) ?: return null
        return src to (getBody(src, originOf(embed)?.let { "$it/" } ?: "$base/", HTML_ACCEPT) ?: return null)
    }

    /** Ujung bersama Vip & VidAPI: API `&stream_urls` → `cast_urls` + `gen_token` → token host → master `/pli/…?token=`. */
    private suspend fun plMaster(api: String, apiToken: String, player: String): Master? {
        if (!api.startsWith("http", true)) return null
        val full = if (api.contains("stream_urls", true)) api else "$api&stream_urls"
        val resp = Tap2PlayParser.streamResp(getBody("$full&api_token=$apiToken", player) ?: return null)
        val cast = resp.casts.firstOrNull() ?: return null
        val token = hostToken(originOf(cast) ?: return null, resp.genToken, apiToken, player) ?: return null
        return Tap2PlayParser.pliMaster(cast, token)?.let { Master(it, player) }
    }

    /** Token playlist [host] (`generate.php?api_token=`), diingat di [hostTokens]. */
    private suspend fun hostToken(host: String, genToken: String, apiToken: String, referer: String): String? {
        hostTokens.get(host)?.let { return it }
        return listOf(genToken, apiToken).filter { it.isNotBlank() }.distinct().firstNotNullOfOrNull { at ->
            getBody("$host/generate.php?api_token=$at", referer)?.trim()?.takeIf { it.length > 20 }
        }?.also { hostTokens.put(host, it) }
    }

    /** GET kecil untuk rantai Direct: JSON/HTML polos (UA Chrome + Referer); galat, kosong, atau waktu habis = null. */
    private suspend fun getBody(url: String, referer: String, accept: String = JSON_ACCEPT, timeoutMs: Long = 12_000): String? =
        withTimeoutOrNull(timeoutMs) { DramaPriority.quiet { SourceHttp.get(url, headers(referer, accept)) } }?.takeIf { it.isNotBlank() }

    /** `data-api` di halaman [embed] sebagai alamat lengkap. */
    private suspend fun embedApi(embed: String, timeoutMs: Long = 12_000): String? =
        getBody(embed, "$base/", HTML_ACCEPT, timeoutMs)?.let { absolutize(embed, Tap2PlayParser.embedDataApi(it)) }

    /** Path relatif → absolut terhadap asal [from]; null bila kosong. */
    private fun absolutize(from: String, path: String?): String? {
        val p = path?.trim().orEmpty()
        return if (p.isEmpty() || p.startsWith("http", true)) p.ifEmpty { null } else originOf(from)?.let { "$it/${p.removePrefix("/")}" }
    }

    /** Balasan `data-api` (`{"src":…}`) → halaman Stella; "busy" atau galat jaringan diulang sekali setelah jeda singkat. */
    private suspend fun stellaSrc(api: String, embed: String): String? {
        val h = mapOf("User-Agent" to CHROME_UA, "Accept" to JSON_ACCEPT, "Referer" to embed)
        repeat(2) { attempt ->
            val kf = DramaPriority.quiet { SourceHttp.get(api, h) }?.let(Tap2PlayParser::kf)
            if (kf != null && kf.src.startsWith("http", true)) return kf.src
            if (kf != null && !kf.error.equals("busy", true)) return null
            if (attempt == 0) delay(if (kf == null) 800 else 1_200)
        }
        return null
    }

    private fun originOf(url: String): String? = runCatching {
        val u = java.net.URI(url)
        "${u.scheme}://${u.host}" + if (u.port > 0) ":${u.port}" else ""
    }.getOrNull()

    // ------------------------------------------------------------------------------------------------ cadangan

    /**
     * Server cadangan untuk judul yang dibuka dari sumber Drama lain: cari judulnya (persis, lihat [MovieBoxMatch.strict]) lalu buka
     * episode dengan season dan nomor yang sama. Kosong = tidak ada padanan.
     */
    internal suspend fun backupStreams(ref: DramaBackupRef): List<VideoStream> {
        val r = ref.seasoned()
        val hit = search(r.title, 1).firstOrNull {
            MovieBoxMatch.strict(MbCandidate(it.title, it.sourceKey, it.year, it.type == "Movie", true), r.title, r.year, r.movie)
        } ?: return emptyList()
        val k = Tap2PlayParser.parseKey(hit.sourceKey) ?: return emptyList()
        return getStreams(if (k.movie) hit.sourceKey else Tap2PlayParser.epKeyOf(k.id, r.season.coerceAtLeast(1), r.no))
    }
}
