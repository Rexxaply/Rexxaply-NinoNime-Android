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
import com.ninonime.app.data.source.anichin.AnichinSource
import com.ninonime.app.data.source.animasu.AnimasuSource
import com.ninonime.app.data.source.drama.BlurayUfrSource
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.data.source.drama.DramaSource
import com.ninonime.app.data.source.drama.KissKhSource
import com.ninonime.app.data.source.drama.VipDramaSource
import com.ninonime.app.data.source.kuronime.KuronimeSource
import com.ninonime.app.data.source.nekopoi.NekopoiSource
import com.ninonime.app.data.source.samehadaku.SamehadakuSource
import com.ninonime.app.ui.player.ServerPolicy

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
        KissKhSource, VipDramaSource,
    )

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
    private suspend fun animeMerged(useComplement: Boolean, primary: suspend () -> AnimePage, complement: suspend () -> AnimePage): AnimePage {
        val (items, next) = AnimeComplement.combine(useComplement, { primary().let { it.items to it.next } }, { complement().let { it.items to it.next } }, { it.title }, { it.type })
        return AnimePage(items, next)
    }
    /** "Musim ini" / New Update (Anime), berhalaman. */
    suspend fun season(page: Int): AnimePage = animeMerged(page <= 1, { anime.latestPage(page) }, { animeComplement.latestPage(1) })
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
        "anime" -> animeMerged(true, { AnimePage(anime.shelf(), false) }, { AnimePage(animeComplement.shelf(), false) }).items.take(10)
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

    private suspend fun searchInRaw(cat: ContentCategory, q: String, type: String, page: Int): AnimePage =
        if (cat == ContentCategory.MATURE) AnimePage(emptyList(), false)
        else if (cat == ContentCategory.ANIME && q.isNotBlank()) animeMerged(page <= 1, { anime.searchPage(q, type, page) }, { animeComplement.searchPage(q, type, 1) })
        else forCategory(cat)?.searchPage(q, type, page) ?: AnimePage(emptyList(), false)

    /** Pencarian + saringan Status Penayangan & Urutan (tab Cari). Sumber tanpa parameter itu menyaring hasilnya di aplikasi. */
    suspend fun searchFiltered(cat: ContentCategory, q: String, type: String, status: String, sort: String, page: Int): AnimePage =
        strict(q, searchFilteredRaw(cat, q, type, status, sort, page))

    private suspend fun searchFilteredRaw(cat: ContentCategory, q: String, type: String, status: String, sort: String, page: Int): AnimePage =
        if (cat == ContentCategory.MATURE) AnimePage(emptyList(), false)
        else if (cat == ContentCategory.ANIME && q.isNotBlank() && status.isEmpty())
            animeMerged(page <= 1, { anime.searchFiltered(q, type, status, sort, page) }, { animeComplement.searchPage(q, type, 1) })
        else forCategory(cat)?.searchFiltered(q, type, status, sort, page) ?: AnimePage(emptyList(), false)

    /** Seperti [searchFiltered] + 1-2 genre (irisan). 18+ tetap kosong; genre dewasa disaring di [GenreLogic.normalize]. */
    suspend fun searchGenres(cat: ContentCategory, q: String, type: String, status: String, sort: String, genres: List<String>, page: Int): AnimePage =
        if (cat == ContentCategory.MATURE) AnimePage(emptyList(), false)
        else if (cat == ContentCategory.ANIME && genres.isEmpty()) searchFiltered(cat, q, type, status, sort, page)
        else strict(q, forCategory(cat)?.searchGenres(q, type, status, sort, genres, page) ?: AnimePage(emptyList(), false))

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
        val start = SourceRanges.of(id)?.let { SourceRanges.startOf(it.sourceId) } ?: return false
        return key.isNotBlank() && stableId(start, key) == id
    }
    const val NOT_FOUND_MSG = "Judul ini belum ditemukan di sumbernya. Ketuk untuk coba lagi."

    suspend fun episodes(a: Anime): List<EpInfo> {
        val eps = sourceFor(a.id, a.category, a.sourceId).getEpisodes(keyOf(a))
        // label episode "END/TAMAT/[FINAL]" lebih dipercaya daripada status Ongoing dari sumber; diperbarui di cache tanpa request tambahan
        if (hasEndEpisodeMarker(eps) && (a.category != ContentCategory.MATURE || MatureMode.show)) {
            val base = MetadataCache.get(a.id) ?: a
            if (base.airing || !base.status.contains("finished", true)) MetadataCache.put(base.copy(airing = false, status = "Finished Airing"))
        }
        return eps
    }
    suspend fun thumbs(a: Anime): Map<Int, String> = sourceFor(a.id, a.category, a.sourceId).episodeThumbs(keyOf(a))
    suspend fun related(a: Anime): List<Anime> = sourceFor(a.id, a.category, a.sourceId).related(keyOf(a))

    /** Stream episode [n] judul [a]: alamat langsung (ExoPlayer) lebih dulu, embed (WebView) di belakang. */
    suspend fun streams(a: Anime, n: Int, info: EpInfo?, extras: Boolean = true): List<VideoStream> {
        val s = sourceFor(a.id, a.category, a.sourceId)
        val key = episodeKey(a, n, info)
        if (!extras || s !== SamehadakuSource || a.category != ContentCategory.ANIME) return s.getStreams(key).sortedBy { it.isEmbed }
        // Samehadaku: server NinoNime VIP (Kuronime) disisipkan di DEPAN daftar Direct. Dicari paralel dengan server utama; keterlambatan
        // atau galatnya tidak pernah menggagalkan/menunda server utama lebih dari STREAM_GRACE_MS. Bila Samehadaku gagal, VIP jadi cadangan.
        val (list, _) = AnimeComplement.combineWith(
            true, { s.getStreams(key) to false }, { kuronimeStreams(a, n) to false }, graceMs = STREAM_GRACE_MS,
        ) { primary, extra ->
            // urutan: NinoNime VIP, lalu server Samehadaku, lalu cadangan Kuronime lain (NinoNime Lokalan)
            val (vip, backup) = extra.partition { it.serverName == KuronimeSource.NAME_VIP }
            vip + primary + backup
        }
        return list.sortedBy { it.isEmbed }
    }

    private const val STREAM_GRACE_MS = 4000L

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
    /** id judul Samehadaku → kunci judulnya di Kuronime ("" = dicari dan tidak ada); hanya hasil pencarian yang sukses disimpan. */
    private val kuroKeys = java.util.concurrent.ConcurrentHashMap<Int, String>()

    /** Stream Direct Kuronime untuk episode [n] judul [a] (cocok lewat [TitleNorm] + nomor episode); kosong bila tidak ada kecocokan. */
    private suspend fun kuronimeStreams(a: Anime, n: Int): List<VideoStream> {
        var key = kuroKeys[a.id]
        if (key == null) {
            val want = TitleNorm.dedupeKey(a.title, a.type)
            val seen = ArrayList<Anime>()
            var exact: Anime? = null
            if (want.isNotEmpty()) for (q in SourceRanges.searchQueries(a.title).take(2)) {
                seen += animeComplement.search(q, 1)
                exact = seen.firstOrNull { TitleNorm.dedupeKey(it.title, it.type) == want }
                if (exact != null) break
            }
            // judul Samehadaku kadang dipotong: baru dicocokkan sebagai awalan setelah semua kata kunci tak memberi yang persis
            val found = (exact ?: TitleNorm.pick(a.title, a.type, seen, { it.title }, { it.type }))?.sourceKey.orEmpty()
            kuroKeys[a.id] = found; key = found
        }
        if (key.isEmpty()) return emptyList()
        val ep = animeComplement.getEpisodes(key).firstOrNull { it.n == n } ?: return emptyList()
        return animeComplement.getStreams(ep.key).filter { !it.isEmbed }
    }
}
