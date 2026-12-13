package com.ninonime.app.data.source.drama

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
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.stableId
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import java.net.URLEncoder
import java.time.DayOfWeek
import java.util.Locale

/**
 * Sumber Drama Korea (Drakor) dari KissKH (JSON API), khusus judul berlabel Korea.
 *
 * Katalog/daftar memakai `/api/DramaList/List` dengan `country=2` (Korea); pencarian hasil campur disaring ke Korea lewat
 * detail. Halaman episode memakai kunci `kkey` berumur pendek dari `enc-dec.app/api/enc-kisskh` (dibuat TEPAT sebelum tiap
 * permintaan), lalu video HLS `/api/DramaList/Episode/<id>.png?kkey=` dan subtitle `.srt` `/api/Sub/<id>?kkey=` (bahasa
 * Indonesia dipilih sebagai bawaan). CDN HLS/subtitle bisa diambil tanpa Referer.
 *
 * Judul di sini membawa `sourceId = "kisskh"`, `category = DRAMA`, `sourceKey = <id drama>`; kunci episode =
 * `<id drama>|<id episode>|<nomor>`. Hasilnya digabung ke facade [DramaSource] dan dipakai sebagai server cadangan.
 */
object KissKhSource : VideoSource {
    override val sourceId = "kisskh"
    override val name = "NinoNime DK"
    override val category = ContentCategory.DRAMA

    const val DEFAULT_BASE_URL = "https://kisskh.do"
    private const val ID_OFFSET = SourceRanges.KISSKH
    private const val CHROME_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/137.0.0.0 Safari/537.36"
    private const val ENC_API = "https://enc-dec.app/api/enc-kisskh"
    private const val KOREA = "Korea"
    private const val DIRECT_SERVER = "NinoNime DK"
    private const val WEB_SERVER = "NinoNime DK Web"

    private val base: String get() = RemoteConfig.getUrl("kisskh_base_url", DEFAULT_BASE_URL).trimEnd('/')

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    private val pageCache = GenreLogic.TtlLru<String, AnimePage>(64, 5 * 60_000L)
    private val detailCache = GenreLogic.TtlLru<String, ContentDetail>(64, 12 * 60 * 60_000L)

    private fun headers(referer: String = "$base/"): Map<String, String> = mapOf(
        "User-Agent" to CHROME_UA,
        "Accept" to "application/json, text/plain, */*",
        "Accept-Language" to "id-ID,id;q=0.9,en-US;q=0.8,en;q=0.7",
        "Referer" to referer,
    )

    private fun idOf(dramaId: String): Int = stableId(ID_OFFSET, "kk:$dramaId")

    // ------------------------------------------------------------------------------------------------ Katalog

    private fun cleanTitle(raw: String): String =
        raw.replace(Regex("""\s*\((?:19|20)\d{2}\)\s*$"""), "").trim()

    private fun yearOf(raw: String): Int? =
        Regex("""\((19|20)\d{2}\)""").find(raw)?.value?.filter { it.isDigit() }?.toIntOrNull()

    private fun listUrl(page: Int, type: Int, country: Int, status: Int, order: Int): String =
        "$base/api/DramaList/List?page=${page.coerceAtLeast(1)}&type=$type&sub=3&country=$country&status=$status&order=$order"

    /** (jenis, status, urutan) per rak; negara selalu Korea (2) dan diteruskan [section]. */
    private fun shelfParams(shelf: DramaShelf): Triple<Int, Int, Int> = when (shelf) {
        DramaShelf.TRENDING -> Triple(1, 0, 2)
        DramaShelf.TOP_KOREA -> Triple(1, 0, 1)
        DramaShelf.TOP_JAPAN -> Triple(1, 0, 1)              // daftar Korea; Top Jepang disaring pemanggil
        DramaShelf.BOX_MOVIES -> Triple(2, 0, 2)
        DramaShelf.LATEST_SERIES -> Triple(1, 0, 2)
        DramaShelf.LATEST_MOVIES -> Triple(2, 0, 2)
    }

    private fun card(o: JsonObject, page: Int): Anime? {
        val dramaId = o.str("id") ?: return null
        val rawTitle = o.str("title") ?: return null
        val title = cleanTitle(rawTitle).ifBlank { return null }
        val cover = o.str("thumbnail").orEmpty()
        val total = o.int("episodesCount") ?: 0
        return Anime(
            id = idOf(dramaId), title = title, cover = cover, genres = listOf(KOREA),
            eps = total.takeIf { it > 0 }, status = "Currently Airing", airing = true, type = "Series",
            year = yearOf(rawTitle), category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = dramaId,
        )
    }

    private fun parseList(raw: String, page: Int): AnimePage {
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull() ?: return AnimePage(emptyList(), false)
        val arr = when (root) {
            is JsonArray -> root
            is JsonObject -> root["data"] as? JsonArray
            else -> null
        } ?: return AnimePage(emptyList(), false)
        val items = arr.mapNotNull { (it as? JsonObject)?.let { o -> card(o, page) } }.distinctBy { it.id }
        val total = (root as? JsonObject)?.int("totalCount") ?: 0
        return AnimePage(items, items.isNotEmpty() && page * 10 < total)
    }

    private suspend fun getJson(url: String, referer: String = "$base/"): String {
        try {
            return SourceHttp.get(url, headers(referer))
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: ApiError) {
            throw e
        } catch (e: Exception) {
            throw ApiError("Tidak bisa terhubung ke NinoNime DK. Periksa koneksi internet.")
        }
    }

    private suspend fun page(type: Int, country: Int, status: Int, order: Int, page: Int): AnimePage {
        if (country <= 0) return AnimePage(emptyList(), false)
        val key = "$type|$country|$status|$order|$page"
        pageCache.get(key)?.let { return it }
        val result = parseList(getJson(listUrl(page, type, country, status, order)), page)
        if (result.items.isNotEmpty()) pageCache.put(key, result)
        return result
    }

    override suspend fun getHot(): List<Anime> = page(1, 2, 0, 2, 1).items.take(10)
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun latestPage(page: Int): AnimePage = page(1, 2, 0, 2, page)
    override suspend fun getCompleted(page: Int): List<Anime> = page(1, 2, 1, 2, page).items
    override suspend fun getMovies(page: Int): List<Anime> = page(2, 2, 0, 2, page).items

    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genrePage(genre, page).items

    suspend fun genrePage(genre: String, page: Int): AnimePage {
        val g = genre.trim().lowercase(Locale.ROOT)
        return when {
            g.isEmpty() || g == KOREA.lowercase() -> page(1, 2, 0, 1, page)
            g.contains("movie") || g.contains("film") -> page(2, 2, 0, 2, page)
            else -> page(1, 2, 0, 2, page)
        }
    }

    suspend fun section(shelf: DramaShelf, page: Int): AnimePage {
        val (type, status, order) = shelfParams(shelf)
        return page(type, 2, status, order, page)
    }

    /** Daftar dari satu negara ISO-2; hanya Korea yang didukung (selain itu kosong tanpa permintaan). */
    suspend fun byCountry(code: String, page: Int): AnimePage {
        val c = DramaCountries.clean(code) ?: return AnimePage(emptyList(), false)
        return if (c == "KR") page(1, 2, 0, 1, page) else AnimePage(emptyList(), false)
    }

    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    // ------------------------------------------------------------------------------------------------ Pencarian

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        if (q.isEmpty()) return latestPage(page)
        val raw = getJson("$base/api/DramaList/Search?q=${URLEncoder.encode(q, "UTF-8")}&page=${page.coerceAtLeast(1)}")
        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull()
        val arr = when (root) {
            is JsonArray -> root
            is JsonObject -> root["data"] as? JsonArray
            else -> null
        } ?: return AnimePage(emptyList(), false)
        val cards = arr.mapNotNull { (it as? JsonObject)?.let { o -> card(o, page) } }.distinctBy { it.id }
        // Hasil pencarian mencampur negara: saring ke Korea lewat detail (paralel, dibatasi). Detail yang gagal dimuat
        // TIDAK dibuang — judul (mis. Drakor lama seperti "Blind") harus tetap bisa ditemukan sebagai cadangan.
        val korean = coroutineScope {
            cards.take(24).map { a -> async { a to runCatching { getDetail(a.sourceKey) }.getOrNull()?.anime } }.map { it.await() }
        }.filter { pair -> pair.second?.let { isKorea(it.genres) } ?: true }.map { pair -> pair.second ?: pair.first }
        val typed = if (type.isBlank()) korean else korean.filter { it.type.equals(type, true) }
        return AnimePage(typed, false)
    }

    private fun isKorea(genres: List<String>) = genres.any { it.equals(KOREA, true) }

    // ------------------------------------------------------------------------------------------------ Detail

    override suspend fun getDetail(sourceKey: String): ContentDetail {
        val dramaId = sourceKey.trim().substringAfterLast('|').ifBlank { return missing() }
        detailCache.get(dramaId)?.let { return it }
        val raw = getJson("$base/api/DramaList/Drama/$dramaId?isq=false")
        val root = runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull() ?: return missing()
        val rawTitle = root.str("title") ?: return missing()
        val title = cleanTitle(rawTitle).ifBlank { return missing() }
        val country = root.str("country").orEmpty()
        val type = if (root.str("type")?.contains("Movie", true) == true) "Movie" else "Series"
        val status = root.str("status").orEmpty()
        // Negara/asal dipakai, bukan hanya label genre: KissKH menulis "South Korea"/"Korea" yang berbeda-beda;
        // negara kosong dianggap Korea (daftar sumber memang country=2).
        val isKr = country.isBlank() || country.contains("korea", true)
        val genres = buildList {
            if (isKr) add(KOREA)
            if (!isKr && country.isNotBlank()) add(country)
        }
        val episodes = (root["episodes"] as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val epId = o.str("id") ?: return@mapNotNull null
            val no = o.epNo("number") ?: 0
            if (no <= 0) return@mapNotNull null
            EpInfo(
                n = EpCode.code(0, no), title = "Episode $no", aired = "", filler = false,
                key = "$dramaId|$epId|$no", season = 0, no = no,
            )
        }.distinctBy { it.n }.sortedBy { it.n }
        val effective = episodes.ifEmpty { listOf(EpInfo(n = 1, title = title, aired = "", filler = false, key = "$dramaId|0|1", season = 0, no = 1)) }
        val anime = Anime(
            id = idOf(dramaId), title = title, cover = root.str("thumbnail").orEmpty(), score = null,
            eps = effective.size, status = status.ifBlank { "Currently Airing" }, airing = !status.contains("complete", true),
            type = type, year = yearOf(rawTitle), genres = genres, synopsis = root.str("description").orEmpty(),
            category = ContentCategory.DRAMA, sourceId = sourceId, sourceKey = dramaId,
        )
        val detail = ContentDetail(anime.copy(eps = if (type == "Series") effective.size else 1), effective)
        detailCache.put(dramaId, detail)
        return detail
    }

    private fun missing(): Nothing = throw ApiError("Judul drama ini tidak ditemukan di NinoNime DK.")

    override suspend fun getEpisodes(sourceKey: String): List<EpInfo> = getDetail(sourceKey).episodes

    override suspend fun related(sourceKey: String): List<Anime> = runCatching {
        val key = getDetail(sourceKey).anime.title.split(' ').take(2).joinToString(" ")
        search(key, 1).filter { it.sourceKey != sourceKey }.take(10)
    }.getOrDefault(emptyList())

    // ------------------------------------------------------------------------------------------------ Pemutar

    private suspend fun kkey(epId: String, type: String): String? = runCatching {
        val raw = SourceHttp.get("$ENC_API?text=${URLEncoder.encode(epId, "UTF-8")}&type=$type", headers())
        val root = json.parseToJsonElement(raw) as? JsonObject ?: return@runCatching null
        root.str("result")
    }.getOrNull()

    override suspend fun getStreams(episodeKey: String): List<VideoStream> {
        val parts = episodeKey.split('|')
        val dramaId = parts.getOrNull(0)?.trim().orEmpty()
        val epId = parts.getOrNull(1)?.trim().orEmpty()
        val epNo = parts.getOrNull(2)?.toIntOrNull() ?: 1
        val embeds = if (dramaId.isNotBlank()) listOf(embedUrl(dramaId, epNo)) else emptyList()
        if (epId.isBlank() || epId == "0") return embeds.map { web(it) }
        val (vidKey, subKey) = coroutineScope {
            val v = async { kkey(epId, "vid") }
            val s = async { kkey(epId, "sub") }
            v.await() to s.await()
        }
        val video = if (vidKey.isNullOrBlank()) null else runCatching {
            val raw = SourceHttp.get("$base/api/DramaList/Episode/$epId.png?kkey=$vidKey", headers())
            (json.parseToJsonElement(raw) as? JsonObject)?.str("Video")
        }.getOrNull()
        if (video.isNullOrBlank() || !video.startsWith("http", true)) return embeds.map { web(it) }
        val subs = if (subKey.isNullOrBlank()) emptyList() else subtitles(epId, subKey)
        // `Video` adalah berkas MP4 biasa di R2, bukan playlist: menandainya `isHls` membuat ExoPlayer memakai pengurai HLS
        // untuk XML playlist pada berkas MP4 → galat → server Direct dibuang `failover` (hanya WebView tersisa). Tanda HLS
        // hanya dipasang bila URL memang `.m3u8`.
        return listOf(
            VideoStream(
                serverName = DIRECT_SERVER, quality = "Auto", url = video,
                headers = mapOf("User-Agent" to CHROME_UA, "Referer" to "$base/"),
                isEmbed = false, isHls = video.contains(".m3u8", true), subtitles = subs,
                pairUrl = embeds.firstOrNull().orEmpty(),
            ),
        ) + embeds.map { web(it) }
    }

    private suspend fun subtitles(epId: String, subKey: String): List<VideoSubtitle> = runCatching {
        val raw = SourceHttp.get("$base/api/Sub/$epId?kkey=$subKey", headers())
        (json.parseToJsonElement(raw) as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val src = o.str("src") ?: return@mapNotNull null
            val land = o.str("land")?.lowercase(Locale.ROOT).orEmpty()
            if (land != "id" && land != "in") return@mapNotNull null
            VideoSubtitle(label = "Indonesia", url = src, language = "id", default = true)
        }.distinctBy { it.url }
    }.getOrDefault(emptyList())

    private fun embedUrl(dramaId: String, no: Int): String = "$base/Drama/$dramaId/Episode/$no?ep=$dramaId"

    private fun web(url: String) = VideoStream(WEB_SERVER, "Web", url, headers("$base/"), isEmbed = true)

    /**
     * Stream cadangan untuk episode sumber Drama lain: cari judul → kandidat terbaik → episode sama → stream Direct.
     * Pencarian TIDAK dijaga label genre Korea (metadata Moviebox/Idlix seperti "Blind" sering tanpa tag itu); kecocokan
     * judul + tahun/jenis dari [MovieBoxMatch] yang menentukan. Halaman WebView KissKH tetap dikembalikan bila `kkey` gagal,
     * supaya server DK tidak hilang sama sekali dari lembar pilihan.
     */
    suspend fun backupStreams(episodeKey: String): List<VideoStream> {
        val ref = DramaBackupRefs.of(episodeKey) ?: run {
            DramaBackupLog.step("dk", episodeKey, "penanda judul tak dikenali")
            return emptyList()
        }
        val hits = SourceRanges.searchQueries(ref.title).take(2)
            .map { q -> runCatching { search(q, 1) }.getOrDefault(emptyList()) }
            .firstOrNull { it.isNotEmpty() }
        if (hits.isNullOrEmpty()) {
            DramaBackupLog.step("dk", episodeKey, "pencarian \"${ref.title}\" kosong/gagal")
            return emptyList()
        }
        val sameType = hits.filter { (it.type == "Movie") == ref.movie }.ifEmpty { hits }
        val best = sameType
            .mapNotNull { a -> MovieBoxMatch.score(MbCandidate(a.title, a.sourceKey, a.year, a.type == "Movie", true), ref.title, "", ref.year, ref.movie).takeIf { it > 0 }?.let { it to a } }
            .maxByOrNull { it.first }?.second
        if (best == null) {
            DramaBackupLog.step("dk", episodeKey, "tidak ada kandidat cocok dari ${hits.size} hasil")
            return emptyList()
        }
        val detail = runCatching { getDetail(best.sourceKey) }.getOrNull() ?: run {
            DramaBackupLog.step("dk", episodeKey, "detail \"${best.title}\" gagal")
            return emptyList()
        }
        val idx = DramaBackupRefs.episodeIndex(detail.episodes, ref, { it.season }, { it.no }) ?: run {
            DramaBackupLog.step("dk", episodeKey, "episode S${ref.season}E${ref.no} tidak ada (${detail.episodes.size} episode)")
            return emptyList()
        }
        val all = runCatching { getStreams(detail.episodes[idx].key) }.getOrDefault(emptyList())
        val direct = all.filter { !it.isEmbed }
        val web = all.filter { it.isEmbed }.take(1)
        if (direct.isEmpty()) DramaBackupLog.step("dk", episodeKey, "kkey/stream langsung gagal, hanya ${web.size} WebView")
        val out = direct + web
        DramaBackupLog.items("dk", episodeKey, out)
        return out
    }

    private fun JsonObject.str(key: String): String? =
        (this[key] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }

    private fun JsonObject.int(key: String): Int? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.intOrNull ?: p.contentOrNull?.toIntOrNull()
    }

    /**
     * Nomor episode: KissKH menulisnya sebagai pecahan JSON (`16.0`), jadi [intOrNull] gagal dan seluruh daftar episode
     * rontok kalau hanya `toIntOrNull()`. Int biasa tetap diterima.
     */
    private fun JsonObject.epNo(key: String): Int? {
        val p = this[key] as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.intOrNull ?: p.contentOrNull?.toDoubleOrNull()?.toInt()
    }
}
