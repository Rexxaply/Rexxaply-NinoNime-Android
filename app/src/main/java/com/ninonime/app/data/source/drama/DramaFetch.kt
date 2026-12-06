package com.ninonime.app.data.source.drama

import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceHttp.textCapped
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.genreToSlug
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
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
     * Pencarian judul.
     * @param query kata kunci (sudah di-trim, tidak kosong).
     * @param page nomor halaman mulai 1.
     */
    suspend fun search(query: String, page: Int): AnimePage {
        val p = page.coerceAtLeast(1)
        return DramaParse.list(get("/api/search?q=${enc(query.trim())}&page=$p&limit=24&order=popular"))
    }

    /**
     * Metadata + semua episode (lintas season) satu judul.
     * @param sourceKey kunci judul di sumber (`Anime.sourceKey`).
     * @return [ContentDetail]; film = tepat satu episode n = 1.
     */
    suspend fun detail(sourceKey: String): ContentDetail {
        val key = sourceKey.trim()
        if (key.startsWith("movie/")) {
            val slug = key.removePrefix("movie/")
            return DramaParse.detail(get("/api/movies/${enc(slug)}"), "movie/$slug")
        }
        if (key.startsWith("series/")) {
            return seriesDetail(key.removePrefix("series/"))
        }
        // kunci lama tanpa awalan: coba film dulu, lalu series
        val movie = tryGet("/api/movies/${enc(key)}")
        if (movie != null) return DramaParse.detail(movie, "movie/$key")
        return seriesDetail(key)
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
     * Stream satu episode. Direct (ExoPlayer) dicoba lebih dulu lewat [tryDirect]; bila sumber meminta verifikasi
     * Cloudflare (tanpa token) hasilnya halaman tonton (WebView) yang menyelesaikan verifikasi lalu di-sniff ke ExoPlayer.
     * @param episodeKey kunci episode (`EpInfo.key`, atau kunci bentukan [com.ninonime.app.data.source.SourceRegistry.episodeKey]).
     * @return daftar [VideoStream]; kosong bila tidak ada (pemanggil menampilkan pesan).
     */
    suspend fun streams(episodeKey: String): List<VideoStream> {
        DramaConfig.ensureBase()
        val watch = watchPath(episodeKey) ?: throw ApiError("Episode drama tidak dikenali.")
        val url = if (watch.startsWith("http://", true) || watch.startsWith("https://", true)) watch else base + watch
        val embed = DramaParse.streams(url, episodeKey)
        val direct = tryDirect(episodeKey)
        return if (direct == null) embed else listOf(direct) + embed.filterNot { it.url == direct.url }
    }

    /**
     * Coba resolusi stream langsung (ExoPlayer) lewat rangkaian pemutar situs:
     * `play-info` → tunggu `unlockAt` → `session/claim` → `session/redeem` (CDN Pentos) → URL master HLS.
     * Butuh verifikasi Cloudflare Turnstile; bila `play-info` meminta verifikasi (tanpa token), langsung null agar
     * pemanggil memakai halaman tonton (WebView) yang bisa menyelesaikannya. Semua galat → null.
     */
    private suspend fun tryDirect(episodeKey: String): VideoStream? = runCatching {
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
                if (wait in 1L..15_500L) kotlinx.coroutines.delay(wait + 300L)
                var c = claimSession(gate, cookie) ?: return@runCatching null
                var retries = 0
                while (c.str("kind") == "pending" && retries < 3) {
                    val remaining = c.long("remainingMs") ?: 1_000L
                    kotlinx.coroutines.delay(minOf(maxOf(500L, remaining + 200L), 3_000L))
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
            "IDLIX", "Otomatis", master,
            headers = playbackHeaders(master), isEmbed = false, isHls = true,
            subtitles = subtitles(payload, master),
        )
    }.getOrNull()

    /** Klaim sesi lewat `gateToken`; balasan `pending` berarti preroll belum selesai. */
    private suspend fun claimSession(gate: String, cookie: String?): JsonObject? {
        val raw = postJsonWithCookie("/api/watch/session/claim", """{"gateToken":"$gate"}""", cookie) ?: return null
        return runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    /** Tukar [token] di [redeem] (relatif ke situs, atau absolut untuk Pentos) menjadi `{ url, subtitles[] }`. */
    private suspend fun redeem(token: String, redeem: String?, cookie: String?): JsonObject? {
        val raw = redeem.orEmpty()
        val external = raw.startsWith("http://", true) || raw.startsWith("https://", true)
        val url = when {
            external -> raw
            raw.isNotBlank() -> base + (if (raw.startsWith("/api")) "" else "/api") + (if (raw.startsWith("/")) raw else "/$raw")
            else -> "$base/api/watch/session/redeem"
        }
        val text = postJsonWithCookie(url, """{"claim":"$token","mode":"browser"}""", if (external) null else cookie) ?: return null
        return runCatching { json.parseToJsonElement(text) as? JsonObject }.getOrNull()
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

    /** GET play-info sambil menyimpan `Set-Cookie` (token `did` wajib saat claim, cookie lain ikut diteruskan). */
    private suspend fun getWithCookie(path: String): Pair<String, String?>? = runCatching {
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
