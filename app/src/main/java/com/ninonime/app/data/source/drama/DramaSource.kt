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
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.VideoSource
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.tap2play.Tap2PlayFirst
import com.ninonime.app.data.source.tap2play.Tap2PlaySource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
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
    /** Pagar keseluruhan rantai cadangan; lebih longgar dari tiap batas di atas karena semuanya berjalan bersamaan. */
    private const val BACKUP_TOTAL_MS = 17_000L
    /** Batas waktu BlurayUFR sebagai sumber sekunder untuk DAFTAR (rak, genre, negara, cari): lewat ini, hasil IDLIX/MovieBox tampil tanpanya. */
    private const val LIST_TIMEOUT_MS = 4_500L
    /** Umur hasil cadangan BlurayUFR di [backupCache] (dibuka ulang / pindah server tidak mengulang rantai permintaan). */
    private const val BACKUP_TTL_MS = 60_000L
    /** Batas waktu Tap2Play (sumber utama Drama & Film) untuk SATU halaman daftar; lewat ini IDLIX dipakai tanpa menunggu. */
    private const val TP_LIST_TIMEOUT_MS = 4_500L

    /**
     * Halaman/list dari Tap2Play dulu (sumber utama); kosong/gagal/lambat jatuh ke IDLIX tanpa menunggu lebih lama
     * (aturan prioritas murni di [Tap2PlayFirst], diuji di jvm-tests).
     */
    private suspend fun tpPage(tp: suspend () -> AnimePage, idlix: suspend () -> AnimePage): AnimePage {
        val t = runCatching { withTimeoutOrNull(TP_LIST_TIMEOUT_MS) { tp() } }.getOrNull()
        if (Tap2PlayFirst.wins(t?.items)) return t!!
        return idlix()
    }

    private suspend fun tpList(tp: suspend () -> List<Anime>, idlix: suspend () -> List<Anime>): List<Anime> {
        val t = runCatching { withTimeoutOrNull(TP_LIST_TIMEOUT_MS) { tp() } }.getOrNull()
        if (Tap2PlayFirst.wins(t)) return t!!
        return idlix()
    }

    /** Cache memori halaman daftar: lengkap (kedua sumber menjawab) 5 menit; sebagian (BlurayUFR terlambat/gagal) 1 menit. */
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

    /** Gabung hasil tiga sumber tambahan (BlurayUFR, VIP, DK) paralel & toleran galat; urutan gabung tetap mengutamakan sumber utama. */
    private suspend fun extras(
        bluray: suspend () -> AnimePage, vip: suspend () -> AnimePage, dk: suspend () -> AnimePage,
    ): AnimePage = coroutineScope {
        val a = async { runCatching { bluray() }.getOrNull() }
        val b = async { runCatching { vip() }.getOrNull() }
        val c = async { runCatching { dk() }.getOrNull() }
        listOf(a.await(), b.await(), c.await()).filterNotNull().fold(AnimePage(emptyList(), false)) { acc, p -> mergePages(acc, p) }
    }

    /** Paling lama hasil utama (IDLIX) menunggu BlurayUFR; sisanya berjalan di latar belakang dan menyempurnakan cache. */
    private const val MERGE_WAIT_MS = 1_200L
    /** Paling lama menunggu daftar anime IDLIX (paralel dengan daftar Top); lewat ini rak tampil tanpa saringan itu. */
    private const val ANIME_WAIT_MS = 2_500L
    private val bgScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Hasil gabungan + penanda [complete]: false bila BlurayUFR terlambat/gagal (hasil sementara, cache pendek). */
    private class Merged(val page: AnimePage, val complete: Boolean)

    /**
     * Gabung hasil dua sumber utama Drama (IDLIX + MovieBox) dengan BlurayUFR: judul yang sama (dinormalisasi [MovieBoxMatch.norm])
     * hanya tampil sekali dengan entri utama diutamakan; item BlurayUFR yang judulnya belum ada di kedua sumber utama ditambahkan
     * DI BELAKANG (tanpa diselang-seling) supaya katalog/pencarian tetap mengutamakan sumber utama.
     */
    private fun mergeBluray(primary: List<Anime>, extra: List<Anime>): List<Anime> {
        if (extra.isEmpty()) return primary
        if (primary.isEmpty()) return extra
        val seen = HashSet<String>()
        primary.forEach { a -> MovieBoxMatch.norm(a.title).takeIf { it.isNotEmpty() }?.let { seen += it } }
        val fresh = extra.filter { a ->
            val k = MovieBoxMatch.norm(a.title)
            k.isEmpty() || seen.add(k)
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
    private suspend fun mergedFull(primary: suspend () -> AnimePage, extra: suspend () -> AnimePage): Merged {
        if (!live) return Merged(primary(), true)
        return coroutineScope {
            val b = async { bluray { extra() } }
            val p = primary()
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
        key: String, ok: () -> Boolean = { true }, primary: suspend () -> AnimePage, extra: suspend () -> AnimePage,
    ): AnimePage {
        if (!live) return primary()
        (pageCache.get(key) ?: partialCache.get(key))?.let { return it }
        val t0 = System.currentTimeMillis()
        val b = bgScope.async { bluray { extra() } }
        val pr = runCatching { primary() }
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
            if (ok()) pageCache.put(key, m)
            return m
        }
        if (ok()) partialCache.put(key, p)
        bgScope.launch {
            val late = runCatching { b.await() }.getOrNull() ?: return@launch
            if (late.items.isNotEmpty() && ok()) pageCache.put(key, mergePages(p, late))
        }
        return p
    }

    private suspend fun merged(primary: suspend () -> AnimePage, extra: suspend () -> AnimePage): AnimePage = mergedFull(primary, extra).page

    override suspend fun getHot(): List<Anime> = pick({ DramaMock.shelf("hot").take(10) }) {
        tpList({ Tap2PlaySource.getHot() }, { DramaFetch.list("hot", 1).items })
    }
    override suspend fun getLatest(page: Int): List<Anime> = latestPage(page).items
    override suspend fun latestPage(page: Int): AnimePage = swr("latest|$page",
        primary = {
            pick({ slice(DramaMock.shelf("latest"), page) }) {
                tpPage({ Tap2PlaySource.latestPage(page) }, { DramaFetch.list("latest", page) })
            }
        },
        extra = { extras({ BlurayUfrSource.latestPage(page) }, { VipDramaSource.latestPage(page) }, { KissKhSource.latestPage(page) }) })
    override suspend fun getCompleted(page: Int): List<Anime> = pick({ slice(DramaMock.shelf("completed"), page).items }) {
        tpList({ Tap2PlaySource.getCompleted(page) }, { DramaFetch.list("completed", page).items })
    }
    override suspend fun getMovies(page: Int): List<Anime> = pick({ slice(DramaMock.shelf("movies"), page).items }) {
        tpList({ Tap2PlaySource.getMovies(page) }, { DramaFetch.list("movies", page).items })
    }
    override suspend fun getByGenre(genre: String, page: Int): List<Anime> = genreResults(genre, page).items

    private suspend fun genreResults(genre: String, page: Int): AnimePage = swr("genre|${genre.trim().lowercase(Locale.ROOT)}|$page",
        primary = {
            pick({ slice(DramaMock.byGenre(genre), page) }) {
                tpPage({ Tap2PlaySource.genrePage(genre, page) }, { DramaFetch.byGenre(genre, page) })
            }
        },
        extra = { extras({ BlurayUfrSource.genrePage(genre, page) }, { VipDramaSource.genrePage(genre, page) }, { KissKhSource.genrePage(genre, page) }) })

    private suspend fun countryResults(code: String, page: Int): AnimePage = swr("country|${code.trim().uppercase(Locale.ROOT)}|$page",
        primary = {
            pick({ slice(DramaMock.byCountry(code), page) }) {
                tpPage({ Tap2PlaySource.byCountry(code, page) }, { DramaFetch.byCountry(code, page) })
            }
        },
        extra = { extras({ BlurayUfrSource.byCountry(code, page) }, { VipDramaSource.byCountry(code, page) }, { KissKhSource.byCountry(code, page) }) })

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
            primary = {
                pick({ slice(DramaMock.section(shelf), page) }) {
                    tpPage(
                        // Tap2Play sudah menyaring jenis TV per negara di situsnya; tanpa saringan anime tambahan
                        { Tap2PlaySource.section(shelf, page) },
                        {
                            coroutineScope {
                                val set = if (country != null) async { DramaAnimeSet.get(country, ANIME_WAIT_MS) } else null
                                val parsed = DramaParse.section(shelf, DramaFetch.section(shelf, page))
                                val slugs = set?.await()
                                if (country != null && slugs == null) animeOk = false
                                if (slugs.isNullOrEmpty()) parsed
                                else parsed.copy(items = parsed.items.filterNot { DramaAnimeSet.slugOf(it.sourceKey) in slugs })
                            }
                        },
                    )
                }
            },
            extra = { extras({ BlurayUfrSource.section(shelf, page) }, { VipDramaSource.section(shelf, page) }, { KissKhSource.section(shelf, page) }) })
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
     * Sumber nyata melengkapi lewat [DramaFetch.genres] → [DramaParse.genres].
     */
    suspend fun genres(): List<DramaGenre> {
        val fallback = GenreLogic.listFor("drama").map { (slug, name) -> DramaGenre(slug, name) }
        if (!live) return fallback
        genreListCache.get("genres")?.let { return it }
        // IDLIX, BlurayUFR, VIP, dan Tap2Play paralel; sumber tambahan dibatasi LIST_TIMEOUT_MS
        val all = coroutineScope {
            val primary = async { runCatching { DramaParse.genres(DramaFetch.genres()) }.getOrDefault(emptyList()) }
            val bluray = async { withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { BlurayUfrSource.genres() }.getOrNull() }.orEmpty() }
            val vip = async { withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { VipDramaSource.genres() }.getOrNull() }.orEmpty() }
            val tp = async { withTimeoutOrNull(LIST_TIMEOUT_MS) { runCatching { Tap2PlaySource.genres() }.getOrNull() }.orEmpty() }
            primary.await() + bluray.await() + vip.await() + tp.await()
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
        val res = merged({
            pick({ slice(if (q.isEmpty()) DramaMock.shelf("hot") else DramaMock.search(q), page) }) {
                tpPage(
                    { Tap2PlaySource.searchPage(q, type, page) },
                    { if (q.isEmpty()) DramaFetch.list("hot", page) else DramaFetch.search(q, page) },
                )
            }
        }) {
            extras({ BlurayUfrSource.searchPage(q, type, page) }, { VipDramaSource.searchPage(q, type, page) }, { KissKhSource.searchPage(q, type, page) })
        }
        return if (type.isEmpty()) res else AnimePage(res.items.filter { it.type.equals(type, true) }, res.next)
    }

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
     * Penanda episode dari kunci episode Drama apa pun, dipakai mencari episode yang sama di server susulan.
     * Daftar lengkap bentuk kunci ada di [DramaBackupRefs.of]; kunci asing = null (tanpa cadangan).
     */
    private data class EpRef(val title: String, val year: Int?, val movie: Boolean, val season: Int, val no: Int)

    private suspend fun epRefOf(episodeKey: String): EpRef? {
        val r = DramaBackupRefs.of(episodeKey) ?: return null
        return EpRef(r.title, r.year, r.movie, r.season, r.no)
    }

    /**
     * Server Direct Abyss (beserta subtitle .srt/.vtt) dari episode BlurayUFR yang cocok dengan [ref]: cari judul, pilih kandidat
     * terbaik (judul + jenis + tahun lewat [MovieBoxMatch.score]), lalu episode dengan season/no yang sama (film: episode pertama).
     * Kosong = tak ada padanan / bukan stream langsung.
     */
    private suspend fun blurayBackupStreams(ref: EpRef): List<VideoStream> {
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
     * Stream episode. Mode contoh: video uji publik (Big Buck Bunny, CC BY 3.0). Sumber nyata: [DramaFetch.streams] SAJA — hasilnya
     * langsung dikembalikan tanpa menunggu server susulan, lalu server susulan (NinoNime HD, VIP, DK) dimuat pemutar di latar
     * belakang lewat [backupStreams]. Bila server utama gagal/kosong, barulah cadangan ditunggu penuh (maks. [BACKUP_TOTAL_MS])
     * supaya judul yang hanya ada di salah satu server susulan tetap bisa diputar.
     */
    override suspend fun getStreams(episodeKey: String): List<VideoStream> = pick({ DemoStreams.list }) {
        // Episode Tap2Play (kunci `tp|…`): server NinoNime Play dulu, kosong/gagal → server susulan biasa.
        if (episodeKey.startsWith("tp|")) {
            val own = runCatching { Tap2PlaySource.getStreams(episodeKey) }.getOrDefault(emptyList())
            if (own.isNotEmpty()) return@pick own
            val extra = backupStreams(episodeKey)
            if (extra.isNotEmpty()) return@pick extra
            throw ApiError("Belum ada server untuk episode ini.")
        }
        // Episode yang hanya tersedia di sumber cadangan (hasil union multi-season) langsung diputar dari sumber cadangannya.
        if (episodeKey.startsWith(DramaEpisodeMerge.VIP_EP_PREFIX)) {
            val vipKey = episodeKey.removePrefix(DramaEpisodeMerge.VIP_EP_PREFIX)
            val vipStreams = runCatching { VipDramaSource.getStreams(vipKey) }.getOrDefault(emptyList())
            if (vipStreams.isNotEmpty()) return@pick vipStreams
            val extra = backupStreams(episodeKey)
            if (extra.isNotEmpty()) return@pick extra
            throw ApiError("Belum ada server untuk episode ini.")
        }
        if (episodeKey.startsWith(DramaEpisodeMerge.DK_EP_PREFIX)) {
            val dkKey = episodeKey.removePrefix(DramaEpisodeMerge.DK_EP_PREFIX)
            val dkStreams = runCatching { KissKhSource.getStreams(dkKey) }.getOrDefault(emptyList())
            if (dkStreams.isNotEmpty()) return@pick dkStreams
            val extra = backupStreams(episodeKey)
            if (extra.isNotEmpty()) return@pick extra
            throw ApiError("Belum ada server untuk episode ini.")
        }
        val primary = runCatching { DramaFetch.streams(episodeKey) }
        val own = primary.getOrNull()
        if (!own.isNullOrEmpty()) return@pick own
        val backup = backupStreams(episodeKey)
        if (backup.isNotEmpty()) return@pick backup
        throw primary.exceptionOrNull() ?: ApiError("Belum ada server untuk episode ini.")
    }

    /**
     * Hasil cadangan BlurayUFR per kunci episode, disimpan sebagai [Deferred] supaya panggilan bersamaan untuk episode yang sama
     * (buka ulang cepat, atau fallback + susulan) berbagi SATU rantai permintaan, bukan mengulanginya. Maksimal
     * [BACKUP_CACHE_MAX] entri (tertua dibuang) dan entri kedaluwarsa disapu setiap kali menulis, jadi tidak tumbuh liar.
     */
    private val backupCache = LinkedHashMap<String, Pair<Long, Deferred<List<VideoStream>>>>()
    private val backupLock = Mutex()
    private val backupScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private const val BACKUP_CACHE_MAX = 20

    /**
     * Server susulan (BlurayUFR "NinoNime HD", VIP, DK) untuk [episodeKey], ketiganya BERSAMAAN dengan batas waktu
     * masing-masing dan pagar [BACKUP_TOTAL_MS]. Hanya dipanggil setelah server utama tampil (lihat [getStreams]), jadi
     * lambatnya tidak menunda pemutaran. Hasil (termasuk kosong) disimpan [BACKUP_TTL_MS] agar tidak diulang saat episode
     * dibuka ulang. Menunggu hasil bisa dibatalkan kapan saja; pekerjaannya sendiri berhenti maksimal [BACKUP_TOTAL_MS].
     */
    suspend fun backupStreams(episodeKey: String): List<VideoStream> {
        if (!live) return emptyList()
        val job = backupLock.withLock {
            val now = System.currentTimeMillis()
            backupCache.entries.removeAll { now - it.value.first >= BACKUP_TTL_MS }
            backupCache[episodeKey]?.second ?: backupScope.async { fetchBackup(episodeKey) }.also {
                if (backupCache.size >= BACKUP_CACHE_MAX) backupCache.remove(backupCache.keys.first())
                backupCache[episodeKey] = now to it
            }
        }
        // Pembatalan milik pemanggil (pindah episode / tutup pemutar) harus tetap diteruskan, bukan ditelan jadi daftar kosong.
        return try { job.await() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
    }

    /** Rantai pengambilan cadangan di IO: tidak menyentuh thread UI dan tidak bisa menggantung pemanggil. */
    private suspend fun fetchBackup(episodeKey: String): List<VideoStream> =
        withTimeoutOrNull(BACKUP_TOTAL_MS) {
            val ref = runCatching { epRefOf(episodeKey) }.getOrNull()
            if (ref == null) {
                DramaBackupLog.step("cadangan", episodeKey, "penanda judul tak dikenali")
                return@withTimeoutOrNull emptyList()
            }
            // Ketiga server susulan berjalan BERSAMAAN dengan batas waktunya sendiri: satu situs lambat/mati tidak boleh
            // memakan jatah waktu server lain (dulu berurutan, jadi DK/VIP kerap tak pernah dicoba).
            coroutineScope {
                val bluray = async { stepTime("bluray", BLURAY_TIMEOUT_MS) { blurayBackupStreams(ref) } }
                val vip = async { stepTime("vip", VIP_TIMEOUT_MS) { VipDramaSource.backupStreams(episodeKey) } }
                val dk = async { stepTime("dk", DK_TIMEOUT_MS) { KissKhSource.backupStreams(episodeKey) } }
                val (a, b, c) = Triple(bluray.await(), vip.await(), dk.await())
                DramaBackupLog.step("cadangan", episodeKey, "hasil bluray=${a.size} vip=${b.size} dk=${c.size}")
                (a + b + c).distinctBy { it.url }
            }
        }.orEmpty()

    /** Satu server susulan dengan batas waktunya sendiri; galat apa pun jadi daftar kosong (dicatat ke log). */
    private suspend fun stepTime(name: String, ms: Long, block: suspend () -> List<VideoStream>): List<VideoStream> =
        withTimeoutOrNull(ms) {
            runCatching { block() }.onFailure { DramaBackupLog.step(name, "", "gagal: ${it.message}") }.getOrDefault(emptyList())
        } ?: run {
            DramaBackupLog.step(name, "", "lewat batas ${ms} ms")
            emptyList()
        }
}
