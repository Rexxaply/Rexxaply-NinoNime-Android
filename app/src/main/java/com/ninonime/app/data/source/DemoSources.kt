package com.ninonime.app.data.source

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DITUNDA
import com.ninonime.app.data.Demo
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.GENRE_LIST
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.SRC_DEMO
import com.ninonime.app.data.SRC_DEMO_DONGHUA
import com.ninonime.app.data.SRC_DEMO_MATURE
import com.ninonime.app.data.SRC_JIKAN
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.sortSchedule
import kotlinx.coroutines.delay
import java.time.DayOfWeek

/**
 * Stream uji publik untuk semua sumber demo: Big Buck Bunny (© Blender Foundation, CC BY 3.0).
 * - HLS adaptif (Mux test stream) dan MP4 720p → ExoPlayer (MP4 sekaligus menguji penerusan header).
 * - Halaman embed archive.org → WebView pemutar.
 */
internal object DemoStreams {
    val list = listOf(
        VideoStream("Mux (HLS)", "Otomatis", "https://test-streams.mux.dev/x36xhzz/x36xhzz.m3u8"),
        VideoStream(
            "Google (MP4)", "720p", "https://commondatastorage.googleapis.com/gtv-videos-bucket/sample/BigBuckBunny.mp4",
            headers = mapOf("Referer" to "https://ninokuu.site/", "User-Agent" to SourceHttp.UA),
        ),
        VideoStream(
            "Archive (embed)", "Web", "https://archive.org/embed/BigBuckBunny_124",
            headers = mapOf("Referer" to "https://archive.org/"), isEmbed = true,
        ),
    )
}

/** Kunci episode demo: "sumber|kunciAnime|nomor". */
internal fun demoEpKey(src: String, key: String, n: Int) = "$src|$key|$n"
private fun List<EpInfo>.keyed(src: String, key: String) = map { it.copy(key = demoEpKey(src, key, it.n)) }
private fun idOf(key: String) = key.toIntOrNull() ?: throw com.ninonime.app.data.ApiError("Kunci judul tidak dikenal: $key")
private fun weekFrom(m: Map<Int, List<ScheduleItem>>): Map<DayOfWeek, List<ScheduleItem>> =
    m.filterKeys { it in 0..6 }.mapKeys { (d, _) -> VideoSource.dayOf(d) }

/**
 * Sumber ANIME: katalog dari mesin [AnimeApi] (MyAnimeList; data contoh bila DEMO_DATA), stream masih demo.
 * Menangani item ber-sourceId "demo" dan "jikan".
 */
object DemoAnimeSource : VideoSource {
    override val sourceId = SRC_DEMO
    override val name = "Anime (katalog MyAnimeList · stream demo)"
    override val category = ContentCategory.ANIME
    override val aliases = setOf(SRC_JIKAN)

    override suspend fun getHot() = AnimeApi.hot()
    override suspend fun getLatest(page: Int) = AnimeApi.now(page).items
    override suspend fun latestPage(page: Int) = AnimeApi.now(page)
    override suspend fun getCompleted(page: Int) = AnimeApi.browse(Browse("end"), page).items
    override suspend fun getMovies(page: Int) = AnimeApi.browse(Browse("movie"), page).items
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> {
        val g = GENRE_LIST.firstOrNull { it.name.equals(genre, true) } ?: return emptyList()
        return AnimeApi.browse(Browse("genre", g.id), page).items
    }
    override suspend fun browse(b: Browse, page: Int) = AnimeApi.browse(b, page)
    override suspend fun shelf() = AnimeApi.catalog()
    override suspend fun getSchedule() = weekFrom(AnimeApi.scheduleWeek(false, (0..6).toList()) { _, _ -> })
    override suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit) = AnimeApi.scheduleWeek(force, order, onDay)
    override suspend fun search(query: String, page: Int) = AnimeApi.searchIn(query, "", page).items
    override suspend fun searchPage(query: String, type: String, page: Int) = AnimeApi.searchIn(query, type, page)

    override suspend fun getInfo(sourceKey: String) = AnimeApi.detail(idOf(sourceKey))
    override suspend fun getEpisodes(sourceKey: String) = AnimeApi.episodes(idOf(sourceKey)).keyed(sourceId, sourceKey)
    override suspend fun getDetail(sourceKey: String) = ContentDetail(getInfo(sourceKey), getEpisodes(sourceKey))
    override suspend fun episodeThumbs(sourceKey: String) = AnimeApi.epThumbs(idOf(sourceKey))
    override suspend fun related(sourceKey: String) = AnimeApi.related(idOf(sourceKey))
    override suspend fun getStreams(episodeKey: String) = DemoStreams.list
}

/** Sumber DONGHUA demo (katalog rekaan id 910001+). */
object DemoDonghuaSource : VideoSource {
    override val sourceId = SRC_DEMO_DONGHUA
    override val name = "Donghua (demo)"
    override val category = ContentCategory.DONGHUA

    override suspend fun getHot() = Demo.donghuaAiring().sortedByDescending { it.members }.take(10)
    override suspend fun getLatest(page: Int) = if (page == 1) Demo.donghuaAiring() else emptyList()
    override suspend fun latestPage(page: Int) = AnimePage(getLatest(page), false)
    override suspend fun getCompleted(page: Int) = Demo.browseDonghua(Browse("end"), page).items
    override suspend fun getMovies(page: Int) = Demo.browseDonghua(Browse("movie"), page).items
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> {
        val g = GENRE_LIST.firstOrNull { it.name.equals(genre, true) } ?: return emptyList()
        return Demo.browseDonghua(Browse("genre", g.id), page).items
    }
    override suspend fun browse(b: Browse, page: Int) = Demo.browseDonghua(b, page)
    override suspend fun shelf() = Demo.browseDonghua(Browse("donghua", sort = "upd"), 1).items.take(10)
    override suspend fun getSchedule() = weekFrom(scheduleWeek(false, (0..6).toList()) { _, _ -> })
    /** Sebagian berjam, sebagian tanpa jam → menguji kedua tampilan kartu Jadwal. */
    override suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>> {
        val out = LinkedHashMap<Int, List<ScheduleItem>>()
        for (d in order + DITUNDA) { val l = sortSchedule(Demo.donghuaSchedule(d)); out[d] = l; onDay(d, l) }
        return out
    }
    override suspend fun search(query: String, page: Int) = Demo.searchIn(ContentCategory.DONGHUA, query.trim().take(60), "", page).items
    override suspend fun searchPage(query: String, type: String, page: Int) = Demo.searchIn(ContentCategory.DONGHUA, query.trim().take(60), type, page)

    override suspend fun getInfo(sourceKey: String) = Demo.byId(idOf(sourceKey)) ?: throw com.ninonime.app.data.ApiError("Donghua tidak ditemukan.")
    override suspend fun getEpisodes(sourceKey: String) = Demo.episodes(idOf(sourceKey)).keyed(sourceId, sourceKey)
    override suspend fun getDetail(sourceKey: String) = ContentDetail(getInfo(sourceKey), getEpisodes(sourceKey))
    override suspend fun related(sourceKey: String) = Demo.related(idOf(sourceKey))
    override suspend fun getStreams(episodeKey: String) = DemoStreams.list
}

/**
 * Sumber 18+ demo (judul rekaan tanpa gambar, stream Big Buck Bunny). JANGAN dipanggil langsung:
 * hanya lewat [SourceRegistry], yang menolak semua panggilan selama sakelar 18+ mati (tidak ada permintaan sama sekali).
 */
object DemoMatureSource : VideoSource {
    override val sourceId = SRC_DEMO_MATURE
    override val name = "18+ (demo)"
    override val category = ContentCategory.MATURE

    private suspend fun all(): List<Anime> { delay(200); return MatureMode.DEMO }
    override suspend fun getHot() = all().sortedByDescending { it.members }.take(10)
    override suspend fun getLatest(page: Int) = if (page == 1) all().filter { it.airing }.sortedByDescending { it.from } else emptyList()
    override suspend fun latestPage(page: Int) = AnimePage(getLatest(page), false)
    override suspend fun getCompleted(page: Int) = if (page == 1) all().filter { !it.airing } else emptyList()
    override suspend fun getMovies(page: Int) = if (page == 1) all().filter { it.type == "Movie" } else emptyList()
    override suspend fun getByGenre(genre: String, page: Int) = if (page == 1) all().filter { g -> g.genres.any { it.equals(genre, true) } } else emptyList()
    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()      // 18+ tidak masuk Jadwal
    override suspend fun search(query: String, page: Int): List<Anime> {
        if (page != 1) return emptyList()
        val q = query.trim()
        return all().filter { q.isEmpty() || it.title.contains(q, true) }.sortedByDescending { it.from }
    }

    override suspend fun getInfo(sourceKey: String) = Demo.byId(idOf(sourceKey))?.takeIf { it.category == ContentCategory.MATURE }
        ?: throw com.ninonime.app.data.ApiError("Judul tidak ditemukan.")
    override suspend fun getEpisodes(sourceKey: String) = Demo.episodes(idOf(sourceKey)).keyed(sourceId, sourceKey)
    override suspend fun getDetail(sourceKey: String) = ContentDetail(getInfo(sourceKey), getEpisodes(sourceKey))
    override suspend fun related(sourceKey: String) = Demo.related(idOf(sourceKey))
    override suspend fun getStreams(episodeKey: String) = DemoStreams.list
}
