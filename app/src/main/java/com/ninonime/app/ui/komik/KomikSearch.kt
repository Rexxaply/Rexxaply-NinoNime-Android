package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.text.style.TextOverflow
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.screens.FilterButton
import com.ninonime.app.ui.screens.FilterStrip
import com.ninonime.app.ui.screens.MorphChips
import com.ninonime.app.ui.screens.RecentRow
import com.ninonime.app.ui.screens.ResultHead
import com.ninonime.app.ui.screens.SearchRecent
import com.ninonime.app.ui.screens.UsedChip
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.animation.core.tween
import androidx.compose.foundation.border
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikFilterData
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay

private val TYPES = listOf("" to "Semua", "manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")
private val STATUS_NAME = mapOf("" to "Semua", "ongoing" to "Berjalan", "completed" to "Tamat", "hiatus" to "Hiatus")

/** Isi tab Pencarian (bertahan selama aplikasi terbuka). Sumbernya dipakai bersama Beranda Mode Baca. */
object KomikSearchState : KomikSearchBox()

/**
 * Keadaan satu layar pencarian komik: kata kunci, filter, hasil, dan posisi gulir. Tab Pencarian memakai [KomikSearchState]; halaman genre dan pencarian
 * dari anime memakai kotaknya sendiri ([KomikVisits]) dengan sumber sendiri ([own]), jadi tidak pernah mengubah isi tab Pencarian maupun Beranda.
 */
open class KomikSearchBox(private val own: String? = null) {
    private var ownSrc by mutableStateOf(own.orEmpty())
    /** Tab Pencarian: memilih sumber di sini langsung terbawa ke Beranda, dan sebaliknya. */
    var src: String
        get() = if (own == null) KomikHomeState.src else ownSrc
        set(v) { if (own == null) KomikHomeState.src = v else ownSrc = v }
    private var lastSrc = src
    var q by mutableStateOf("")
    var applied by mutableStateOf("")
    var key: String? = null
    val list = KomikListState()
    val grid = androidx.compose.foundation.lazy.grid.LazyGridState()
    /** Halaman genre: genre pembukanya sudah dicocokkan dengan sumber ini. */
    var genreSrc by mutableStateOf<String?>(null)
    /** Dipanggil layar Cari: bila sumber berubah dari Beranda, genre & draf filter sumber lama dibuang. */
    fun syncSrc() { if (lastSrc != src) { lastSrc = src; genres.clear(); resetDraft() } }
    var type by mutableStateOf("")
    var status by mutableStateOf("")
    val genres = mutableStateListOf<String>()
    // Draf filter tersimpan: lembar ditutup tanpa "Terapkan" pun pilihan, grup "Lihat semua" yang terbuka, dan posisi gulir tetap
    var draftOn by mutableStateOf(false)
    var dType by mutableStateOf("")
    var dStatus by mutableStateOf("")
    val dGenres = mutableStateListOf<String>()
    val openGroups = mutableStateListOf<String>()
    var scroll = 0
    fun clear() { q = ""; applied = ""; key = null; list.reset() }
    fun resetDraft() { draftOn = false; openGroups.clear(); scroll = 0 }
    /** Halaman genre: jenis atau genre pembukanya. Bukan pilihan pengguna, jadi tidak dihitung dan tidak ikut hilang saat direset. */
    var baseType = ""
    var baseGenres: List<String> = emptyList()
    val extraGenres: Int get() = genres.count { it !in baseGenres }
    val active: Int get() = (if (type != baseType) 1 else 0) + (if (status.isNotEmpty()) 1 else 0) + extraGenres
    val changed: Boolean get() = active > 0 || !genres.containsAll(baseGenres)
    fun clearGenres() { genres.clear(); genres.addAll(baseGenres); resetDraft() }
    /** Semua filter kembali seperti semula; kata yang dicari tetap. */
    fun resetFilters() { type = baseType; status = ""; clearGenres() }
}

/** Keadaan pencarian tiap kunjungan halaman genre / pencarian dari anime, menurut kunci kunjungannya; yang paling lama tidak dipakai dibuang. */
internal object KomikVisits {
    private val boxes = object : LinkedHashMap<String, KomikSearchBox>(8, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, KomikSearchBox>?) = size > 12
    }
    fun box(visit: String, make: () -> KomikSearchBox): KomikSearchBox = boxes.getOrPut(visit, make)
    fun clear() = boxes.clear()
}

/**
 * Pencarian Ninokuu, sesusunan dengan Cari di NinoNime: kolom cari, tombol filter, dan chip jenis (putih) diam di atas bersama tombol Reset; pemilih sumber,
 * kata yang terakhir dicari, dan kepala hasil ikut tergulir. Hasil teratas tampil besar. [onRead] = langsung ke pembaca (src, id, chapter, halaman).
 */
@Composable
fun KomikSearch(S: KomikSearchBox = KomikSearchState, title: String? = "Pencarian", onRead: ((String, String, String, Int) -> Unit)? = null, onOpen: (src: String, id: String) -> Unit) {
    // kata kunci, hasil, dan posisi gulir disimpan di [S] (pindah tab lalu kembali: tetap di tempat yang sama)
    val C = KomikCache
    var filterOpen by remember { mutableStateOf(false) }
    val st = S.list
    val grid = S.grid
    LaunchedEffect(S.src) { S.syncSrc() }
    LaunchedEffect(KomikBrowseState.pendingType, KomikBrowseState.pendingSrc) {
        if (S !== KomikSearchState) return@LaunchedEffect
        KomikBrowseState.pendingType?.let { S.type = it; S.status = KomikBrowseState.pendingStatus.orEmpty(); S.draftOn = false; KomikBrowseState.pendingType = null; KomikBrowseState.pendingStatus = null }
        KomikBrowseState.pendingSrc?.let { if (it != S.src) { S.src = it; S.genres.clear(); S.resetDraft() }; KomikBrowseState.pendingSrc = null }
    }
    LaunchedEffect(S.q) { if (S.q != S.applied) { delay(500); S.applied = S.q } }
    val gkey = S.genres.joinToString(",")
    fun load() = st.more(C.scope) { p -> KomikApi.browse(S.src, q = S.applied.trim(), type = S.type, status = S.status, page = p, genres = S.genres.toList()) }
    LaunchedEffect(S.applied, S.src, S.type, S.status, gkey) {
        val key = listOf(S.applied.trim(), S.src, S.type, S.status, gkey).joinToString("|")
        // filter berubah → mulai dari awal (dan gulir ke atas); sama seperti terakhir → pakai yang tersimpan
        val changed = key != S.key
        if (changed || C.stale(st) || (st.error != null && st.items.isEmpty())) {
            if (changed && S.key != null) runCatching { grid.scrollToItem(0) }
            S.key = key; st.reset(); load()
        } else if (!st.warm) load()
    }
    val tab = S === KomikSearchState
    val word = S.applied.trim()
    fun keepWord() { if (tab && word.isNotEmpty()) SearchRecent.add(RECENT, word) }
    fun open(c: KomikItem) { keepWord(); onOpen(c.src, c.id) }
    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp)) {
            if (title != null) Text(title, color = Nn.Tx, fontSize = 28.sp, lineHeight = 32.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 18.dp))
            Row(Modifier.padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                // judul contohnya dari sumber yang sedang dipilih: terbaru selang-seling dengan terpopuler
                val fresh = C.homeList(S.src, "", "update").items.map { it.title }.ifEmpty { if (S.applied.isBlank()) st.items.map { it.title } else emptyList<String>() }.take(12)
                val top = C.homeTop[S.src].orEmpty().map { it.title }
                val hints = remember(fresh, top) { com.ninonime.app.data.SearchHints.titles(fresh, top) }
                // kolom kosong langsung kembali ke daftar awal, tanpa menunggu jeda mengetik
                SearchBox(S.q, "Cari judul komik", Modifier.weight(1f), hints, onSearch = { S.applied = S.q; if (tab) SearchRecent.add(RECENT, S.q) }, tall = true) { S.q = it; if (it.isEmpty()) S.applied = "" }
                FilterButton(S.active) { filterOpen = true }
            }
        }
        // selama ada filter yang dipakai, Reset tampil di kiri dan tiap filter bisa dilepas satu per satu tanpa membuka lembarnya
        FilterStrip(S.changed, S::resetFilters, Modifier.padding(top = 12.dp, bottom = 10.dp)) {
            if (S.extraGenres > 0) UsedChip("${S.extraGenres} genre") { S.clearGenres() }
            else Row(
                Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable { filterOpen = true }.padding(start = 14.dp, end = 10.dp, top = 7.dp, bottom = 7.dp),
                Arrangement.spacedBy(5.dp), Alignment.CenterVertically,
            ) { Text("Genre", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1); Icon(NnIcons.get("down", 2.2f), null, Modifier.size(15.dp), Nn.Mu) }
            if (S.status.isNotEmpty()) UsedChip(STATUS_NAME[S.status] ?: typeName(S.status)) { S.status = ""; S.resetDraft() }
            Box(Modifier.size(1.dp, 20.dp).background(Nn.Line))
            MorphChips(TYPES, S.type, pill = Color.White, activeFg = Nn.Bg, idleFg = Nn.Soft) { S.type = it; S.resetDraft() }
        }
        val list = KomikBrowseState.listLayout
        Box(Modifier.weight(1f)) {
            KomikGrid(
                st, onOpen = ::open, onLoad = ::load, gridState = grid, empty = if (S.applied.isBlank()) "Komik tidak ditemukan." else com.ninonime.app.ui.screens.SEARCH_EMPTY, list = list,
                first = if (word.isEmpty() || list) null else ({ c -> TopComic(c, if (onRead == null) null else ({ keepWord(); readNow(c, onRead) })) { open(c) } }),
            ) {
                Column(Modifier.padding(bottom = if (list) 6.dp else 0.dp), Arrangement.spacedBy(14.dp)) {
                    SourceSegmented(S.src, Modifier.padding(top = 2.dp)) { if (it != S.src) { S.src = it; S.genres.clear(); S.resetDraft() } }
                    val recent = if (tab && word.isEmpty()) SearchRecent.of(RECENT) else emptyList()
                    if (recent.isNotEmpty()) RecentRow(recent, { S.q = it; S.applied = it }) { SearchRecent.clear(RECENT) }
                    val n = st.items.size
                    ResultHead(
                        if (word.isEmpty()) "Terbaru di ${srcName(S.src)}" else if (n == 0) "Hasil pencarian" else "$n${if (st.hasNext) "+" else ""} hasil",
                        if (word.isEmpty()) "" else "untuk \"$word\" di ${srcName(S.src)}", !list,
                    ) { KomikBrowseState.listLayout = !list }
                }
            }
        }
    }
    if (filterOpen) FilterSheet(S, onClose = { filterOpen = false })
}

private const val RECENT = "komik"

/** Ke pembaca: lanjut dari halaman terakhir bila pernah dibaca, selain itu chapter pertama. */
private fun readNow(c: KomikItem, onRead: (String, String, String, Int) -> Unit) {
    val h = KomikLibrary.hist.firstOrNull { it.src == c.src && it.id == c.id } ?: KomikCache.reads.firstOrNull { it.src == c.src && it.id == c.id }
    KomikResume.hintTitle(c.src, c.id, c.title); onRead(c.src, c.id, h?.chapter.orEmpty(), h?.page ?: 1)
}

/** Hasil teratas ditampilkan besar di atas sampul buramnya sendiri, dengan tombol langsung baca. */
@Composable
private fun TopComic(c: KomikItem, onRead: (() -> Unit)?, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onOpen)) {
        Box(Modifier.matchParentSize().clipToBounds()) { ComicImage(c.src, c.id, c.cover, c.title, Modifier.fillMaxSize().blur(24.dp), w = 120, crop = true) }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Nn.Bg.copy(alpha = .66f), 1f to Nn.Bg.copy(alpha = .90f))))
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(112.dp, 168.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2)) { ComicImage(c.src, c.id, c.cover, c.title, Modifier.fillMaxSize(), w = 480) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                Text("Paling cocok", fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
                Text(c.title, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val line = listOf(typeName(c.type), if (c.chapter.isNotEmpty()) "Chapter ${c.chapter}" else "", scoreText(c.score, c.src).let { if (it.isEmpty()) "" else "★\u00A0$it" }).filter { it.isNotEmpty() }.joinToString(" · ")
                if (line.isNotEmpty()) Text(line, fontSize = 12.sp, lineHeight = 17.sp, color = Nn.Soft, maxLines = 2)
                if (c.genres.isNotEmpty()) Text(c.genres.take(3).joinToString(", ") { niceName(it) }, fontSize = 12.sp, lineHeight = 16.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (onRead != null) Row(Modifier.padding(top = 5.dp).height(40.dp).clip(CircleShape).background(Nn.Red).clickable(onClick = onRead).padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Icon(KomikIcons.get(KomikIcons.READ, 2f), null, Modifier.size(16.dp), Color.White)
                    Text("Baca", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                }
            }
        }
    }
}

/** Lembar Filter (Ninokuu filters.js): Tipe komik, Status, Genre, Demografis, Tema, Konten; Reset + Terapkan filter. */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
private fun FilterSheet(S: KomikSearchBox, onClose: () -> Unit) {
    // mulai dari draf tersimpan bila ada; kalau tidak, dari filter yang sedang berlaku
    if (!S.draftOn) { S.dType = S.type; S.dStatus = S.status; S.dGenres.clear(); S.dGenres.addAll(S.genres) }
    var type by remember { mutableStateOf(S.dType) }
    var status by remember { mutableStateOf(S.dStatus) }
    val picked = S.dGenres
    fun keep() { S.dType = type; S.dStatus = status; S.draftOn = true }
    var data by remember { mutableStateOf<KomikFilterData?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    var tick by remember { mutableStateOf(0) }
    val openGroups = S.openGroups
    val scroll = rememberScrollState(S.scroll)
    DisposableEffect(Unit) { onDispose { S.scroll = scroll.value } }
    LaunchedEffect(S.src, tick) {
        err = null
        try {
            val d = KomikApi.filters(S.src)
            // pilihan yang tidak didukung sumber ini dibuang (seperti filters.js Ninokuu)
            if (status.isNotEmpty() && status !in d.status) status = ""
            picked.retainAll { id -> d.genres.any { it.id == id } }
            data = d
        } catch (e: KomikError) { err = if (e.blocked) "${srcName(S.src)} menolak server. Genre belum bisa dimuat." else e.message } catch (e: Exception) { err = "Daftar genre belum bisa dimuat." }
    }
    val sheet = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val maxH = (LocalConfiguration.current.screenHeightDp * 0.86f).dp
    ModalBottomSheet(onDismissRequest = onClose, sheetState = sheet, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp)) {
        Column(Modifier.fillMaxWidth().heightIn(max = maxH).navigationBarsPadding()) {
            Row(Modifier.fillMaxWidth().padding(horizontal = 18.dp), verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Filter", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Text(srcName(S.src), color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.clip(RoundedCornerShape(50)).background(Nn.S2).padding(horizontal = 8.dp, vertical = 2.dp))
                    }
                    Text("Pilihan mengikuti sumber ini", color = Nn.Mu, fontSize = 11.5.sp)
                }
                Box(Modifier.size(36.dp).clip(RoundedCornerShape(50)).background(Nn.S2).clickable(onClick = onClose), contentAlignment = Alignment.Center) { Icon(NnIcons.get("x", 2f), "Tutup", tint = Nn.Tx, modifier = Modifier.size(17.dp)) }
            }
            Column(Modifier.weight(1f, fill = false).verticalScroll(scroll).padding(horizontal = 18.dp).padding(top = 8.dp, bottom = 12.dp)) {
                FilterHead("Tipe komik", "Asal komik")
                Segmented(TYPES, type) { type = it; keep() }
                FilterHead("Status", "Masih berjalan atau sudah tamat")
                // hanya status yang benar-benar didukung sumber (mis. Komiku tanpa Hiatus)
                val sts = listOf("") + (data?.status ?: listOf("ongoing", "completed"))
                Segmented(sts.map { it to (STATUS_NAME[it] ?: typeName(it)) }, status) { status = it; keep() }
                val d = data
                when {
                    err != null -> KomikMessage(err.orEmpty(), retry = { tick++ }, mascot = true)
                    d == null -> KomikLoading()
                    else -> {
                        val g = KomikFilters.group(d.genres)
                        val full = picked.size >= d.maxGenres
                        if (d.maxGenres < 10) LimitNote(srcName(S.src), d.maxGenres, picked.size)
                        listOf(Triple("genre", "Genre", "Romance, slice of life, komedi, dan lainnya"), Triple("demo", "Demografis", "Target pembaca: shounen, seinen, josei, dll."),
                            Triple("tema", "Tema", "Fantasy, isekai, harem, dan lainnya"), Triple("konten", "Konten", "Konten dewasa atau sensitif")).forEach { (k, title, sub) ->
                            val list = g[k].orEmpty(); if (list.isEmpty()) return@forEach
                            val n = list.count { it.id in picked }
                            FilterHead(title + if (n > 0) "  ($n)" else "", sub)
                            val open = k in openGroups
                            // yang dipilih selalu terlihat walau grup diringkas
                            // urutan asli dipertahankan: memilih tidak memindahkan tile ke depan
                            val shown = if (open || list.size <= 12) list else list.take(9)
                            val hidden = if (open || list.size <= 12) 0 else list.drop(9).count { it.id in picked }
                            Column(Modifier.animateContentSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                shown.chunked(3).forEach { row ->
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        row.forEach { x ->
                                            val on = x.id in picked
                                            GenreTile(niceName(x.name), on, enabled = on || !full, Modifier.weight(1f)) { if (on) picked.remove(x.id) else picked.add(x.id); keep() }
                                        }
                                        repeat(3 - row.size) { Spacer(Modifier.weight(1f)) }
                                    }
                                }
                            }
                            if (list.size > 12) {
                                // tombol lebar bergaris (bukan tautan teks): panah berputar halus saat grup dibuka/diringkas
                                val rot by androidx.compose.animation.core.animateFloatAsState(if (open) -90f else 90f, androidx.compose.animation.core.spring(.85f, 420f), label = "seeAll")
                                val sh = RoundedCornerShape(14.dp)
                                Row(
                                    Modifier.fillMaxWidth().padding(top = 10.dp).clip(sh).background(Color(0x14E0242B)).border(1.dp, Color(0x40FF6B70), sh)
                                        .clickable { if (open) openGroups.remove(k) else openGroups.add(k) }.padding(horizontal = 14.dp, vertical = 12.dp),
                                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
                                ) {
                                    Text(if (open) "Ringkas" else "Lihat semua ${list.size}", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.Bold)
                                    if (!open && hidden > 0) Text("  ·  $hidden dipilih", color = Nn.Mu, fontSize = 12.sp)
                                    Icon(NnIcons.get("chev", 2.4f), null, tint = Nn.RedT, modifier = Modifier.padding(start = 8.dp).size(16.dp).graphicsLayer { rotationZ = rot })
                                }
                            }
                        }
                        if (full && d.maxGenres >= 10) Text("Maksimal ${d.maxGenres} genre sekaligus.", color = Nn.Gold, fontSize = 11.5.sp, modifier = Modifier.padding(top = 10.dp))
                    }
                }
            }
            Row(Modifier.fillMaxWidth().background(Color(0xFF121826)).padding(horizontal = 18.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.height(48.dp).clip(RoundedCornerShape(14.dp)).clickable { type = ""; status = ""; picked.clear(); keep() }.padding(horizontal = 14.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) { Icon(NnIcons.get("refresh", 2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp)); Text("Reset", color = Nn.Mu, fontWeight = FontWeight.SemiBold) }
                Box(
                    Modifier.weight(1f).height(48.dp).clip(RoundedCornerShape(24.dp)).background(Nn.Red)
                        .clickable { S.type = type; S.status = status; S.genres.clear(); S.genres.addAll(picked); S.draftOn = false; onClose() },
                    contentAlignment = Alignment.Center,
                ) { Text("Terapkan filter", color = Color.White, fontSize = 14.sp, fontWeight = FontWeight.Bold) }
            }
        }
    }
}

@Composable
private fun FilterHead(title: String, sub: String) {
    Column(Modifier.padding(top = 18.dp, bottom = 10.dp)) {
        Text(title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold)
        Text(sub, color = Nn.Mu, fontSize = 11.sp)
    }
}

/** Label genre rapi: huruf awal tiap kata kapital ("dark fantasy" → "Dark Fantasy"); singkatan/angka dibiarkan. */
private fun niceName(n: String): String = n.trim().split(Regex("\\s+")).joinToString(" ") { w -> if (w.any { it.isUpperCase() }) w else w.replaceFirstChar { it.uppercase() } }

/** Banner batas genre (.flt-lim Ninokuu), mis. Komiku maksimal 2 genre/tag. */
@Composable
private fun LimitNote(src: String, max: Int, n: Int) {
    val full = n >= max
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().padding(top = 16.dp).clip(shape)
            .background(if (full) Color(0x1AE0242B) else Color(0x14F2B33D))
            .border(1.dp, if (full) Color(0x66FF6B70) else Color(0x4DF2B33D), shape).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(NnIcons.get("info", 2f), null, tint = if (full) Nn.RedT else Nn.Gold, modifier = Modifier.size(16.dp))
        Text(
            if (full) androidx.compose.ui.text.AnnotatedString("Sudah $max dari $max genre/tag. Hapus salah satu untuk ganti.")
            else androidx.compose.ui.text.buildAnnotatedString {
                append("$src maksimal ")
                pushStyle(androidx.compose.ui.text.SpanStyle(fontWeight = FontWeight.Bold)); append("$max genre/tag"); pop()
                append(" sekaligus · dipilih $n/$max")
            },
            color = if (full) Color(0xFFFFD3D5) else Color(0xFFE9DDBF), fontSize = 12.sp, lineHeight = 16.sp,
        )
    }
}

/** Tile genre gaya .ftile Ninokuu: permukaan gelap solid tanpa garis, aktif merah solid. */
@Composable
private fun GenreTile(name: String, on: Boolean, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(12.dp)
    val bg by androidx.compose.animation.animateColorAsState(if (on) Color(0x29E0242B) else Nn.S2, tween(150), label = "ftile")
    val bd by androidx.compose.animation.animateColorAsState(if (on) Color(0x99FF6B70) else Color.Transparent, tween(150), label = "ftileB")
    Box(
        modifier.heightIn(min = 46.dp).clip(shape).background(bg).border(1.dp, bd, shape)
            .graphicsLayer { alpha = if (enabled) 1f else 0.35f }
            .clickable(enabled = enabled, onClick = onClick).padding(horizontal = 4.dp, vertical = 6.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name, color = if (on) Color.White else Color(0xFFD5DAE3), fontSize = 12.5.sp, lineHeight = 15.sp,
            fontWeight = if (on) FontWeight.Bold else FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 2, softWrap = true,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}
