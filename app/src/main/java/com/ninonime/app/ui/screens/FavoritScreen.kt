package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import com.ninonime.app.ui.cover.PosterItem
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.episodeSummary
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ninonime.app.ui.common.NnMenu
import com.ninonime.app.ui.common.NnMenuItem
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.Spacer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.Brush
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AirState
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Library
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.toAnime
import com.ninonime.app.data.Social
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/** Pilihan layar Favorit yang diingat selama aplikasi terbuka: tab (Koleksi/Riwayat) dan filter Koleksi. */
internal object FavStore {
    var tab by mutableStateOf(0)
    var filter by mutableStateOf(0)       // 0 Semua, 1 Ongoing, 2 Tamat
    var sort by mutableStateOf("new")
    var qK by mutableStateOf("")          // pencarian Koleksi
    var qR by mutableStateOf("")          // pencarian Riwayat
}

private val FILTERS = listOf("Semua", "Ongoing", "Tamat")

/** Sesuai filter: Ongoing = sedang tayang (termasuk ditunda), Tamat = sudah tamat. Yang keadaan tayangnya belum diketahui hanya muncul di Semua. */
private fun matches(s: SavedItem, f: Int): Boolean {
    if (f == 0) return true
    if (s.sourceId == com.ninonime.app.data.SRC_SOON) return false          // belum tayang: hanya di Semua
    val a = Library.airOf(s) ?: return false
    return if (f == 1) a == AirState.ONGOING || a == AirState.DITUNDA else a == AirState.TAMAT
}

/**
 * Favorit: dua bagian. Koleksi = anime yang disimpan lewat tombol Simpan di Info (filter Ongoing/Tamat, lonceng "Beri tahu saya" yang
 * sinkron dengan Info). Riwayat = episode terakhir yang ditonton per anime (lihat [RiwayatPane]).
 */
@Composable
fun FavoritScreen() {
    val grid = androidx.compose.foundation.lazy.grid.rememberLazyGridState()
    val list = androidx.compose.foundation.lazy.rememberLazyListState()
    val sc = rememberCoroutineScope()
    val dens = androidx.compose.ui.platform.LocalDensity.current
    val statusTop = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
    var titleH by remember { mutableStateOf(0) }       // px: judul "Favorit" (ikut tergulir)
    var pinH by remember { mutableStateOf(0) }         // px: tab + pencarian (tetap di atas)
    // jarak gulir daftar yang sedang tampil (px); setelah item pertama lewat dianggap sangat jauh
    val offset by remember {
        androidx.compose.runtime.derivedStateOf {
            if (FavStore.tab == 0) { if (grid.firstVisibleItemIndex > 0) 100_000 else grid.firstVisibleItemScrollOffset }
            else { if (list.firstVisibleItemIndex > 0) 100_000 else list.firstVisibleItemScrollOffset }
        }
    }
    val showTop by remember(grid, list) {
        androidx.compose.runtime.derivedStateOf {
            when (FavStore.tab) {
                0 -> grid.firstVisibleItemIndex > 2
                1 -> list.firstVisibleItemIndex > 2
                else -> false
            }
        }
    }
    com.ninonime.app.ui.komik.ScrollTopOn(FavStore.qK) { grid.requestScrollToItem(0) }
    com.ninonime.app.ui.komik.ScrollTopOn(FavStore.qR) { list.requestScrollToItem(0) }
    val collapse = offset.coerceIn(0, titleH)
    // mode tetap: setelah judul habis tergulir, tab + pencarian memakai latar kaca; makin dalam daftar tergulir makin jelas
    val glass = ((offset - titleH).toFloat() / with(dens) { 28.dp.toPx() }).coerceIn(0f, 1f)
    val topPad = statusTop + with(dens) { (titleH + pinH).toDp() }

    Box(Modifier.fillMaxSize()) {
        FavPanels(FavStore.tab) { t -> Column(Modifier.fillMaxSize()) { when (t) { 0 -> KoleksiPane(grid, topPad); 1 -> RiwayatPane(list, topPad); else -> UnduhanPane(list, topPad) } } }
        // latar kaca di balik tab + pencarian
        Box(
            Modifier.fillMaxWidth().height(statusTop + with(dens) { pinH.toDp() }).graphicsLayer { alpha = glass }
                .background(Brush.verticalGradient(listOf(Nn.Bg.copy(alpha = .94f), Nn.Bg.copy(alpha = .80f))))
                .background(Brush.verticalGradient(listOf(Color.White.copy(alpha = .07f), Color.Transparent))),
        ) { Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = .16f), Color.Transparent)))) }
        Column(Modifier.fillMaxWidth().statusBarsPadding().graphicsLayer { translationY = -collapse.toFloat() }) {
            Column(Modifier.onSizeChanged { titleH = it.height }.padding(horizontal = 20.dp).padding(top = 18.dp).graphicsLayer { alpha = 1f - collapse.toFloat() / titleH.coerceAtLeast(1) }) {
                Text("Favorit", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 32.sp))
            }
            Column(Modifier.onSizeChanged { pinH = it.height }.padding(horizontal = 20.dp).padding(top = 12.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                FavTabs(FavStore.tab, listOf("Koleksi", "Riwayat", "Unduhan"), { FavStore.tab = it }, Modifier.fillMaxWidth())
                if (FavStore.tab == 0) HistorySearch(FavStore.qK, "Cari di koleksi") { FavStore.qK = it }
                else if (FavStore.tab == 1) HistorySearch(FavStore.qR, "Cari di riwayat") { FavStore.qR = it }
            }
        }
        com.ninonime.app.ui.common.ScrollTopButton(
            visible = showTop,
            onClick = { sc.launch { if (FavStore.tab == 0) grid.animateScrollToItem(0) else list.animateScrollToItem(0) } },
            modifier = Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(end = 20.dp, bottom = 98.dp),
        )
    }
}

/** Urutan Koleksi: kunci, label. */
private val SORTS = listOf("new" to "New Update", "saved" to "Terbaru disimpan", "az" to "Judul A–Z", "score" to "Skor tertinggi")

@Composable
private fun KoleksiPane(state: androidx.compose.foundation.lazy.grid.LazyGridState, topPad: androidx.compose.ui.unit.Dp) {
    var reload by remember { mutableStateOf(0) }
    // salinan di HP: skor, "Eps N", NEW & urutan langsung tampil tanpa menunggu server/sumber
    remember { com.ninonime.app.data.LibraryDisk.restore() }
    // selalu segarkan saat dibuka (Simpan/lepas di Info ikut tercermin); daftar lama tetap tampil selagi memuat
    LaunchedEffect(reload) { Library.load() }
    val all = Library.shown
    // data lengkap (episode terbaru, skor, status) dilengkapi satu per satu di latar, pelan agar tidak kena batas Jikan
    var tick by remember { mutableStateOf(0) }
    LaunchedEffect(all?.map { it.id }) {
        for (s in all.orEmpty()) {
            // belum tayang: rinciannya bukan dari sumber streaming
            if (s.sourceId == com.ninonime.app.data.SRC_SOON) { com.ninonime.app.data.SoonStore.info(s.id)?.let { AnimeCache.put(it.toAnime()); tick++ }; continue }
            val c = AnimeCache.get(s.id)
            if (c != null && c.status.isNotEmpty() && (!c.airing || !com.ninonime.app.data.LibraryDisk.fresh.add(s.id))) continue      // yang sedang tayang disegarkan sekali per sesi
            runCatching { com.ninonime.app.data.source.SourceRegistry.info(s.id, s.category, s.sourceId, s.sourceKey) }.onSuccess { AnimeCache.put(it.copy(category = s.category, sourceId = s.sourceId.ifEmpty { it.sourceId })); tick++ }
            kotlinx.coroutines.delay(380)
        }
        com.ninonime.app.data.LibraryDisk.save()
    }
    tick.let { }                                   // membaca tick supaya daftar disusun ulang tiap data baru masuk
    val f = FavStore.filter
    var sortMenu by remember { mutableStateOf(false) }

    // satu baris data per anime: Anime lengkap bila sudah ada di cache, ringkasan episodenya, dan keadaan tayangnya
    class Row(val s: SavedItem, val a: Anime, val ep: EpSummary?, val air: AirState?)
    val metaV = com.ninonime.app.data.source.MetadataCache.version      // status baru dari Info/Beranda/Cari langsung memindah grup
    val rows = remember(all, tick, metaV) {
        all.orEmpty().map { s ->
            val full = (com.ninonime.app.data.source.MetadataCache.get(s.id)?.takeIf { it.status.isNotEmpty() } ?: AnimeCache.get(s.id)?.takeIf { it.status.isNotEmpty() })
            val a = if (full != null) com.ninonime.app.data.withStoredSource(full, s.anime) else s.anime      // sumber & kunci judul tersimpan ikut terbawa ke Info
            Row(s, a, full?.let { episodeSummary(it) }, Library.airOf(s))
        }
    }
    val newCount = remember(rows) { rows.count { it.ep?.rows?.firstOrNull()?.isNew == true } }
    val q = FavStore.qK
    val sortKey = FavStore.sort
    // saring + urut + kelompok hanya dihitung ulang bila bahannya berubah (bukan tiap rekomposisi)
    class Grouped(val shown: List<Row>, val ongoing: List<Row>, val tamat: List<Row>, val other: List<Row>, val soon: List<Row>)
    val g = remember(rows, f, q, sortKey) {
        val shown = rows.filter { matches(it.s, f) && (q.isBlank() || it.a.title.contains(q.trim(), true) || it.a.alt.contains(q.trim(), true)) }.let { l ->
            when (sortKey) {
                "az" -> l.sortedBy { it.a.title.lowercase() }
                "score" -> l.sortedByDescending { it.a.score ?: -1.0 }
                "saved" -> l.sortedByDescending { it.s.addedAt }
                else -> l.sortedBy { it.ep?.rows?.firstOrNull()?.ageH ?: Long.MAX_VALUE }        // rilis terbaru dulu, yang tak diketahui di akhir
            }
        }
        Grouped(
            shown,
            shown.filter { it.s.sourceId != com.ninonime.app.data.SRC_SOON && (it.air == AirState.ONGOING || it.air == AirState.DITUNDA) },
            shown.filter { it.air == AirState.TAMAT },
            shown.filter { it.s.sourceId != com.ninonime.app.data.SRC_SOON && (it.air == null || it.air == AirState.OTHER) },
            shown.filter { it.s.sourceId == com.ninonime.app.data.SRC_SOON },
        )
    }
    val shown = g.shown
    val ongoing = g.ongoing
    val tamat = g.tamat
    val other = g.other

    // judul + filter ikut tergulir bersama daftar; yang tetap hanya bilah tab & pencarian
    val head: @Composable () -> Unit = {
        Row(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 6.dp), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.SpaceBetween) {
            Column {
                Text("Koleksi", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold)
                Text(
                    if (all == null) "Memuat…" else "${all.size} anime" + if (newCount > 0) " · $newCount episode baru" else "",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 2.dp),
                )
            }
            Box {
                Row(
                    Modifier.clip(RoundedCornerShape(10.dp)).clickable { sortMenu = true }.padding(horizontal = 6.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(NnIcons.get("sort", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                    Text(buildAnnotatedString {
                        withStyle(SpanStyle(color = Nn.Mu)) { append("Urutkan: ") }
                        withStyle(SpanStyle(fontWeight = FontWeight.Bold)) { append(SORTS.first { it.first == FavStore.sort }.second) }
                    }, fontSize = 13.sp)
                }
                NnMenu(sortMenu, { sortMenu = false }) {
                    for ((k, label) in SORTS) NnMenuItem(label, { FavStore.sort = k }, icon = "sort", selected = FavStore.sort == k)
                }
            }
        }
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp, vertical = 12.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FILTERS.forEachIndexed { i, label ->
                val on = f == i
                val n = all?.let { l -> l.count { matches(it, i) } }
                Text(
                    if (n != null) "$label $n" else label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Nn.Mu,
                    modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
                        .clickable { FavStore.filter = i }.padding(horizontal = 14.dp, vertical = 7.dp),
                )
            }
        }
    }
    if (all == null || shown.isEmpty()) Spacer(Modifier.height(topPad))      // keadaan tanpa daftar: turun di bawah tab + pencarian
    when {
        all == null && Library.failed -> Column(Modifier.fillMaxWidth()) { head(); Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Koleksi belum bisa dimuat. Cek internetmu, lalu coba lagi.", color = Nn.RedT, fontSize = 13.sp, textAlign = TextAlign.Center)
            NnButton("Coba lagi", { reload++ }, primary = false)
        } }
        all == null -> Column(Modifier.fillMaxWidth()) { head(); Box(Modifier.fillMaxWidth().padding(top = 50.dp), contentAlignment = Alignment.Center) {
            CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
        } }
        shown.isEmpty() -> Column(Modifier.fillMaxWidth()) { head(); Column(Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Icon(NnIcons.get("heart", 1.8f), null, tint = Nn.Mu, modifier = Modifier.size(34.dp))
            Text(
                if (all.isEmpty()) "Belum ada anime yang disimpan." else if (q.isNotBlank()) "Tidak ada yang cocok dengan \"${q.trim()}\"." else "Tidak ada anime ${FILTERS[f].lowercase()} di koleksimu.",
                color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center,
            )
            if (all.isEmpty()) Text("Ketuk Simpan di halaman Info anime, nanti muncul di sini.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center)
        } }
        else -> LazyVerticalGrid(
            columns = GridCells.Fixed(gridCols()), state = state, modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = topPad, bottom = 130.dp),
            horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "head", span = { GridItemSpan(maxLineSpan) }) { Column(Modifier.layout { m, c -> val p = m.measure(c.copy(maxWidth = c.maxWidth + 40.dp.roundToPx())); layout(c.maxWidth, p.height) { p.place(-20.dp.roundToPx(), 0) } }) { head() } }
            val firstKey = if (ongoing.isNotEmpty()) "ongoing" else if (tamat.isNotEmpty()) "tamat" else if (g.soon.isNotEmpty()) "soon" else "other"
            fun section(key: String, title: String, l: List<Row>) {
                if (l.isEmpty()) return
                item(key = "h-$key", span = { GridItemSpan(maxLineSpan) }) { SectionHead(title, topGap = key != firstKey) }
                gridItems(l.distinctBy { it.s.id }, key = { "$key-${it.s.id}" }, contentType = { "anime" }) { r ->
                    // belum tayang: lencananya tanggal tayang, bukan nomor episode
                    val soon = if (r.s.sourceId == com.ninonime.app.data.SRC_SOON) com.ninonime.app.data.SoonStore.cached(r.s.id)?.let { com.ninonime.app.data.SoonLogic.shortDate(it, System.currentTimeMillis()) } ?: "Segera" else null
                    PosterItem(r.a, r.ep, Modifier.fillMaxWidth(), from = "fav", label = soon, showCat = true)
                }
            }
            section("ongoing", "Ongoing", ongoing)
            section("tamat", "Tamat", tamat)
            section("soon", "Segera tayang", g.soon)
            section("other", "Lainnya", other)
        }
    }
}

/** Judul bagian dengan garis merah di kiri, huruf besar berjarak (seperti "ONGOING" / "COMPLETED" di versi lama). */
@Composable
private fun SectionHead(title: String, topGap: Boolean) {
    Row(Modifier.fillMaxWidth().padding(top = if (topGap) 26.dp else 4.dp, bottom = 2.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(4.dp).height(24.dp).clip(RoundedCornerShape(2.dp)).background(Nn.Red))
        Text(title.uppercase(), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 2.sp)
    }
}
