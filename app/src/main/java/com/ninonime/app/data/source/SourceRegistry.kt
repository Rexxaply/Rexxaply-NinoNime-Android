package com.ninonime.app.data.source

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Browse
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.mixEven
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.anichin.AnichinSource
import com.ninonime.app.data.source.animeindo.AnimeIndoSource
import com.ninonime.app.data.source.animasu.AnimasuSource
import com.ninonime.app.data.source.drama.BlurayUfrSource
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.data.source.drama.DramaSource
import com.ninonime.app.data.source.drama.KissKhSource
import com.ninonime.app.data.source.drama.VipDramaSource
import com.ninonime.app.data.source.kuronime.KuronimeSource
import com.ninonime.app.data.source.mynimeku.MyNimekuSource
import com.ninonime.app.data.source.nekopoi.NekopoiSource
import com.ninonime.app.data.source.samehadaku.SamehadakuSource
import com.ninonime.app.data.source.tap2play.Tap2PlaySource
import com.ninonime.app.ui.player.ServerPolicy
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Pintu tunggal semua layar ke data katalog & stream. Menambah penyedia baru = buat kelas [VideoSource] baru di folder ini lalu
 * daftarkan di [sources] (atau ganti sumber demo kategori itu). Layar tidak perlu diubah.
 *
 * ISOLASI 18+: sumber [ContentCategory.MATURE] hanya bisa dicapai lewat [mature], yang mengembalikan null selama [MatureMode.show] mati.
 * Jadi saat sakelar mati tidak ada satu pun panggilan (apalagi permintaan jaringan) ke sumber 18+, termasuk lewat [byId] / [of].
 */
object SourceRegistry {
    // DramaSource tetap sumber utama kategori DRAMA (forCategory memakai yang pertama); BlurayUFR adalah sumber kedua
    // yang hasilnya digabung ke facade DramaSource, tetapi Detail/Pemutar item-nya tetap lewat sourceId "blurayufr".
    private val sources: List<VideoSource> = listOf(
        SamehadakuSource, AnimasuSource, KuronimeSource, AnichinSource, NekopoiSource, DramaSource, BlurayUfrSource,
        KissKhSource, VipDramaSource, MyNimekuSource, AnimeIndoSource, AlqanimeSource, Tap2PlaySource,
    )

    /** Sumber Anime reguler yang saling menjadi cadangan pencarian, episode, dan stream (NinoNime 5 di urutan terakhir). */
    private val ANIME_REGULAR: List<VideoSource> = listOf(SamehadakuSource, KuronimeSource, MyNimekuSource, AnimeIndoSource, AlqanimeSource)

    /** 18+ hanya bila sakelarnya menyala; DRAMA hanya bila [DramaSource.visible] (build DEV atau sumber nyata terpasang). */
    private fun allowed(s: VideoSource) = when (s.category) {
        ContentCategory.MATURE -> MatureMode.show
        ContentCategory.DRAMA -> DramaSource.visible
        else -> true
    }

    /** Sumber utama satu kategori (null untuk 18+ saat sakelar mati). */
    fun forCategory(cat: ContentCategory): VideoSource? = sources.firstOrNull { it.category == cat }?.takeIf(::allowed)

    /** Sumber komik 18+ Ninokuu ([DoujindesuSource], isAdult = true): selalu null selama sakelar 18+ mati. */
    fun komikMature(): com.ninonime.app.data.komik.DoujindesuSource? =
        com.ninonime.app.data.komik.DoujindesuSource.takeIf { MatureMode.show && it.isAdult }

    /** Sumber dengan id / alias [id] (null bila tidak ada atau 18+ saat sakelar mati). */
    fun byId(id: String): VideoSource? = if (id.isEmpty()) null
    else sources.firstOrNull { it.sourceId == id || id in it.aliases }?.takeIf(::allowed)

    /** Sumber sebuah item: menurut sourceId-nya, kalau tidak dikenal menurut kategorinya. */
    fun of(a: Anime): VideoSource? = byId(a.sourceId) ?: forCategory(a.category)

    private val anime get() = forCategory(ContentCategory.ANIME)!!
    /** Sumber PELENGKAP Anime (Kuronime): hanya mengisi judul yang tidak ada di sumber utama atau menggantikan saat utama gagal. */
    private val animeComplement: VideoSource get() = KuronimeSource
    private val donghua get() = forCategory(ContentCategory.DONGHUA)!!
    private val mature get() = forCategory(ContentCategory.MATURE)
    private val drama get() = forCategory(ContentCategory.DRAMA)

    /** Kunci item di sumbernya. */
    fun keyOf(a: Anime) = a.sourceKey.ifEmpty { a.id.toString() }
    /** Kunci episode [n]: dari daftar episode sumber bila ada, kalau tidak dibentuk dari kunci judul. */
    fun episodeKey(a: Anime, n: Int, info: EpInfo?) = info?.key?.takeIf { it.isNotEmpty() } ?: demoEpKey(a.sourceId, keyOf(a), n)

    private fun blocked(): Nothing = throw ApiError("Konten 18+ sedang dimatikan.")
    private fun sourceFor(id: Int, cat: ContentCategory, sourceId: String): VideoSource {
        if (cat == ContentCategory.MATURE && !MatureMode.show) blocked()
        if (cat == ContentCategory.DRAMA && !DramaSource.visible) throw ApiError("Kategori Drama belum tersedia di versi ini.")
        return byId(sourceId) ?: forCategory(cat) ?: blocked()
    }

    // ---------------------------------------------------------------- Beranda
    suspend fun hot(): List<Anime> = try { anime.getHot() } catch (e: kotlinx.coroutines.CancellationException) { throw e
    } catch (e: Exception) { runCatching { animeComplement.getHot() }.getOrNull()?.takeIf { it.isNotEmpty() } ?: throw e }
    /**
     * Gabung sumber utama + pelengkap ([AnimeComplement]): paralel, judul yang sama (dinormalisasi, lihat [TitleNorm]) tampil dari sumber
     * utama saja; pelengkap hanya di halaman 1 (halaman berikutnya murni sumber utama) dan hanya menutupi sumber utama yang gagal.
     */
    private suspend fun pagePair(block: suspend () -> AnimePage): Pair<List<Anime>, Boolean> =
        block().let { it.items to it.next }

    /** Gabung sumber utama + semua pelengkap Anime (Kuronime, NinoNime 4, NinoNime 3); urutan & dedupe judul lewat [AnimeMerge]. */
    private suspend fun animeMergedMany(
        useComplement: Boolean,
        primary: suspend () -> AnimePage,
        complements: List<suspend () -> AnimePage>,
        graceMs: Long = AnimeComplement.GRACE_MS,
        fallbackWaitMs: Long = AnimeComplement.FALLBACK_WAIT_MS,
    ): AnimePage {
        val wrapped: List<suspend () -> Pair<List<Anime>, Boolean>> = complements.map { c ->
            val fn: suspend () -> Pair<List<Anime>, Boolean> = { pagePair(c) }
            fn
        }
        val (items, next) = AnimeComplement.combineMany(
            useComplement, { pagePair(primary) }, wrapped, { it.title }, { it.type }, graceMs, fallbackWaitMs,
        )
        return AnimePage(items, next)
    }

    private fun animeComplements(): List<suspend () -> AnimePage> = listOf(
        { animeComplement.latestPage(1) },
        { MyNimekuSource.latestPage(1) },
        { AnimeIndoSource.latestPage(1) },
        { AlqanimeSource.latestPage(1) },
    )
    /** Sumber lain untuk pencarian berkata kunci. NinoNime 3 tidak menuliskan status tayang, jadi tidak ikut saat status disaring. */
    private fun animeSearchComplements(q: String, type: String, status: String, sort: String, page: Int): List<suspend () -> AnimePage> =
        listOfNotNull(animeComplement, MyNimekuSource, AnimeIndoSource.takeIf { status.isEmpty() }, AlqanimeSource).map { s ->
            val fn: suspend () -> AnimePage = { s.searchFiltered(q, type, status, sort, page) }
            fn
        }

    /** Sumber utama saja; [backups] baru dipanggil bila ia gagal (HTTP 403, Cloudflare, jaringan). Galat hanya bila semuanya gagal. */
    private suspend fun animeOrElse(primary: suspend () -> AnimePage, backups: List<suspend () -> AnimePage>): AnimePage {
        val wrapped: List<suspend () -> Pair<List<Anime>, Boolean>> = backups.map { b ->
            val fn: suspend () -> Pair<List<Anime>, Boolean> = { pagePair(b) }
            fn
        }
        val (items, next) = AnimeComplement.orElse({ pagePair(primary) }, wrapped, { it.title }, { it.type }, SEARCH_FALLBACK_MS)
        return AnimePage(items, next)
    }

    /** "Musim ini" / New Update (Anime), berhalaman. */
    suspend fun season(page: Int): AnimePage = animeMergedMany(page <= 1, { anime.latestPage(page) }, animeComplements())
    /** Donghua yang sedang tayang (New Update). */
    suspend fun donghuaLatest(): List<Anime> = donghua.getLatest(1)
    /** Rilis 18+ terbaru (New Update & Folder 18+); kosong TANPA memanggil sumber bila sakelar mati. */
    suspend fun matureLatest(): List<Anime> = mature?.getLatest(1).orEmpty()
    /** Halaman katalog 18+ (Semua) dengan penanda halaman berikutnya. */
    suspend fun matureLatestPage(page: Int): AnimePage = mature?.latestPage(page) ?: AnimePage(emptyList(), false)
    /** Kategori 18+ (mis. "hentai", "jav") berhalaman; kosong tanpa memanggil sumber saat sakelar mati. */
    suspend fun matureCategory(slug: String, page: Int): AnimePage =
        (mature as? NekopoiSource)?.categoryPageInfo(slug, page) ?: AnimePage(emptyList(), false)
    /** JAV 18+ berhalaman. */
    suspend fun matureMovies(page: Int): AnimePage =
        (mature as? NekopoiSource)?.categoryPageInfo("jav", page) ?: AnimePage(emptyList(), false)
    /** Genre 18+ berhalaman (genre = nama; sumber mengubahnya ke slug). */
    suspend fun matureByGenre(genre: String, page: Int): AnimePage =
        (mature as? NekopoiSource)?.genrePageInfo(genre, page) ?: AnimePage(emptyList(), false)

    /** Satu rak Hub Drama; kosong tanpa memanggil sumber bila Drama tidak boleh tampil (rilis tanpa sumber nyata). */
    suspend fun dramaShelf(shelf: DramaShelf, page: Int = 1): AnimePage =
        if (drama == null) AnimePage(emptyList(), false) else DramaSource.section(shelf, page)

    /** Pencarian cepat Drama (maks. satu halaman); kosong tanpa memanggil sumber bila Drama tidak tampil. */
    suspend fun dramaSearch(query: String): List<Anime> = if (drama == null) emptyList() else DramaSource.searchPage(query, "", 1).items

    /** Genre Pilihan Hub Drama; kosong bila Drama tidak tampil. */
    suspend fun dramaGenres(): List<com.ninonime.app.data.source.drama.DramaGenre> = if (drama == null) emptyList() else DramaSource.genres()

    /** Rak Beranda: "anime", "donghua", "drama", "end" (Tamat: Anime + Donghua selang-seling), "movie" (sama; tanpa Drama). */
    suspend fun shelf(kind: String): List<Anime> = when (kind) {
        "anime" -> animeMergedMany(true, { AnimePage(anime.shelf(), false) }, listOf(
            { AnimePage(animeComplement.shelf(), false) },
            { AnimePage(MyNimekuSource.shelf(), false) },
            { AnimePage(AnimeIndoSource.shelf(), false) },
            { AnimePage(AlqanimeSource.shelf(), false) },
        )).items.take(10)
        "donghua" -> donghua.shelf()
        "end" -> mixEven(anime.getCompleted(1).take(10), donghua.getCompleted(1).take(10)).take(10)
        "movie" -> mixEven(anime.getMovies(1).take(10), donghua.getMovies(1).take(10)).take(10)
        "drama" -> drama?.shelf().orEmpty()          // kosong tanpa memanggil sumber bila Drama belum tampil (rilis tanpa sumber nyata)
        else -> emptyList()
    }

    /** Halaman "Lihat semua". Tamat & Movie mencampur Anime + Donghua; "donghua" hanya Donghua; "drama" hanya Drama (tidak pernah bercampur); lainnya Anime. */
    suspend fun browse(b: Browse, page: Int): AnimePage = if (DramaShelf.isDramaKind(b.kind)) drama?.browse(b, page) ?: AnimePage(emptyList(), false) else when (b.cat) {
        // jenis konten dipilih di lembar filter: memaksa satu sumber (kind "anime"/"donghua" disesuaikan dengan sumbernya)
        "anime" -> animeBrowse(if (b.kind == "donghua") b.copy(kind = "anime") else b, page)
        "donghua" -> donghua.browse(if (b.kind == "anime") b.copy(kind = "donghua") else b, page)
        else -> browseDefault(b, page)
    }

    private suspend fun browseDefault(b: Browse, page: Int): AnimePage = when (b.kind) {
        "donghua" -> donghua.browse(b, page)
        "end", "movie" -> {
            val a = runCatching { anime.browse(b, page) }; val d = runCatching { donghua.browse(b, page) }
            if (a.isFailure && d.isFailure) throw a.exceptionOrNull()!!
            val x = a.getOrNull(); val y = d.getOrNull()
            AnimePage(mixEven(x?.items.orEmpty(), y?.items.orEmpty()), x?.next == true || y?.next == true)
        }
        else -> animeBrowse(b, page)
    }

    /** "Lihat semua" Anime: hanya tampilan polos Musim ini/New Update yang digabung; genre, status, skor, tahun, urutan khusus tetap murni sumber utama. */
    private suspend fun animeBrowse(b: Browse, page: Int): AnimePage =
        if (b.kind == "season" && b.sort == "new" && b.status.isEmpty() && b.minScore == 0 && b.year == 0) season(page) else anime.browse(b, page)

    // ---------------------------------------------------------------- Pencarian & Jadwal
    /**
     * Saringan AND di aplikasi untuk semua hasil pencarian Tontonan (lihat [SearchFilter]): judul, judul alternatif, slug.
     * Halaman yang tersaring habis → `next = false` supaya layar langsung menampilkan "Tidak ditemukan".
     */
    private fun strict(q: String, r: AnimePage): AnimePage {
        if (q.isBlank()) return r
        val f = SearchFilter.filter(q, r.items, { it.title }, { listOf(it.alt, SearchFilter.slugText(it.sourceKey)) })
        return AnimePage(f, r.next && f.isNotEmpty())
    }

    /** Pencarian per section (tab Cari). 18+ tidak ikut di sini (punya pencarian sendiri di Folder 18+). */
    suspend fun searchIn(cat: ContentCategory, q: String, type: String, page: Int): AnimePage = strict(q, searchInRaw(cat, q, type, page))

    private suspend fun searchInRaw(cat: ContentCategory, q: String, type: String, page: Int): AnimePage = when (cat) {
        ContentCategory.MATURE -> AnimePage(emptyList(), false)
        ContentCategory.ANIME -> searchFilteredRaw(cat, q, type, "", "popular", page)
        else -> forCategory(cat)?.searchPage(q, type, page) ?: AnimePage(emptyList(), false)
    }

    /** Pencarian + saringan Status Penayangan & Urutan (tab Cari). Sumber tanpa parameter itu menyaring hasilnya di aplikasi. */
    suspend fun searchFiltered(cat: ContentCategory, q: String, type: String, status: String, sort: String, page: Int): AnimePage =
        strict(q, searchFilteredRaw(cat, q, type, status, sort, page))

    private suspend fun searchFilteredRaw(cat: ContentCategory, q: String, type: String, status: String, sort: String, page: Int): AnimePage =
        if (cat == ContentCategory.MATURE) AnimePage(emptyList(), false)
        else if (cat != ContentCategory.ANIME) forCategory(cat)?.searchFiltered(q, type, status, sort, page) ?: AnimePage(emptyList(), false)
        else if (typeListed(cat, q, type)) typeList(type, status, sort).let { c ->
            val (l, next) = c.page(page)
            AnimePage(when (sort) {
                "title" -> l.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
                "titlereverse" -> l.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
                else -> l
            }, next)
        }
        else if (q.isBlank()) animeOrElse({ anime.searchFiltered(q, type, status, sort, page) }, listOf(
            { KuronimeSource.typePage("", status, sort, page) },
            { MyNimekuSource.typePage("TV", status, sort, page) },
        ))
        else if (page <= 1 && status.isEmpty()) animeMergedMany(
            true, { anime.searchFiltered(q, type, status, sort, page) }, animeSearchComplements(q, type, status, sort, page),
            graceMs = SEARCH_GRACE_MS, fallbackWaitMs = SEARCH_FALLBACK_MS,
        )
        else animeOrElse({ anime.searchFiltered(q, type, status, sort, page) }, animeSearchComplements(q, type, status, sort, page))

    private val TYPES = setOf("TV", "BD", "Movie", "OVA", "ONA", "Special")
    /** Daftar satu jenis Anime tanpa kata kunci: halamannya diteruskan dari katalog lain, jadi satu halaman bisa saja tidak menambah judul baru. */
    fun typeListed(cat: ContentCategory, q: String, type: String): Boolean = cat == ContentCategory.ANIME && q.isBlank() && type in TYPES

    private val typeLists = object : LinkedHashMap<String, TypeCatalog<Anime>>(8, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, TypeCatalog<Anime>>?) = size > 12
    }
    /** Samehadaku hanya menandai belasan judul sebagai Special/OVA/ONA; sisanya ada di Kuronime dan NinoNime 4. */
    private fun typeList(type: String, status: String, sort: String): TypeCatalog<Anime> = synchronized(typeLists) {
        typeLists.getOrPut("$type|$status|$sort") {
            if (type == "BD") bdList(status) else TypeCatalog(
                { p -> pagePair { anime.searchFiltered("", type, status, sort, p) } },
                listOf<suspend (Int) -> Pair<List<Anime>, Boolean>>(
                    { p -> pagePair { KuronimeSource.typePage(type, status, sort, p) } },
                    // dua halaman sekaligus: banyak kartunya tersaring karena bergenre Hentai
                    { p -> coroutineScope { val (a, b) = listOf(2 * p - 1, 2 * p).map { n -> async { MyNimekuSource.typePage(type, status, sort, n) } }.awaitAll(); a.items + b.items to (a.next && b.next) } },
                ),
                { it.title }, { it.type }, blocked = ::refused,
            )
        }
    }
    private fun refused(e: Exception) = SourceBlock.isBlocked((e as? ApiError)?.status ?: 0)

    /**
     * Daftar BD. Hanya NinoNime 4 yang punya katalog BD (`/full-list/mix/t:BD/`), jadi ia yang utama. Sumber lain tidak punya jenis BD dan hanya
     * menuliskannya di judul, jadi dicari dengan kata "BD": menambah di ujung katalog, dan menggantikannya saat NinoNime 4 tidak terjangkau.
     */
    private fun bdList(status: String): TypeCatalog<Anime> {
        fun pick(r: AnimePage) = r.items.filter { status.isEmpty() || it.airing == (status == "on") } to r.next
        val alqFn: suspend (Int) -> Pair<List<Anime>, Boolean> = { p -> pick(AlqanimeSource.bdCatalogPage(p)) }
        val others: List<suspend (Int) -> Pair<List<Anime>, Boolean>> = listOf(anime, KuronimeSource, AnimeIndoSource).map { s ->
            val fn: suspend (Int) -> Pair<List<Anime>, Boolean> = { p -> pick(s.searchPage("BD", "BD", p)) }
            fn
        } + alqFn
        return TypeCatalog({ p -> pick(MyNimekuSource.bdCatalogPage(p)) }, others, { it.title }, { it.type }, blocked = ::refused)
    }

    /** Seperti [searchFiltered] + 1-2 genre (irisan). 18+ tetap kosong; genre dewasa disaring di [GenreLogic.normalize]. */
    suspend fun searchGenres(cat: ContentCategory, q: String, type: String, status: String, sort: String, genres: List<String>, page: Int): AnimePage =
        if (cat == ContentCategory.MATURE) AnimePage(emptyList(), false)
        else if (cat == ContentCategory.ANIME && genres.isEmpty()) searchFiltered(cat, q, type, status, sort, page)
        else if (cat == ContentCategory.ANIME) strict(q, animeOrElse(
            { anime.searchGenres(q, type, status, sort, genres, page) }, listOf({ KuronimeSource.searchGenres(q, type, status, sort, genres, page) }),
        ))
        else strict(q, forCategory(cat)?.searchGenres(q, type, status, sort, genres, page) ?: AnimePage(emptyList(), false))

    private val searched = ProgressiveSearch.Memory<AnimePage>()
    /**
     * Halaman pertama pencarian, bertahap ([ProgressiveSearch]): pencarian Anime berkata kunci menampilkan hasil sumber tercepat dulu, lalu digabung
     * dengan yang menyusul. Pencarian lain (Donghua, Drama, daftar tanpa kata, genre, status) hanya satu langkah. Hasil yang lengkap diingat sebentar.
     */
    fun searchSteps(cat: ContentCategory, q: String, type: String, status: String, sort: String, genres: List<String>): Flow<ProgressiveSearch.Step<Anime>> {
        val split = cat == ContentCategory.ANIME && q.isNotBlank() && status.isEmpty() && genres.isEmpty()
        if (!split) return flow { val r = searchGenres(cat, q, type, status, sort, genres, 1); emit(ProgressiveSearch.Step(r.items, r.next, settled = true, complete = true)) }.flowOn(Dispatchers.IO)
        val key = "${SearchFilter.normalize(q)}|$type|$sort"
        searched.get(key)?.let { return flowOf(ProgressiveSearch.Step(it.items, it.next, settled = true, complete = true)) }
        val main: suspend () -> AnimePage = { anime.searchFiltered(q, type, status, sort, 1) }
        val sources = (listOf(main) + animeSearchComplements(q, type, status, sort, 1)).map { s -> val fn: suspend () -> Pair<List<Anime>, Boolean> = { pagePair(s) }; fn }
        return ProgressiveSearch.run(sources) { lists ->
            strict(q, AnimePage(lists.reduceOrNull { all, l -> AnimeMerge.merge(all, l, { it.title }, { it.type }) }.orEmpty(), false)).items
        }.onEach { if (it.complete && it.items.isNotEmpty()) searched.put(key, AnimePage(it.items, it.next)) }.flowOn(Dispatchers.IO)
    }

    /** Pencarian Folder 18+; kosong tanpa memanggil sumber bila sakelar mati. */
    suspend fun matureSearch(q: String): List<Anime> = mature?.search(q, 1).orEmpty()

    /** Jadwal seminggu satu sumber ([src] = id sumber, lihat ScheduleSources). */
    suspend fun scheduleWeek(src: String, force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>> {
        val s = byId(src)?.takeIf { it.category != ContentCategory.MATURE } ?: anime
        return s.scheduleWeek(force, order, onDay)
    }

    // ---------------------------------------------------------------- Info & pemutar
    /** Metadata satu judul. Item yang dihasilkan selalu membawa sumber & kuncinya. */
    suspend fun info(id: Int, cat: ContentCategory, sourceId: String, sourceKey: String = ""): Anime {
        val s = sourceFor(id, cat, sourceId)
        val key = sourceKey.ifEmpty { id.toString() }
        val a = s.getInfo(key)
        if (a.category == ContentCategory.MATURE && !MatureMode.show) blocked()
        val item = if (a.sourceId.isEmpty()) a.copy(sourceId = s.sourceId, sourceKey = a.sourceKey.ifEmpty { sourceKey })
        else a.copy(sourceKey = a.sourceKey.ifEmpty { sourceKey })
        MetadataCache.put(item)
        return item
    }
    /**
     * Seperti [info], tetapi untuk item rintisan (dari komentar / Diskusi / chat) yang membawa id tanpa kunci sumber. Id sumber nyata
     * berada di rentang tetap ([SourceRanges]), jadi sumbernya ditebak dari id lalu kuncinya dicari lewat judul; hasil pencarian harus
     * berid SAMA agar tidak salah judul. Id MyAnimeList / demo, atau item yang sudah punya kunci, memakai jalur [info] biasa.
     * 18+ tidak pernah dicari lewat jalur ini (tetap lewat [info] dan sakelarnya).
     */
    suspend fun infoFor(id: Int, cat: ContentCategory, sourceId: String, sourceKey: String, title: String): Anime {
        val hint = SourceRanges.of(id)
        if (sourceKey.isNotEmpty() || hint == null || hint.category == ContentCategory.MATURE) return info(id, cat, sourceId, sourceKey)
        val s = sourceFor(id, hint.category, sourceId.ifEmpty { hint.sourceId })           // galat yang sama dengan info (mis. Drama belum tersedia)
        val found = SourceRanges.searchQueries(title).firstNotNullOfOrNull { q ->
            runCatching { s.search(q, 1) }.getOrNull().orEmpty().firstOrNull { it.id == id }
        } ?: throw ApiError(NOT_FOUND_MSG)
        return info(found.id, found.category, found.sourceId.ifEmpty { s.sourceId }, found.sourceKey)
    }
    /** Kunci [key] memang menghasilkan [id] lewat rumus `stableId` sumbernya (pagar terhadap kunci dari server yang tidak cocok). */
    fun keyMatches(id: Int, key: String): Boolean {
        val hit = SourceRanges.of(id) ?: return false
        val start = SourceRanges.startOf(hit.sourceId) ?: return false
        return key.isNotBlank() && stableId(start, key, SourceRanges.spanOf(hit.sourceId)) == id
    }
    const val NOT_FOUND_MSG = "Judul ini belum ditemukan di sumbernya. Ketuk untuk coba lagi."

    /** Satu kelompok episode dari satu sumber (dipakai penggabungan first-available lintas sumber Anime). */
    private data class EpSourceGroup(val sourceId: String, val sourceKey: String, val title: String, val type: String, val eps: List<EpInfo>)

    /** Baca episode utama + episode cadangan (paralel, batas waktu per sumber), lalu gabung per nomor episode. */
    private suspend fun mergedEpisodes(a: Anime, primary: VideoSource): List<EpInfo> {
        val primaryKey = keyOf(a)
        val backups = ANIME_REGULAR.filter { it.sourceId != primary.sourceId }
        val comps: List<suspend () -> Pair<List<EpSourceGroup>, Boolean>> = backups.map { t ->
            val fn: suspend () -> Pair<List<EpSourceGroup>, Boolean> = {
                val g = backupEpisodeGroup(a, t)
                (if (g == null) emptyList() else listOf(g)) to false
            }
            fn
        }
        val (groups, _) = AnimeComplement.combineManyWith(
            true,
            { listOf(EpSourceGroup(primary.sourceId, primaryKey, a.title, a.type, primary.getEpisodes(primaryKey))) to false },
            comps,
            graceMs = EPISODE_GRACE_MS,
            fallbackWaitMs = EPISODE_FALLBACK_MS,
        ) { primaryList, extra -> primaryList + extra.flatten() }
        if (groups.isEmpty()) return emptyList()
        val merged = EpisodeMerge.merge(a.title, a.type, groups.map { g ->
            EpisodeMerge.Group(g.sourceId, g.title, g.type, g.eps.map { ep ->
                val rawKey = ep.key
                val key = if (g.sourceId == primary.sourceId) rawKey else "${g.sourceId}|ep|$rawKey"
                EpRow(
                    n = ep.n, title = ep.title, aired = ep.aired, filler = ep.filler,
                    key = key, noText = ep.noText.ifEmpty { ep.n.toString() }, sourceId = g.sourceId,
                )
            })
        })
        val keyBySource = groups.associate { it.sourceId to it.sourceKey }
        var nextSpecialN = merged.mapNotNull { EpisodeMerge.numberValue(it.noText)?.toInt() }.maxOrNull() ?: 0
        return merged.map { row ->
            // OVA/Special (noText non-angka) mendapat nomor UI sesudah episode reguler supaya tidak menimpa epMap[n]
            val n = EpisodeMerge.normNumber(row.noText)?.substringBefore('.')?.toIntOrNull() ?: ++nextSpecialN
            val origin = if (row.sourceId != primary.sourceId) row.sourceId else ""
            EpInfo(
                n = n, title = row.title, aired = row.aired, filler = row.filler, key = row.key,
                noText = row.noText,
                originSourceId = origin,
                originSourceKey = if (origin.isNotEmpty()) keyBySource[origin].orEmpty() else "",
            )
        }
    }

    private suspend fun backupEpisodeGroup(a: Anime, target: VideoSource): EpSourceGroup? {
        val ref = backupRefFor(target, a) ?: return null
        val eps = withTimeoutOrNull(SOURCE_TIMEOUT_MS) { target.getEpisodes(ref.key) } ?: return null
        if (eps.isEmpty()) return null
        return EpSourceGroup(target.sourceId, ref.key, a.title, a.type, eps)
    }

    suspend fun episodes(a: Anime): List<EpInfo> {
        val s = sourceFor(a.id, a.category, a.sourceId)
        val eps = if (a.category == ContentCategory.ANIME && s in ANIME_REGULAR) mergedEpisodes(a, s) else s.getEpisodes(keyOf(a))
        // label episode "END/TAMAT/[FINAL]" lebih dipercaya daripada status Ongoing dari sumber; diperbarui di cache tanpa request tambahan
        if (hasEndEpisodeMarker(eps) && (a.category != ContentCategory.MATURE || MatureMode.show)) {
            val base = MetadataCache.get(a.id) ?: a
            if (base.airing || !base.status.contains("finished", true)) MetadataCache.put(base.copy(airing = false, status = "Finished Airing"))
        }
        return eps
    }
    suspend fun thumbs(a: Anime): Map<Int, String> = sourceFor(a.id, a.category, a.sourceId).episodeThumbs(keyOf(a))
    suspend fun related(a: Anime): List<Anime> = sourceFor(a.id, a.category, a.sourceId).related(keyOf(a))

    /** Satu sumber asal daftar stream di penggabungan (supaya urutan VIP/kuronime tetap bisa dipisah). */
    private data class StreamPack(val sourceId: String, val streams: List<VideoStream>)

    /**
     * Stream episode [n] judul [a]: alamat langsung (ExoPlayer) lebih dulu, embed (WebView) di belakang.
     * Episode cadangan (key berawalan `<sumber>|ep|`) diarahkan ke sumber asalnya; sumber Anime reguler lain (Samehadaku,
     * Kuronime, NinoNime 3, NinoNime 4, NinoNime 5) dicari paralel sebagai cadangan server. NinoNime VIP tetap di depan untuk Samehadaku.
     */
    suspend fun streams(a: Anime, n: Int, info: EpInfo?, extras: Boolean = true): List<VideoStream> {
        var s = sourceFor(a.id, a.category, a.sourceId)
        var key = episodeKey(a, n, info)
        val pref = splitOriginKey(key)
        var originId = pref?.first
        if (pref != null) key = pref.second
        if (originId.isNullOrEmpty()) originId = info?.originSourceId?.takeIf { it.isNotEmpty() }
        if (!originId.isNullOrEmpty() && originId != s.sourceId) byId(originId)?.let { s = it }
        if (!extras || a.category != ContentCategory.ANIME || s !in ANIME_REGULAR) return s.getStreams(key).sortedBy { it.isEmbed }
        val primaryIsSame = s === SamehadakuSource
        val backups = ANIME_REGULAR.filter { it.sourceId != s.sourceId }
        val comps: List<suspend () -> Pair<List<StreamPack>, Boolean>> = backups.map { t ->
            val fn: suspend () -> Pair<List<StreamPack>, Boolean> = {
                val list = backupStreamsFor(a, n, info, t)
                (if (list.isEmpty()) emptyList() else listOf(StreamPack(t.sourceId, list))) to false
            }
            fn
        }
        val (list, _) = AnimeComplement.combineManyWith(
            true,
            { listOf(StreamPack(s.sourceId, s.getStreams(key))) to false },
            comps,
            graceMs = STREAM_GRACE_MS,
            fallbackWaitMs = STREAM_FALLBACK_MS,
        ) { primary, extra ->
            val prim = primary.flatMap { it.streams }
            val ex = extra.flatten().flatMap { it.streams }
            // urutan: NinoNime VIP, lalu server Samehadaku, lalu cadangan sumber lain (Kuronime, NinoNime 3/4/5)
            val ordered = RegularBackup.orderStreams(primaryIsSame, prim, ex, { it.serverName }, KuronimeSource.NAME_VIP)
            listOf(StreamPack("", ordered))
        }
        return list.flatMap { it.streams }.sortedBy { it.isEmbed }
    }

    // Anggaran waktu cadangan harus mencakup alur NinoNime 5: cari -> detail -> ouo.io -> folder MediaFire -> file.
    private const val STREAM_GRACE_MS = 25_000L
    private const val STREAM_FALLBACK_MS = 25_000L
    private const val EPISODE_GRACE_MS = 12_000L
    private const val EPISODE_FALLBACK_MS = 25_000L
    private const val SOURCE_TIMEOUT_MS = 40_000L
    private const val SEARCH_TIMEOUT_MS = 6_000L
    // Pencarian pelengkap (mis. NinoNime 4 yang kadang lambat saat dingin) diberi waktu lebih supaya tidak terpotong grace utama.
    private const val SEARCH_GRACE_MS = 10_000L
    private const val SEARCH_FALLBACK_MS = 15_000L

    /** Kunci episode ber-prefix sumber (`<sourceId>|ep|<keyAsli>`) → (sourceId, keyAsli); null bila bukan. */
    private fun splitOriginKey(key: String): Pair<String, String>? {
        val i = key.indexOf("|ep|")
        if (i <= 0) return null
        val src = key.substring(0, i)
        if (byId(src) == null) return null
        return src to key.substring(i + 4)
    }

    private fun normEpNo(raw: String): String = EpisodeMerge.normNumber(raw) ?: raw.trim()
    private fun wantedNo(n: Int, info: EpInfo?): String =
        normEpNo(info?.noText?.takeIf { it.isNotBlank() } ?: n.toString())

    /** Rujukan judul di sumber cadangan (kunci seri + judul/tipe yang cocok); sentinel [NO_BACKUP] tidak pernah dikembalikan. */
    private data class BackupRef(val key: String, val title: String, val type: String)
    private val NO_BACKUP = BackupRef("", "", "")
    private val backupRefs = java.util.concurrent.ConcurrentHashMap<String, BackupRef>()

    /**
     * Cari kunci judul [a] di [target] lewat [RegularBackup] (kunci judul longgar: BD/Sub Indo/Batch/Uncensored/tanda baca
     * diabaikan; persis atau judul dipotong). Hasil pencarian yang sukses disimpan di cache (termasuk "tidak ada");
     * bila semua pencarian gagal, tidak di-cache supaya dicoba lagi nanti.
     */
    private suspend fun backupRefFor(target: VideoSource, a: Anime): BackupRef? {
        if (a.sourceId == target.sourceId && a.sourceKey.isNotEmpty()) return BackupRef(a.sourceKey, a.title, a.type)
        val ck = "${target.sourceId}|${a.id}|${a.type}|${TitleNorm.matchKey(a.title, a.type)}"
        val cached = backupRefs[ck]
        if (cached != null) return if (cached.key.isEmpty()) null else cached
        if (RegularBackup.matchKey(a.title, a.type).isEmpty()) return null
        val accept: suspend (Anime) -> Boolean = { target.isRegularForBackup(it.sourceKey) }
        val bdCheck: suspend (Anime) -> Boolean = { target.isBdForBackup(it.sourceKey, it.title, it.type) }
        val seen = ArrayList<Anime>()
        var anyOk = false
        var exact: Anime? = null
        for (q in SourceRanges.searchQueries(a.title).take(2)) {
            val res = runCatching { withTimeoutOrNull(SEARCH_TIMEOUT_MS) { target.searchRegular(q, 1) } }.getOrNull()
            if (res != null) {
                anyOk = true
                seen += res
                exact = RegularBackup.pickExact(a.title, a.type, seen, { it.title }, { it.type }, bdCheck, accept)
                if (exact != null) break
            }
        }
        // judul sumber kadang dipotong: baru dicocokkan sebagai awalan setelah semua kata kunci tak memberi yang persis
        val found = exact ?: RegularBackup.pickCut(a.title, a.type, seen, { it.title }, { it.type }, bdCheck, accept)
        if (found != null) {
            val key = found.sourceKey
            if (key.isNotEmpty()) {
                val ref = BackupRef(key, found.title, found.type)
                backupRefs[ck] = ref
                return ref
            }
        }
        if (anyOk) backupRefs[ck] = NO_BACKUP
        return null
    }

    /** Episode [n] dari sumber cadangan [target]: cari judulnya lalu nomor episode yang sama (bukan URL). */
    private suspend fun backupStreamsFor(a: Anime, n: Int, info: EpInfo?, target: VideoSource): List<VideoStream> {
        val wantNo = wantedNo(n, info)
        return withTimeoutOrNull(SOURCE_TIMEOUT_MS) {
            val ref = backupRefFor(target, a) ?: return@withTimeoutOrNull emptyList()
            val eps = target.getEpisodes(ref.key)
            val ep = RegularBackup.pickEpisode(wantNo, eps) { it.noText.ifEmpty { it.n.toString() } }
                ?: return@withTimeoutOrNull emptyList()
            // Utamakan alamat langsung; khusus NinoNime 5 bila direct kosong (mis. folder GoFile), embed web tetap ditawarkan
            val all = target.getStreams(ep.key)
            val direct = all.filter { !it.isEmbed }
            direct.ifEmpty { if (target is AlqanimeSource) all else emptyList() }
        }.orEmpty()
    }

    /**
     * Server susulan untuk episode [n] judul [a] (Drama: NinoNime HD dari BlurayUFR, NinoNime VIP, NinoNime DK), dimuat pemutar
     * SETELAH server utama tampil lalu disisipkan ke daftar "Pilih Server". Untuk judul berlabel Korea (Drakor) server NinoNime DK
     * didahulukan. Kosong untuk kategori lain atau item tanpa padanan di sumber cadangan.
     */
    suspend fun extraStreams(a: Anime, n: Int, info: EpInfo?): List<VideoStream> {
        if (a.category != ContentCategory.DRAMA) return emptyList()
        val s = sourceFor(a.id, a.category, a.sourceId)
        val key = episodeKey(a, n, info)
        val backups = when (s) {
            is DramaSource -> DramaSource.backupStreams(key)          // BlurayUFR + VIP + DK
            is Tap2PlaySource -> DramaSource.backupStreams(key)       // judul dari Tap2Play: cadangan facade biasa
            is VipDramaSource -> KissKhSource.backupStreams(key)      // judul dari VIP: hanya DK yang dicari
            is KissKhSource -> VipDramaSource.backupStreams(key)      // judul dari DK: hanya VIP yang dicari
            else -> emptyList()
        }
        // Drakor: DK lebih dulu, lalu VIP; lainnya biarkan urutan sumber.
        return if (ServerPolicy.isDrakor(a.genres)) backups.sortedBy {
            when {
                it.serverName.startsWith("NinoNime DK") -> 0
                it.serverName.startsWith("NinoNime VIP") -> 1
                else -> 2
            }
        } else backups
    }
}
