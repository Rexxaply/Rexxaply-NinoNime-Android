package com.ninonime.app.data.source.drama

import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.SRC_DRAMA
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.DemoStreams
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import kotlinx.coroutines.delay
import java.time.DayOfWeek

/**
 * Sumber kategori DRAMA (seri non-anime & film). Selama [DramaConfig.BASE_URL] kosong memakai [DramaMock]; bila terisi memakai
 * [DramaFetch]/[DramaParse]. Seluruh UI hanya mengenal kontrak [VideoSource], jadi memasang sumber nyata cukup di folder ini.
 * Kunci judul = [Anime.sourceKey]; nomor episode = [com.ninonime.app.data.EpCode].
 */
object DramaSource : VideoSource {
    override val sourceId = SRC_DRAMA
    override val name = "Drama & Film"
    override val category = ContentCategory.DRAMA

    /** true bila sumber nyata terpasang; otomatis mengikuti [DramaConfig.BASE_URL]. */
    val live: Boolean get() = DramaConfig.live

    /**
     * Apakah kategori Drama terbuka penuh (rak Beranda, tab Cari, hasil registri): build DEV atau [DramaConfig.RELEASED].
     * Di `main` (RELEASED = false) Drama hanya teaser "Coming Soon", sekalipun [live]; data contoh tidak pernah bocor ke rilis global.
     */
    val visible: Boolean get() = DramaConfig.open

    /** Jeda kecil di mode contoh supaya tampilan loading ikut teruji. */
    private suspend fun <T> pick(mock: () -> T, real: suspend () -> T): T {
        if (live) return real()
        delay(250)
        return mock()
    }

    private fun slice(all: List<Anime>, page: Int): AnimePage = DramaMock.page(all, page).let { (items, next) -> AnimePage(items, next) }

    override suspend fun getHot(): List<Anime> = pick({ DramaMock.shelf("hot").take(10) }) { DramaFetch.list("hot", 1).items }
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun latestPage(page: Int): AnimePage = pick({ slice(DramaMock.shelf("latest"), page) }) { DramaFetch.list("latest", page) }
    override suspend fun getCompleted(page: Int): List<Anime> = pick({ slice(DramaMock.shelf("completed"), page).items }) { DramaFetch.list("completed", page).items }
    override suspend fun getMovies(page: Int): List<Anime> = pick({ slice(DramaMock.shelf("movies"), page).items }) { DramaFetch.list("movies", page).items }
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> =
        pick({ slice(DramaMock.byGenre(genre), page).items }) { DramaFetch.byGenre(genre, page).items }

    // ------------------------------------------------------------------------------------------------------------ Hub Drama
    /**
     * Satu halaman rak Hub Drama — satu-satunya pintu yang dipakai UI Hub dan grid "Lihat semua" (`drama-<key>`).
     * Mode contoh: [DramaMock.section]; sumber nyata: [DramaFetch.section] → [DramaParse.section]. Film di rak film saja ([DramaShelf.moviesOnly]).
     */
    suspend fun section(shelf: DramaShelf, page: Int = 1): AnimePage =
        pick({ slice(DramaMock.section(shelf), page) }) { DramaParse.section(shelf, DramaFetch.section(shelf, page)) }

    suspend fun trending(page: Int = 1) = section(DramaShelf.TRENDING, page)
    suspend fun topJapan(page: Int = 1) = section(DramaShelf.TOP_JAPAN, page)
    suspend fun topKorea(page: Int = 1) = section(DramaShelf.TOP_KOREA, page)
    suspend fun boxMovies(page: Int = 1) = section(DramaShelf.BOX_MOVIES, page)
    suspend fun latestSeries(page: Int = 1) = section(DramaShelf.LATEST_SERIES, page)
    suspend fun latestMovies(page: Int = 1) = section(DramaShelf.LATEST_MOVIES, page)

    /**
     * Genre untuk "Genre Pilihan" di Hub. Mode contoh atau sumber gagal/kosong → daftar bawaan `GenreLogic.DRAMA` (tanpa genre dewasa).
     * Sumber nyata melengkapi lewat [DramaFetch.genres] → [DramaParse.genres].
     */
    suspend fun genres(): List<DramaGenre> {
        val fallback = com.ninonime.app.data.source.GenreLogic.listFor("drama").map { (slug, name) -> DramaGenre(slug, name) }
        if (!live) return fallback
        return runCatching { DramaParse.genres(DramaFetch.genres()) }.getOrDefault(emptyList())
            .filterNot { com.ninonime.app.data.source.GenreLogic.isAdult(it.slug) || com.ninonime.app.data.source.GenreLogic.isAdult(it.name) }
            .distinctBy { it.name.lowercase() }.ifEmpty { fallback }
    }

    /**
     * Halaman "Lihat semua": `drama-<key>` → rak itu; `drama-genre` → judul bergenre `b.q`; `drama-country` → judul dari negara berkode `b.q`; `drama-search` → hasil cari `b.q`;
     * "drama" (lama) → Series Terbaru. Saringan Status/Skor/Tahun dari filter diterapkan di sini per halaman (sumber contoh/nyata
     * tak perlu mendukungnya); urutan "az"/"score" mengurutkan per halaman, lainnya mengikuti urutan sumber.
     */
    override suspend fun browse(b: com.ninonime.app.data.Browse, page: Int): AnimePage {
        val r = when (b.kind) {
            DramaShelf.GENRE -> pick({ slice(DramaMock.byGenre(b.q), page) }) { DramaFetch.byGenre(b.q, page) }
            DramaShelf.COUNTRY -> pick({ slice(DramaMock.byCountry(b.q), page) }) { DramaFetch.byCountry(b.q, page) }
            DramaShelf.SEARCH -> searchPage(b.q, "", page)
            else -> section(DramaShelf.fromKind(b.kind) ?: DramaShelf.LATEST_SERIES, page)
        }
        val l = r.items.filter { a ->
            (b.status.isEmpty() || (b.status == "on") == a.airing) && (b.minScore <= 0 || (a.score ?: 0.0) >= b.minScore) && (b.year <= 0 || a.year == b.year)
        }
        val sorted = when (b.sort) { "az" -> l.sortedBy { it.title.lowercase() }; "score" -> l.sortedByDescending { it.score ?: 0.0 }; else -> l }
        return AnimePage(sorted, r.next)
    }

    /** Rak Beranda: rilis terbaru dulu. */
    override suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    /** Drama tidak punya jadwal tayang per hari. */
    override suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>> = emptyMap()

    override suspend fun search(query: String, page: Int): List<Anime> = searchPage(query, "", page).items

    /** Pencarian dengan saringan jenis ("" | Series | Movie); kata kosong = daftar terpopuler. */
    override suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val q = query.trim()
        val res = pick({ slice(if (q.isEmpty()) DramaMock.shelf("hot") else DramaMock.search(q), page) }) {
            if (q.isEmpty()) DramaFetch.list("hot", page) else DramaFetch.search(q, page)
        }
        return if (type.isEmpty()) res else AnimePage(res.items.filter { it.type.equals(type, true) }, res.next)
    }

    override suspend fun getDetail(sourceKey: String): ContentDetail =
        pick({ DramaMock.detail(sourceKey) ?: throw ApiError("Judul drama tidak ditemukan.") }) { DramaFetch.detail(sourceKey) }

    /** Stream episode. Mode contoh: video uji publik (Big Buck Bunny, CC BY 3.0); sumber nyata: [DramaFetch.streams]. */
    override suspend fun getStreams(episodeKey: String): List<VideoStream> =
        pick({ DemoStreams.list }) { DramaFetch.streams(episodeKey) }
}
