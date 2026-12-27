package com.ninonime.app.data.source.drama

import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SRC_DRAMA
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.DemoStreams
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.tap2play.Tap2PlaySource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.DayOfWeek
import java.util.Locale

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

    /** Batas waktu pengambilan stream cadangan BlurayUFR (rantai panjang: cari → detail → episode → iframe → dekripsi). */
    private const val BLURAY_TIMEOUT_MS = 15_000L
    /** Batas waktu server cadangan VIP (cari lewat API → detail → halaman episode → dekripsi/hybrid). */
    private const val VIP_TIMEOUT_MS = 13_000L
    /** Batas waktu gabung episode cadangan di halaman Detail (tidak boleh menahan lama pembukaan detail). */
    private const val DETAIL_BACKUP_TIMEOUT_MS = 4_500L
    /** Batas waktu server cadangan DK (cari → detail → kkey → HLS). */
    private const val DK_TIMEOUT_MS = 10_000L
    /** Batas waktu server NinoNime Play (Tap2Play) sebagai susulan. */
    private const val TP_STREAM_TIMEOUT_MS = 16_000L
    /** Batas waktu MovieBox sebagai susulan (lebih longgar dari [MOVIEBOX_FIRST_MS]: video sudah jalan). */
    private const val MOVIEBOX_TIMEOUT_MS = 12_000L
    /** Batas waktu membaca judul dari kunci episode bila data judulnya belum lengkap. */
    private const val REF_TIMEOUT_MS = 6_000L
    /** Batas waktu BlurayUFR sebagai sumber sekunder untuk DAFTAR (rak, genre, negara, cari): lewat ini, hasil IDLIX/MovieBox tampil tanpanya. */
    private const val LIST_TIMEOUT_MS = 4_500L
    /** Batas waktu tiap sumber pelengkap, sedikit di bawah [LIST_TIMEOUT_MS] yang membatasi keseluruhannya. */
    private const val EXTRA_TIMEOUT_MS = 4_200L
    /** Umur hasil cadangan BlurayUFR di [backupCache] (dibuka ulang / pindah server tidak mengulang rantai permintaan). */
    private const val BACKUP_TTL_MS = 60_000L
    /** Batas waktu IDLIX (sumber utama Drama & Film) untuk SATU halaman daftar; lewat ini Tap2Play, yang sudah jalan paralel, menggantikannya. */
    private const val IDLIX_LIST_TIMEOUT_MS = 6_000L
    /** Batas waktu Tap2Play sebagai cadangan dan pelengkap daftar (dihitung sejak keduanya mulai). */
    private const val TP_LIST_TIMEOUT_MS = 9_000L

    /** Penanda bahwa sebuah halaman terpaksa memakai Tap2Play: disimpan sebentar saja supaya IDLIX segera dipakai lagi. */
    private class Origin { @Volatile var backup = false }

    /** IDLIX dulu, dilengkapi Tap2Play di belakang; Tap2Play menggantikan bila IDLIX bermasalah ([DramaPriority.complemented], diuji di jvm-tests). */
    private suspend fun idlixList(idlix: suspend () -> List<Anime>, tp: suspend () -> List<Anime>): List<Anime> =
        DramaPriority.complemented(IDLIX_LIST_TIMEOUT_MS, MERGE_WAIT_MS, { it.isEmpty() }, idlix, { tpInTime(tp) }, ::mergeBluray)

    /** Satu permintaan Tap2Play untuk satu halaman, dipakai bersama sebagai cadangan dan pelengkap (tidak pernah diminta dua kali). */
    private class Tp(val page: suspend () -> AnimePage) {
        /** Tidak sempat atau gagal melengkapi: daftarnya hanya disimpan singkat. */
        @Volatile var missing = false
    }

    private fun sharedTp(tp: suspend () -> AnimePage): suspend () -> AnimePage {
        val job = bgScope.async { tpInTime(tp) }
        return { job.await() }
    }

    /** IDLIX, atau halaman Tap2Play yang sama ([tp]) bila IDLIX kosong, gagal, atau lewat waktu ([DramaPriority.catalog]). */
    private suspend fun idlixPage(idlix: suspend () -> AnimePage, tp: Tp, origin: Origin = Origin()): AnimePage =
        DramaPriority.catalog(IDLIX_LIST_TIMEOUT_MS, { it.items.isEmpty() }, idlix) { origin.backup = true; tp.page() }

    private suspend fun <T> tpInTime(tp: suspend () -> T): T =
        withTimeoutOrNull(TP_LIST_TIMEOUT_MS) { tp() } ?: throw ApiError("Sumber Drama & Film sedang lambat. Coba lagi.")

    /** Cache memori halaman daftar: lengkap (semua sumber menjawab) 5 menit; sebagian (pelengkap terlambat/gagal, atau IDLIX diganti Tap2Play) 1 menit. */
    private const val PAGE_TTL_MS = 5 * 60_000L
    private const val PARTIAL_TTL_MS = 60_000L
    private const val GENRES_TTL_MS = 10 * 60_000L
    private val pageCache = GenreLogic.TtlLru<String, AnimePage>(64, PAGE_TTL_MS)
    private val partialCache = GenreLogic.TtlLru<String, AnimePage>(64, PARTIAL_TTL_MS)
    private val genreListCache = GenreLogic.TtlLru<String, List<DramaGenre>>(1, GENRES_TTL_MS)

    /** Kosongkan cache daftar (tarik-untuk-segarkan di Hub). */
    fun invalidateCache() { pageCache.clear(); partialCache.clear(); genreListCache.clear() }

    /** BlurayUFR sebagai sumber Drama kedua (kosong/gagal/lambat = null, bukan galat, karena sumber utama tetap tampil). */
    private suspend fun bluray(block: suspend () -> AnimePage): AnimePage? =
        withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { block() }.getOrNull() }

    /** Gabung hasil sumber tambahan (Tap2Play, BlurayUFR, VIP, DK) paralel & toleran galat; urutan gabung tetap mengutamakan sumber utama. */
    private suspend fun extras(
        tp: Tp,
        bluray: suspend () -> AnimePage, vip: suspend () -> AnimePage, dk: suspend () -> AnimePage,
    ): AnimePage = coroutineScope {
        // batas per sumber: satu yang macet tidak ikut membuang hasil yang lain
        listOf(tp.page, bluray, vip, dk).map { f -> async { withTimeoutOrNull(EXTRA_TIMEOUT_MS) { runCatching { f() }.getOrNull() } } }.awaitAll()
            .also { tp.missing = it.first() == null }.filterNotNull().fold(AnimePage(emptyList(), false)) { acc, p -> mergePages(acc, p) }
    }

    /** Paling lama hasil utama (IDLIX) menunggu BlurayUFR; sisanya berjalan di latar belakang dan menyempurnakan cache. */
    private const val MERGE_WAIT_MS = 1_200L
    /** Paling lama menunggu daftar anime IDLIX (paralel dengan daftar Top); lewat ini rak tampil tanpa saringan itu. */
    private const val ANIME_WAIT_MS = 2_500L
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Hasil gabungan + penanda [complete]: false bila BlurayUFR terlambat/gagal (hasil sementara, cache pendek). */
    private class Merged(val page: AnimePage, val complete: Boolean)

    /**
     * Gabung hasil sumber utama Drama (IDLIX + MovieBox) dengan pelengkapnya (Tap2Play, BlurayUFR, VIP, DK): judul yang sama (dinormalisasi [MovieBoxMatch.norm])
     * hanya tampil sekali dengan entri utama diutamakan; item pelengkap yang judulnya belum ada di kedua sumber utama ditambahkan
     * DI BELAKANG (tanpa diselang-seling) supaya katalog/pencarian tetap mengutamakan sumber utama.
     */
    private fun mergeBluray(primary: List<Anime>, extra: List<Anime>): List<Anime> {
        if (extra.isEmpty()) return primary
        if (primary.isEmpty()) return extra
        val seen = HashSet<String>()
        val ids = HashSet<Int>()          // judul yang sama persis asalnya (Tap2Play sebagai cadangan sekaligus pelengkap) tidak boleh dobel
        primary.forEach { a -> ids += a.id; MovieBoxMatch.norm(a.title).takeIf { it.isNotEmpty() }?.let { seen += it } }
        val fresh = extra.filter { a ->
            val k = MovieBoxMatch.norm(a.title)
            ids.add(a.id) && (k.isEmpty() || seen.add(k))
        }
        return if (fresh.isEmpty()) primary else primary + fresh
    }

    private fun mergePages(primary: AnimePage, extra: AnimePage?): AnimePage =
        if (extra == null || extra.items.isEmpty()) primary
        else AnimePage(mergeBluray(primary.items, extra.items), primary.next || extra.next)

    /**
     * Jalankan sumber utama dan BlurayUFR PARALEL; sumber utama tidak pernah menunggu BlurayUFR lebih lama dari [LIST_TIMEOUT_MS]
     * (dihitung sejak keduanya mulai). Di mode contoh tidak ada permintaan tambahan.
     */
    private suspend fun mergedFull(primary: suspend (Tp) -> AnimePage, tp: suspend () -> AnimePage, extra: suspend (Tp) -> AnimePage): Merged {
        if (!live) return Merged(primary(Tp { throw ApiError("Mode contoh") }), true)
        return coroutineScope {
            val shared = Tp(sharedTp(tp))
            val b = async { bluray { extra(shared) } }
            val p = primary(shared)
            val e = b.await()
            Merged(mergePages(p, e), e != null)
        }
    }

    /**
     * Stale-while-revalidate untuk daftar: cache → langsung. Selain itu sumber utama dan BlurayUFR jalan paralel; hasil utama tampil begitu
     * selesai (menunggu BlurayUFR paling lama [MERGE_WAIT_MS] sejak mulai). Bila BlurayUFR belum selesai, hasil utama dikembalikan DULU dan
     * BlurayUFR dilanjutkan di [bgScope]: begitu selesai, hasil gabungan menggantikan isi cache (dipakai pembukaan berikutnya).
     * Sumber utama gagal/kosong → BlurayUFR jadi cadangan (ditunggu sampai [LIST_TIMEOUT_MS]). [ok] false = jangan simpan di cache.
     */
    private suspend fun swr(
        key: String, ok: () -> Boolean = { true }, mock: () -> AnimePage, idlix: suspend () -> AnimePage, tp: suspend () -> AnimePage,
        extra: suspend (Tp) -> AnimePage,
    ): AnimePage = pick(mock) { swrRaw(key, ok, idlix, tp, extra) }.let { it.copy(items = DramaCovers.dress(it.items)) }

    private suspend fun swrRaw(
        key: String, ok: () -> Boolean, idlix: suspend () -> AnimePage, tp: suspend () -> AnimePage, extra: suspend (Tp) -> AnimePage,
    ): AnimePage {
        (pageCache.get(key) ?: partialCache.get(key))?.let { return it }
        val t0 = System.currentTimeMillis()
        val shared = Tp(sharedTp(tp)); val origin = Origin()
        val b = bgScope.async { bluray { extra(shared) } }
        val pr = runCatching { idlixPage(idlix, shared, origin) }
        // halaman dari Tap2Play (IDLIX sedang bermasalah) atau tanpa pelengkapnya hanya disimpan singkat
        fun save(x: AnimePage) = (if (origin.backup || shared.missing) partialCache else pageCache).put(key, x)
        pr.exceptionOrNull()?.let { if (it is CancellationException) { b.cancel(); throw it } }
        val p = pr.getOrNull()
        if (p == null || p.items.isEmpty()) {
            val e = b.await()
            if (e != null && e.items.isNotEmpty()) { if (ok()) partialCache.put(key, e); return e }
            return p ?: throw pr.exceptionOrNull()!!
        }
        val left = (MERGE_WAIT_MS - (System.currentTimeMillis() - t0)).coerceAtLeast(1L)
        val e = withTimeoutOrNull(left) { b.await() }
        if (e != null) {
            val m = mergePages(p, e)
            if (ok()) save(m)
            return m
        }
        if (ok()) partialCache.put(key, p)
        bgScope.launch {
            val late = runCatching { b.await() }.getOrNull() ?: return@launch
            if (late.items.isNotEmpty() && ok()) save(mergePages(p, late))
        }
        return p
    }

    private suspend fun merged(primary: suspend (Tp) -> AnimePage, tp: suspend () -> AnimePage, extra: suspend (Tp) -> AnimePage): AnimePage =
        mergedFull(primary, tp, extra).page

    override suspend fun getHot(): List<Anime> = pick({ DramaMock.shelf("hot").take(10) }) {
        idlixList({ DramaFetch.list("hot", 1).items }, { Tap2PlaySource.getHot() })
    }
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun latestPage(page: Int): AnimePage = swr("latest|$page",
        mock = { slice(DramaMock.shelf("latest"), page) },
        idlix = { DramaFetch.list("latest", page) },
        tp = { Tap2PlaySource.latestPage(page) },
        extra = { t -> extras(t, { BlurayUfrSource.latestPage(page) }, { VipDramaSource.latestPage(page) }, { KissKhSource.latestPage(page) }) })
    override suspend fun getCompleted(page: Int): List<Anime> = pick({ slice(DramaMock.shelf("completed"), page).items }) {
        idlixList({ DramaFetch.list("completed", page).items }, { Tap2PlaySource.getCompleted(page) })
    }
    override suspend fun getMovies(page: Int): List<Anime> = pick({ slice(DramaMock.shelf("movies"), page).items }) {
        idlixList({ DramaFetch.list("movies", page).items }, { Tap2PlaySource.getMovies(page) })
    }
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genreResults(genre, page).items

    private suspend fun genreResults(genre: String, page: Int): AnimePage = swr("genre|${genre.trim().lowercase(Locale.ROOT)}|$page",
        mock = { slice(DramaMock.byGenre(genre), page) },
        idlix = { DramaFetch.byGenre(genre, page) },
        tp = { Tap2PlaySource.genrePage(genre, page) },
        extra = { t -> extras(t, { BlurayUfrSource.genrePage(genre, page) }, { VipDramaSource.genrePage(genre, page) }, { KissKhSource.genrePage(genre, page) }) })

    private suspend fun countryResults(code: String, page: Int): AnimePage = swr("country|${code.trim().uppercase(Locale.ROOT)}|$page",
        mock = { slice(DramaMock.byCountry(code), page) },
        idlix = { DramaFetch.byCountry(code, page) },
        tp = { Tap2PlaySource.byCountry(code, page) },
        extra = { t -> extras(t, { BlurayUfrSource.byCountry(code, page) }, { VipDramaSource.byCountry(code, page) }, { KissKhSource.byCountry(code, page) }) })

    // ------------------------------------------------------------------------------------------------------------ Hub Drama
    /**
     * Satu halaman rak Hub Drama — satu-satunya pintu yang dipakai UI Hub dan grid "Lihat semua" (`drama-<key>`).
     * Mode contoh: [DramaMock.section]; sumber nyata: [DramaFetch.section] → [DramaParse.section]. Film di rak film saja ([DramaShelf.moviesOnly]).
     */
    suspend fun section(shelf: DramaShelf, page: Int = 1): AnimePage {
        // Top Jepang/Korea: buang slug anime IDLIX (set dimuat paralel dengan daftar, ditunggu paling lama ANIME_WAIT_MS; tak siap = tak di-cache)
        val country = when (shelf) { DramaShelf.TOP_JAPAN -> "JP"; DramaShelf.TOP_KOREA -> "KR"; else -> null }
        var animeOk = true
        val page0 = swr("section|${shelf.key}|$page", ok = { animeOk },
            mock = { slice(DramaMock.section(shelf), page) },
            idlix = {
                coroutineScope {
                    val set = if (country != null) async { DramaAnimeSet.get(country, ANIME_WAIT_MS) } else null
                    val parsed = DramaParse.section(shelf, DramaFetch.section(shelf, page))
                    val slugs = set?.await()
                    if (country != null && slugs == null) animeOk = false
                    if (slugs.isNullOrEmpty()) parsed
                    else parsed.copy(items = parsed.items.filterNot { DramaAnimeSet.slugOf(it.sourceKey) in slugs })
                }
            },
            // Tap2Play sudah menyaring jenis TV per negara di situsnya; tanpa saringan anime tambahan
            tp = { Tap2PlaySource.section(shelf, page) },
            extra = { t -> extras(t, { BlurayUfrSource.section(shelf, page) }, { VipDramaSource.section(shelf, page) }, { KissKhSource.section(shelf, page) }) })
        // Top Jepang/Korea: hasil gabungan dua sumber diurutkan ulang menurut skor (per halaman); tanpa skor di belakang
        return if (shelf == DramaShelf.TOP_JAPAN || shelf == DramaShelf.TOP_KOREA) page0.copy(items = DramaScore.rank(page0.items) { it.score }) else page0
    }

    suspend fun trending(page: Int = 1) = section(DramaShelf.TRENDING, page)
    suspend fun topJapan(page: Int = 1) = section(DramaShelf.TOP_JAPAN, page)
    suspend fun topKorea(page: Int = 1) = section(DramaShelf.TOP_KOREA, page)
    suspend fun boxMovies(page: Int = 1) = section(DramaShelf.BOX_MOVIES, page)
    suspend fun latestSeries(page: Int = 1) = section(DramaShelf.LATEST_SERIES, page)
    suspend fun latestMovies(page: Int = 1) = section(DramaShelf.LATEST_MOVIES, page)

    /**
     * Genre untuk "Genre Pilihan" di Hub. Mode contoh atau sumber gagal/kosong → daftar bawaan `GenreLogic.DRAMA` (tanpa genre dewasa).
     * Sumber nyata: genre IDLIX, dilengkapi Tap2Play, BlurayUFR, dan VIP (urutan yang sama dengan katalognya).
     */
    suspend fun genres(): List<DramaGenre> {
        val fallback = GenreLogic.listFor("drama").map { (slug, name) -> DramaGenre(slug, name) }
        if (!live) return fallback
        genreListCache.get("genres")?.let { return it }
        val all = coroutineScope {
            val idlix = async { withTimeoutOrNull(IDLIX_LIST_TIMEOUT_MS) { runCatching { DramaParse.genres(DramaFetch.genres()) }.getOrNull() }.orEmpty() }
            val tp = async { withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { Tap2PlaySource.genres() }.getOrNull() }.orEmpty() }
            val bluray = async { withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { BlurayUfrSource.genres() }.getOrNull() }.orEmpty() }
            val vip = async { withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { VipDramaSource.genres() }.getOrNull() }.orEmpty() }
            idlix.await() + tp.await() + bluray.await() + vip.await()
        }
        val out = all
            .filterNot { GenreLogic.isAdult(it.slug) || GenreLogic.isAdult(it.name) }
            .distinctBy { it.name.lowercase(Locale.ROOT) }
        if (out.isEmpty()) return fallback
        genreListCache.put("genres", out)
        return out
    }

    /**
     * Halaman "Lihat semua": `drama-<key>` → rak itu; `drama-genre` → judul bergenre `b.q`; `drama-country` → judul dari negara berkode `b.q`; `drama-search` → hasil cari `b.q`;
     * "drama" (lama) → Series Terbaru. Saringan Status/Skor/Tahun dari filter diterapkan di sini per halaman (sumber contoh/nyata
     * tak perlu mendukungnya); urutan "az"/"score" mengurutkan per halaman, lainnya mengikuti urutan sumber.
     */
    override suspend fun browse(b: com.ninonime.app.data.Browse, page: Int): AnimePage {
        val r = when (b.kind) {
            DramaShelf.GENRE -> genreResults(b.q, page)
            DramaShelf.COUNTRY -> countryResults(b.q, page)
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
        val res = merged({ tp ->
            pick({ slice(if (q.isEmpty()) DramaMock.shelf("hot") else DramaMock.search(q), page) }) {
                // jenis disaring sebelum dinilai kosong: IDLIX yang hanya punya film tidak menghalangi seri dari Tap2Play
                idlixPage({ typed(if (q.isEmpty()) DramaFetch.list("hot", page) else DramaFetch.search(q, page), type) }, tp)
            }
        }, { typed(Tap2PlaySource.searchPage(q, type, page), type) }) { tp ->
            extras(tp, { BlurayUfrSource.searchPage(q, type, page) }, { VipDramaSource.searchPage(q, type, page) }, { KissKhSource.searchPage(q, type, page) })
        }
        return typed(res, type).let { it.copy(items = DramaCovers.dress(it.items)) }
    }

    private fun typed(p: AnimePage, type: String): AnimePage =
        if (type.isEmpty()) p else AnimePage(p.items.filter { it.type.equals(type, true) }, p.next)

    override suspend fun getDetail(sourceKey: String): ContentDetail =
        pick({ DramaMock.detail(sourceKey) ?: throw ApiError("Judul drama tidak ditemukan.") }) {
            if (sourceKey.startsWith("tp|")) return@pick withVipEpisodes(Tap2PlaySource.getDetail(sourceKey))
            withVipEpisodes(DramaFetch.detail(sourceKey))
        }

    /**
     * Union episode cadangan VIP (LK21) untuk detail sumber utama mana pun (IDLIX maupun Tap2Play): film langsung
     * kembali; seri digabung per (season, no) supaya episode yang baru muncul di cadangan ikut tampil.
     */
    private suspend fun withVipEpisodes(primary: ContentDetail): ContentDetail {
        if (primary.anime.type == "Movie") return primary
        val vipDetail = withTimeoutOrNull(DETAIL_BACKUP_TIMEOUT_MS) {
            runCatching { VipDramaSource.matchDetail(primary.anime.title, primary.anime.year, movie = false) }.getOrNull()
        }
        if (vipDetail == null || vipDetail.episodes.isEmpty()) return primary
        val pSlots = primary.episodes.map { EpSlot(it.season, it.no, it.key, it.title, it.aired, it.filler) }
        val vSlots = vipDetail.episodes.map {
            EpSlot(it.season, it.no, DramaEpisodeMerge.VIP_EP_PREFIX + it.key, it.title, it.aired, it.filler)
        }
        val merged = DramaEpisodeMerge.union(pSlots, listOf(vSlots)).map { s ->
            com.ninonime.app.data.EpInfo(n = s.code, title = s.title, aired = s.aired, filler = s.filler, key = s.key, season = s.season, no = s.no)
        }
        return primary.copy(anime = primary.anime.copy(eps = merged.size), episodes = merged)
    }

    /**
     * Server Direct Abyss (beserta subtitle .srt/.vtt) dari episode BlurayUFR yang cocok dengan [ref]: cari judul, pilih kandidat
     * terbaik (judul + jenis + tahun lewat [MovieBoxMatch.score]), lalu episode dengan season/no yang sama (film: episode pertama).
     * Kosong = tak ada padanan / bukan stream langsung.
     */
    private suspend fun blurayBackupStreams(ref: DramaBackupRef): List<VideoStream> {
        val hits = BlurayUfrSource.search(ref.title, 1)
        if (hits.isEmpty()) return emptyList()
        val sameType = hits.filter { (it.type == "Movie") == ref.movie }.ifEmpty { hits }
        val best = sameType
            .mapNotNull { a -> MovieBoxMatch.score(MbCandidate(a.title, a.sourceKey, a.year, a.type == "Movie", true), ref.title, "", ref.year, ref.movie).takeIf { it > 0 }?.let { it to a } }
            .maxByOrNull { it.first }?.second ?: return emptyList()
        val detail = runCatching { BlurayUfrSource.getDetail(best.sourceKey) }.getOrNull() ?: return emptyList()
        val ep = detail.episodes.firstOrNull {
            when {
                ref.movie -> true
                ref.season > 0 -> it.season == ref.season && it.no == ref.no
                else -> it.no == ref.no
            }
        } ?: detail.episodes.firstOrNull { it.no == ref.no } ?: return emptyList()
        return runCatching { BlurayUfrSource.getStreams(ep.key) }.getOrNull().orEmpty().filter { !it.isEmbed }
    }

    /**
     * Stream episode lewat kunci saja (kontrak [VideoSource]; dipakai unduhan dan pilihan audio): server sumber judulnya, dan bila kosong
     * atau gagal, server cadangan. Pemutar memakai [playerStreams], yang selalu mendahulukan MovieBox.
     * Mode contoh: video uji publik (Big Buck Bunny, CC BY 3.0).
     */
    override suspend fun getStreams(episodeKey: String): List<VideoStream> = pick({ DemoStreams.list }) {
        orBackup({ ownStreams(episodeKey) }) { backup(episodeKey, null, this, ownFailed = true) }
    }

    /** Server milik sumber asal kunci [episodeKey]; episode gabungan (`vip_ep|`, `dk_ep|`) dibuka di sumber cadangan pemiliknya. */
    private suspend fun ownStreams(episodeKey: String): List<VideoStream> = when {
        episodeKey.startsWith("tp|") -> Tap2PlaySource.getStreams(episodeKey)
        episodeKey.startsWith(DramaEpisodeMerge.VIP_EP_PREFIX) -> VipDramaSource.getStreams(episodeKey.removePrefix(DramaEpisodeMerge.VIP_EP_PREFIX))
        episodeKey.startsWith(DramaEpisodeMerge.DK_EP_PREFIX) -> KissKhSource.getStreams(episodeKey.removePrefix(DramaEpisodeMerge.DK_EP_PREFIX))
        else -> DramaFetch.streams(episodeKey)
    }

    /** [first] bila berisi, selain itu [backup]; keduanya kosong = galat [first]. */
    private suspend fun orBackup(first: suspend () -> List<VideoStream>, backup: suspend () -> List<VideoStream>): List<VideoStream> {
        val r = DramaPriority.attempt(first)
        val out = r.getOrNull().orEmpty().ifEmpty { backup() }
        if (out.isEmpty()) throw r.exceptionOrNull() ?: ApiError("Belum ada server untuk episode ini.")
        return ordered(out)
    }

    /** Daftar server gabungan yang siap tampil: tanpa server web cadangan Tap2Play bila sudah ada server langsung, lalu diurutkan. */
    private fun ordered(l: List<VideoStream>): List<VideoStream> =
        DramaPriority.order(DramaPriority.dropSpareWeb(l, { it.serverName }, { it.isEmbed }), { it.serverName }, { it.isEmbed })

    /** Paling lama pemutar menunggu MovieBox sebelum memakai server lain (sama dengan jalur IDLIX di [DramaFetch.streams]). */
    private const val MOVIEBOX_FIRST_MS = 7_000L
    /** Setelah MovieBox siap, server sumber asal hanya ditunggu sebentar; yang terlambat menyusul lewat [backupStreams]. */
    private const val OWN_GRACE_MS = 1_200L

    /**
     * Daftar server pertama untuk pemutar, dari sumber Drama mana pun judul [a] dibuka ([source]): MovieBox (NinoNime 1) di urutan pertama,
     * lalu server sumber asalnya. Server lain menyusul lewat [backupStreams] setelah video mulai.
     */
    suspend fun playerStreams(a: Anime, n: Int, info: EpInfo?, episodeKey: String, source: VideoSource): List<VideoStream> {
        if (!live) return source.getStreams(episodeKey)
        val ref = refOf(a, n, info)
        return orBackup({
            // kunci IDLIX dan MovieBox sudah mencoba MovieBox lebih dulu di DramaFetch.streams
            if (source === this && ownerOf(episodeKey, source).let { it == DramaProvider.IDLIX || it == DramaProvider.MOVIEBOX }) ownStreams(episodeKey)
            else DramaPriority.firstStreams(MOVIEBOX_FIRST_MS, OWN_GRACE_MS, { movieBox(episodeKey, ref) }, { own(episodeKey, source) })
        }) { backup(episodeKey, ref, source, ownFailed = true) }
    }

    /**
     * Server cadangan untuk episode yang sama, semuanya BERSAMAAN dengan batas waktu masing-masing, tersusun
     * menurut [DramaPriority.STREAMS]. Dimuat pemutar setelah server pertama tampil, jadi lambatnya tidak menunda pemutaran. MovieBox ikut
     * dicoba lagi (hasil yang sudah ada diambil dari ingatan) untuk kasus ia terlambat di [playerStreams].
     */
    suspend fun backupStreams(a: Anime, n: Int, info: EpInfo?, episodeKey: String, source: VideoSource): List<VideoStream> =
        if (live) backup(episodeKey, refOf(a, n, info), source) else emptyList()

    /** Penanda episode dari data judul yang sedang dibuka; null bila jenis atau tahunnya belum diketahui (dibaca dari kuncinya di [backup]). */
    private fun refOf(a: Anime, n: Int, info: EpInfo?): DramaBackupRef? {
        if (a.title.isBlank() || a.type.isBlank() || a.year == null) return null
        val movie = a.type == "Movie"
        val season = info?.season?.takeIf { it > 0 } ?: EpCode.season(n)
        val no = info?.no?.takeIf { it in 1..EpCode.MAX_NO } ?: EpCode.no(n)
        return DramaBackupRef(a.title, a.year, movie, if (movie) 0 else season, if (movie) 1 else no)
    }

    private fun ownerOf(key: String, source: VideoSource): DramaProvider? = when {
        DramaPriority.isMovieBoxKey(key) || key.startsWith(MovieBoxFetch.KEY_PREFIX) -> DramaProvider.MOVIEBOX
        source === Tap2PlaySource || key.startsWith("tp|") -> DramaProvider.TAP2PLAY
        source === VipDramaSource || key.startsWith(DramaEpisodeMerge.VIP_EP_PREFIX) -> DramaProvider.VIP
        source === KissKhSource || key.startsWith(DramaEpisodeMerge.DK_EP_PREFIX) -> DramaProvider.KISSKH
        source === BlurayUfrSource -> DramaProvider.BLURAY
        source === this -> DramaProvider.IDLIX
        else -> null
    }

    private suspend fun movieBox(key: String, known: DramaBackupRef?): List<VideoStream> = when {
        DramaPriority.isMovieBoxKey(key) -> MovieBoxFetch.streamsFor(key)
        key.startsWith("movie|") || key.startsWith("episode|") -> MovieBoxFetch.streamsForIdlix(key, DramaTitles.ofKey(key))
        else -> (known ?: DramaBackupRefs.of(key))?.let { MovieBoxFetch.streamsForRef(it) }.orEmpty()
    }

    /** Server sumber asal, dibagi antara [playerStreams] dan [backup] supaya permintaan yang masih berjalan tidak diulang. */
    private suspend fun own(key: String, source: VideoSource): List<VideoStream> =
        shared("asal|${source.sourceId}|$key") { if (source === this) ownStreams(key) else source.getStreams(key) }

    /**
     * Pekerjaan ambil stream yang sedang atau baru saja berjalan, disimpan sebagai [Deferred] supaya panggilan bersamaan untuk episode yang
     * sama (buka ulang cepat, atau server pertama + susulan) berbagi SATU rantai permintaan. Maksimal [BACKUP_CACHE_MAX] entri (tertua
     * dibuang) dan entri kedaluwarsa disapu setiap kali menulis, jadi tidak tumbuh liar.
     */
    private val jobs = LinkedHashMap<String, Pair<Long, Deferred<List<VideoStream>>>>()
    private val jobsLock = Mutex()
    private val jobsScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val BACKUP_CACHE_MAX = 40

    /**
     * Menunggu hasil bisa dibatalkan kapan saja; pekerjaannya sendiri jalan terus. Gagal atau kosong tidak diingat: daftar kosong bisa saja
     * karena internetnya sedang putus, dan "Coba lagi" harus benar-benar bertanya lagi.
     */
    private suspend fun shared(key: String, block: suspend () -> List<VideoStream>): List<VideoStream> {
        val job = jobsLock.withLock {
            val now = System.currentTimeMillis()
            jobs.entries.removeAll { now - it.value.first >= BACKUP_TTL_MS }
            jobs[key]?.second ?: jobsScope.async { block() }.also {
                if (jobs.size >= BACKUP_CACHE_MAX) jobs.remove(jobs.keys.first())
                jobs[key] = now to it
            }
        }
        val r = DramaPriority.attempt { job.await() }
        if (r.getOrNull().isNullOrEmpty()) jobsLock.withLock { if (jobs[key]?.second === job) jobs.remove(key) }
        return r.getOrThrow()
    }

    /** [ownFailed] = server sumber asalnya baru saja kosong atau gagal, jadi tidak ditanya lagi. */
    private suspend fun backup(key: String, known: DramaBackupRef?, source: VideoSource, ownFailed: Boolean = false): List<VideoStream> {
        if (!live) return emptyList()
        return DramaPriority.quiet { shared("cadangan|${source.sourceId}|$key") { fetchBackup(key, known, source, ownFailed) } }.orEmpty()
    }

    /** Rantai pengambilan cadangan di IO: tidak menyentuh thread UI dan tidak bisa menggantung pemanggil. */
    private suspend fun fetchBackup(key: String, known: DramaBackupRef?, source: VideoSource, ownFailed: Boolean): List<VideoStream> {
        val owner = ownerOf(key, source)
        val ref = known ?: withTimeoutOrNull(REF_TIMEOUT_MS) { DramaPriority.quiet { DramaBackupRefs.of(key) } }
        if (ref == null) DramaBackupLog.step("cadangan", key, "penanda judul tak dikenali")
        /** Server [p]: sumber asal memakai hasil yang sudah berjalan, sumber lain dicari lewat judulnya. */
        suspend fun from(p: DramaProvider): List<VideoStream> = when {
            p == DramaProvider.MOVIEBOX -> stepTime("moviebox", MOVIEBOX_TIMEOUT_MS) { movieBox(key, ref) }
            // server IDLIX judul ini sudah ada di daftar pertama
            p == owner -> if (ownFailed || owner == DramaProvider.IDLIX) emptyList() else stepTime("asal", TP_STREAM_TIMEOUT_MS) { own(key, source) }
            ref == null -> emptyList()
            p == DramaProvider.TAP2PLAY -> stepTime("tap2play", TP_STREAM_TIMEOUT_MS) { Tap2PlaySource.backupStreams(ref) }
            p == DramaProvider.KISSKH -> stepTime("dk", DK_TIMEOUT_MS) { KissKhSource.backupStreams(key, ref) }
            // satu pencarian untuk VIP film dan VIP Series: jenis judulnya yang menentukan situsnya
            p == DramaProvider.VIP -> stepTime("vip", VIP_TIMEOUT_MS) { VipDramaSource.backupStreams(key, ref) }
            p == DramaProvider.IDLIX -> stepTime("idlix", BLURAY_TIMEOUT_MS) { DramaFetch.backupStreams(ref) }
            p == DramaProvider.BLURAY -> stepTime("bluray", BLURAY_TIMEOUT_MS) { blurayBackupStreams(ref) }
            else -> emptyList()
        }
        // Semua server berjalan BERSAMAAN dengan batas waktunya sendiri: satu situs lambat/mati tidak memakan jatah server lain.
        return coroutineScope {
            val all = DramaPriority.STREAMS.map { p -> p to async { from(p) } }.map { (p, d) -> p to d.await() }
            DramaBackupLog.step("cadangan", key, "hasil " + all.joinToString(" ") { (p, l) -> "$p=${l.size}" })
            ordered(all.flatMap { it.second }.distinctBy { it.url })
        }
    }

    /** Satu server susulan dengan batas waktunya sendiri; galat apa pun jadi daftar kosong (dicatat ke log). */
    private suspend fun stepTime(name: String, ms: Long, block: suspend () -> List<VideoStream>): List<VideoStream> =
        withTimeoutOrNull(ms) {
            DramaPriority.attempt(block).onFailure { DramaBackupLog.step(name, "", "gagal: ${it.message}") }.getOrDefault(emptyList())
        } ?: run {
            DramaBackupLog.step(name, "", "lewat batas ${ms} ms")
            emptyList()
        }
}
