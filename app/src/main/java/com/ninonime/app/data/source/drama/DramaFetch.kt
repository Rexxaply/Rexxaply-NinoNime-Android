package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceHttp.textCapped
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.genreToSlug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder

/**
 * Lapisan jaringan sumber drama (dipanggil [DramaSource] hanya bila [DramaConfig.live]). Semua alamat dibangun dari [DramaConfig.BASE_URL],
 * permintaan lewat `SourceHttp` (DNS-over-HTTPS, timeout aman), lalu hasilnya diserahkan ke [DramaParse]. Semua fungsi `suspend`: jalankan
 * jaringan di `Dispatchers.IO` dan lempar [ApiError] dengan pesan Indonesia yang ramah bila gagal.
 *
 * Sumber memakai API JSON same-origin (bukan mengurai HTML): `/api/browse`, `/api/movies`, `/api/series`, `/api/search`,
 * `/api/genres`, dan `/api/series/{slug}/season/{n}`. Pemutar memakai halaman tonton (WebView) karena stream langsung dijaga
 * verifikasi Cloudflare Turnstile yang hanya bisa diselesaikan di browser.
 */
internal object DramaFetch {
    private val base: String get() = DramaConfig.currentBase.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private suspend fun headers(): Map<String, String> = buildMap {
        val b = DramaConfig.ensureBase().trimEnd('/')
        put("Accept", "application/json, text/plain, */*")
        if (b.isNotBlank()) {
            put("Referer", "$b/")
            put("Origin", b)
        }
    }

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        try {
            SourceHttp.get(DramaConfig.ensureBase().trimEnd('/') + path, headers())
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ApiError) {
            val message = when {
                e.status == 404 -> "Judul drama tidak ditemukan."
                e.status > 0 -> "Gagal memuat data drama (HTTP ${e.status})."
                else -> e.message ?: "Gagal memuat data drama."
            }
            throw ApiError(message, e.status)
        } catch (e: Exception) {
            throw ApiError("Tidak bisa terhubung ke sumber drama. Periksa koneksi internet.")
        }
    }

    private suspend fun tryGet(path: String): String? = try { get(path) } catch (e: ApiError) { null }

    private fun enc(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JsonObject.int(key: String): Int? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.intOrNull ?: p.contentOrNull?.toIntOrNull()
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.long(key: String): Long? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.toLongOrNull()

    /**
     * Daftar judul sebuah rak.
     * @param kind "hot" (populer), "latest" (rilis terbaru), "completed" (tamat), atau "movies" (film).
     * @param page nomor halaman mulai 1.
     * @return halaman judul ([DramaParse.card]) dan penanda `next`.
     */
    suspend fun list(kind: String, page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        val path = when (kind) {
            "hot" -> "/api/browse?page=$p&limit=36&sort=popular"
            "latest" -> "/api/browse?page=$p&limit=36&sort=latest"
            "completed" -> "/api/series?page=$p&limit=36&sort=rating"
            "movies" -> "/api/movies?page=$p&limit=36&sort=createdAt"
            else -> "/api/browse?page=$p&limit=36&sort=latest"
        }
        return DramaParse.list(get(path))
    }

    /**
     * Mentah satu rak Hub Drama (dan grid "Lihat semua"-nya). Kembalikan teks apa adanya (HTML atau JSON); penguraian di [DramaParse.section].
     * Satu permintaan per panggilan; jangan memuat halaman berikutnya diam-diam (hemat data).
     *
     * Alamat yang diharapkan per rak (sesuaikan dengan sumber, semua dari [DramaConfig.BASE_URL]):
     *  - [DramaShelf.TRENDING]      : daftar populer/trending minggu ini. Hub memakai 5 teratas untuk banner, grid memakai semuanya.
     *  - [DramaShelf.TOP_JAPAN]     : daftar drama negara Jepang, urut skor/rating tertinggi.
     *  - [DramaShelf.TOP_KOREA]     : daftar drama negara Korea Selatan, urut skor/rating tertinggi.
     *  - [DramaShelf.BOX_MOVIES]    : daftar FILM terpopuler/terlaris (hanya film).
     *  - [DramaShelf.LATEST_SERIES] : daftar SERIES urut rilis/update terbaru.
     *  - [DramaShelf.LATEST_MOVIES] : daftar FILM urut rilis terbaru.
     * Bila sumber tak punya halaman khusus untuk satu rak, ambil daftar terdekat (mis. filter negara/jenis) dan biarkan [DramaParse.section]
     * menyaring; jangan mengubah kontrak.
     *
     * @param shelf rak yang diminta.
     * @param page nomor halaman mulai 1.
     * @return teks mentah halaman/respons.
     * @throws com.ninonime.app.data.ApiError pesan Indonesia yang ramah bila jaringan/sumber gagal (UI menyembunyikan rak yang gagal).
     */
    suspend fun section(shelf: DramaShelf, page: Int): String {
        val p = page.coerceAtLeast(1)
        val path = when (shelf) {
            DramaShelf.TRENDING -> "/api/browse?page=$p&limit=36&sort=popular"
            DramaShelf.TOP_JAPAN -> "/api/browse?page=$p&limit=36&sort=rating&country=JP"
            DramaShelf.TOP_KOREA -> "/api/browse?page=$p&limit=36&sort=rating&country=KR"
            DramaShelf.BOX_MOVIES -> "/api/movies?page=$p&limit=36&sort=popular"
            DramaShelf.LATEST_SERIES -> "/api/series?page=$p&limit=36&sort=createdAt"
            DramaShelf.LATEST_MOVIES -> "/api/movies?page=$p&limit=36&sort=createdAt"
        }
        return get(path)
    }

    /**
     * Slug judul bergenre animasi di negara [country] ("JP"/"KR"), satu halaman 36 judul dari `/api/browse?genre=animation&country=`.
     * Kartu IDLIX tidak membawa genre, jadi daftar inilah yang dipakai membuang anime dari rak Top Drama ([DramaAnimeSet]).
     */
    suspend fun animeSlugs(country: String, page: Int): List<String> =
        DramaParse.slugs(get("/api/browse?page=${page.coerceAtLeast(1)}&limit=36&sort=popular&genre=animation&country=$country"))

    /**
     * Mentah daftar genre untuk "Genre Pilihan" di Hub Drama. Satu permintaan; hasilnya di-cache selama sesi oleh UI.
     * @return teks mentah halaman/respons yang memuat genre (mis. menu genre di beranda sumber); penguraian di [DramaParse.genres].
     * @throws com.ninonime.app.data.ApiError bila gagal; [DramaSource.genres] lalu memakai daftar bawaan `GenreLogic.DRAMA`.
     */
    suspend fun genres(): String = get("/api/genres")

    /**
     * Daftar per genre.
     * @param genre nama genre tampil (mis. "Drama", "Thriller"); ubah ke slug sumber bila perlu.
     * @param page nomor halaman mulai 1.
     */
    suspend fun byGenre(genre: String, page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        val slug = genreToSlug(genre)
        val path = if (slug.isBlank()) "/api/browse?page=$p&limit=36&sort=latest"
        else "/api/browse?page=$p&limit=36&sort=latest&genre=$slug"
        return DramaParse.list(get(path))
    }

    /**
     * Daftar film & drama per negara asal (filter `country=` di `/api/browse`, sama dengan rak Top Jepang/Korea), terpopuler dulu.
     *
     * IDLIX tidak punya katalog untuk semua negara (mis. `ID`/Indonesia kosong). Bila halaman dari IDLIX kosong, daftar diambil
     * dari katalog MovieBox untuk negara yang sama ([MovieBoxFetch.countryPage]) — item tetap ber-`sourceKey` MovieBox sehingga
     * detail & pemutarannya memakai alur MovieBox biasa.
     *
     * @param code kode ISO-2 (mis. "KR"); kode tidak valid ditolak sebelum permintaan dikirim.
     * @param page nomor halaman mulai 1 (paginasi dari sumber, sama dengan genre).
     */
    suspend fun byCountry(code: String, page: Int): AnimePage = coroutineScope {
        val c = DramaCountries.clean(code) ?: throw ApiError("Negara tidak dikenal.")
        val p = page.coerceAtLeast(1)
        // MovieBox dimulai BERSAMAAN dengan IDLIX (IDLIX kosong untuk banyak negara, mis. ID; menunggunya dulu hanya menambah waktu).
        // Bila IDLIX berisi, permintaan MovieBox dibatalkan. MovieBox tidak boleh menahan tampilan bila lambat.
        val movieBoxDef = async { withTimeoutOrNull(7_000) { runCatching { MovieBoxFetch.countryPage(c, p) }.getOrNull() } }
        val idlix = runCatching { DramaParse.list(get("/api/browse?page=$p&limit=36&sort=popular&country=$c")) }
        val idlixPage = idlix.getOrNull()
        if (idlixPage != null && idlixPage.items.isNotEmpty()) {
            movieBoxDef.cancel()
            return@coroutineScope idlixPage
        }
        // galat MovieBox tidak menggagalkan halaman IDLIX yang memang kosong
        val movieBox = movieBoxDef.await()
        if (movieBox != null && movieBox.items.isNotEmpty()) return@coroutineScope movieBox
        idlixPage ?: throw (idlix.exceptionOrNull() ?: ApiError("Gagal memuat data drama."))
    }

    /**
     * Pencarian judul dari IDLIX saja (tanpa gabungan MovieBox; dipakai juga oleh cadangan MovieBox → IDLIX).
     * @param query kata kunci (sudah di-trim, tidak kosong).
     * @param page nomor halaman mulai 1.
     */
    suspend fun searchIdlix(query: String, page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        return DramaParse.list(get("/api/search?q=${enc(query.trim())}&page=$p&limit=24&order=popular"))
    }

    /**
     * Pencarian judul: IDLIX dan MovieBox berjalan paralel lalu hasilnya digabung. Judul yang ada di keduanya tampil satu
     * kartu (entri IDLIX diprioritaskan); judul eksklusif MovieBox tetap tampil dengan kunci `mb:<detailPath>`.
     *
     * @param query kata kunci (sudah di-trim, tidak kosong).
     * @param page nomor halaman mulai 1.
     */
    suspend fun search(query: String, page: Int): AnimePage = coroutineScope {
        val p = page.coerceAtLeast(1)
        val idlixDef = async { runCatching { searchIdlix(query, p) } }
        // hasil tambahan MovieBox tidak boleh menahan daftar Cari bila layanannya lambat
        val movieBoxDef = async { withTimeoutOrNull(6_000) { runCatching { MovieBoxFetch.searchPage(query, p) }.getOrNull() } }
        val idlixRes = idlixDef.await()
        val movieBox = movieBoxDef.await()
        val idlix = idlixRes.getOrNull()
        if (idlix == null && movieBox == null) throw idlixRes.exceptionOrNull() ?: ApiError("Pencarian drama gagal.")

        val out = ArrayList<Anime>()
        val seen = HashSet<String>()
        idlix?.items?.forEach { a ->
            val k = MovieBoxMatch.norm(a.title)
            if (k.isEmpty() || seen.add(k)) out += a
            val alt = MovieBoxMatch.norm(a.alt)
            if (alt.isNotEmpty()) seen += alt
        }
        movieBox?.items?.let { m ->
            MovieBoxMatch.cleanIndices(m.map { it.title }).forEach { i ->
                val a = m[i]
                val k = MovieBoxMatch.norm(a.title)
                if (k.isEmpty() || seen.add(k)) out += a
            }
        }
        AnimePage(out, idlix?.next == true || (idlix == null && movieBox?.next == true))
    }

    /**
     * Metadata + semua episode (lintas season) satu judul.
     * @param sourceKey kunci judul di sumber (`Anime.sourceKey`).
     * @return [ContentDetail]; film = tepat satu episode n = 1.
     */
    suspend fun detail(sourceKey: String): ContentDetail {
        val key = sourceKey.trim()
        if (key.startsWith(MovieBoxFetch.KEY_PREFIX)) {
            val detailPath = key.removePrefix(MovieBoxFetch.KEY_PREFIX).trim()
            if (detailPath.isEmpty()) throw ApiError("Judul MovieBox tidak dikenali.")
            val parsed = MovieBoxFetch.detail(detailPath)
            rememberTitle(parsed)
            return parsed
        }
        val parsed = when {
            key.startsWith("movie/") -> DramaParse.detail(get("/api/movies/${enc(key.removePrefix("movie/"))}"), key)
            key.startsWith("series/") -> seriesDetail(key.removePrefix("series/"))
            else -> {
                // kunci lama tanpa awalan: coba film dulu, lalu series
                val movie = tryGet("/api/movies/${enc(key)}")
                if (movie != null) DramaParse.detail(movie, "movie/$key") else seriesDetail(key)
            }
        }
        rememberTitle(parsed)
        return parsed
    }

    /** Simpan judul/tahun/jenis untuk pencarian MovieBox saat episode diputar (kontrak stream hanya membawa kunci). */
    private fun rememberTitle(d: ContentDetail) {
        DramaTitles.put(d.anime.sourceKey, d.anime.title, d.anime.year, d.anime.type == "Movie")
    }

    private suspend fun seriesDetail(slug: String): ContentDetail {
        val raw = get("/api/series/${enc(slug)}")
        val parsed = DramaParse.detail(raw, "series/$slug")
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return parsed
        val defaultSeason = (root["defaultSeason"] as? JsonObject)?.int("seasonNumber")
        val seasonNumbers = (root["seasons"] as? JsonArray)?.mapNotNull { el ->
            ((el as? JsonObject)?.get("seasonNumber") as? JsonPrimitive)?.let { p ->
                if (p is JsonNull) null else p.intOrNull ?: p.contentOrNull?.toIntOrNull()
            }
        }?.filter { it > 0 }?.distinct().orEmpty()
        // defaultSeason sudah dibawa DramaParse.detail; ambil season lain (atau semua bila default kosong)
        val missing = seasonNumbers.filter { it != defaultSeason || parsed.episodes.isEmpty() }
        if (missing.isEmpty()) return parsed
        val extra = missing.flatMap { s ->
            DramaParse.seasonEpisodes(get("/api/series/${enc(slug)}/season/$s"), "series/$slug", s)
        }
        return parsed.copy(episodes = (parsed.episodes + extra).distinctBy { it.n }.sortedBy { it.n })
    }

    /**
     * Stream satu episode. Untuk judul IDLIX, MovieBox dicoba lebih dulu (anggaran 7 detik); berhasil → stream MovieBox di
     * depan dan halaman tonton IDLIX tetap disertakan sebagai cadangan. Kosong/VIP/timeout → jalur IDLIX seperti biasa
     * (`tryDirect` → halaman tonton). Untuk judul eksklusif MovieBox (`mb:`), MovieBox dicoba lalu cadangan IDLIX.
     * @param episodeKey kunci episode (`EpInfo.key`, atau kunci bentukan [com.ninonime.app.data.source.SourceRegistry.episodeKey]).
     * @return daftar [VideoStream]; kosong bila tidak ada (pemanggil menampilkan pesan).
     */
    suspend fun streams(episodeKey: String): List<VideoStream> {
        if (episodeKey.startsWith(MovieBoxFetch.KEY_PREFIX) ||
            (episodeKey.startsWith("mb") && episodeKey.contains('|'))
        ) {
            return movieBoxStreams(episodeKey)
        }
        DramaConfig.ensureBase()
        return coroutineScope {
            // halaman tonton IDLIX diambil sambil MovieBox dicoba; galatnya tidak boleh membatalkan jalur MovieBox
            val embedDef = async { runCatching { embedStreams(episodeKey) } }
            val movieBox = withTimeoutOrNull(7_000) {
                runCatching { MovieBoxFetch.streamsForIdlix(episodeKey, DramaTitles.ofKey(episodeKey)) }.getOrNull()
            }.orEmpty()
            // MovieBox berhasil: jangan tunggu jalur langsung IDLIX (bisa sampai 9 detik); halaman tonton tetap jadi cadangan
            if (movieBox.isNotEmpty()) movieBox + embedDef.await().getOrDefault(emptyList())
            else directFirst(episodeKey, embedDef.await().getOrElse { throw it })
        }
    }

    /** Direct IDLIX lebih dulu, lalu halaman tonton; dipakai jalur tanpa MovieBox. */
    private suspend fun directFirst(episodeKey: String, embed: List<VideoStream>): List<VideoStream> {
        val direct = tryDirect(episodeKey)
        return if (direct == null) embed else listOf(direct) + embed.filterNot { it.url == direct.url }
    }

    /** Halaman tonton IDLIX sebagai stream embed (WebView). */
    private fun embedStreams(episodeKey: String): List<VideoStream> {
        val watch = watchPath(episodeKey) ?: throw ApiError("Episode drama tidak dikenali.")
        val url = if (watch.startsWith("http://", true) || watch.startsWith("https://", true)) watch else base + watch
        return DramaParse.streams(url, episodeKey)
    }

    /** Judul eksklusif MovieBox: stream MovieBox, dan bila kosong/VIP → cari padanan di IDLIX lalu pakai jalur IDLIX. */
    private suspend fun movieBoxStreams(episodeKey: String): List<VideoStream> {
        val first = withTimeoutOrNull(7_000) { runCatching { MovieBoxFetch.streamsFor(episodeKey) } }
        val own = first?.getOrNull().orEmpty()
        if (own.isNotEmpty()) return own
        // alasan MovieBox gagal (mis. "MovieBox: Server play menolak (HTTP 403, …)") dipertahankan: bila cadangan IDLIX juga kosong, itu yang tampil
        val why = first?.exceptionOrNull()?.takeIf { it is ApiError }?.message ?: if (first == null) "MovieBox: waktu habis" else null
        val fallback = movieBoxIdlixFallback(episodeKey)
        if (fallback.isEmpty() && why != null) throw ApiError(why)
        return fallback
    }

    private suspend fun movieBoxIdlixFallback(episodeKey: String): List<VideoStream> {
        val meta = MovieBoxFetch.metaOf(episodeKey) ?: return emptyList()
        val parts = episodeKey.split('|')
        val season = when (parts.getOrNull(0)) {
            "mbep" -> parts.getOrNull(3)?.toIntOrNull() ?: 0
            "mbaudio" -> parts.getOrNull(5)?.toIntOrNull() ?: 0
            else -> 0
        }
        val no = when (parts.getOrNull(0)) {
            "mbep" -> parts.getOrNull(4)?.toIntOrNull() ?: 1
            "mbaudio" -> parts.getOrNull(6)?.toIntOrNull() ?: 1
            else -> 1
        }
        return idlixStreams(meta, season, no)
    }

    /** Server IDLIX untuk judul yang dibuka dari sumber Drama lain; kosong = tidak ada padanan. */
    suspend fun backupStreams(ref: DramaBackupRef): List<VideoStream> {
        val r = ref.seasoned()
        return idlixStreams(DramaTitles.Meta(r.title, r.year, r.movie), if (r.movie) r.season else r.season.coerceAtLeast(1), r.no)
    }

    private suspend fun idlixStreams(meta: DramaTitles.Meta, season: Int, no: Int): List<VideoStream> {
        val idlixKey = withTimeoutOrNull(10_000) { runCatching { idlixFallback(meta, season, no) }.getOrNull() } ?: return emptyList()
        return withTimeoutOrNull(14_000) {
            runCatching {
                val embed = embedStreams(idlixKey)
                directFirst(idlixKey, embed)
            }.getOrNull()
        }.orEmpty()
    }

    /** Cari judul yang sama di IDLIX (judul + tahun, jenis sama) dan kembalikan kunci episode padanannya. */
    private suspend fun idlixFallback(meta: DramaTitles.Meta, season: Int, no: Int): String? {
        val candidates = searchIdlix(meta.title, 1).items
            .sortedByDescending { if (meta.year != null && it.year == meta.year) 1 else 0 }
        for (c in candidates.take(12)) {
            val movie = c.type == "Movie"
            if (movie != meta.movie) continue
            if (!MovieBoxMatch.sameTitle(meta.title, c.title) && !MovieBoxMatch.sameTitle(meta.title, c.alt)) continue
            if (meta.year != null && c.year != null && kotlin.math.abs(meta.year - c.year) > 1) continue
            val d = runCatching { detail(c.sourceKey) }.getOrNull() ?: continue
            if (d.episodes.isEmpty()) continue
            val hit = if (movie) d.episodes.minByOrNull { it.no } else d.episodes.firstOrNull { it.season == season && it.no == no }
            if (hit != null) return hit.key
        }
        return null
    }

    /**
     * Coba resolusi stream langsung (ExoPlayer) lewat rangkaian pemutar situs:
     * `play-info` → tunggu `unlockAt` → `session/claim` → `session/redeem` (CDN Pentos) → URL master HLS.
     * Butuh verifikasi Cloudflare Turnstile; bila `play-info` meminta verifikasi (tanpa token) atau preroll-nya masih
     * > 6 detik, langsung null agar pemanggil memakai halaman tonton (WebView) yang bisa menyelesaikannya.
     * Batas tiap langkah 5 detik dan total 9 detik supaya pemutar tidak menggantung menunggu jalur yang kemungkinan gagal.
     * Semua galat → null.
     */
    private suspend fun tryDirect(episodeKey: String): VideoStream? = withTimeoutOrNull(9_000) {
        runCatching {
            DramaConfig.ensureBase()
            val (kind, id) = playTarget(episodeKey) ?: return@runCatching null
            val infoRaw = getWithCookie("/api/watch/play-info/$kind/${enc(id)}") ?: return@runCatching null
            val info = json.parseToJsonElement(infoRaw.first) as? JsonObject ?: return@runCatching null
            // tamu tanpa token Turnstile selalu ditolak saat claim: serahkan ke halaman tonton (WebView)
            if (info["verification"] is JsonObject) return@runCatching null

            val cookie = infoRaw.second
            val claim = when (info.str("kind")) {
                "gate" -> {
                    val gate = info.str("gateToken") ?: return@runCatching null
                    val wait = (info.long("unlockAt") ?: 0L) - (info.long("serverNow") ?: 0L)
                    // preroll panjang (biasanya 15 detik): jalur langsung tak sepadan, WebView memutar praroll sambil menunggu
                    if (wait > 6_000L) return@runCatching null
                    if (wait in 1L..6_000L) kotlinx.coroutines.delay(wait + 200L)
                    var c = claimSession(gate, cookie) ?: return@runCatching null
                    var retries = 0
                    while (c.str("kind") == "pending" && retries < 2) {
                        val remaining = c.long("remainingMs") ?: 1_000L
                        kotlinx.coroutines.delay(minOf(maxOf(400L, remaining + 200L), 2_000L))
                        c = claimSession(gate, cookie) ?: return@runCatching null
                        retries++
                    }
                    c
                }
                "pentos" -> info
                else -> null
            } ?: return@runCatching null

            val token = claim.str("claim") ?: return@runCatching null
            val redeemPath = claim.str("redeemUrl")
            var data = redeem(token, redeemPath, cookie)
            // redeem situs kadang tidak mengembalikan URL: tanya endpoint Pentos langsung
            if (data?.str("url") == null && redeemPath?.contains("majorplay.net") != true) {
                data = redeem(token, "https://e2e.majorplay.net/api/play", null) ?: data
            }
            val master = data?.str("url") ?: return@runCatching null
            if (!master.startsWith("https://", true) || !master.contains("/v/")) return@runCatching null
            val payload = data ?: return@runCatching null

            StreamSessions.register(
                master = master,
                claim = token,
                redeemUrl = redeemPath,
                renewalToken = claim.str("renewalToken"),
                progressToken = claim.str("progressToken"),
                userAgent = SourceHttp.UA,
                cookie = cookie,
            )
            VideoStream(
                "NinoNime 2", "Otomatis", master,
                headers = playbackHeaders(master), isEmbed = false, isHls = true,
                subtitles = subtitles(payload, master),
            )
        }.getOrNull()
    }

    /** Klaim sesi lewat `gateToken`; balasan `pending` berarti preroll belum selesai. Dibatasi 5 detik. */
    private suspend fun claimSession(gate: String, cookie: String?): JsonObject? = withTimeoutOrNull(5_000) {
        val raw = postJsonWithCookie("/api/watch/session/claim", """{"gateToken":"$gate"}""", cookie) ?: return@withTimeoutOrNull null
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    /** Tukar [token] di [redeem] (relatif ke situs, atau absolut untuk Pentos) menjadi `{ url, subtitles[] }`. Dibatasi 5 detik. */
    private suspend fun redeem(token: String, redeem: String?, cookie: String?): JsonObject? = withTimeoutOrNull(5_000) {
        val raw = redeem.orEmpty()
        val external = raw.startsWith("http://", true) || raw.startsWith("https://", true)
        val url = when {
            external -> raw
            raw.isNotBlank() -> base + (if (raw.startsWith("/api")) "" else "/api") + (if (raw.startsWith("/")) raw else "/$raw")
            else -> "$base/api/watch/session/redeem"
        }
        val text = postJsonWithCookie(url, """{"claim":"$token","mode":"browser"}""", if (external) null else cookie) ?: return@withTimeoutOrNull null
        runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
    }

    /** Daftar subtitle dari balasan redeem (`subtitles[] = { label, lang, path }`), alamat relatif diselesaikan terhadap [master]. */
    private fun subtitles(obj: JsonObject, master: String): List<VideoSubtitle> {
        val arr = obj["subtitles"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val sub = el as? JsonObject ?: return@mapNotNull null
            val path = sub.str("path") ?: return@mapNotNull null
            val label = sub.str("label") ?: sub.str("lang") ?: return@mapNotNull null
            val url = if (path.startsWith("http://", true) || path.startsWith("https://", true)) path
            else runCatching { java.net.URI(master).resolve(path).toString() }.getOrNull() ?: return@mapNotNull null
            VideoSubtitle(label, url, sub.str("lang").orEmpty())
        }
    }

    private fun playTarget(episodeKey: String): Pair<String, String>? {
        val parts = episodeKey.split('|')
        return when (parts.getOrNull(0)) {
            "movie" -> parts.getOrNull(2)?.takeIf { it.isNotBlank() }?.let { "movie" to it }
            "episode" -> parts.getOrNull(4)?.takeIf { it.isNotBlank() }?.let { "episode" to it }
            else -> null
        }
    }

    private fun playbackHeaders(master: String): Map<String, String> = buildMap {
        put("User-Agent", SourceHttp.UA)
        put("Accept", "*/*")
        put("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
        runCatching { java.net.URI(master) }.getOrNull()?.let { uri ->
            val origin = "${uri.scheme}://${uri.host}"
            put("Referer", "$origin/")
            put("Origin", origin)
        }
        put("Sec-Fetch-Dest", "empty")
        put("Sec-Fetch-Mode", "cors")
        put("Sec-Fetch-Site", "cross-site")
    }

    /** GET play-info sambil menyimpan `Set-Cookie` (token `did` wajib saat claim, cookie lain ikut diteruskan). Dibatasi 5 detik. */
    private suspend fun getWithCookie(path: String): Pair<String, String?>? = withTimeoutOrNull(5_000) {
        runCatching {
            val origin = DramaConfig.ensureBase().trimEnd('/')
            withContext(Dispatchers.IO) {
                val req = okhttp3.Request.Builder().url(origin + path)
                    .header("User-Agent", SourceHttp.UA)
                    .header("Accept", "application/json, text/plain, */*")
                    .header("Referer", "$origin/").header("Origin", origin)
                    .build()
                SourceHttp.await(SourceHttp.client.newCall(req)) { r ->
                    if (!r.isSuccessful) throw ApiError("Gagal memuat info pemutar.", r.code)
                    val cookie = r.headers("Set-Cookie")
                        .mapNotNull { it.substringBefore(';').trim().takeIf { c -> c.contains('=') } }
                        .joinToString("; ").takeIf { it.isNotBlank() }
                    r.textCapped() to cookie
                }
            }
        }.getOrNull()
    }

    private suspend fun postJsonWithCookie(url: String, json: String, cookie: String?): String? = runCatching {
        val origin = DramaConfig.ensureBase().trimEnd('/')
        val headers = buildMap {
            put("Referer", "$origin/")
            put("Origin", origin)
            if (!cookie.isNullOrBlank()) put("Cookie", cookie)
        }
        SourceHttp.postJson(url, json, headers)
    }.getOrNull()

    private fun watchPath(episodeKey: String): String? {
        val parts = episodeKey.split('|')
        return when (parts.getOrNull(0)) {
            "movie" -> parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { "/movie/$it" }
            "episode" -> {
                val slug = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                val season = parts.getOrNull(2)?.toIntOrNull()
                val no = parts.getOrNull(3)?.toIntOrNull()
                if (slug != null && season != null && no != null) "/series/$slug/season/$season/episode/$no" else null
            }
            else -> episodeKey.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) || it.startsWith("/") }
        }
    }
}
