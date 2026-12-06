package com.ninonime.app.data.source.drama

import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoStream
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
    private val base: String get() = DramaConfig.BASE_URL.trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private fun headers(): Map<String, String> = buildMap {
        put("Accept", "application/json, text/plain, */*")
        if (base.isNotBlank()) {
            put("Referer", "$base/")
            put("Origin", base)
        }
    }

    private suspend fun get(path: String): String = withContext(Dispatchers.IO) {
        try {
            SourceHttp.get(base + path, headers())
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
     * Stream satu episode.
     * @param episodeKey kunci episode (`EpInfo.key`, atau kunci bentukan [com.ninonime.app.data.source.SourceRegistry.episodeKey]).
     * @return daftar [VideoStream]; kosong bila tidak ada (pemanggil menampilkan pesan).
     */
    suspend fun streams(episodeKey: String): List<VideoStream> {
        val watch = watchPath(episodeKey) ?: throw ApiError("Episode drama tidak dikenali.")
        val url = if (watch.startsWith("http://", true) || watch.startsWith("https://", true)) watch else base + watch
        return DramaParse.streams(url, episodeKey)
    }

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
