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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/** Satu berkas subtitle (VTT/SRT) yang dipasang ExoPlayer di samping video; [language] kode ISO (mis. "id"), boleh kosong. */
data class VideoSubtitle(val label: String, val url: String, val language: String = "", val default: Boolean = false)

/**
 * Satu pilihan audio (dub/sulih suara) yang disediakan sumber untuk episode yang sama.
 * [key] = kunci stream khusus audio ini, untuk diminta ulang saat pengguna berpindah audio (dibaca pemutar pada tahap berikutnya).
 */
data class VideoAudio(val label: String, val language: String, val key: String)

/**
 * Satu varian resolusi dari stream yang sama (mis. MP4 360p/480p/720p/1080p milik satu server).
 * Pemutar memuat ulang [url] varian lain di posisi yang sama saat pengguna memilih resolusi (lihat `PlayerHost.playVariant`).
 */
data class VideoVariant(
    val quality: String, val height: Int, val url: String,
    val isHls: Boolean = false, val headers: Map<String, String> = emptyMap(),
)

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
    /** Alamat HLS walau tidak berakhiran `.m3u8` (mis. CDN bertoken `/v/…?t=`): pemutar memasang MIME HLS eksplisit. */
    val isHls: Boolean = false,
    /** Subtitle terpisah (VTT/SRT) yang diteruskan ke ExoPlayer; kosong = hanya subtitle tanam (bila ada). */
    val subtitles: List<VideoSubtitle> = emptyList(),
    /** Pilihan audio alternatif (mis. dub Indonesia/Inggris) untuk episode yang sama; kosong = hanya audio utama stream ini. */
    val audios: List<VideoAudio> = emptyList(),
    /**
     * Varian resolusi lain dari media yang SAMA (stream langsung per resolusi): [url] di atas = varian pertama (tertinggi).
     * Pemutar menampilkan daftar ini di lembar Resolusi tanpa memecahnya jadi beberapa baris server; kosong = satu resolusi / HLS adaptif.
     */
    val variants: List<VideoVariant> = emptyList(),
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

    /**
     * Pencarian 1 halaman untuk cadangan server reguler Anime (judul/seri yang sama di sumber lain). Bawaan: [search].
     * Sumber boleh menimpa bila cadangan reguler tidak perlu memindai tag 18+ (mis. NinoNime 5).
     */
    suspend fun searchRegular(query: String, page: Int): List<Anime> = search(query, page)

    /** True bila judul di [sourceKey] boleh menjadi cadangan reguler (bawaan ya; NinoNime 5 menolak Hentong/Hentai). */
    suspend fun isRegularForBackup(sourceKey: String): Boolean = true

    /**
     * True bila judul di [sourceKey] adalah rilis BD. Bawaan membaca judul/tipe kartu; sumber boleh memeriksa halaman
     * detail bila kartu pencariannya tidak menyebut BD (dipakai isolasi server BD di [RegularBackup]).
     */
    suspend fun isBdForBackup(sourceKey: String, title: String, type: String): Boolean =
        TitleNorm.matchesType("BD", type, title)

    /** Pencarian dengan saringan jenis ("" | TV | Movie | OVA | ONA | Special). */
    suspend fun searchPage(query: String, type: String, page: Int): AnimePage {
        val l = search(query, page).filter { TitleNorm.matchesType(type, it.type, it.title) }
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
        if (type.isNotEmpty()) l = l.filter { TitleNorm.matchesType(type, it.type, it.title) }
        if (status == "on") l = l.filter { it.airing }
        if (status == "done") l = l.filter { !it.airing }
        return AnimePage(l, l.isNotEmpty())
    }

    /** Pembersihan akhir hasil genre (deduplikasi judul + buang 404). Sumber boleh menimpa dengan penyaringnya sendiri. */
    fun cleanGenreResults(items: List<Anime>): List<Anime> =
        com.ninonime.app.data.source.samehadaku.SearchLogic.dedupeByTitle(items, { it.title }, { it.sourceKey }, { if (it.eps != null) 1 else 0 }, { false })

    /** Nilai "kesehatan" kartu hasil cari untuk memilih satu dari judul kembar lintas halaman (lebih tinggi = lebih layak tampil). */
    fun searchRank(a: Anime): Int = 0

    /** Path/kunci kartu yang sudah terbukti mati (404) di sumber ini: disembunyikan dari daftar Cari yang sedang tampil. */
    fun isDeadKey(key: String): Boolean = false

    /** false = kartu daftar/cari sumber ini tidak membawa genre (mis. Anichin): kata kunci + genre dicari lewat arsip genre & kunci daftar lebih dalam. */
    val cardsHaveGenres: Boolean get() = true

    /**
     * Cari/daftar dengan 1-2 genre (irisan), satu "jendela" beberapa halaman server per halaman logis [page], tanpa permintaan per kartu.
     * - Tanpa kata kunci: daftar genre pertama (disaring server), genre kedua diiris lewat genre kartu; kartu tanpa genre -> himpunan kunci daftar
     *   genre itu (di-cache, kedalaman terbatas).
     * - Dengan kata kunci: sumber berkartu-genre -> hasil cari disaring genre; sumber tanpa genre kartu -> arsip genre pertama disaring judulnya.
     * Halaman pertama jendela yang gagal = galat; halaman lain yang gagal (jaringan sesaat) tidak dianggap akhir daftar (next tetap true).
     */
    suspend fun searchGenres(query: String, type: String, status: String, sort: String, genres: List<String>, page: Int): AnimePage {
        val sel = GenreLogic.normalize(genres)
        if (sel.isEmpty()) return searchFiltered(query, type, status, sort, page)
        val q = query.trim()
        val viaArchive = q.isNotEmpty() && !cardsHaveGenres
        val pages = if (viaArchive) GenreLogic.window(page, GenreLogic.ARCHIVE_QUERY_PAGES) else GenreLogic.window(page, sel.size, q.isNotEmpty())
        val failed = java.util.concurrent.atomic.AtomicBoolean(false)
        val parts = coroutineScope {
            pages.map { p ->
                async {
                    try {
                        if (q.isEmpty() || viaArchive) genreListPage(sel[0], type, status, sort, p) else searchFiltered(q, type, status, sort, p)
                    } catch (e: kotlinx.coroutines.CancellationException) { throw e
                    } catch (e: Exception) { if (p == pages.first) throw e; failed.set(true); null }
                }
            }.map { it.await() }
        }
        val ok = parts.filterNotNull()
        var all = ok.flatMap { it.items }.distinctBy { it.sourceKey.ifEmpty { it.id.toString() } }
        if (viaArchive) all = all.filter { GenreLogic.titleMatches(it.title, q) }
        // genre yang belum dijamin server: tanpa kata kunci / lewat arsip, genre pertama sudah disaring server
        val unverified = if (q.isEmpty() || viaArchive) sel.drop(1) else sel
        val keySets = if (unverified.isNotEmpty() && all.any { it.genres.isEmpty() }) unverified.associateWith { genreKeys(it, sort) } else emptyMap()
        val picked = GenreLogic.intersect(all, sel, { it.genres }, { it.sourceKey }, unverified, keySets)
        // halaman terakhir jendela gagal / galat di tengah: belum tentu habis -> biarkan "Muat lagi"
        val next = (parts.last()?.next ?: false) || (failed.get() && ok.lastOrNull()?.next == true)
        return AnimePage(cleanGenreResults(picked), next)
    }

    /** Himpunan [Anime.sourceKey] daftar genre [slug] (urutan [sort]), kedalaman [GenreLogic.KEY_PAGES] / [GenreLogic.KEY_PAGES_CARDLESS], di-cache. */
    private suspend fun genreKeys(slug: String, sort: String): Set<String> {
        val ck = "$sourceId|$slug|$sort"
        GENRE_KEY_CACHE.get(ck)?.let { return it }
        val depth = if (cardsHaveGenres) GenreLogic.KEY_PAGES else GenreLogic.KEY_PAGES_CARDLESS
        val keys = HashSet<String>()
        var complete = true
        var start = 1
        while (start <= depth) {
            val batch = start..minOf(depth, start + GenreLogic.KEY_BATCH - 1)
            val res = coroutineScope {
                batch.map { p ->
                    async {
                        try { genreListPage(slug, "", "", sort, p) }
                        catch (e: kotlinx.coroutines.CancellationException) { throw e }
                        catch (e: Exception) { null }
                    }
                }.map { it.await() }
            }
            res.forEach { r -> r?.items?.forEach { keys += it.sourceKey } }
            if (res.any { it == null }) complete = false
            if (res.any { it != null && (!it.next || it.items.isEmpty()) }) break   // daftar habis
            start = batch.last + 1
        }
        // hasil sebagian karena galat jaringan tidak di-cache (dicoba lagi lain kali)
        if (complete) GENRE_KEY_CACHE.put(ck, keys)
        return keys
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

/** Kunci daftar genre per (sumber, genre, urutan): maks. 48 entri (LRU), umur 10 menit. */
private val GENRE_KEY_CACHE = GenreLogic.TtlLru<String, Set<String>>(48, 600_000)
