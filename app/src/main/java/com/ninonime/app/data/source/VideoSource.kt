package com.ninonime.app.data.source

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.DITUNDA
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.GENRE_LIST
import com.ninonime.app.data.ScheduleItem
import java.time.DayOfWeek

/**
 * Satu stream yang bisa diputar.
 * [isEmbed] false = alamat media langsung (MP4/HLS/DASH) untuk ExoPlayer; [headers] diteruskan ke tiap permintaan (Referer, User-Agent, …).
 * [isEmbed] true = halaman pemutar web; dibuka di WebView khusus pemutar dengan [headers] ikut di loadUrl.
 */
data class VideoStream(
    val serverName: String, val quality: String, val url: String,
    val headers: Map<String, String> = emptyMap(), val isEmbed: Boolean = false,
    /** Stream Direct: alamat halaman embed (WEB) asalnya, dipasangkan supaya WEB disembunyikan saat Direct menyala dan jadi cadangan bila Direct gagal. */
    val pairUrl: String = "",
)

/** Info lengkap satu judul dari sumbernya: metadata + daftar episode (dengan [EpInfo.key] untuk [VideoSource.getStreams]). */
data class ContentDetail(val anime: Anime, val episodes: List<EpInfo>)

/**
 * Kontrak seragam semua penyedia konten. Satu sumber = satu [category]; [sourceId] sama dengan [Anime.sourceId] item yang dihasilkannya.
 * Item dari sumber WAJIB mengisi [Anime.sourceId] (dan [Anime.sourceKey] bila kuncinya bukan [Anime.id]).
 *
 * Fungsi inti (wajib) sesuai rencana Tahap 6. Fungsi `open` di bawahnya punya bawaan yang dibangun dari fungsi inti, dan boleh ditimpa
 * sumber yang punya cara lebih tepat (urut/saring di server, halaman berlanjut, jadwal per hari, dll.).
 * Semua fungsi dijalankan dari coroutine; sumber bertanggung jawab atas utas jaringannya sendiri (lihat [SourceHttp]).
 */
interface VideoSource {
    val sourceId: String
    val name: String
    val category: ContentCategory
    /** Id sumber lain yang juga ditangani sumber ini (mis. "jikan" & "demo" untuk katalog Anime). */
    val aliases: Set<String> get() = emptySet()

    suspend fun getHot(): List<Anime>
    suspend fun getLatest(page: Int = 1): List<Anime>
    suspend fun getCompleted(page: Int = 1): List<Anime>
    suspend fun getMovies(page: Int = 1): List<Anime>
    suspend fun getByGenre(genre: String, page: Int = 1): List<Anime>
    suspend fun getSchedule(): Map<DayOfWeek, List<ScheduleItem>>
    suspend fun search(query: String, page: Int = 1): List<Anime>
    suspend fun getDetail(sourceKey: String): ContentDetail
    suspend fun getStreams(episodeKey: String): List<VideoStream>

    // ---------- bawaan yang boleh ditimpa ----------

    /** Rilis terbaru dengan penanda halaman berikutnya (New Update / Musim ini). */
    suspend fun latestPage(page: Int): AnimePage = getLatest(page).let { AnimePage(it, it.isNotEmpty()) }

    /** Rak kategori di Beranda (10 teratas, update terbaru dulu). */
    suspend fun shelf(): List<Anime> = getLatest(1).take(10)

    /** Halaman "Lihat semua" (kategori, genre, tamat, movie) dengan urutan & saringan [b]. */
    suspend fun browse(b: Browse, page: Int): AnimePage {
        val l = when (b.kind) {
            "end" -> getCompleted(page)
            "movie" -> getMovies(page)
            "genre" -> getByGenre(GENRE_LIST.firstOrNull { it.id == b.genre }?.name.orEmpty(), page)
            else -> getLatest(page)
        }
        return AnimePage(l, l.isNotEmpty())
    }

    /** Pencarian dengan saringan jenis ("" | TV | Movie | OVA | ONA | Special). */
    suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val l = search(query, page).filter { type.isEmpty() || it.type.equals(type, true) }
        return AnimePage(l, l.isNotEmpty())
    }

    /**
     * Pencarian/daftar dengan saringan jenis + status penayangan ("" | "on" | "done") + urutan
     * ("update" | "latest" | "popular" | "title" | "titlereverse"). Bawaan: sumber yang tak punya parameter ini memakai [searchPage]
     * lalu menyaring/mengurutkan hasil per halaman di sisi aplikasi.
     */
    suspend fun searchFiltered(query: String, type: String, status: String, sort: String, page: Int): AnimePage {
        val res = searchPage(query, type, page)
        var l = res.items
        if (status == "on") l = l.filter { it.airing }
        if (status == "done") l = l.filter { !it.airing }
        l = when (sort) {
            "title" -> l.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            "titlereverse" -> l.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
            else -> l
        }
        return AnimePage(l, res.next)
    }

    /** Satu halaman daftar per genre ([slug]) + saringan status/jenis/urutan. Bawaan: [getByGenre] disaring di aplikasi; sumber boleh menimpa. */
    suspend fun genreListPage(slug: String, type: String, status: String, sort: String, page: Int): AnimePage {
        var l = getByGenre(slug, page)
        if (type.isNotEmpty()) l = l.filter { it.type.equals(type, true) }
        if (status == "on") l = l.filter { it.airing }
        if (status == "done") l = l.filter { !it.airing }
        return AnimePage(l, l.isNotEmpty())
    }

    /** Pembersihan akhir hasil genre (deduplikasi judul + buang 404). Sumber boleh menimpa dengan penyaringnya sendiri. */
    fun cleanGenreResults(items: List<Anime>): List<Anime> =
        com.ninonime.app.data.source.samehadaku.SearchLogic.dedupeByTitle(items, { it.title }, { it.sourceKey }, { if (it.eps != null) 1 else 0 }, { false })

    /**
     * Cari/daftar dengan 1-2 genre (irisan). Tanpa kata kunci: daftar per genre pertama (server), genre kedua diiris lewat genre kartu
     * (kartu tanpa genre -> kunci daftar genre kedua, di-cache); dengan kata kunci: hasil pencarian disaring genre. Tanpa permintaan per kartu.
     */
    suspend fun searchGenres(query: String, type: String, status: String, sort: String, genres: List<String>, page: Int): AnimePage {
        val sel = com.ninonime.app.data.source.GenreLogic.normalize(genres)
        if (sel.isEmpty()) return searchFiltered(query, type, status, sort, page)
        val q = query.trim()
        val pages = com.ninonime.app.data.source.GenreLogic.window(page, sel.size, q.isNotEmpty())
        val parts = kotlinx.coroutines.coroutineScope {
            pages.map { p ->
                kotlinx.coroutines.async {
                    runCatching { if (q.isEmpty()) genreListPage(sel[0], type, status, sort, p) else searchFiltered(q, type, status, sort, p) }
                        .getOrElse { if (p == pages.first) throw it else AnimePage(emptyList(), false) }
                }
            }.map { it.await() }
        }
        val all = parts.flatMap { it.items }.distinctBy { it.sourceKey.ifEmpty { it.id.toString() } }
        val unverified = if (q.isEmpty()) sel.drop(1) else sel
        val keySets = if (all.any { it.genres.isEmpty() }) unverified.associateWith { genreKeys(it, sort) } else emptyMap()
        val picked = com.ninonime.app.data.source.GenreLogic.intersect(all, sel, { it.genres }, { it.sourceKey }, unverified, keySets)
        return AnimePage(cleanGenreResults(picked), parts.last().next)
    }

    private suspend fun genreKeys(slug: String, sort: String): Set<String> {
        val ck = "$sourceId|$slug"
        GENRE_KEY_CACHE[ck]?.takeIf { System.currentTimeMillis() - it.first < 600_000 }?.let { return it.second }
        val set = kotlinx.coroutines.coroutineScope {
            (1..4).map { p -> kotlinx.coroutines.async { runCatching { genreListPage(slug, "", "", sort, p).items }.getOrDefault(emptyList()) } }
                .flatMap { it.await() }.map { it.sourceKey }.toSet()
        }
        GENRE_KEY_CACHE[ck] = System.currentTimeMillis() to set
        return set
    }

    /**
     * Jadwal seminggu dalam hari WIB 0 (Minggu)..6 + [DITUNDA], hari-hari di [order] dulu; [onDay] dipanggil tiap hari selesai.
     * Bawaan: dari [getSchedule] (hari Senin..Minggu → indeks WIB).
     */
    suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>> {
        val week = getSchedule()
        val out = LinkedHashMap<Int, List<ScheduleItem>>()
        for (d in order) { val l = week[dayOf(d)].orEmpty(); out[d] = l; onDay(d, l) }
        out[DITUNDA] = emptyList(); onDay(DITUNDA, emptyList())
        return out
    }

    /** Metadata saja (Info tampil lebih dulu, episode menyusul). */
    suspend fun getInfo(sourceKey: String): Anime = getDetail(sourceKey).anime
    /** Daftar episode saja. */
    suspend fun getEpisodes(sourceKey: String): List<EpInfo> = getDetail(sourceKey).episodes
    /** Gambar kecil per episode (nomor → URL); kosong = daftar memakai sampul. */
    suspend fun episodeThumbs(sourceKey: String): Map<Int, String> = emptyMap()
    /** Judul terkait (sekategori). */
    suspend fun related(sourceKey: String): List<Anime> = emptyList()

    companion object {
        /** Indeks hari WIB (0 = Minggu) ↔ [DayOfWeek]. */
        fun dayOf(wib: Int): DayOfWeek = if (wib == 0) DayOfWeek.SUNDAY else DayOfWeek.of(wib)
        fun wibOf(d: DayOfWeek): Int = d.value % 7
    }
}

private val GENRE_KEY_CACHE = java.util.concurrent.ConcurrentHashMap<String, Pair<Long, Set<String>>>()
