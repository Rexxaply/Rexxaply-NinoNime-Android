package com.ninonime.app.ui.screens

import android.os.SystemClock
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.ticketWidth
import com.ninonime.app.ui.cover.shelfWidth
import com.ninonime.app.ui.cover.screenWidth
import com.ninonime.app.ui.cover.TicketCard
import com.ninonime.app.ui.cover.TICKET_H
import com.ninonime.app.ui.cover.StackCard
import com.ninonime.app.ui.cover.Showcase
import com.ninonime.app.ui.cover.SHOWCASE_H
import com.ninonime.app.ui.cover.PosterItem
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.cover.phoneLayout
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.ContinueCard
import com.ninonime.app.ui.cover.CinemaRow
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.mixEven
import com.ninonime.app.data.EpRow
import com.ninonime.app.data.EpState
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.UpdateListState
import com.ninonime.app.data.source.MetadataCache
import com.ninonime.app.data.agoText
import com.ninonime.app.data.episodeSummary
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalAnimScope
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.revealUp
import com.ninonime.app.ui.common.IosSmooth
import com.ninonime.app.ui.common.FlyEase
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateContentSize
import androidx.compose.runtime.key
import com.ninonime.app.ui.common.LocalSharedScope
import com.ninonime.app.data.GENRE_LIST
import com.ninonime.app.ui.common.LocalOpenCategory
import com.ninonime.app.ui.common.rememberCardDecor
import com.ninonime.app.ui.common.rememberFlyZoom
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.rememberScrollState
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.common.ScoreBadge
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.roundToInt

private const val CARD_RATIO = 2f / 2.85f
/** Zoom sampul di kartu 10 Hot Anime (sama dengan web). Poster Info memakai angka yang sama untuk titik awal terbangnya. */
const val CARD_ZOOM = 1.24f
private val PinkWatched = Color(0xFFD4768A)

@Composable
private fun SecTitle(t: String, sub: String? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Text(t, style = MaterialTheme.typography.titleLarge)
        if (sub != null) Text(sub, style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
    }
}

@Composable
private fun Skeleton(h: Int) = Box(Modifier.fillMaxWidth().height(h.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1))

/** Etalase Donghua butuh tempat lebar: tablet miring, dan bukan saat Info terbuka di panel sebelahnya. */
@Composable
private fun showcaseFits() = isWideWindow() && (LocalContentWidth.current ?: 900) >= 700

/** Kerangka rak Beranda: bentuk dan tingginya sama dengan kartu aslinya, jadi isi di bawahnya tidak melompat saat rak terisi. */
@Composable
private fun ShelfSkeleton(kind: String) {
    if (ownShelf(kind)) { PhoneShelfSkeleton(kind); return }
    if (kind == "donghua" && showcaseFits()) { Box(Modifier.fillMaxWidth().height(SHOWCASE_H).clip(RoundedCornerShape(20.dp)).background(Nn.S1)); return }
    val wide = kind == "drama" || kind == "movie"
    Row(
        Modifier.fullBleed(20.dp).horizontalScroll(rememberScrollState(), enabled = false).padding(horizontal = 20.dp, vertical = if (kind == "drama") 28.dp else 0.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        repeat(if (wide) 4 else 8) {
            val card = Modifier.clip(RoundedCornerShape(12.dp)).background(Nn.S1)
            when (kind) {
                "drama" -> Box(Modifier.width(screenWidth()).aspectRatio(16f / 9f).then(card))
                "movie" -> Box(Modifier.width(ticketWidth()).height(TICKET_H.dp).then(card))
                else -> Column(Modifier.width(shelfWidth()), Arrangement.spacedBy(7.dp)) {
                    Box(Modifier.padding(top = if (kind == "end") 13.dp else 0.dp).fillMaxWidth().aspectRatio(COVER_RATIO).then(card))
                    // tinggi dua baris tulisan di bawah sampul, mengikuti ukuran huruf HP
                    Box { CoverTitle(" "); Box(Modifier.fillMaxWidth(.75f).height(12.dp).then(card)) }
                }
            }
        }
    }
}

/** Melebar sampai tepi layar walau induknya punya padding horizontal [pad]. */
private fun Modifier.fullBleed(pad: Dp): Modifier = layout { m, c ->
    val extra = (pad * 2).roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}

/**
 * Isi Beranda: 10 Hot Anime (khusus Anime), New Update (Anime + Donghua, bisa disaring), rak Anime, rak Donghua,
 * Tamat & Movie (Anime + Donghua selang-seling), Genre Pilihan. Paling atas: Terakhir Ditonton (hanya bila sudah ada riwayat).
 */
// Tiap bagian = satu item daftar lazy: bagian yang jauh dari layar tidak dibuat/digambar dan sampulnya belum dimuat (ringan untuk
// HP kelas menengah seperti MediaTek G99). Isi & posisi tiap bagian sudah disimpan di HomeStore, jadi dibuat ulang tanpa memuat ulang.
// Dialog 18+ (MatureGate) dipasang di HomeScreen, di luar daftar, supaya selalu ada.
fun LazyListScope.homeSections(onFold: suspend () -> Unit = {}) {
    // Terakhir Ditonton: hanya ada bila sudah ada riwayat tontonan; kosong = tidak tampil sama sekali (tanpa pembatas)
    item(key = "last", contentType = "last") {
        if (com.ninonime.app.data.WatchHistory.shown.isNotEmpty()) Column { LastWatchedSection(); SectionDivider() }
    }
    item(key = "leader", contentType = "leader") { Column { com.ninonime.app.ui.screens.leader.TopLeaderSection(); SectionDivider() } }
    // ulang tahun karakter: bagian sendiri di bawah leaderboard; tidak ada karakter = tanpa pembatas
    item(key = "ultah", contentType = "ultah") { Column { BirthdaySection(); if (com.ninonime.app.data.Birthday.line.isNotEmpty()) SectionDivider() } }
    // kilas balik dan rekap bulan lalu: hanya ada di hari yang memang punya
    item(key = "balik", contentType = "balik") { FlashSection { SectionDivider() } }
    item(key = "hot", contentType = "hot") { Column { HotSection(); SectionDivider() } }
    item(key = "season", contentType = "season") { Column { SeasonSection(onFold); SectionDivider() } }
    // Segera Tayang: hanya di HP (tablet memakai susunan lamanya)
    item(key = "soon", contentType = "soon") { if (phoneLayout()) SoonSection() }
    item(key = "gacha", contentType = "gacha") { Column { AnimeGacha(); SectionDivider() } }
    item(key = "radio", contentType = "radio") { Column { RadioHomeSection(); SectionDivider() } }
    item(key = "shelf_anime", contentType = "shelf") { Column { ShelfSection("anime"); SectionDivider() } }
    item(key = "shelf_donghua", contentType = "shelf") {
        Column {
            ShelfSection("donghua")
            // Folder 18+: hanya bila sakelar "Tampilkan Konten 18+" di Akun menyala
            if (com.ninonime.app.data.MatureMode.show) MatureFolderCard()
            SectionDivider()
        }
    }
    // Drama (seri non-anime & film): hanya di build DEV atau saat sumber nyata terpasang; tidak dicampur ke New Update/Tamat/Movie
    // build global: satu kartu teaser "Coming Soon" (tidak bisa dibuka, tanpa data/mock); DEV atau setelah dirilis: rak Drama penuh
    if (com.ninonime.app.data.source.drama.DramaSource.visible) item(key = "shelf_drama", contentType = "shelf") { Column { ShelfSection("drama"); SectionDivider() } }
    else item(key = "teaser_drama", contentType = "teaser") { Column { ComingSoonCard(); SectionDivider() } }
    item(key = "shelf_end", contentType = "shelf") { Column { ShelfSection("end"); SectionDivider() } }
    item(key = "shelf_movie", contentType = "shelf") { Column { ShelfSection("movie"); SectionDivider() } }
    item(key = "genre", contentType = "genre") { Column { GenreSection() } }
}

/**
 * Muat isi rak di belakang layar (satu per satu, setelah bagian atas tampil) supaya saat digulir ke bawah isinya sudah siap,
 * tanpa membuat & menggambar raknya lebih awal.
 */
suspend fun prefetchShelves() = kotlinx.coroutines.coroutineScope {
    // semua rak paralel & langsung (tanpa jeda); rak yang masih salinan lokal disegarkan juga. Satu pemuatan per rak ([ShelfLoader]).
    val kinds = listOf("drama", "anime", "donghua", "end", "movie").filter { it != "drama" || com.ninonime.app.data.source.drama.DramaSource.visible }
    kinds.filter { HomeStore.shelf[it] == null || it in HomeStore.stale }.map { k ->
        async { com.ninonime.app.data.ShelfLoader.refresh(k); shelfTick.value++ }
    }.awaitAll()
    Unit
}

/** Naik tiap kali satu rak Beranda selesai disegarkan di belakang layar, supaya [ShelfSection] yang sudah tampil memakai isi barunya. */
private val shelfTick = mutableStateOf(0)

/** Garis putih tipis pembatas antarbagian Beranda, supaya Musim ini / Tamat / Movie / Genre mudah dibedakan. */
@Composable
internal fun SectionDivider() = Box(
    Modifier.fillMaxWidth().padding(top = 30.dp, bottom = 4.dp).height(1.dp)
        .background(Brush.horizontalGradient(listOf(Color(0x14FFFFFF), Color(0x66FFFFFF), Color(0x14FFFFFF)))),
)

/** Judul besar bagian (Musim ini, Tamat, Movie, Genre Pilihan). */
private val BigTitle: TextStyle @Composable get() = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp)

// =====================================================================================================
// 10 Hot Anime: carousel melingkar. Kartu tengah lebih besar (mahkota + bingkai peringkat), kiri/kanan mengecil & redup.
// Bergeser sendiri tiap 3,5 dtk (jeda 6 dtk setelah disentuh), bisa digeser jari, ketuk kartu samping → ke tengah.
// Posisi terakhir diingat (HomeStore.hotPage) supaya kembali dari halaman lain tidak lompat ke #1.
// =====================================================================================================

/** Geser otomatis / ketuk kartu samping: kurva keluar-lembut ala Apple (cubic-bezier .32,.72,0,1), 650 ms — tidak tersentak. */
private val HOT_SLIDE = tween<Float>(650, easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f))

private class RankStyle(val rc: Color, val rg: Color, val rt: Color, val a: Color, val b: Color)

private val RANKS = listOf(
    RankStyle(Color(0xFFF2B33D), Color(0x73F2B33D), Color(0xFF2A1600), Color(0xFFFFE9A3), Color(0xFFB9771A)),   // emas
    RankStyle(Color(0xFFC9D0DC), Color(0x52C9D0DC), Color(0xFF2B3140), Color.White, Color(0xFF7E8798)),          // perak
    RankStyle(Color(0xFFD08A4E), Color(0x5CD08A4E), Color(0xFF2A1200), Color(0xFFFFD3A8), Color(0xFF8C4F22)),    // perunggu
)
private val RANK_REST = Color(0x80FFFFFF) to Color(0x1FFFFFFF)
/** Bingkai & glow kartu tengah di rak Tamat (hijau) dan Movie (merah-jingga, seperti halaman kategori Movie). */
private val SHELF_ACCENT = mapOf(
    "end" to (Color(0xFF5DD39E) to Color(0x595DD39E)),
    "movie" to (Color(0xFFF2763D) to Color(0x59F2763D)),
)

@Composable
private fun HotSection() {
    var items by remember { mutableStateOf(HomeStore.hot) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        if (items == null) runCatching { com.ninonime.app.data.source.SourceRegistry.hot() }.onSuccess { items = it; HomeStore.hot = it }.onFailure { failed = true }
    }
    SecTitle("Top 10 minggu ini")
    val l = items
    if (failed) { Text("Daftar belum bisa dimuat.", color = Nn.Mu, style = MaterialTheme.typography.bodySmall); return }
    if (l == null) { Skeleton(300); return }
    if (l.isEmpty()) return
    HotCarousel(l)
}

/**
 * Carousel kartu besar. [from] = asal kartu ("hot", "end", "movie"). [loop] = melingkar & bergeser sendiri (10 Hot Anime);
 * tanpa loop = berhenti di ujung, tidak bergeser sendiri (Tamat, Movie).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun HotCarousel(l: List<Anime>, from: String = "hot", loop: Boolean = true) {
    val n = l.size
    val open = LocalOpenAnime.current
    var visible by remember { mutableStateOf(true) }
    val winH = LocalConfiguration.current.screenHeightDp * LocalDensity.current.density
    BoxWithConstraints(
        Modifier.fillMaxWidth().fullBleed(20.dp).onGloballyPositioned { c -> val b = c.boundsInWindow(); visible = b.bottom > 0f && b.top < winH },
    ) {
        val cw = min(maxWidth.value * 0.6f, 236f).dp
        val pad = (maxWidth - cw) / 2
        val start = if (loop) HomeStore.hotPage.takeIf { it >= 0 } ?: (n * 1000) else (HomeStore.shelfPage[from] ?: 0).coerceIn(0, n - 1)
        val pager = rememberPagerState(initialPage = start) { if (loop) n * 2000 else n }
        val scope = rememberCoroutineScope()
        val dragging by pager.interactionSource.collectIsDraggedAsState()
        val dr by rememberUpdatedState(dragging)
        val vis by rememberUpdatedState(visible)
        var pauseUntil by remember { mutableLongStateOf(0L) }

        // ingat posisi; disentuh → pergantian otomatis menunggu 6 detik
        LaunchedEffect(pager) { snapshotFlow { pager.settledPage }.collect { if (loop) HomeStore.hotPage = it else HomeStore.shelfPage[from] = it } }
        LaunchedEffect(dragging) { pauseUntil = SystemClock.uptimeMillis() + 6000 }
        if (loop) LaunchedEffect(pager) {
            while (true) {
                delay(3500)
                if (vis && !dr && !HomeStore.homeScrolling && !pager.isScrollInProgress && SystemClock.uptimeMillis() > pauseUntil) pager.animateScrollToPage(pager.currentPage + 1, animationSpec = HOT_SLIDE)
            }
        }

        HorizontalPager(
            pager, contentPadding = PaddingValues(horizontal = pad), pageSize = PageSize.Fixed(cw), pageSpacing = 10.dp,
            modifier = Modifier.fillMaxWidth(), beyondViewportPageCount = 1,
        ) { page ->
            HotCard(page, page % n, l[page % n], pager, cw, from) {
                pauseUntil = SystemClock.uptimeMillis() + 6000
                if (page != pager.currentPage) scope.launch { pager.animateScrollToPage(page, animationSpec = HOT_SLIDE) }
                else open(l[page % n], from)      // kartu tengah diketuk → Info anime
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class, ExperimentalSharedTransitionApi::class)
@Composable
private fun HotCard(page: Int, rank: Int, a: Anime, pager: PagerState, cw: Dp, from: String, onTap: () -> Unit) {
    val ranked = from == "hot"
    val dist = { (page - pager.currentPage) - pager.currentPageOffsetFraction }     // jarak ke tengah, dalam kartu
    // kekuatan bingkai/glow/mahkota mengikuti jarak ke tengah secara kontinu (1 = tepat di tengah, 0 = satu kartu jauhnya):
    // tidak ada saklar on/off & tidak ada animasi susulan, jadi tidak ada yang tiba-tiba hilang atau muncul saat digeser/berhenti
    val fa by remember(page) { derivedStateOf { (1f - abs(page - pager.currentPage - pager.currentPageOffsetFraction)).coerceIn(0f, 1f) } }
    val rs = if (ranked) RANKS.getOrNull(rank) else null
    val accent = SHELF_ACCENT[from]
    val rc = accent?.first ?: rs?.rc ?: RANK_REST.first
    val rg = accent?.second ?: rs?.rg ?: RANK_REST.second
    val shape = RoundedCornerShape(22.dp)
    val stepPx = with(LocalDensity.current) { cw.toPx() }

    // dekorasi (garis, glow, lencana, judul, bintang, zoom sampul) menunggu poster mendarat, lalu muncul perlahan — seperti versi web
    val decor = rememberCardDecor(coverKey(a.id, from))
    // zoom sampul kartu (1,24) ikut terbang: saat kembali 1,0 → 1,24 selama poster melayang, bukan sesudah mendarat
    val zoom = rememberFlyZoom(coverKey(a.id, from), CARD_ZOOM, onCard = true)

    Box(
        Modifier.width(cw).padding(top = 34.dp, bottom = 30.dp)
            .graphicsLayer {
                val m = min(1f, abs(dist()))
                val sc = 1f - m * 0.15f
                scaleX = sc; scaleY = sc; alpha = 1f - m * 0.5f
                transformOrigin = TransformOrigin(0.5f, 0.6f)
                // tanpa ini, alpha < 1 merender kartu ke buffer seukuran kartu → mahkota & glow (di luar kartu) terpotong
                compositingStrategy = CompositingStrategy.ModulateAlpha
            }
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = onTap),
    ) {
        Box(
            Modifier.fillMaxWidth().aspectRatio(CARD_RATIO)
                .drawBehind {
                    // glow persis seperti web/Ninokuu: box-shadow 0 10px 26px + 0 0 18px dengan warna rank (menyala setelah mendarat)
                    val k = rg.alpha * fa * decor.value
                    if (k > 0.01f) {
                        softShadow(rg, k, 26.dp.toPx(), 10.dp.toPx(), 22.dp.toPx())
                        softShadow(rg, k, 18.dp.toPx(), 0f, 22.dp.toPx())
                    }
                }
                // bingkai, latar, lencana & judul berada DI DALAM elemen bersama: saat kembali semuanya menempel pada sampul yang
                // terbang dan mendarat bersamaan; saat masuk yang terbang adalah poster Info (tanpa bingkai), jadi bingkai ikut hilang
                .sharedCover(coverKey(a.id, from), 22.dp)
                .clip(shape).background(Nn.S1)
                .border(2.dp, rc.copy(alpha = rc.alpha * fa), shape),
        ) {
            Box(Modifier.fillMaxSize()) {
                com.ninonime.app.ui.common.HdCoverImage(
                    a.cover, a.title, maxW = (stepPx * CARD_ZOOM * 1.08f).roundToInt(),
                    modifier = Modifier.fillMaxSize().graphicsLayer {
                        translationX = -dist().coerceIn(-1.3f, 1.3f) * 0.08f * stepPx
                        val z = zoom.value
                        scaleX = z; scaleY = z
                    },
                )
            }
            Box(Modifier.fillMaxSize()) {
            Box(
                Modifier.fillMaxSize().background(
                    Brush.verticalGradient(0f to Color(0x47000000), 0.26f to Color.Transparent, 0.46f to Color.Transparent, 0.76f to Color(0xC705080E), 1f to Color(0xF005080E)),
                ),
            )
            // lencana peringkat (top 3 bergradien emas/perak/perunggu); Tamat/Movie memakai label END / MOVIE
            if (!ranked) Tag(
                if (from == "movie") "MOVIE" else "END", rc, Color(0xD90C0D12), 9f,
                Modifier.align(Alignment.TopStart).padding(12.dp),
            ) else Box(
                Modifier.align(Alignment.TopStart).padding(10.dp).size(width = 30.dp, height = 30.dp).clip(RoundedCornerShape(9.dp))
                    .then(
                        if (rs != null) Modifier.background(Brush.linearGradient(listOf(rs.a, rs.rc, rs.b)))
                        else Modifier.background(Color(0xC70C0D12)).border(1.dp, Color(0x29FFFFFF), RoundedCornerShape(9.dp)),
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Text("${rank + 1}", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = rs?.rt ?: Color.White, maxLines = 1, softWrap = false)
            }
            ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(10.dp))
            Column(Modifier.align(Alignment.BottomStart).padding(start = 14.dp, end = 14.dp, bottom = 13.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(a.title, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                val sc = a.score ?: 0.0
                if (sc > 0) {
                    val p = ((sc * 10).roundToInt().coerceIn(0, 100)) / 100f
                    val dim = Color(0x47FFFFFF)
                    Text(
                        "★★★★★",
                        style = TextStyle(
                            brush = Brush.horizontalGradient(0f to Nn.Gold, p to Nn.Gold, p to dim, 1f to dim),
                            fontSize = 14.sp, letterSpacing = 1.sp,
                        ),
                    )
                } else if (a.type.isNotEmpty()) Text(a.type, fontSize = 12.sp, color = Color(0xB3FFFFFF))
            }
            }
        }
        // mahkota hanya untuk #1, muncul saat kartu di tengah
        if (ranked && rank == 0) Crown(Modifier.align(Alignment.TopCenter).offset27().graphicsLayer { alpha = fa * decor.value })
    }
}

/**
 * Meniru box-shadow CSS `0 [dy] [blur] color`: profil gaussian (sigma = blur/2), di tepi kartu tepat setengah kuat lalu memudar
 * habis sejauh [blur]. Digambar sebagai persegi membulat bertumpuk dari yang terluas; alpha tiap lapis dihitung agar gabungannya
 * sama dengan kurva (pendekatan logistik untuk ekor normal).
 */
private fun DrawScope.softShadow(color: Color, alpha: Float, blur: Float, dy: Float, corner: Float) {
    val steps = 8
    var prev = 0f
    for (n in steps downTo 0) {
        val e = blur * n / steps
        val c = alpha / (1f + exp(1.702f * e / (blur / 2f)))
        val a = (1f - (1f - c) / (1f - prev)).coerceIn(0f, 1f)
        prev = c
        drawRoundRect(
            color.copy(alpha = a), topLeft = Offset(-e, -e + dy), size = Size(size.width + 2 * e, size.height + 2 * e),
            cornerRadius = CornerRadius(corner + e),
        )
    }
}

private fun Modifier.offset27(): Modifier = this.then(Modifier.layout { m, c ->
    val p = m.measure(c)
    layout(p.width, p.height) { p.place(0, -27.dp.roundToPx()) }
})

/** Mahkota emas (digambar ulang dari SVG .t10-crown di web, kotak 64×52). */
@Composable
internal fun Crown(modifier: Modifier = Modifier) {
    val body = remember { PathParser().parsePathString("M6 40 2 12l16 12L32 4l14 20 16-12-4 28Z").toPath() }
    Canvas(modifier.size(width = 44.dp, height = 36.dp)) {
        val k = size.width / 64f
        withTransform({ scale(k, k, Offset.Zero) }) {
            val g = Brush.verticalGradient(0f to Color(0xFFFFE9A3), 0.55f to Color(0xFFF2B33D), 1f to Color(0xFFB9771A), startY = 0f, endY = 52f)
            val edge = Color(0xFF7A4A0E)
            drawPath(body, g)
            drawPath(body, edge, style = Stroke(width = 2.4f, join = StrokeJoin.Round))
            drawRoundRect(g, Offset(5f, 39f), Size(54f, 9f), CornerRadius(3f))
            drawRoundRect(edge, Offset(5f, 39f), Size(54f, 9f), CornerRadius(3f), style = Stroke(width = 2.4f))
            fun gem(x: Float, y: Float, r: Float, fill: Color, line: Color, w: Float) {
                drawCircle(fill, r, Offset(x, y)); drawCircle(line, r, Offset(x, y), style = Stroke(width = w))
            }
            gem(32f, 27f, 4.2f, Color(0xFFE0242B), Color(0xFF7A0E12), 1.4f)
            gem(17f, 31f, 3f, Color(0xFF5AA9FF), Color(0xFF13406E), 1.2f)
            gem(47f, 31f, 3f, Color(0xFF5DD39E), Color(0xFF12603E), 1.2f)
            gem(2f, 12f, 3f, Color(0xFFFFE9A3), edge, 1.6f)
            gem(32f, 4f, 3.4f, Color(0xFFFFE9A3), edge, 1.6f)
            gem(62f, 12f, 3f, Color(0xFFFFE9A3), edge, 1.6f)
        }
    }
}

// =====================================================================================================
// Musim ini: tombol urutan + tombol Grid/Daftar (seperti Ninokuu), dua episode per anime, label NEW / END.
// =====================================================================================================

private class SortOpt(val key: String, val name: String, val desc: String, val icon: String)

private val SORTS = listOf(
    SortOpt("new", "Update terbaru", "Episode terbaru di atas", "clock"),
    SortOpt("pop", "Populer", "Paling populer di MyAnimeList", "flame"),
    SortOpt("az", "Judul A-Z", "A sampai Z", "az"),
    SortOpt("za", "Judul Z-A", "Z sampai A", "za"),
)

/** Saringan New Update: Semua / Anime / Donghua. Konten 18+ TIDAK pernah muncul di sini; hanya ada di Folder 18+. */
private val FILTERS = listOf(
    SortOpt("all", "Semua", "Anime dan donghua sekaligus", "list"),
    SortOpt("anime", "Anime", "Hanya anime", "play"),
    SortOpt("donghua", "Donghua", "Hanya donghua (animasi Tiongkok)", "sparkle"),
)
private fun filters() = FILTERS

private val NewFg = Color(0xFFE5484D)
private val NewBg = Color(0x29E5484D)
private val EndBg = Color(0x295DD39E)

/** Label kecil NEW / END. Satu baris, tidak pernah dipotong. */
@Composable
private fun Tag(text: String, fg: Color, bg: Color, size: Float, modifier: Modifier = Modifier) = Text(
    text, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.Medium, color = fg, maxLines = 1, softWrap = false,
    modifier = modifier.clip(RoundedCornerShape(4.dp)).background(bg).padding(horizontal = 3.5.dp, vertical = 1.dp),
)

@Composable
private fun SqBtn(icon: String, label: String, active: Boolean = false, onClick: () -> Unit) {
    val shape = RoundedCornerShape(13.dp)
    Box(
        Modifier.size(38.dp).clip(shape).background(Color(0xFF121926)).border(1.dp, if (active) Nn.RedT.copy(alpha = 0.6f) else Color(0xFF232B3B), shape).clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(NnIcons.get(icon, 2f), contentDescription = label, tint = if (active) Nn.RedT else Nn.Tx, modifier = Modifier.size(18.dp)) }
}

/** [onFold] = gulir Beranda ke awal bagian ini, dipakai sebelum daftarnya diringkas. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SeasonSection(onFold: suspend () -> Unit) {
    val scope = rememberCoroutineScope()
    val open = LocalOpenAnime.current
    val list = remember { mutableStateListOf<Anime>().apply { addAll(HomeStore.season) } }
    var page by remember { mutableStateOf(HomeStore.seasonPage) }
    var more by remember { mutableStateOf(HomeStore.seasonMore) }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    var kick by remember { mutableStateOf(0) }
    var grid by remember { mutableStateOf(HomeStore.seasonGrid) }
    var sort by remember { mutableStateOf(HomeStore.seasonSort.takeIf { k -> SORTS.any { it.key == k } } ?: "new") }
    var sheet by remember { mutableStateOf(false) }
    var filter by remember { mutableStateOf(HomeStore.seasonFilter.takeIf { k -> filters().any { it.key == k } } ?: "all") }
    var fsheet by remember { mutableStateOf(false) }
    var dong by remember { mutableStateOf(HomeStore.donghuaSeason) }
    var dongLoading by remember { mutableStateOf(false) }
    var dongFailed by remember { mutableStateOf(false) }
    var dongKick by remember { mutableStateOf(0) }
    LaunchedEffect(dongKick) {
        if (dong != null) return@LaunchedEffect
        dongLoading = true; dongFailed = false
        runCatching { com.ninonime.app.data.source.SourceRegistry.donghuaLatest() }.onSuccess { dong = it; HomeStore.donghuaSeason = it }.onFailure { dongFailed = true }
        dongLoading = false
    }
    val openTab = LocalOpenTab.current
    LaunchedEffect(kick) {
        if (loading || !more) return@LaunchedEffect
        if (kick == 0 && list.isNotEmpty()) return@LaunchedEffect          // sudah ada dari kunjungan sebelumnya: tidak dimuat ulang
        loading = true; failed = false
        runCatching { com.ninonime.app.data.source.SourceRegistry.season(page) }
            .onSuccess { r ->
                r.items.forEach { n -> if (list.none { it.id == n.id }) { list.add(n); HomeStore.season.add(n) } }
                more = r.next; page++; HomeStore.seasonMore = more; HomeStore.seasonPage = page
            }
            .onFailure { failed = true }
        loading = false
    }

    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(Modifier.weight(1f)) {
            Text("New Update", style = BigTitle.copy(fontSize = 20.sp, lineHeight = 24.sp), maxLines = 1)
            // FlowRow: bila sempit (tiga tombol di kanan + saringan aktif), "Lihat Jadwal" turun ke baris bawah, tidak terpotong
            FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    SORTS.first { it.key == sort }.name + if (filter != "all") " · " + (filters().firstOrNull { it.key == filter }?.name ?: "") else "",
                    style = MaterialTheme.typography.bodySmall, color = Nn.Mu, maxLines = 1, modifier = Modifier.align(Alignment.CenterVertically),
                )
                Row(
                    Modifier.align(Alignment.CenterVertically).clip(RoundedCornerShape(8.dp)).clickable { openTab("jadwal") },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Lihat Jadwal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold, maxLines = 1, softWrap = false)
                    Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(13.dp))
                }
            }
        }
        SqBtn("filter", "Saring: Semua / Anime / Donghua", active = filter != "all") { fsheet = true }
        SqBtn("sort", "Urutkan") { sheet = true }
        SqBtn(if (grid) "list" else "grid", if (grid) "Tampilan daftar" else "Tampilan grid") { grid = !grid; HomeStore.seasonGrid = grid }
    }

    val dl = dong.orEmpty()
    val eps = remember(list.size, dl.size) { (list + dl).associate { it.id to episodeSummary(it) } }
    // urut + gabung + lengkapi metadata hanya dihitung ulang bila bahannya berubah (bukan tiap rekomposisi, mis. saat pindah tab atau gulir)
    val metaV = MetadataCache.version      // dibaca di sini supaya metadata baru dari cache memicu hitung ulang
    val shown = remember(list.size, dl, sort, filter, eps, metaV) {      // list hanya bertambah di belakang (size cukup sebagai kunci)
        fun ordered(l: List<Anime>): List<Anime> = when (sort) {
            "pop" -> l.sortedByDescending { it.members }
            "az" -> l.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            "za" -> l.sortedWith(compareByDescending(String.CASE_INSENSITIVE_ORDER) { it.title })
            else -> l.sortedBy { eps[it.id]?.rows?.firstOrNull()?.ageH ?: Long.MAX_VALUE }
        }
        // Semua = Anime & Donghua selang-seling (urutan pilihan berlaku di tiap kategori); saringan memilih salah satunya
        val baseShown = when (filter) {
            "anime" -> ordered(list); "donghua" -> ordered(dl)
            else -> mixEven(ordered(list), ordered(dl))
        }
        // Kartu memakai metadata lengkap dari cache bila sudah ada; sisanya dilengkapi di latar belakang (maks. 2 permintaan).
        MetadataCache.hydrate(baseShown)
    }
    LaunchedEffect(list.size, dl.size) { MetadataCache.enrichInBackground(list + dl) }
    // dibuka per blok 3 baris (grid: 9 kartu, detail: 3 anime); tiap ketuk "Tampilkan lebih banyak" menambah 3 baris lagi
    var blocks by remember { mutableStateOf(HomeStore.seasonBlocks) }
    val cols = gridCols()
    val per = if (grid) cols * 3 else 3
    val limit = blocks * per
    // data kurang untuk blok yang dibuka: muat halaman berikutnya
    LaunchedEffect(limit, list.size, filter) { if (filter != "donghua" && shown.size < limit && more && !loading && list.isNotEmpty()) kick++ }
    val state = UpdateListState.of(filter, shown.size, limit, per, more, loading, failed, dongLoading, dongFailed)
    // tinggi bagian ikut bertambah/berkurang dengan pegas halus (konten di bawahnya tidak melompat);
    // ganti grid ⇄ detail memudar silang dengan kurva morph yang sama dengan sampul
    Box(Modifier.fillMaxWidth().animateContentSize(IosSmooth)) {
        if (state.skeleton) SeasonSkeleton(grid, cols)
        else Crossfade(grid, animationSpec = tween(300, easing = FlyEase), label = "seasonView") { g ->
            val per2 = if (g) cols * 3 else 3
            Column(verticalArrangement = Arrangement.spacedBy(if (g) 14.dp else 12.dp)) {
                shown.take(blocks * per2).chunked(per2).forEachIndexed { b, chunk ->
                    key(g, b) {
                        // blok pertama tampil biasa; blok baru muncul baris demi baris (memudar, naik, sedikit membesar)
                        if (g) chunk.chunked(cols).forEachIndexed { r, row ->
                            Row(if (b == 0) Modifier else Modifier.revealUp(r * 60), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                row.forEach { GridItem(it, eps[it.id], Modifier.weight(1f), showCat = filter == "all") }
                                repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                        } else chunk.forEachIndexed { r, a ->
                            CatCard(a, if (b == 0) Modifier else Modifier.revealUp(r * 60), from = "list", showCat = filter == "all") { open(a, "list") }
                        }
                    }
                }
            }
        }
    }
    if (state.button || state.fewer) Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        // gulir dulu ke awal bagiannya, baru diringkas: yang di bawahnya tidak melompat dan tempatnya tidak hilang
        if (state.fewer) FoldButton(if (state.button) "Lebih sedikit" else "Tampilkan lebih sedikit", up = true, Modifier.weight(1f)) {
            scope.launch { try { onFold() } finally { blocks = 1; HomeStore.seasonBlocks = 1 } }
        }
        if (state.button) FoldButton(if (state.fewer) "Lebih banyak" else "Tampilkan lebih banyak", up = false, Modifier.weight(1f)) { blocks++; HomeStore.seasonBlocks = blocks }
    }

    when (state.foot) {
        UpdateListState.Foot.LOADING -> Text("Memuat…", color = Nn.Mu, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(top = 14.dp))
        UpdateListState.Foot.FAILED -> Text(
            "Gagal memuat. Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 14.dp).clickable { if (failed) { failed = false; kick++ }; if (dongFailed) { dongFailed = false; dongKick++ } },
        )
        UpdateListState.Foot.NONE -> Unit
    }

    if (sheet) OptionSheet("Urutkan", "New Update", SORTS, sort, onPick = { sort = it; HomeStore.seasonSort = it; sheet = false }, onClose = { sheet = false })
    if (fsheet) OptionSheet(
        "Saring", "New Update", filters(), filter,
        onPick = { filter = it; HomeStore.seasonFilter = it; blocks = 1; HomeStore.seasonBlocks = 1; fsheet = false }, onClose = { fsheet = false },
    )
}

@Composable
private fun FoldButton(text: String, up: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1)
        Spacer(Modifier.width(6.dp))
        Icon(NnIcons.get("down", 2.2f), null, tint = Nn.Mu, modifier = Modifier.size(15.dp).graphicsLayer { rotationZ = if (up) 180f else 0f })
    }
}

/** Pengganti satu blok kartu New Update selama kartunya belum ada; bentuknya sama dengan kartu aslinya supaya tidak terbaca sebagai kotak kosong. */
@Composable
private fun SeasonSkeleton(grid: Boolean, cols: Int) = Column(verticalArrangement = Arrangement.spacedBy(if (grid) 14.dp else 12.dp)) {
    repeat(3) {
        if (grid) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(cols) {
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.fillMaxWidth().aspectRatio(CARD_RATIO).clip(RoundedCornerShape(12.dp)).background(Nn.S1))
                    Box(Modifier.fillMaxWidth(.75f).height(10.dp).clip(CircleShape).background(Nn.S1))
                }
            }
        } else Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(Nn.S1).padding(10.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Box(Modifier.width(110.dp).aspectRatio(CARD_RATIO).clip(RoundedCornerShape(16.dp)).background(Nn.S2))
            Column(Modifier.weight(1f).padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                for (w in listOf(.9f, .6f, .4f)) Box(Modifier.fillMaxWidth(w).height(12.dp).clip(CircleShape).background(Nn.S2))
            }
        }
    }
}

/** Kartu New Update. Grid 3 kolom: sampul + chip "Eps N" (+ NEW / END) di bawahnya, judul satu baris. */
@Composable
internal fun GridItem(a: Anime, ep: EpSummary?, modifier: Modifier = Modifier, from: String = "grid", label: String? = null, showCat: Boolean = false, onOpen: () -> Unit = {}) {
    val open = LocalOpenAnime.current
    val decor = rememberCardDecor(coverKey(a.id, from))
    // 18+ yang belum dikonfirmasi: tanya usia dulu, Info baru dibuka setelah disetujui
    Column(modifier.clickable { if (a.category == ContentCategory.MATURE) com.ninonime.app.data.MatureMode.gate { onOpen(); open(a, from) } else { onOpen(); open(a, from) } }, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Box(Modifier.fillMaxWidth().sharedCover(coverKey(a.id, from)).aspectRatio(CARD_RATIO).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            // Samehadaku: poster vertikal hasil background fetch langsung menggantikan cuplikan episode tanpa refresh
            val posters by com.ninonime.app.data.source.samehadaku.SamehadakuSource.posterUpdates.collectAsState()
            val cover = if (a.sourceId == "samehadaku") posters[a.sourceKey] ?: a.cover else a.cover
            CoverImage(cover, a.title, Modifier.fillMaxSize().matureBlur(a))
            ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(5.dp).graphicsLayer { alpha = decor.value })
            val top = ep?.rows?.firstOrNull()
            // daftar campuran (New Update, Tamat, Movie): penanda kecil di kanan bawah sampul untuk Donghua
            if (showCat && a.category == ContentCategory.DONGHUA) DonghuaTag(7.5f, Modifier.align(Alignment.BottomEnd).padding(5.dp).graphicsLayer { alpha = decor.value })
            if (a.category == ContentCategory.MATURE) MatureTag(7.5f, Modifier.align(Alignment.BottomEnd).padding(5.dp).graphicsLayer { alpha = decor.value })
            // NEW: tab kecil merah menempel di sudut kiri atas sampul (sudut luar ikut bulatan sampul)
            if (top?.isNew == true) Text(
                "NEW", fontSize = 9.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 0.6.sp, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.TopStart).graphicsLayer { alpha = decor.value }
                    .clip(RoundedCornerShape(topStart = 12.dp, bottomEnd = 9.dp)).background(Nn.Red).padding(horizontal = 8.dp, vertical = 3.5.dp),
            )
            // tanpa kotak hitam: gradasi gelap dari bawah sampul supaya tulisan Eps / label tetap terbaca
            if (label != null || top != null) Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.5f).graphicsLayer { alpha = decor.value }
                    // gradasi lembut: naik perlahan dari bening, paling pekat 70% di dasar sampul
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.35f to Color(0x14000000), 0.65f to Color(0x4D000000), 1f to Color(0xB3000000))),
            )
            if (label != null) Text(
                label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false,
                modifier = Modifier.align(Alignment.BottomStart).padding(horizontal = 8.dp, vertical = 7.dp).graphicsLayer { alpha = decor.value },
            ) else if (top != null) {
                val t = com.ninonime.app.data.EpCode.eps(a.category, top.n)
                Row(
                    Modifier.align(Alignment.BottomStart).graphicsLayer { alpha = decor.value }.fillMaxWidth().padding(horizontal = 8.dp, vertical = 7.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.Top,
                ) {
                    Text(
                        t, fontSize = if (t.length > 6) 8.5.sp else 10.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false,
                        color = if (EpState.watched(a.id, top.n)) PinkWatched else Color.White,
                    )
                    if (ep?.tamat == true) Tag("END", Nn.Ok, EndBg, 6f, Modifier.padding(top = 1.dp))
                }
            }
            MatureVeil(a)
        }
        Text(a.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

/** Daftar: sampul di kiri; judul (2 baris) + dua baris episode di kanan. */
@Composable
private fun ListItem(a: Anime, ep: EpSummary?) {
    val open = LocalOpenAnime.current
    val decor = rememberCardDecor(coverKey(a.id, "list"))
    Row(Modifier.fillMaxWidth().clickable { open(a, "list") }, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.width(96.dp).sharedCover(coverKey(a.id, "list")).aspectRatio(CARD_RATIO).clip(RoundedCornerShape(14.dp)).background(Nn.S2)) {
            CoverImage(a.cover, a.title, Modifier.fillMaxSize())
            ScoreBadge(a.score, Modifier.align(Alignment.TopEnd).padding(5.dp).graphicsLayer { alpha = decor.value })
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Text(a.title, fontSize = 15.sp, lineHeight = 19.sp, fontWeight = FontWeight.Medium, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(bottom = 6.dp))
            if (ep == null) {
                Text(listOfNotNull(a.type.ifEmpty { null }, a.year?.toString(), a.eps?.let { "$it eps" }).joinToString(" · "), style = MaterialTheme.typography.bodySmall)
            } else ep.rows.forEachIndexed { j, r -> EpRowView(a, r, ep.tamat && j == 0) }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EpRowView(a: Anime, r: EpRow, tamat: Boolean) {
    val shape = RoundedCornerShape(12.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Color(0xFF11151D)).border(0.5.dp, Color(0xFF222A38), shape)
            .clickable { /* membuka pemutar: tahap 6 */ }.padding(horizontal = 12.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Top,
    ) {
        FlowRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(5.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(
                com.ninonime.app.data.EpCode.label(a.category, r.n), fontSize = 14.sp, lineHeight = 18.sp, fontWeight = FontWeight.Medium, maxLines = 1, softWrap = false,
                color = if (EpState.watched(a.id, r.n)) PinkWatched else Nn.Tx,
            )
            if (r.isNew) Tag("NEW", NewFg, NewBg, 7f, Modifier.padding(top = 2.dp))
            if (tamat) Tag("END", Nn.Ok, EndBg, 7f, Modifier.padding(top = 2.dp))
        }
        r.ageH?.let { Text(agoText(it), fontSize = 12.sp, color = Nn.Mu, maxLines = 1, softWrap = false, modifier = Modifier.padding(start = 8.dp, top = 1.dp)) }
    }
}

// =====================================================================================================
// Rak Tamat & Movie: gaya kartu 10 Hot Anime, tapi tidak melingkar & tidak bergeser sendiri; 10 kartu, berhenti di ujung.
// =====================================================================================================
@Composable
private fun ShelfSection(kind: String) {
    var items by remember { mutableStateOf(HomeStore.shelf[kind]) }
    var failed by remember { mutableStateOf(false) }
    var kick by remember { mutableStateOf(0) }
    LaunchedEffect(kick) {
        if (items == null) {
            com.ninonime.app.data.ShelfLoader.refresh(if (kind == "movie" || kind == "end" || kind == "anime" || kind == "drama") kind else "donghua")
            val got = HomeStore.shelf[kind]
            if (got != null) items = got else failed = true
        }
    }
    val tick = shelfTick.value
    LaunchedEffect(tick) { HomeStore.shelf[kind]?.let { if (it !== items) items = it } }
    val title = when (kind) { "movie" -> "Movie"; "end" -> "Tamat"; "anime" -> "Anime"; "drama" -> "Drama & Film"; else -> "Donghua" }
    val sub = when (kind) {
        "movie" -> "Film layar lebar terbaru"; "end" -> "Sudah tamat, tinggal ditonton"
        "anime" -> "Episode terbaru dulu"; "drama" -> "Seri dan film non-anime terbaru"; else -> "Animasi Tiongkok terbaru"
    }
    val openCat = LocalOpenCategory.current
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text(title, style = BigTitle)
            Text(sub, style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        }
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { openCat(kind, 0, title) }.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Lihat semua", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
            Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(14.dp))
        }
    }
    val l = items
    LaunchedEffect(l?.size) { l?.let { MetadataCache.enrichInBackground(it) } }
    when {
        failed -> Text("Daftar belum bisa dimuat. Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { failed = false; kick++ })
        l == null -> ShelfSkeleton(kind)
        l.isEmpty() -> Text(if (kind == "drama") "Belum ada drama atau film." else "Belum ada anime.", style = MaterialTheme.typography.bodySmall)
        else -> {
            // kartu sama dengan Musim ini (grid), disusun sebagai satu baris yang digeser; 10 saja, berhenti di ujung
            val metaV = MetadataCache.version
            val shown = remember(l, metaV) { MetadataCache.hydrate(l) }
            val eps = remember(shown) { shown.associate { it.id to episodeSummary(it) } }
            val st = rememberLazyListState(HomeStore.shelfPage[kind] ?: 0)
            LaunchedEffect(st) { snapshotFlow { st.firstVisibleItemIndex }.collect { HomeStore.shelfPage[kind] = it } }
            val list = shown.distinctBy { it.id }
            // tiap rak punya bentuk sampulnya sendiri, sama dengan di PC
            when {
                ownShelf(kind) && list.size >= 3 -> PhoneShelf(kind, list, eps, st)
                kind == "drama" -> CinemaRow(list, st, Modifier.fullBleed(20.dp), from = kind)
                kind == "donghua" && showcaseFits() && list.size >= 4 -> Showcase(list, eps, from = kind)
                else -> LazyRow(
                    state = st, modifier = Modifier.fullBleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(list, key = { it.id }) { a ->
                        when (kind) {
                            "end" -> StackCard(a, Modifier.width(shelfWidth()), from = kind)
                            "movie" -> TicketCard(a, Modifier.width(ticketWidth()), from = kind)
                            else -> PosterItem(a, eps[a.id], Modifier.width(shelfWidth()), from = kind)
                        }
                    }
                }
            }
        }
    }
}

// =====================================================================================================
// Genre Pilihan: dua baris chip berwarna yang bisa digeser; diketuk → halaman kategori genre itu.
// =====================================================================================================
@Composable
private fun GenreSection() {
    val openCat = LocalOpenCategory.current
    Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 14.dp)) {
        Text("Genre Pilihan", style = BigTitle)
        Text("Jelajahi sesuai selera", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
    }
    val rows = remember { GENRE_LIST.withIndex().groupBy { it.index % 2 }.values.map { r -> r.map { it.value } } }
    Column(Modifier.fullBleed(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        rows.forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                row.forEach { g ->
                    val shape = RoundedCornerShape(14.dp)
                    Row(
                        Modifier.clip(shape).background(Brush.linearGradient(listOf(Nn.S2, Nn.S1)))      // satu gaya untuk semua genre, sama dengan tombol urut/filter
                            .border(1.dp, Nn.Line, shape).clickable { openCat("genre", g.id, g.name) }
                            .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                    ) {
                        Icon(NnIcons.get(g.icon, 2.1f), null, tint = Nn.RedT, modifier = Modifier.size(17.dp))
                        Text(g.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false)
                    }
                }
            }
        }
    }
}

// ---------------- Lembar urutan ----------------
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun OptionSheet(title: String, sub: String, opts: List<SortOpt>, cur: String, onPick: (String) -> Unit, onClose: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), dragHandle = null,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(
            Modifier.fillMaxWidth().background(Brush.verticalGradient(listOf(Color(0xFF1B2336), Color(0xFF121826))))
                .navigationBarsPadding().padding(start = 14.dp, end = 14.dp, top = 10.dp, bottom = 20.dp),
        ) {
            Box(Modifier.align(Alignment.CenterHorizontally).size(width = 38.dp, height = 4.dp).clip(RoundedCornerShape(2.dp)).background(Color(0xFF3A4560)))
            Spacer(Modifier.height(12.dp))
            Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
                Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(sub, style = MaterialTheme.typography.bodySmall)
            }
            opts.forEachIndexed { i, s -> SortOption(i, s, s.key == cur) { onPick(s.key) } }
        }
    }
}

@Composable
private fun SortOption(i: Int, s: SortOpt, selected: Boolean, onClick: () -> Unit) {
    val enter = remember { Animatable(0f) }
    LaunchedEffect(Unit) { delay(60L + i * 45L); enter.animateTo(1f, tween(320)) }
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val press by animateFloatAsState(if (pressed) 0.98f else 1f, tween(120), label = "sortPress")
    val shape = RoundedCornerShape(18.dp)
    val bg = if (selected) Brush.linearGradient(listOf(Color(0x38E5232B), Color(0x14E5232B))) else Brush.linearGradient(listOf(Color(0xFF151C2D), Color(0xFF151C2D)))
    Row(
        Modifier.fillMaxWidth().padding(bottom = 8.dp)
            .graphicsLayer { alpha = enter.value; translationY = (1f - enter.value) * 24f; scaleX = press; scaleY = press }
            .clip(shape).background(bg)
            .border(1.dp, if (selected) Color(0xA6E5484D) else Color(0xFF232C42), shape)
            .clickable(interactionSource = src, indication = null, onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            Modifier.size(40.dp).clip(RoundedCornerShape(13.dp))
                .background(if (selected) Brush.linearGradient(listOf(Color(0xFFF2565B), Color(0xFFB3202B))) else Brush.linearGradient(listOf(Color(0xFF202A40), Color(0xFF202A40)))),
            contentAlignment = Alignment.Center,
        ) { Icon(NnIcons.get(s.icon, 2f), null, tint = if (selected) Color.White else Color(0xFF9AA6C2), modifier = Modifier.size(21.dp)) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(s.name, fontSize = 15.sp, fontWeight = FontWeight.Medium)
            Text(s.desc, fontSize = 12.sp, lineHeight = 15.sp, color = if (selected) Color(0xFFE3B0B3) else Nn.Mu)
        }
        Box(
            Modifier.size(22.dp).clip(CircleShape).background(if (selected) NewFg else Color.Transparent)
                .border(1.5.dp, if (selected) NewFg else Color(0xFF3A4560), CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (selected) Icon(NnIcons.get("check", 3f), null, tint = Color.White, modifier = Modifier.size(13.dp)) }
    }
}

/** Jumlah kolom grid menurut lebar layar: HP tetap 3, tablet/miring makin banyak (sel ±140dp, isi dibatasi 900dp seperti di MainActivity). */
@Composable
fun gridCols(): Int {
    // di panel kiri (dua panel) pakai lebar panel, bukan lebar layar
    val w = LocalContentWidth.current ?: minOf(androidx.compose.ui.platform.LocalConfiguration.current.screenWidthDp, 900)
    return ((w - 32) / 140).coerceIn(3, 8)
}


// =====================================================================================================
// Terakhir Ditonton: episode terakhir tiap anime dari Riwayat (paling baru di kiri), dengan bilah progres. Ketuk → Info anime.
// =====================================================================================================
@Composable
private fun LastWatchedSection() {
    val l = com.ninonime.app.data.WatchHistory.shown.take(10)
    val openTab = LocalOpenTab.current
    Row(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween) {
        Column {
            Text("Terakhir Ditonton", style = BigTitle)
            Text("Lanjut dari episode terakhir", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        }
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { com.ninonime.app.ui.screens.FavStore.tab = 1; openTab("favorit") }.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Riwayat", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
            Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(14.dp))
        }
    }
    LazyRow(modifier = Modifier.fullBleed(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        items(l.distinctBy { it.animeId }, key = { it.animeId }) { e ->
            ContinueCard(e, Modifier.width(screenWidth()))
        }
    }
}
