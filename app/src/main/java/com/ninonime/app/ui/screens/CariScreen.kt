package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.material3.Icon
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import com.ninonime.app.data.fmtScore
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.cover.CoverShape
import com.ninonime.app.ui.cover.CoverBadge
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.airLabel
import com.ninonime.app.data.airShort
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/** Ingatan layar Cari: pilihan section, serta kata & jenis TERPISAH per section (Anime dan Donghua tidak saling mengubah). */
internal object SearchStore {
    var section by mutableStateOf(ContentCategory.ANIME)
    val query = mutableStateMapOf<ContentCategory, String>()
    val type = mutableStateMapOf<ContentCategory, String>()
    val status = mutableStateMapOf<ContentCategory, String>()   // "" semua | on | done
    val genres = mutableStateMapOf<ContentCategory, List<String>>()   // 0..2 slug genre per section (irisan)
    val sort = mutableStateMapOf<ContentCategory, String>()     // update | latest | popular | title | titlereverse
    // false = daftar kartu, true = grid sampul saja; diingat walau aplikasi ditutup
    var grid by mutableStateOf(com.ninonime.app.data.Supa.prefs().getBoolean("cari_grid", false))
        private set
    fun saveGrid(v: Boolean) { grid = v; com.ninonime.app.data.Supa.prefs().edit().putBoolean("cari_grid", v).apply() }

    /** Hasil + posisi gulir per pencarian: kembali dari Info anime menampilkan daftar yang sama seketika (tanpa memuat ulang / lompat ke atas). */
    class Mem(val items: List<Anime>, val page: Int, val next: Boolean, /** false = sebagian sumber belum menjawab saat layar ditinggalkan: dilanjutkan saat kembali */ val done: Boolean = true)
    // dibatasi (LRU): kombinasi kata/filter/genre bisa banyak; hanya dipakai di utas UI
    val mem = lru<Mem>(40)
    val pos = lru<Pair<Int, Int>>(80)
    /** Kunci (pencarian+filter+tab, kata mentah) terakhir yang sudah ditampilkan. Bertahan saat layar ditinggalkan, jadi kembali dari Info tidak dianggap perubahan. */
    var lastShown: Any? = null
    private fun <V> lru(max: Int): LinkedHashMap<Any, V> = object : LinkedHashMap<Any, V>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Any, V>?): Boolean = size > max
    }
}

/** Pilihan jenis per section. Pasangan = (nilai ke API, label). Donghua memakai jenis yang ada di katalognya. */
private fun typesOf(c: ContentCategory) =
    if (c == ContentCategory.DRAMA) listOf("" to "Semua", "Series" to "Series", "Movie" to "Film")
    else if (c == ContentCategory.ANIME) listOf("" to "Semua", "TV" to "TV", "BD" to "BD", "Movie" to "Movie", "OVA" to "OVA", "ONA" to "ONA", "Special" to "Special")
    else listOf("" to "Semua", "TV" to "TV", "Movie" to "Movie", "ONA" to "ONA")

/** Daftar genre per section: "anime" | "donghua" | "drama". */
private fun genreKind(c: ContentCategory) = when (c) { ContentCategory.DONGHUA -> "donghua"; ContentCategory.DRAMA -> "drama"; else -> "anime" }

private const val DEFAULT_SORT = "popular"
private val STATUS_OPTS = listOf("" to "Semua", "on" to "Ongoing", "done" to "Completed")
private val SORT_OPTS = listOf("update" to "Update", "latest" to "Terbaru", "popular" to "Populer", "title" to "A-Z", "titlereverse" to "Z-A")
private val PickRed = Color(0xFFE11D48)

private class SearchKey(val cat: ContentCategory, val q: String, val type: String, val status: String, val sort: String, val genres: List<String> = emptyList()) {
    override fun equals(other: Any?) = other is SearchKey && other.cat == cat && other.q == q && other.type == type && other.status == status && other.sort == sort && other.genres == genres
    override fun hashCode() = ((((cat.hashCode() * 31 + q.hashCode()) * 31 + type.hashCode()) * 31 + status.hashCode()) * 31 + sort.hashCode()) * 31 + genres.hashCode()
}

/**
 * Pencarian dipisah per section (Anime | Donghua): tiap section punya kata, filter jenis, dan hasil sendiri.
 * Kata kosong = daftar terpopuler section itu. Ada loading, kosong, dan "Coba lagi" bila galat; halaman berikutnya dimuat otomatis di ujung daftar.
 */
@Composable
fun CariScreen() {
    val cat = SearchStore.section
    val query = SearchStore.query[cat].orEmpty()
    val type = SearchStore.type[cat].orEmpty().let { t -> if (typesOf(cat).any { it.first == t }) t else "" }
    LaunchedEffect(cat, type) { if (SearchStore.type[cat].orEmpty() != type) SearchStore.type[cat] = type }      // filter yang tak ada di tab ini kembali ke Semua
    // kata dipakai mencari setelah jeda mengetik; ganti section/jenis langsung berlaku
    var applied by remember(cat) { mutableStateOf(query.trim()) }
    LaunchedEffect(query, cat) { if (query.trim() != applied) { delay(300); applied = query.trim() } }
    val status = SearchStore.status[cat].orEmpty().let { v -> if (STATUS_OPTS.any { it.first == v }) v else "" }
    val sort = SearchStore.sort[cat].orEmpty().let { v -> if (SORT_OPTS.any { it.first == v }) v else DEFAULT_SORT }
    val dismissField = com.ninonime.app.ui.common.rememberKeyboardDismiss()
    var filterOpen by remember { mutableStateOf(false) }
    var genreOpen by remember { mutableStateOf(false) }
    val genres = com.ninonime.app.data.source.GenreLogic.normalize(SearchStore.genres[cat].orEmpty())
    val genreNames = remember(cat) { com.ninonime.app.data.source.GenreLogic.listFor(genreKind(cat)).toMap() }
    val key = SearchKey(cat, applied, type, status, sort, genres)

    val saved = remember(key) { SearchStore.mem[key] }
    var items by remember(key) { mutableStateOf<List<Anime>?>(saved?.items) }
    var page by remember(key) { mutableIntStateOf(saved?.page ?: 1) }
    var hasNext by remember(key) { mutableStateOf(saved?.next ?: false) }
    var failed by remember(key) { mutableStateOf(false) }
    var more by remember(key) { mutableStateOf(false) }
    var moreFailed by remember(key) { mutableStateOf(false) }
    var finding by remember(key) { mutableStateOf(false) }      // hasil pertama sudah tampil, sumber lain masih ditunggu
    val scope = rememberCoroutineScope()
    var reload by remember { mutableIntStateOf(0) }
    // daftar yang satu halamannya bisa saja tidak menambah judul baru walau masih ada lanjutannya
    val deep = genres.isNotEmpty() || com.ninonime.app.data.source.SourceRegistry.typeListed(cat, applied, type)
    /**
     * Muat halaman logis [from]; dengan filter genre atau daftar satu jenis, jendela yang tak menyisakan item baru padahal server bilang masih ada dilewati otomatis
     * (maks. [com.ninonime.app.data.source.GenreLogic.MAX_EMPTY_SKIPS] kali). Mengembalikan hasil + halaman logis terakhir yang dibaca.
     */
    suspend fun fetchSkippingEmpty(from: Int, have: () -> Set<Int>): Pair<com.ninonime.app.data.AnimePage, Int> {
        var p = from
        var r = com.ninonime.app.data.source.SourceRegistry.searchGenres(cat, applied, type, status, sort, genres, p)
        var skips = 0
        while (deep && r.next && skips < com.ninonime.app.data.source.GenreLogic.MAX_EMPTY_SKIPS && r.items.none { it.id !in have() }) {
            p++; skips++
            r = com.ninonime.app.data.source.SourceRegistry.searchGenres(cat, applied, type, status, sort, genres, p)
        }
        return r to p
    }
    // tab Drama saat masih "Coming Soon" (build global): tidak memanggil sumber/mock sama sekali
    val soon = cat == ContentCategory.DRAMA && com.ninonime.app.data.source.drama.DramaConfig.teaser
    LaunchedEffect(key, reload) {
        if (soon) return@LaunchedEffect
        if (items != null && saved?.done != false && reload == 0) return@LaunchedEffect       // sudah ada (kembali dari Info): tidak memuat ulang
        failed = false
        try {
            if (deep) {
                val (r, p) = fetchSkippingEmpty(1) { emptySet() }
                items = r.items; hasNext = r.next; page = p; SearchStore.mem[key] = SearchStore.Mem(r.items, p, r.next)
            } else {
                // hasil sumber tercepat tampil dulu, yang menyusul digabung ke daftar yang sama
                val had = items.orEmpty().size
                com.ninonime.app.data.source.SourceRegistry.searchSteps(cat, applied, type, status, sort, genres).collect { s ->
                    if (page > 1 || more) return@collect                                  // "Muat lagi" sudah dipakai: daftar halaman 1 tidak diganti lagi
                    finding = !s.settled
                    if (!s.settled && s.items.size < had) return@collect                  // dilanjutkan setelah kembali: jangan menyusutkan yang sudah tampil
                    items = s.items; hasNext = s.next
                    SearchStore.mem[key] = SearchStore.Mem(s.items, 1, s.next, done = false)
                }
                SearchStore.mem[key]?.let { m -> SearchStore.mem[key] = SearchStore.Mem(m.items, m.page, m.next) }
            }
        } catch (e: CancellationException) { throw e
        } catch (e: Exception) { if (items == null) failed = true
        } finally { finding = false }
    }
    val open = LocalOpenAnime.current
    // halaman berikutnya hanya dimuat saat tombol "Muat lagi" diketuk. State di atas terikat ke [key], jadi hasil yang telat datang
    // setelah ganti pencarian hanya menulis ke state lama dan tidak mengotori daftar baru.
    fun loadMore() {
        if (more) return
        more = true; moreFailed = false
        scope.launch {
            try {
                val have = items.orEmpty().mapTo(HashSet()) { it.id }
                val (r, p) = fetchSkippingEmpty(page + 1) { have }
                // gabung LINTAS halaman: id sama dilewati, judul kembar tidak ditambah; kartu yang lebih sehat (seri asli vs tebakan
                // dari postingan episode/batch) menggantikan kartu lama di posisinya
                val src = com.ninonime.app.data.source.SourceRegistry.forCategory(cat)
                val merged = com.ninonime.app.data.source.samehadaku.SearchLogic.mergePages(
                    items.orEmpty(), r.items, { it.title }, { it.id }, { src?.searchRank(it) ?: 0 },
                )
                val fresh = merged.filter { it.id !in have }
                items = merged
                // daftar biasa: halaman yang tidak menambah item baru = habis. Dengan genre / daftar satu jenis: jendela kosong sudah dilewati otomatis;
                // masih kosong setelah itu tapi server bilang ada lagi -> "Muat lagi" tetap tampil (pengguna yang memutuskan)
                hasNext = r.next && (fresh.isNotEmpty() || deep); page = p
                SearchStore.mem[key] = SearchStore.Mem(items.orEmpty(), page, hasNext)
            } catch (e: CancellationException) { throw e
            } catch (e: Exception) { moreFailed = true
            } finally { more = false }
        }
    }

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
            Text("Cari", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 32.sp))
            Box(Modifier.padding(top = 12.dp)) {
                // tab Drama selalu ada (build global: badge "Soon" dan isinya Coming Soon); 18+ tidak pernah ada di sini
                val secs = listOf(ContentCategory.ANIME, ContentCategory.DONGHUA, ContentCategory.DRAMA)
                val subs = if (com.ninonime.app.data.source.drama.DramaConfig.teaser) listOf("", "", "Soon") else emptyList()
                LvTabs(secs.map { when (it) { ContentCategory.DONGHUA -> "Donghua"; ContentCategory.DRAMA -> "Drama"; else -> "Anime" } }, secs.indexOf(cat).coerceAtLeast(0), subs) { SearchStore.section = secs[it] }
            }
            // judul contoh yang diketik di kolomnya: terbaru selang-seling dengan terpopuler, mengikuti tabnya
            val topList: List<Anime> = if (applied.isEmpty()) items.orEmpty() else emptyList()
            val hints = remember(cat, topList) {
                val store = com.ninonime.app.data.HomeStore
                val (fresh, top) = when (cat) {
                    ContentCategory.DONGHUA -> store.donghuaSeason.orEmpty() to store.shelf["donghua"].orEmpty()
                    ContentCategory.DRAMA -> store.shelf["drama"].orEmpty() to emptyList<Anime>()
                    else -> store.season.toList() to store.hot.orEmpty()
                }
                com.ninonime.app.data.SearchHints.titles(fresh.take(12).map { it.title }, (topList.take(12) + top).map { it.title })
            }
            if (!soon) NnField(
                "", query, { if (it.length <= 60) SearchStore.query[cat] = it }, Modifier.padding(top = 10.dp),
                placeholder = when (cat) { ContentCategory.ANIME -> "Cari judul anime"; ContentCategory.DRAMA -> "Cari drama atau film"; else -> "Cari judul donghua" }, leading = "search",
                keyboard = KeyboardOptions(imeAction = ImeAction.Search), actions = androidx.compose.foundation.text.KeyboardActions(onSearch = { applied = query.trim(); dismissField() }), typing = hints,
            )
            if (!soon) Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
              Box(Modifier.weight(1f).horizontalScroll(rememberScrollState())) {
                  Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                      MorphChips(typesOf(cat), type) { SearchStore.type[cat] = it }
                      val label = com.ninonime.app.data.source.GenreLogic.chipLabel(genres, genreNames)
                      Text(
                          label, fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, color = if (genres.isNotEmpty()) Color.White else Nn.Soft,
                          modifier = Modifier.clip(CircleShape).background(if (genres.isNotEmpty()) PickRed else Nn.S1)
                              .border(1.dp, if (genres.isNotEmpty()) PickRed else Nn.Line, CircleShape).clickable { genreOpen = true }.padding(horizontal = 14.dp, vertical = 8.dp),
                      )
                      if (genres.size == 2) Icon(
                          NnIcons.get("x", 2f), "Hapus genre", tint = Nn.Soft,
                          modifier = Modifier.size(28.dp).clip(CircleShape).background(Nn.S1).clickable { SearchStore.genres[cat] = emptyList() }.padding(6.dp),
                      )
                  }
              }
              // filter lengkap: Status Penayangan + Tipe + Urutkan (Terapkan / Reset)
              val filterActive = status.isNotEmpty() || type.isNotEmpty() || sort != DEFAULT_SORT
              Box(
                  Modifier.size(36.dp).clip(CircleShape).background(Nn.S1).border(1.dp, if (filterActive) PickRed.copy(alpha = .7f) else Nn.Line, CircleShape).clickable { filterOpen = true },
                  contentAlignment = Alignment.Center,
              ) { Icon(NnIcons.get("filter", 2f), "Filter", tint = if (filterActive) PickRed else Nn.Soft, modifier = Modifier.size(18.dp)) }
              // ganti tampilan: daftar kartu ⇄ grid 3 kolom (sampul saja)
              Box(
                  Modifier.size(36.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable { SearchStore.saveGrid(!SearchStore.grid) },
                  contentAlignment = Alignment.Center,
              ) { Icon(NnIcons.get(if (SearchStore.grid) "list" else "grid", 2f), if (SearchStore.grid) "Tampilan daftar" else "Tampilan grid sampul", tint = Nn.Soft, modifier = Modifier.size(18.dp)) }
            }
        }
        if (soon) { ComingSoonPane(Modifier.weight(1f)); return@Column }
        if (genreOpen) GenreSheet(
            cat, genres, onClose = { genreOpen = false },
            onChange = { SearchStore.genres[cat] = it },
        )
        if (filterOpen) SearchFilterSheet(
            cat, type, status, sort, onClose = { filterOpen = false },
            onApply = { t, st, so -> SearchStore.type[cat] = t; SearchStore.status[cat] = st; SearchStore.sort[cat] = so; filterOpen = false },
        )
        // Samehadaku: poster vertikal hasil latar belakang (cache poster seri) menggantikan cuplikan episode landscape tanpa muat ulang, seperti Beranda
        val posters by com.ninonime.app.data.source.samehadaku.SamehadakuSource.posterUpdates.collectAsState()
        // dihitung ulang hanya bila hasil / poster / metadata berubah (bukan tiap rekomposisi, mis. saat layar dibuka kembali dari tab lain)
        val metaV = MetadataCache.version
        val (l, hydrated) = remember(items, posters, metaV) {
            fun withPoster(a: Anime): Anime = if (a.sourceId == "samehadaku") posters[a.sourceKey]?.let { if (it != a.cover) a.copy(cover = it) else a } ?: a else a
            // kartu yang terbukti 404 (mis. setelah dibuka dan gagal) tidak ditampilkan lagi, termasuk di daftar yang dipulihkan dari ingatan
            val src = com.ninonime.app.data.source.SourceRegistry.forCategory(cat)
            val base = items?.filterNot { src?.isDeadKey(it.sourceKey) == true }?.map(::withPoster)
            // metadata kartu daftar dilengkapi seperti Beranda: yang sudah ada di cache langsung dipakai, sisanya diambil di latar belakang
            base to base?.let { MetadataCache.hydrate(it).map(::withPoster) }
        }
        LaunchedEffect(l?.size, SearchStore.grid) { if (l != null && !SearchStore.grid) MetadataCache.enrichInBackground(l) }
        val p0 = remember(key) { SearchStore.pos[key] ?: (0 to 0) }
        val gState = androidx.compose.foundation.lazy.grid.rememberLazyGridState(p0.first, p0.second)
        val lState = androidx.compose.foundation.lazy.rememberLazyListState(p0.first, p0.second)
        // hasil yang menyusul bisa masuk di atas kartu pertama: selama belum digulir, daftarnya tetap menampilkan yang teratas
        androidx.compose.runtime.DisposableEffect(items) {
            if (!gState.isScrollInProgress && gState.firstVisibleItemIndex == 0 && gState.firstVisibleItemScrollOffset == 0) gState.requestScrollToItem(0)
            if (!lState.isScrollInProgress && lState.firstVisibleItemIndex == 0 && lState.firstVisibleItemScrollOffset == 0) lState.requestScrollToItem(0)
            onDispose {}
        }
        // mulai menggulir hasil → keyboard tertutup supaya daftar terlihat lega
        val dismissKb = com.ninonime.app.ui.common.rememberKeyboardDismiss()
        LaunchedEffect(gState, lState) {
            androidx.compose.runtime.snapshotFlow { gState.isScrollInProgress || lState.isScrollInProgress }.collect { if (it) dismissKb() }
        }
        androidx.compose.runtime.DisposableEffect(key) {
            onDispose {
                SearchStore.pos[key] = if (SearchStore.grid) gState.firstVisibleItemIndex to gState.firstVisibleItemScrollOffset
                else lState.firstVisibleItemIndex to lState.firstVisibleItemScrollOffset
            }
        }
        // ganti filter / section / kata → daftar baru mulai dari paling atas. Kedua state gulir hidup lebih lama daripada [key], jadi tanpa ini posisi lama
        // terbawa ke hasil baru. Tidak berlaku saat layar baru dibuka (kembali dari tab lain / Info anime): di sana posisi dipulihkan dari SearchStore.pos.
        // Dua langkah: (1) langsung saat kata ketikan / filter / tab berubah, (2) sekali lagi begitu hasil baru benar-benar tampil, karena
        // pada langkah 1 daftar bisa sedang berganti spinner (belum terpasang) dan posisi lama bisa terbawa ke hasil baru.
        // requestScrollToItem supaya instan dan tidak menunggu tampilan yang sedang tidak dipasang; dua state (list & grid) selalu direset bersama sehingga ganti mode List/Grid ikut di atas.
        val needTop = remember { mutableStateOf(false) }
        LaunchedEffect(key, query) {
            val now = key to query.trim()
            val last = SearchStore.lastShown
            SearchStore.lastShown = now
            // komposisi awal / kembali dari Info (nilai sama dengan terakhir) → posisi dipulihkan, tidak direset
            if (last != null && last != now) {
                needTop.value = true
                gState.requestScrollToItem(0); lState.requestScrollToItem(0)
            }
        }
        LaunchedEffect(needTop.value, l != null) {
            if (needTop.value && l != null) {
                gState.requestScrollToItem(0); lState.requestScrollToItem(0)
                needTop.value = false
            }
        }
        when {
            failed && l == null -> Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pencarian belum bisa dimuat.", color = Nn.RedT, fontSize = 13.sp, textAlign = TextAlign.Center)
                NnButton("Coba lagi", { reload++ }, primary = false)
            }
            l == null -> Box(Modifier.fillMaxWidth().padding(top = 50.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            }
            l.isEmpty() && hasNext && genres.isNotEmpty() -> Column(Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("Belum ketemu di halaman awal untuk genre ${com.ninonime.app.data.source.GenreLogic.chipLabel(genres, genreNames)}.", color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center)
                ListFoot(true, more, moreFailed) { loadMore() }
            }
            l.isEmpty() -> Text(
                if (applied.isEmpty()) if (genres.isEmpty()) "Belum ada ${cat.label()} untuk jenis ini." else "Belum ada ${cat.label()} dengan genre ${com.ninonime.app.data.source.GenreLogic.chipLabel(genres, genreNames)}." else SEARCH_EMPTY,
                color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp),
            )
            else -> if (SearchStore.grid) LazyVerticalGrid(
                state = gState, columns = GridCells.Adaptive(minSize = 104.dp), modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (applied.isEmpty()) item(key = "pop", span = { GridItemSpan(maxLineSpan) }) { Text(SORT_OPTS.first { it.first == sort }.second.let { if (sort == DEFAULT_SORT) "Terpopuler" else "Urut: $it" }, fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp)) }
                // selama masih ada halaman berikutnya, baris terakhir yang belum penuh ditahan dulu supaya ujung grid tidak bolong
                val shown = if (hasNext && !finding && l.size >= 3) l.take(l.size / 3 * 3) else l
                gridItems(shown.distinctBy { it.id }, key = { it.id }, contentType = { "cover" }) { a -> CoverCell(a, if (applied.isEmpty()) Modifier else Modifier.animateItem()) { open(a, "cari-g") } }
                item(key = "foot", span = { GridItemSpan(maxLineSpan) }) { ListFoot(hasNext, more || finding, moreFailed) { loadMore() } }
            } else LazyColumn(
                state = lState, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (applied.isEmpty()) item(key = "pop") { Text(SORT_OPTS.first { it.first == sort }.second.let { if (sort == DEFAULT_SORT) "Terpopuler" else "Urut: $it" }, fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp)) }
                items((hydrated ?: l.orEmpty()).distinctBy { it.id }, key = { it.id }, contentType = { "card" }) { a -> CatCard(a, if (applied.isEmpty()) Modifier else Modifier.animateItem(), from = "cari", air = airLabel(a)) { open(a, "cari") } }
                item(key = "foot") { ListFoot(hasNext, more || finding, moreFailed) { loadMore() } }
            }
        }
    }
}

/** Kartu hasil pencarian: jadwal rilis (atau skor bila tidak ada jadwalnya) di sudut sampul, judul dua baris. */
@Composable
private fun CoverCell(a: Anime, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val key = coverKey(a.id, "cari-g")
    val decor = rememberCardDecor(key)
    Column(modifier.clickable(onClick = onClick), Arrangement.spacedBy(7.dp)) {
        Box(Modifier.fillMaxWidth().sharedCover(key).aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) {
            PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize())
            // kapan rilis: ongoing → "Sab · 00:16", ditunda → "Ditunda"
            val air = airShort(a)
            val text = air ?: if (a.type.equals("Movie", true)) "Film" else fmtScore(a.score)
            if (text.isNotEmpty()) CoverBadge(text, Modifier.align(Alignment.TopStart).padding(6.dp).graphicsLayer { alpha = decor.value }, color = if (air == "Ditunda") Nn.RedT else Nn.Gold)
        }
        CoverTitle(a.title)
    }
}

/** Dasar daftar: masih ada → tombol "Muat lagi" (spinner saat memuat; "Coba lagi" hanya bila memang gagal); habis → penanda paling bawah. */
@Composable
private fun ListFoot(hasNext: Boolean, loading: Boolean, failed: Boolean, onMore: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), contentAlignment = Alignment.Center) {
        when {
            loading -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
            failed -> Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("Gagal memuat halaman berikutnya.", color = Nn.RedT, fontSize = 12.5.sp)
                NnButton("Coba lagi", onMore, primary = false)
            }
            hasNext -> Text(
                "Muat lagi", color = Nn.Gold, fontSize = 14.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(CircleShape).border(1.dp, Nn.Gold.copy(alpha = .5f), CircleShape).clickable(onClick = onMore).padding(horizontal = 22.dp, vertical = 10.dp),
            )
            else -> Text("Kamu sudah sampai paling bawah", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center)
        }
    }
}

private fun ContentCategory.label() = when (this) { ContentCategory.ANIME -> "anime"; ContentCategory.DRAMA -> "drama"; else -> "donghua" }

/** Lembar filter Cari: Status Penayangan, Tipe, Urutkan. Terapkan memakai semua pilihan sekaligus; Reset mengembalikan semuanya ke bawaan. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun SearchFilterSheet(cat: ContentCategory, type0: String, status0: String, sort0: String, onClose: () -> Unit, onApply: (String, String, String) -> Unit) {
    var type by remember { mutableStateOf(type0) }
    var status by remember { mutableStateOf(status0) }
    var sort by remember { mutableStateOf(sort0) }
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text("Filter", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp, bottom = 6.dp))
            @Composable fun group(label: String, opts: List<Pair<String, String>>, sel: String, set: (String) -> Unit) {
                Text(label, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 10.dp))
                androidx.compose.foundation.layout.FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    opts.forEach { (k, l) ->
                        Text(
                            l, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false,
                            modifier = Modifier.clip(CircleShape).background(if (sel == k) PickRed else Color(0xFF2A2E3D)).clickable { set(k) }.padding(horizontal = 18.dp, vertical = 11.dp),
                        )
                    }
                }
            }
            group("Status Penayangan", STATUS_OPTS, status) { status = it }
            group("Tipe", typesOf(cat), type) { type = it }
            group("Urutkan Berdasarkan", SORT_OPTS, sort) { sort = it }
            Row(Modifier.fillMaxWidth().padding(top = 24.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.weight(1f).height(56.dp).clip(CircleShape).background(Color(0xFF2A2E3D)).clickable { type = ""; status = ""; sort = DEFAULT_SORT },
                    contentAlignment = Alignment.Center,
                ) { Text("Reset", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
                Box(
                    Modifier.weight(1f).height(56.dp).clip(CircleShape).background(PickRed).clickable { onApply(type, status, sort) },
                    contentAlignment = Alignment.Center,
                ) { Text("Terapkan", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
            }
        }
    }
}

/** Lembar pilih genre (maks. [com.ninonime.app.data.source.GenreLogic.MAX]); daftar mengikuti tab Anime/Donghua dan tak pernah memuat genre 18+. */
@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class, androidx.compose.foundation.layout.ExperimentalLayoutApi::class)
@Composable
private fun GenreSheet(cat: ContentCategory, selected: List<String>, onClose: () -> Unit, onChange: (List<String>) -> Unit) {
    val all = remember(cat) { com.ninonime.app.data.source.GenreLogic.listFor(genreKind(cat)) }
    val max = com.ninonime.app.data.source.GenreLogic.MAX
    androidx.compose.material3.ModalBottomSheet(
        onDismissRequest = onClose, sheetState = androidx.compose.material3.rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Row(Modifier.fillMaxWidth().padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Genre ${cat.label().replaceFirstChar { it.uppercase() }}", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("Maks. $max genre (${selected.size}/$max)", fontSize = 12.5.sp, color = if (selected.size >= max) Nn.Gold else Nn.Mu)
            }
            androidx.compose.foundation.layout.FlowRow(
                Modifier.padding(top = 14.dp).height(300.dp).verticalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                all.forEach { (slug, name) ->
                    val on = slug in selected
                    val blocked = !on && selected.size >= max
                    Text(
                        name, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        color = if (blocked) Color(0xFF6B7186) else Color.White,
                        modifier = Modifier.clip(CircleShape).background(if (on) PickRed else Color(0xFF2A2E3D))
                            .then(if (blocked) Modifier else Modifier.clickable { onChange(com.ninonime.app.data.source.GenreLogic.toggle(selected, slug)) })
                            .padding(horizontal = 18.dp, vertical = 11.dp),
                    )
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    Modifier.weight(1f).height(52.dp).clip(CircleShape).background(Color(0xFF2A2E3D)).clickable { onChange(emptyList()) },
                    contentAlignment = Alignment.Center,
                ) { Text("Hapus", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
                Box(
                    Modifier.weight(1f).height(52.dp).clip(CircleShape).background(PickRed).clickable(onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Text("Selesai", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
            }
        }
    }
}

/** Pesan kosong pencarian (sama untuk Tontonan & Komik): hasil yang tidak memuat semua kata kueri sudah dibuang. */
internal const val SEARCH_EMPTY = "Tidak ditemukan. Coba kata lain, atau ganti sumbernya di atas."
