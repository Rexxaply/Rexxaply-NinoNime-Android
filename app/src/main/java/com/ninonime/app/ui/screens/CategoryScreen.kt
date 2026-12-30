package com.ninonime.app.ui.screens

import com.ninonime.app.ui.cover.CoverBadge
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.PosterItem
import com.ninonime.app.data.source.drama.DramaShelf
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import com.ninonime.app.ui.common.NnMenu
import com.ninonime.app.ui.common.NnMenuItem
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Browse
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.fmtDate
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.statusName
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.ScoreBadge
import com.ninonime.app.data.episodeSummary
import androidx.compose.foundation.lazy.items
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.anIn
import com.ninonime.app.ui.common.slideInRight
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlin.math.min

private val SORT_OPTS = listOf("upd" to "Update terbaru", "new" to "Rilis terbaru", "pop" to "Paling populer", "score" to "Skor tertinggi", "az" to "Judul A–Z")
private val PickRed = Color(0xFFE11D48)

/** Pilihan tampilan (detail / grid sampul) disimpan di HP, tetap ada walau aplikasi ditutup. */
private object CatPrefs {
    var grid by mutableStateOf(com.ninonime.app.data.Supa.prefs().getBoolean("cat_grid", false))
        private set
    fun save(v: Boolean) { grid = v; com.ninonime.app.data.Supa.prefs().edit().putBoolean("cat_grid", v).apply() }
}

/** Ingatan halaman kategori selama aplikasi hidup: kembali dari Info tidak memuat ulang & tidak lompat ke atas. */
private object CatStore {
    class Mem(val b: Browse, val items: List<Anime>, val page: Int, val more: Boolean, val scroll: Int, val off: Int)
    private val m = object : LinkedHashMap<String, Mem>(16, .75f, true) { override fun removeEldestEntry(e: MutableMap.MutableEntry<String, Mem>?) = size > 24 }
    /** Isi kunjungan ini; kunjungan baru dimulai dari isi terakhir halaman yang sama asalkan tanpa filter, jadi filter lama tidak pernah tersangkut. */
    fun get(visit: String, page: String): Mem? = m[visit] ?: m[page]
    fun put(visit: String, page: String, v: Mem, plain: Boolean) { m[visit] = v; if (plain) m[page] = v }
}

/**
 * Warna khas, ikon, ornamen, dan keterangan kepala halaman per jenis kategori; ikon, ornamen, dan warnanya sama dengan NinoNime PC (theme/Look.kt).
 * [shift] = bagian kiri ornamen yang dilewati di layar sempit.
 */
private class CatLook(val accent: Color, val icon: String, val ornament: String, val sub: String, val shift: Float = 0f)
private val Purple = Color(0xFFA78BFA)
private fun lookOf(kind: String, genre: Int, name: String): CatLook = when (kind) {
    "movie" -> CatLook(Color(0xFF60A5FA), "movie", "movie", "Film anime dan donghua, lama maupun baru.")
    "end" -> CatLook(Nn.Ok, "end", "end", "Anime dan donghua yang sudah tamat, bisa ditonton sampai habis.")
    "anime" -> CatLook(Nn.RedT, "anime", "anime", "Seri anime, yang terbaru di atas.")
    "donghua" -> CatLook(Color(0xFF4FD1C5), "donghua", "donghua", "Donghua (animasi Tiongkok), yang terbaru di atas.", .27f)
    "season" -> CatLook(Color(0xFFFF8A4C), "update", "season", "Anime yang sedang tayang, episode terbaru di atas.")
    "drama" -> CatLook(Purple, "drama", "drama", "Drama dan film non-anime, rilis terbaru di atas.")
    DramaShelf.GENRE -> CatLook(Purple, "genre", "genre", "Drama dan film bergenre $name.")
    DramaShelf.COUNTRY -> CatLook(Purple, "country", "country", "Drama dan film asal ${com.ninonime.app.data.source.drama.DramaCountries.byCode(name)?.name ?: name}.")
    DramaShelf.SEARCH -> CatLook(Purple, "search", "series", "Drama dan film yang cocok dengan pencarianmu.")
    GenreLogic.TAG -> CatLook(Nn.RedT, "genre", "genre", "Anime bergenre $name.")
    GenreLogic.TAG_DONGHUA -> CatLook(Color(0xFF4FD1C5), "genre", "genre", "Donghua (animasi Tiongkok) bergenre $name.")
    else -> DramaShelf.fromKind(kind)?.let { d -> (if (d.moviesOnly) "movie" else if (d == DramaShelf.LATEST_SERIES) "series" else "hot").let { CatLook(Purple, it, it, d.sub + ".") } }
        ?: CatLook(Nn.RedT, "genre", "genre", "Anime bergenre $name pilihan dari MyAnimeList.")
}

/** Jenis konten bawaan tiap halaman: Movie & Tamat campur Anime + Donghua (""), Donghua, selain itu Anime. */
private fun defaultCat(kind: String) = when {
    kind == "movie" || kind == "end" -> ""; kind == "donghua" || kind == GenreLogic.TAG_DONGHUA -> "donghua"; DramaShelf.isDramaKind(kind) -> "drama"; else -> "anime"
}

/** Keterangan kepala halaman menyesuaikan jenis konten yang dipilih di filter. */
private fun catSub(base: String, cat: String, kind: String, name: String): String = when (cat) {
    "" -> base
    "anime" -> if (kind == "genre") "Anime bergenre $name pilihan dari MyAnimeList." else "Anime ($name), yang terbaru di atas."
    "donghua" -> "Donghua (animasi Tiongkok) kategori $name."
    else -> base
}

/**
 * Halaman kategori (genre / Movie / Tamat / Musim ini): kepala berwarna, pilihan urutan, tombol filter (Status, Skor minimal,
 * Tahun rilis), lalu daftar kartu yang dimuat bertahap saat digulir ke bawah. Kartu diketuk → Info anime (sampul ikut terbang).
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CategoryScreen(kind: String, genre: Int, name: String, visit: String, onBack: () -> Unit) {
    // "Lihat semua" Drama dari Beranda → Hub Drama (rak-rak); grid tiap rak memakai kind "drama-<key>" di halaman ini juga
    // build global: seluruh rute Drama (Hub, grid rak, genre, pencarian) ditutup, termasuk lewat jalan pintas / rute lama
    if (DramaShelf.isDramaKind(kind) && com.ninonime.app.data.source.drama.DramaConfig.teaser) { ComingSoonScreen(onBack); return }
    if (kind == DramaShelf.HUB) { DramaHubScreen(onBack); return }
    // grid genre/pencarian Drama: genre atau kata kunci dibawa di `name`; ikut kunci cache supaya hasil tiap genre/kata tidak saling menimpa
    val tag = GenreLogic.isTag(kind)
    val q = if (tag || DramaShelf.isQueryKind(kind)) name else ""
    val memKey = if (q.isEmpty()) "$kind/$genre" else "$kind/$genre/$q"
    val saved = CatStore.get(visit, memKey)
    val plain = remember { Browse(kind, genre, sort = if (kind == "anime" || kind == "donghua") "upd" else "new", q = q) }
    var browse by remember { mutableStateOf(saved?.b ?: plain) }
    val items = remember { mutableStateListOf<Anime>().apply { saved?.items?.let { addAll(it) } } }
    var page by remember { mutableStateOf(saved?.page ?: 1) }
    var more by remember { mutableStateOf(saved?.more ?: true) }
    var loading by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    var kick by remember { mutableStateOf(0) }
    var sortOpen by remember { mutableStateOf(false) }
    var filterOpen by remember { mutableStateOf(false) }
    // dibuka baru dari Beranda → true; kembali dari Info anime → dipulihkan false (rememberSaveable per entri navigasi)
    var fresh by rememberSaveable { mutableStateOf(true) }
    val list = rememberLazyListState(if (fresh) 0 else saved?.scroll ?: 0, if (fresh) 0 else saved?.off ?: 0)
    val look = remember(kind, genre) { lookOf(kind, genre, name) }
    val open = LocalOpenAnime.current
    val cols = gridCols()
    // kartu muncul bertahap hanya saat halaman pertama kali dibuka (bukan saat kembali dari Info / digulir ulang)
    // kartu masuk dari kanan setiap kali halaman dibuka (bukan saat kembali dari Info); hitungan mulai saat kartu pertama ada
    var intro by remember { mutableStateOf(fresh) }
    LaunchedEffect(items.isNotEmpty()) { if (items.isNotEmpty() && intro) { kotlinx.coroutines.delay(2200); intro = false; fresh = false } }

    val turn = remember { IntArray(1) }
    // muat halaman berikutnya (kick bertambah = minta halaman berikut; browse berubah = mulai dari awal)
    LaunchedEffect(browse, kick) {
        if (!more) return@LaunchedEffect
        val mine = ++turn[0]           // urutan/filter diganti selagi memuat: hasil dan galat permintaan lama tidak boleh menimpa yang baru
        loading = true; err = null
        val done = runCatching {
            // halaman tanpa judul baru padahal masih ada lanjutannya dilewati, supaya daftar genre tidak terlihat kosong
            var skips = 0
            do {
                val before = items.size
                val r = com.ninonime.app.data.source.SourceRegistry.browse(browse, page)
                r.items.forEach { n -> if (items.none { it.id == n.id }) items.add(n) }; more = r.next; page++
            } while (tag && more && items.size == before && skips++ < GenreLogic.MAX_EMPTY_SKIPS)
        }
        if (mine != turn[0]) return@LaunchedEffect
        done.exceptionOrNull()?.let { if (it is kotlinx.coroutines.CancellationException) throw it; err = it.message ?: "Gagal memuat." }
        loading = false
    }
    // metadata kartu detail (genre, sinopsis) dilengkapi seperti di Pencarian: cache langsung dipakai, sisanya diambil di latar belakang
    var metaTick by remember { mutableStateOf(0) }
    val shown = remember(items.size, metaTick) { com.ninonime.app.data.source.MetadataCache.hydrate(items.toList()) }
    LaunchedEffect(items.size, CatPrefs.grid) {
        if (!CatPrefs.grid && items.isNotEmpty()) com.ninonime.app.data.source.MetadataCache.enrichInBackground(items.toList()) { metaTick++ }
    }
    // hampir sampai bawah → muat lagi
    LaunchedEffect(list) {
        snapshotFlow { list.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0 }.collect { last ->
            if (last >= list.layoutInfo.totalItemsCount - 3 && more && !loading && err == null) kick++
        }
    }
    LaunchedEffect(list) {
        snapshotFlow { list.firstVisibleItemIndex to list.firstVisibleItemScrollOffset }.collect { (i, o) ->
            CatStore.put(visit, memKey, CatStore.Mem(browse, items.toList(), page, more, i, o), browse == plain)
        }
    }
    fun restart(b: Browse) {
        browse = b; items.clear(); page = 1; more = true; err = null
        CatStore.put(visit, memKey, CatStore.Mem(b, emptyList(), 1, true, 0, 0), plain = false)
    }

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        LazyColumn(state = list, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 40.dp)) {
            item(key = "head") { CatHeader(look, when (kind) { DramaShelf.GENRE -> "Genre: $name"; DramaShelf.COUNTRY -> com.ninonime.app.data.source.drama.DramaCountries.byCode(name)?.let { "${it.flag} ${it.name}" } ?: name; DramaShelf.SEARCH -> "Hasil: \"$name\""; else -> name }, onBack, catSub(look.sub, browse.cat, kind, name)) }
            item(key = "tools") {
                Row(
                    Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Box {
                        Row(
                            Modifier.clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp))
                                .clickable { sortOpen = true }.padding(horizontal = 14.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Icon(NnIcons.get("updown", 2.2f), null, tint = Nn.RedT, modifier = Modifier.size(16.dp))
                            Text(SORT_OPTS.first { it.first == browse.sort }.second, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            Icon(NnIcons.get("down", 2.2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
                        }
                        NnMenu(sortOpen, { sortOpen = false }) {
                            SORT_OPTS.filter { !tag || it.first != "score" }.forEach { (k, label) ->
                                NnMenuItem(label, { if (k != browse.sort) restart(browse.copy(sort = k)) }, icon = "sort", selected = k == browse.sort)
                            }
                        }
                    }
                    val active = browse.status.isNotEmpty() || browse.minScore > 0 || browse.year > 0 || browse.cat.isNotEmpty()
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable { CatPrefs.save(!CatPrefs.grid) },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NnIcons.get(if (CatPrefs.grid) "list" else "grid", 2.2f), if (CatPrefs.grid) "Tampilan detail" else "Tampilan grid", tint = Nn.Tx, modifier = Modifier.size(20.dp))
                        }
                        Box(
                            Modifier.size(48.dp).clip(CircleShape).background(Nn.S1).border(1.dp, if (active) PickRed.copy(alpha = 0.6f) else Nn.Line, CircleShape).clickable { filterOpen = true },
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(NnIcons.get("filter", 2.2f), "Filter", tint = if (active) Nn.RedT else Nn.Tx, modifier = Modifier.size(20.dp))
                            if (active) Box(Modifier.align(Alignment.TopEnd).padding(9.dp).size(7.dp).clip(CircleShape).background(PickRed))
                        }
                    }
                }
            }
            if (CatPrefs.grid) {
                val rows = shown.distinctBy { it.id }.chunked(cols)
                itemsIndexed(rows, key = { idx, r -> "g${r.first().id}_$idx" }) { i, row ->
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 7.dp).slideInRight(260 + min(i, 4) * 70, intro && i < 5),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        row.forEach { a -> PosterItem(a, remember(a.id) { episodeSummary(a) }, Modifier.weight(1f), from = "cat", label = if (a.category == com.ninonime.app.data.ContentCategory.DRAMA && a.type.equals("Movie", true)) "Film" else null, showCat = kind == "end" || kind == "movie", onOpen = { fresh = false }) }
                        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else if (cols >= 5) {
                // layar lebar: kartu detail dua per baris, bukan satu kartu melebar
                val rows = shown.distinctBy { it.id }.chunked(2)
                itemsIndexed(rows, key = { idx, r -> "d${r.first().id}_$idx" }) { i, row ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp).slideInRight(260 + min(i, 4) * 70, intro && i < 5), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        row.forEach { a -> CatCard(a, Modifier.weight(1f), showCat = kind == "end" || kind == "movie") { fresh = false; open(a, "cat") } }
                        repeat(2 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            } else itemsIndexed(shown.distinctBy { it.id }, key = { _, a -> a.id }) { i, a ->
                CatCard(a, Modifier.padding(horizontal = 16.dp, vertical = 8.dp).slideInRight(260 + min(i, 8) * 70, intro && i < 9), showCat = kind == "end" || kind == "movie") { fresh = false; open(a, "cat") }
            }
            item(key = "foot") {
                Box(Modifier.fillMaxWidth().padding(20.dp), contentAlignment = Alignment.Center) {
                    when {
                        err != null -> Text("$err Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { err = null; kick++ })
                        loading && items.isEmpty() -> {}      // tanpa kotak kosong: kartu langsung masuk dari kanan begitu data tiba
                        loading -> Text("Memuat…", style = MaterialTheme.typography.bodySmall)
                        items.isEmpty() -> Text("Tidak ada judul yang cocok dengan filter ini.", style = MaterialTheme.typography.bodySmall)
                        !more -> Text("Sudah sampai akhir.", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
    }

    if (filterOpen) FilterSheet(browse, kind, onClose = { filterOpen = false }) { b -> filterOpen = false; if (b != browse) restart(b) }
}

@Composable
private fun CatHeader(look: CatLook, name: String, onBack: () -> Unit, sub: String = look.sub) {
    Box(Modifier.fillMaxWidth().background(Brush.linearGradient(listOf(look.accent.copy(alpha = .34f), look.accent.copy(alpha = .12f), Color.Transparent)))) {
        com.ninonime.app.ui.common.Ornament(look.ornament, look.accent, Modifier.matchParentSize(), look.shift)
        Box(Modifier.matchParentSize().background(Brush.verticalGradient(.35f to Color.Transparent, 1f to Nn.Bg)))
        Column(Modifier.statusBarsPadding().padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 34.dp)) {
            Box(
                Modifier.size(56.dp).clip(CircleShape).background(Color(0x40000000)).clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) { Icon(NnIcons.get("back", 2.4f), "Kembali", tint = Color.White, modifier = Modifier.size(24.dp)) }
            Spacer(Modifier.height(34.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(
                    Modifier.size(64.dp).clip(RoundedCornerShape(20.dp)).background(Nn.Bg.copy(alpha = .55f)).background(look.accent.copy(alpha = .16f)).border(1.5.dp, look.accent.copy(alpha = .42f), RoundedCornerShape(20.dp)),
                    contentAlignment = Alignment.Center,
                ) { com.ninonime.app.ui.common.Glyph(look.icon, look.accent, size = 36.dp) }
                Column(Modifier.weight(1f).anIn(80)) {
                    Text("KATEGORI", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.5.sp, color = look.accent)
                    Text(name, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Text(sub, fontSize = 12.5.sp, lineHeight = 17.sp, color = Nn.Soft, modifier = Modifier.padding(top = 2.dp))
                }
            }
        }
    }
}

/** Kartu daftar kategori: sampul kiri; jumlah episode, status, tanggal; judul; genre; studio · skor; sinopsis. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun CatCard(a: Anime, modifier: Modifier, from: String = "cat", showCat: Boolean = false, air: String? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    val decor = rememberCardDecor(coverKey(a.id, from))
    val st = statusName(a)
    Row(
        modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)
            .clickable { if (a.category == ContentCategory.MATURE) com.ninonime.app.data.MatureMode.gate(onClick) else onClick() }.padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // sampul tidak ikut meregang mengikuti tinggi kartu; daftar New Update di Beranda memakai bentuk sampulnya sendiri
        val update = from == "list"
        Box(Modifier.width(110.dp).sharedCover(coverKey(a.id, from)).aspectRatio(if (update) 2f / 2.85f else COVER_RATIO).clip(RoundedCornerShape(if (update) 16.dp else 12.dp)).background(Nn.S2)) {
            if (update) {
                CoverImage(a.cover, a.title, Modifier.fillMaxSize().matureBlur(a))
                ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(6.dp).graphicsLayer { alpha = decor.value })
            } else {
                PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize().matureBlur(a))
                fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { CoverBadge(it, Modifier.align(Alignment.TopStart).padding(6.dp).graphicsLayer { alpha = decor.value }) }
            }
            if (showCat && a.category == ContentCategory.DONGHUA) DonghuaTag(9f, Modifier.align(Alignment.BottomStart).padding(6.dp).graphicsLayer { alpha = decor.value })
            if (a.category == ContentCategory.MATURE) MatureTag(9f, Modifier.align(Alignment.BottomStart).padding(6.dp).graphicsLayer { alpha = decor.value })
            MatureVeil(a, small = false)
        }
        Column(Modifier.weight(1f).padding(top = 2.dp, end = 2.dp).graphicsLayer { alpha = 0.35f + 0.65f * decor.value }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                a.eps?.let { Pill("$it Eps") }
                if (st.isNotEmpty()) Pill(when (st) { "Tamat" -> "Completed"; "Ongoing" -> "Ongoing"; else -> st }, if (st == "Ongoing") Nn.Ok else null)
                Spacer(Modifier.weight(1f))
                fmtDate(a.from).ifEmpty { a.year?.toString().orEmpty() }.takeIf { it.isNotEmpty() }?.let { Pill(it) }
            }
            Text(a.title, fontSize = 16.sp, lineHeight = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            // jadwal rilis (hasil pencarian): ongoing → hari & jam tayang, ditunda → penanda, tamat → tidak ada
            air?.let { Text(it, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = if (it.startsWith("Ditunda")) Nn.RedT else Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            if (a.genres.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(5.dp), maxLines = 1) {
                a.genres.take(3).forEach { Chip(it) }
                if (a.genres.size > 3) Chip("+${a.genres.size - 3}")
            }
            val meta = listOfNotNull(a.studios.firstOrNull() ?: a.year?.toString(), fmtScore(a.score).ifEmpty { null }?.let { "★ $it" })
            if (meta.isNotEmpty()) Text(meta.joinToString("  •  "), fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (a.synopsis.isNotEmpty()) Text(a.synopsis, fontSize = 12.sp, lineHeight = 16.sp, color = Nn.Mu, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** Badge kecil "Donghua" di kartu pada daftar campuran (New Update, Tamat, Movie). */
@Composable
internal fun DonghuaTag(fs: Float, modifier: Modifier = Modifier) = Text(
    "Donghua", fontSize = fs.sp, lineHeight = (fs * 1.2f).sp, fontWeight = FontWeight.ExtraBold, color = Color(0xFF2A1600), maxLines = 1, softWrap = false,
    modifier = modifier.clip(RoundedCornerShape(5.dp)).background(Nn.Gold).padding(horizontal = 5.dp, vertical = 1.5.dp),
)

@Composable
private fun Pill(t: String, color: Color? = null) = Text(
    t, fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = color ?: Nn.Soft, maxLines = 1, softWrap = false,
    modifier = Modifier.clip(CircleShape).background(Color(0xFF232B44)).padding(horizontal = 8.dp, vertical = 3.dp),
)

@Composable
private fun Chip(t: String) = Text(
    t, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft, maxLines = 1, softWrap = false,
    modifier = Modifier.clip(CircleShape).background(Color(0x14FFFFFF)).padding(horizontal = 8.dp, vertical = 3.dp),
)

/** Lembar filter (foto 3): Status, Skor minimal, Tahun rilis, tombol Terapkan. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(cur: Browse, kind: String, onClose: () -> Unit, onApply: (Browse) -> Unit) {
    val defCat = defaultCat(kind)
    var cat by remember { mutableStateOf(cur.cat.ifEmpty { defCat }) }
    var status by remember { mutableStateOf(cur.status) }
    var score by remember { mutableStateOf(cur.minScore) }
    var year by remember { mutableStateOf(cur.year) }
    val thisYear = remember { java.time.LocalDate.now().year }
    ModalBottomSheet(
        onDismissRequest = onClose, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF1A1D29), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        dragHandle = { Box(Modifier.padding(top = 12.dp, bottom = 6.dp).size(width = 44.dp, height = 5.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(start = 20.dp, end = 20.dp, bottom = 18.dp)) {
            Text("Filter", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 6.dp, bottom = 4.dp))
            val tag = GenreLogic.isTag(kind)          // daftar genre dari pencarian: sumbernya hanya bisa menyaring status
            if (!tag && !DramaShelf.isDramaKind(kind)) {      // Drama punya halaman sendiri dan tidak pernah bercampur dengan Anime/Donghua
                FilterLabel("Jenis konten")
                PickRow((if (defCat.isEmpty()) listOf("" to "Semua") else emptyList()) + listOf("anime" to "Anime", "donghua" to "Donghua"), cat) { cat = it }   // Movie & Tamat: campuran Anime + Donghua
            }
            FilterLabel("Status")
            PickRow(listOf("" to "Semua", "on" to "Ongoing", "done" to "Completed"), status) { status = it }
            if (!tag) {
            FilterLabel("Skor minimal")
            PickRow(listOf(0, 6, 7, 8, 9).map { "$it" to (if (it == 0) "Semua" else "$it+") }, "$score") { score = it.toInt() }
            FilterLabel("Tahun rilis")
            PickRow(listOf("0" to "Semua") + (thisYear downTo thisYear - 15).map { "$it" to "$it" }, "$year", scroll = true) { year = it.toInt() }
            }
            Spacer(Modifier.height(24.dp))
            Box(
                Modifier.fillMaxWidth().height(56.dp).clip(CircleShape).background(PickRed)
                    .clickable {
                        val c = if (cat == defCat) "" else cat      // sama dengan bawaan halaman → "" (filter dianggap tidak aktif)
                        onApply(cur.copy(cat = c, status = status, minScore = score, year = year))
                    },
                contentAlignment = Alignment.Center,
            ) { Text("Terapkan", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White) }
        }
    }
}

@Composable
private fun FilterLabel(t: String) = Text(t, fontSize = 15.sp, fontWeight = FontWeight.Bold, modifier = Modifier.padding(top = 14.dp, bottom = 10.dp))

@Composable
private fun PickRow(items: List<Pair<String, String>>, cur: String, scroll: Boolean = false, onPick: (String) -> Unit) {
    // pil merah berpindah dengan pegas (sama dengan LvTabs), bukan loncat
    Box(if (scroll) Modifier.horizontalScroll(rememberScrollState()) else Modifier) {
        MorphChips(items, cur, pill = PickRed, idleBg = Color(0xFF2A2E3D), border = Color.Transparent, idleFg = Color.White, padH = 18.dp, padV = 11.dp, gap = 10.dp, fontSize = 14.sp, onSel = onPick)
    }
}

@Composable
private fun PickChip(t: String, on: Boolean, onClick: () -> Unit) = Text(
    t, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false,
    modifier = Modifier.clip(CircleShape).background(if (on) PickRed else Color(0xFF2A2E3D)).clickable(onClick = onClick).padding(horizontal = 18.dp, vertical = 11.dp),
)
