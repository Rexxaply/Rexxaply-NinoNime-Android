package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SRC_DRAMA
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.genreToSlug
import com.ninonime.app.data.source.stableId
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import java.util.Locale

/**
 * Pengurai HTML/JSON sumber drama. Fungsi murni: masukan teks, keluaran model aplikasi; tanpa jaringan dan tanpa API Android.
 *
 * ATURAN KELUARAN (berlaku untuk semua fungsi di sini, supaya UI tidak perlu diubah):
 *  - Setiap [Anime] memakai [card]: `category = DRAMA`, `sourceId = "drama"`, `sourceKey` = path/slug judul di sumber, `id = stableId(...)`.
 *  - `type` = "Series" atau "Movie". Film: `eps = 1` dan tepat SATU [EpInfo] (n = 1) di detail.
 *  - Episode series: `n = EpCode.code(season, nomor)` (S2E5 = 2005), `season`/`no` ikut diisi. Judul tanpa season memakai season 0.
 *  - Kunci episode ([EpInfo.key]) bebas bagi sumber, tetapi harus cukup untuk [DramaFetch.streams] (mis. path halaman tonton).
 */
internal object DramaParse {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private const val TMDB_W500 = "https://image.tmdb.org/t/p/w500"
    private const val TMDB_W1280 = "https://image.tmdb.org/t/p/w1280"
    private val TMDB_SIZE = Regex("""(image\.tmdb\.org/t/p/)(w\d+|original)/""")
    private val M3U8_RE = Regex("""https?://[^"'\s<>]+\.m3u8(?:\?[^"'\s<>]*)?""", RegexOption.IGNORE_CASE)
    private val MP4_RE = Regex("""https?://[^"'\s<>]+\.mp4(?:\?[^"'\s<>]*)?""", RegexOption.IGNORE_CASE)
    private val DECOY_HOST_RE = Regex("""test-streams\.mux\.dev|mux\.dev/""", RegexOption.IGNORE_CASE)

    /** Id judul yang stabil dari slug. */
    fun idOf(slug: String): Int = stableId(DramaConfig.ID_OFFSET, slug)

    /** Pembuat item katalog yang memenuhi aturan di atas. [slug] juga menjadi `sourceKey`. */
    fun card(
        slug: String, title: String, cover: String = "", type: String = "Series", year: Int? = null, score: Double? = null,
        genres: List<String> = emptyList(), synopsis: String = "", airing: Boolean = false, eps: Int? = null, duration: String = "",
        backdrop: String = "",
    ) = Anime(
        id = idOf(slug), title = title, cover = cover, score = score, eps = if (type == "Movie") 1 else eps,
        status = if (airing) "Currently Airing" else "Finished Airing", airing = airing, type = type, year = year,
        duration = duration, genres = genres, synopsis = synopsis,
        category = ContentCategory.DRAMA, sourceId = SRC_DRAMA, sourceKey = slug, backdrop = backdrop,
    )

    /** Satu [EpInfo] bersesi: `n` = [EpCode.code]. [aired] ISO ("2025-03-01") atau kosong. */
    fun episode(season: Int, no: Int, title: String, aired: String, key: String) =
        EpInfo(n = EpCode.code(season, no), title = title, aired = aired, filler = false, key = key, season = season, no = no)

    // ------------------------------------------------------------------------------------------------ JSON helpers

    private fun parseObj(raw: String): JsonObject? =
        runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()

    private fun JsonObject.str(k: String): String? =
        (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.intOf(k: String): Int? {
        val p = this[k] as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.intOrNull ?: p.contentOrNull?.toIntOrNull()
    }

    private fun JsonObject.dblOf(k: String): Double? {
        val p = this[k] as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.doubleOrNull ?: p.contentOrNull?.toDoubleOrNull()
    }

    /** Jumlah suara bila sumber memberinya (`voteCount` / `vote_count` / `votes`); null bila tidak ada satu pun. */
    private fun JsonObject.votesOf(): Int? = intOf("voteCount") ?: intOf("vote_count") ?: intOf("votes")

    /** Kunci yang mungkin memuat genre: nama (`genres`), teks tunggal (`genre`), atau ID TMDB (`genre_ids` / `genreIds`). */
    private val GENRE_KEYS = listOf("genres", "genre", "genre_ids", "genreIds", "genreIDs")

    /**
     * Genre dari semua kunci di [GENRE_KEYS]. Elemen bisa berupa objek (`name`/`title`/`label`/`slug`/`id`), string, atau ID angka TMDB
     * (16 = Animation, lewat [DramaScore.genreToken]); nilai teks tunggal dipecah di koma/garis tegak. ID tak dikenal dibuang.
     */
    private fun JsonObject.genresOf(): List<String> {
        val out = LinkedHashSet<String>()
        for (k in GENRE_KEYS) {
            when (val v = this[k]) {
                is JsonArray -> v.forEach { el ->
                    when (el) {
                        is JsonObject -> (el.str("name") ?: el.str("title") ?: el.str("label") ?: el.str("slug") ?: el.str("id"))
                            ?.let { DramaScore.genreToken(it) }?.let { out += it }
                        is JsonPrimitive -> if (el !is JsonNull) el.contentOrNull?.let { DramaScore.genreToken(it) }?.let { out += it }
                        else -> Unit
                    }
                }
                is JsonPrimitive -> if (v !is JsonNull) v.contentOrNull?.let { out += DramaScore.splitGenres(it) }
                else -> Unit
            }
        }
        return out.toList()
    }

    /** true bila kolom jenis/kategori sendiri menyebut animasi/anime (cadangan bila `genres` kosong atau tak terbaca). */
    private fun JsonObject.animeFlag(): Boolean =
        listOf("type", "category", "kind", "subType", "contentCategory").any { k -> str(k)?.let { DramaScore.isAnimeGenre(it) } == true }

    private fun image(path: String?): String {
        if (path.isNullOrBlank()) return ""
        return if (path.startsWith("http://", true) || path.startsWith("https://", true)) path else TMDB_W500 + path
    }

    /** Backdrop horizontal 16:9 (hero layar lebar) dalam ukuran w1280; URL TMDB penuh berukuran lain dinaikkan ke w1280. */
    private fun backdropOf(o: JsonObject): String {
        val path = o.str("backdropPath") ?: o.str("backdrop_path") ?: o.str("backdrop") ?: o.str("backdropUrl")
        if (path.isNullOrBlank()) return ""
        return if (path.startsWith("http://", true) || path.startsWith("https://", true)) TMDB_SIZE.replace(path, "$1w1280/") else TMDB_W1280 + path
    }

    private fun items(root: JsonObject): List<JsonObject> =
        ((root["data"] as? JsonArray) ?: (root["results"] as? JsonArray) ?: (root["items"] as? JsonArray))
            ?.mapNotNull { it as? JsonObject }.orEmpty()

    /** Slug semua kartu di respons daftar `/api/browse` (`data[].slug`); dipakai membuat daftar anime IDLIX untuk dibuang dari rak Top. */
    fun slugs(raw: String): List<String> = parseObj(raw)?.let { items(it) }.orEmpty().mapNotNull { it.str("slug") }

    private fun hasNext(root: JsonObject, got: Int): Boolean {
        val pagination = root["pagination"] as? JsonObject
        if (pagination != null) {
            val page = pagination.intOf("page") ?: 1
            val totalPages = pagination.intOf("totalPages") ?: 0
            return totalPages > page
        }
        // endpoint pencarian hanya memberi `total`; halaman penuh menandakan masih ada halaman berikutnya
        return got >= 24
    }

    private fun page(raw: String, shelf: DramaShelf? = null): AnimePage {
        val root = parseObj(raw) ?: return AnimePage(emptyList(), false)
        val cards = items(root).mapNotNull { card(it, shelf) }
            .distinctBy { it.title.trim().lowercase(Locale.ROOT) }
        return AnimePage(cards, hasNext(root, cards.size))
    }

    private fun card(o: JsonObject, shelf: DramaShelf?): Anime? {
        val rawSlug = o.str("slug") ?: return null
        val title = o.str("title") ?: return null
        val contentType = o.str("contentType")
        val movie = contentType == "movie" || (contentType == null && isMovieShape(o))
        val country = o.str("country")

        if (shelf == DramaShelf.TOP_JAPAN && (movie || country != "JP")) return null
        if (shelf == DramaShelf.TOP_KOREA && (movie || country != "KR")) return null
        if ((shelf == DramaShelf.BOX_MOVIES || shelf == DramaShelf.LATEST_MOVIES) && !movie) return null
        if (shelf == DramaShelf.LATEST_SERIES && movie) return null

        val type = if (movie) "Movie" else "Series"
        val date = o.str("releaseDate") ?: o.str("firstAirDate")
        val year = date?.take(4)?.toIntOrNull()
        val runtime = o.intOf("runtime")
        val genres = o.genresOf().toMutableList()
        // rak Top Jepang/Korea khusus live-action: buang anime/animasi; skor hanya dipakai bila meyakinkan (lihat DramaScore)
        val topShelf = shelf == DramaShelf.TOP_JAPAN || shelf == DramaShelf.TOP_KOREA
        if (topShelf && (DramaScore.hasAnimeGenre(genres) || o.animeFlag())) return null
        val score = o.dblOf("voteAverage").let { if (topShelf) DramaScore.trusted(it, o.votesOf()) else it }
        if (shelf == DramaShelf.TOP_JAPAN && "Jepang" !in genres) genres += "Jepang"
        if (shelf == DramaShelf.TOP_KOREA && "Korea" !in genres) genres += "Korea"

        val eps = o.intOf("numberOfEpisodes")?.takeIf { it > 0 } ?: o.intOf("episodeCount")?.takeIf { it > 0 }
        val statusAiring = o.str("status")?.let { isAiringStatus(it) }
        val airing = if (shelf == DramaShelf.LATEST_SERIES && !movie) statusAiring ?: true else statusAiring == true
        val key = if (movie) "movie/$rawSlug" else "series/$rawSlug"
        return card(
            slug = key, title = title, cover = image(o.str("posterPath") ?: o.str("poster") ?: o.str("cover")), backdrop = backdropOf(o),
            type = type, year = year, score = score, genres = genres.distinct(),
            synopsis = o.str("overview").orEmpty(), airing = airing, eps = eps,
            duration = if (runtime != null && runtime > 0) "$runtime menit" else "",
        )
    }

    private fun isMovieShape(o: JsonObject): Boolean {
        if (o["firstAirDate"] != null || o["seasons"] != null || o["numberOfSeasons"] != null) return false
        return o["runtime"] != null
    }

    private fun isAiringStatus(status: String): Boolean =
        status.contains("returning", true) || status.contains("continuing", true) || status.contains("ongoing", true)

    // ------------------------------------------------------------------------------------------------ daftar, rak, genre

    /**
     * Uraikan halaman daftar/hasil cari.
     * @param html isi halaman daftar (kartu judul).
     * @return [AnimePage]: item dibuat dengan [card]; `next` = masih ada halaman berikutnya.
     */
    fun list(html: String): AnimePage = page(html)

    /**
     * Uraikan teks mentah satu rak Hub Drama ([DramaFetch.section]).
     * @param shelf rak asal teks; menentukan aturan saring di bawah.
     * @param raw HTML/JSON apa adanya.
     * @return [AnimePage]: kartu dibuat dengan [card] (urutan sumber dipertahankan, judul kembar dibuang); `next` = masih ada halaman berikutnya.
     *
     * Aturan per rak:
     *  - [DramaShelf.TRENDING]      : semua jenis (Series & Movie). Item pertama = paling trend (5 teratas jadi banner).
     *  - [DramaShelf.TOP_JAPAN]     : hanya judul asal Jepang. Tulis "Jepang" di `genres` bila sumber memberi negara (dipakai filter genre).
     *  - [DramaShelf.TOP_KOREA]     : hanya judul asal Korea Selatan; tulis "Korea" di `genres` bila ada.
     *  - [DramaShelf.BOX_MOVIES]    : hanya `type = "Movie"` (buang series bila sumber mencampur).
     *  - [DramaShelf.LATEST_SERIES] : hanya `type = "Series"`; `airing = true` bila masih tayang.
     *  - [DramaShelf.LATEST_MOVIES] : hanya `type = "Movie"`.
     * Kartu tanpa judul/slug dilewati (bukan galat); halaman tanpa kartu sama sekali → `AnimePage(emptyList(), false)`.
     */
    fun section(shelf: DramaShelf, raw: String): AnimePage = page(raw, shelf)

    /**
     * Uraikan daftar genre ([DramaFetch.genres]).
     * @param raw teks mentah dari sumber.
     * @return [DramaGenre] urut seperti di sumber, tanpa kembar dan TANPA genre dewasa (`GenreLogic.isAdult`). Kosong = UI memakai daftar bawaan.
     *  `name` harus nama yang juga dikenali [DramaFetch.byGenre] (ubah ke slug sumber di sana bila perlu).
     */
    fun genres(raw: String): List<DramaGenre> {
        val root = parseObj(raw) ?: return emptyList()
        val arr = root["data"] as? JsonArray ?: return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val name = o.str("name") ?: return@mapNotNull null
            val slug = o.str("slug") ?: genreToSlug(name)
            DramaGenre(slug, name)
        }.filterNot { GenreLogic.isAdult(it.slug) || GenreLogic.isAdult(it.name) }
            .distinctBy { it.name.lowercase(Locale.ROOT) }
    }

    // ------------------------------------------------------------------------------------------------ detail & episode

    /**
     * Uraikan halaman detail satu judul.
     * @param html isi halaman detail.
     * @param sourceKey kunci judul (sama dengan `Anime.sourceKey`).
     * @return [ContentDetail]: metadata ([card]) + semua episode lintas season lewat [episode]; film = satu episode n = 1.
     */
    fun detail(html: String, sourceKey: String): ContentDetail {
        val root = parseObj(html) ?: throw ApiError("Detail drama tidak bisa dibaca.")
        val prefixedMovie = sourceKey.startsWith("movie/")
        val prefixedSeries = sourceKey.startsWith("series/")
        val keySlug = sourceKey.substringAfter('/').ifBlank { sourceKey }
        val slug = root.str("slug") ?: keySlug
        val title = root.str("title") ?: slug
        val movie = prefixedMovie || (!prefixedSeries && isMovieShape(root))
        val type = if (movie) "Movie" else "Series"
        val key = if (movie) "movie/$slug" else "series/$slug"
        val date = root.str("releaseDate") ?: root.str("firstAirDate")
        val status = root.str("status").orEmpty()
        val airing = !movie && isAiringStatus(status)
        val contentId = root.str("id").orEmpty()
        val runtime = root.intOf("runtime")

        val detailCard = card(
            slug = key, title = title, cover = image(root.str("posterPath")), backdrop = backdropOf(root), type = type,
            year = date?.take(4)?.toIntOrNull(), score = root.dblOf("voteAverage"), genres = root.genresOf(),
            synopsis = root.str("overview").orEmpty(), airing = airing, eps = root.intOf("numberOfEpisodes")?.takeIf { it > 0 },
            duration = if (runtime != null && runtime > 0) "$runtime menit" else "",
        )
        val episodes = if (movie) {
            listOf(episode(0, 1, title, date.orEmpty(), "movie|$slug|$contentId|1"))
        } else {
            val season = root["defaultSeason"] as? JsonObject
            val seasonNo = season?.intOf("seasonNumber") ?: 0
            seasonEpisodes(season, slug, seasonNo).ifEmpty {
                // judul tanpa season: episode berada langsung di akar respons, pakai season 0
                episodesArray(root["episodes"] as? JsonArray, slug, 0)
            }
        }
        return ContentDetail(detailCard, episodes)
    }

    /**
     * Episode satu season dari respons `/api/series/{slug}/season/{n}`.
     * Dipakai [DramaFetch.detail] untuk melengkapi series multi-season.
     */
    fun seasonEpisodes(raw: String, sourceKey: String, season: Int): List<EpInfo> {
        val root = parseObj(raw) ?: return emptyList()
        val seasonObj = root["season"] as? JsonObject
        val slug = sourceKey.substringAfter('/').ifBlank { sourceKey }
        val no = seasonObj?.intOf("seasonNumber") ?: season
        return seasonEpisodes(seasonObj, slug, no)
    }

    private fun seasonEpisodes(season: JsonObject?, slug: String, seasonNo: Int): List<EpInfo> =
        episodesArray(season?.get("episodes") as? JsonArray, slug, seasonNo)

    private fun episodesArray(arr: JsonArray?, slug: String, seasonNo: Int): List<EpInfo> {
        if (arr == null) return emptyList()
        return arr.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val no = o.intOf("episodeNumber") ?: return@mapNotNull null
            val id = o.str("id").orEmpty()
            val name = o.str("name") ?: "Episode $no"
            episode(seasonNo, no, name, o.str("airDate").orEmpty(), "episode|$slug|$seasonNo|$no|$id")
        }
    }

    // ------------------------------------------------------------------------------------------------ pemutar

    /**
     * Uraikan halaman/respons pemutar menjadi daftar stream.
     * @param html isi halaman tonton atau JSON pemutar.
     * @param episodeKey kunci episode ([EpInfo.key]).
     * @return daftar [VideoStream]: alamat langsung (`isEmbed=false`) untuk ExoPlayer, halaman pemutar web (`isEmbed=true`) sebagai cadangan.
     */
    fun streams(html: String, episodeKey: String): List<VideoStream> {
        val watch = watchUrl(episodeKey)
        val direct = directUrl(html)
        val headers = streamHeaders()

        val out = ArrayList<VideoStream>(2)
        if (direct != null) {
            out += VideoStream("NinoNime 2", "Auto", direct, headers, isEmbed = false, pairUrl = watch.orEmpty(), isHls = direct.contains(".m3u8", true))
        }
        val embed = when {
            direct != null -> watch
            html.trim().startsWith("http://", true) || html.trim().startsWith("https://", true) -> html.trim()
            else -> watch
        }
        if (!embed.isNullOrBlank()) out += VideoStream("NinoNime 2 Web", "Auto", embed, headers, isEmbed = true)
        return out
    }

    private fun watchUrl(key: String): String? {
        val parts = key.split('|')
        val path = when (parts.getOrNull(0)) {
            "movie" -> parts.getOrNull(1)?.takeIf { it.isNotBlank() }?.let { "/movie/$it" }
            "episode" -> {
                val slug = parts.getOrNull(1)?.takeIf { it.isNotBlank() }
                val season = parts.getOrNull(2)?.toIntOrNull()
                val no = parts.getOrNull(3)?.toIntOrNull()
                if (slug != null && season != null && no != null) "/series/$slug/season/$season/episode/$no" else null
            }
            else -> key.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) || it.startsWith("/") }
        } ?: return null
        return if (path.startsWith("http://", true) || path.startsWith("https://", true)) path
        else DramaConfig.currentBase.trimEnd('/') + path
    }

    private fun directUrl(raw: String): String? {
        val text = raw.trim()
        if (text.isEmpty() || text.startsWith("<")) return null
        val exact = text
        if ((M3U8_RE.matches(exact) || MP4_RE.matches(exact)) && !DECOY_HOST_RE.containsMatchIn(exact)) return exact
        val found = M3U8_RE.find(text)?.value ?: MP4_RE.find(text)?.value ?: return null
        return found.takeIf { !DECOY_HOST_RE.containsMatchIn(it) }
    }

    private fun streamHeaders(): Map<String, String> {
        val base = DramaConfig.currentBase.trimEnd('/')
        return buildMap {
            put("User-Agent", SourceHttp.UA)
            if (base.isNotBlank()) {
                put("Referer", "$base/")
                put("Origin", base)
            }
        }
    }
}
