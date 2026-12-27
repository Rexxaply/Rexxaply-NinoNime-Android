package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.Dp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.draw.blur
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.shelfWidth
import com.ninonime.app.ui.cover.PosterItem
import com.ninonime.app.ui.cover.DramaFillCover
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.drama.DramaCountry
import com.ninonime.app.data.source.drama.DramaGenre
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenCategory
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import com.ninonime.app.data.source.drama.DramaTransition
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Isi Hub Drama yang sudah dimuat, disimpan selama sesi (hemat data: satu permintaan per rak sampai ditarik untuk segarkan).
 * null = belum dimuat; daftar kosong = gagal atau memang kosong (bagian itu disembunyikan).
 */
internal object DramaHubStore {
    val shelves = mutableStateMapOf<DramaShelf, List<Anime>>()
    var genres: List<DramaGenre>? by mutableStateOf(null)
    /** true setelah Hub pernah tampil penuh dalam proses ini: masuk berikutnya langsung memakai isi tersimpan (tanpa layar muat & animasi masuk). */
    @Volatile var revealed = false
}

/** Animasi masuk: nilai 0..1 per elemen, dibaca di `graphicsLayer` saja (tanpa recompose per frame). */
private typealias Reveal = Animatable<Float, AnimationVector1D>

private fun Modifier.reveal(p: Reveal): Modifier = graphicsLayer { alpha = p.value; translationY = (1f - p.value) * 20.dp.toPx() }

/**
 * Hub Drama (ala beranda mini streaming): banner "Lagi Trend Sekarang" penuh layar yang bergeser sendiri tiap 5 detik di bawah Top Bar
 * mengambang, rak horizontal (Top Jepang/Korea, Box Movies, Series/Film Terbaru), lalu Genre Pilihan. Setiap rak punya "Lihat semua" →
 * grid kategori yang sama dengan Anime (kind `drama-<key>`, lihat [DramaShelf]). Dibuka dari "Lihat semua" rak Drama di Beranda
 * (kind "drama") lewat [CategoryScreen]. Rak yang gagal atau kosong disembunyikan, bukan galat satu halaman.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun DramaHubScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }
    var searchOpen by remember { mutableStateOf(false) }
    val openCat = LocalOpenCategory.current
    val open = LocalOpenAnime.current

    suspend fun load(force: Boolean) = coroutineScope {
        // tarik-untuk-segarkan membuang cache daftar Drama; rak yang kosong (gagal/kosong sebelumnya) dicoba lagi tiap membuka Hub
        if (force) com.ninonime.app.data.source.drama.DramaSource.invalidateCache()
        val jobs = DramaShelf.values().filter { force || DramaHubStore.shelves[it].let { l -> l == null || l.isEmpty() } }.map { s ->
            async { DramaHubStore.shelves[s] = runCatching { SourceRegistry.dramaShelf(s).items }.getOrDefault(emptyList()) }
        } + (if (force || DramaHubStore.genres.isNullOrEmpty()) listOf(async { DramaHubStore.genres = runCatching { SourceRegistry.dramaGenres() }.getOrDefault(emptyList()) }) else emptyList())
        jobs.awaitAll()
    }
    LaunchedEffect(Unit) { load(force = false) }

    // ---- masuk Hub: pertama kali (belum ada isi tersimpan) → layar muat halus, data + sampul awal disiapkan, lalu satu kali reveal;
    // sudah pernah tampil di sesi ini → langsung tampil apa adanya (tanpa layar muat, tanpa animasi, tanpa menunda rak bawah)
    val fresh = remember { !DramaHubStore.revealed }
    var ready by remember { mutableStateOf(!fresh) }
    val heroA = remember { Animatable(if (fresh) 0f else 1f) }
    val heroS = remember { Animatable(if (fresh) 1.08f else 1f) }
    val glow = remember { Animatable(0f) }
    // 0 judul · 1 info · 2 genre · 3 tombol Tonton · 4 titik halaman · 5..9 rak · 10 Genre Pilihan · 11 Jelajahi Negara
    // rak/genre yang BELUM ada saat Hub dibuka mulai dari 0 dan memudar masuk begitu datanya tiba (tidak muncul mendadak)
    val st = remember {
        val others = DramaShelf.values().filter { it != DramaShelf.TRENDING }
        List(12) { i ->
            val have = when (i) {
                in 5..9 -> others.getOrNull(i - 5)?.let { DramaHubStore.shelves[it] != null } ?: true
                10 -> DramaHubStore.genres != null
                else -> true
            }
            Animatable(if (!fresh && have) 1f else 0f)
        }
    }
    LaunchedEffect(ready) {
        if (!fresh || !ready) return@LaunchedEffect
        DramaHubStore.revealed = true
        launch { heroA.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch { heroS.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch { glow.snapTo(0.22f); glow.animateTo(0f, tween(300)) }
        delay(150)
        (0..4).forEach { i -> launch { delay(70L * i); st[i].animateTo(1f, tween(320, easing = FastOutSlowInEasing)) } }
        launch { delay(70L * 11); st[11].animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    }

    val cfg = LocalConfiguration.current
    // tablet (termasuk tablet kecil tegak yang lebarnya sedikit di bawah 600 dp tetapi tingginya ≥1000 dp)
    val wide = cfg.screenWidthDp >= 600 || cfg.screenHeightDp >= 1000
    // miring: layout sinematik rata kiri (HP miring maupun tablet lanskap); tegak tetap rata tengah
    val land = cfg.orientation == android.content.res.Configuration.ORIENTATION_LANDSCAPE ||
        (cfg.screenWidthDp > cfg.screenHeightDp && cfg.screenWidthDp >= 600)
    // tinggi area Hub sebenarnya (termasuk area di balik bilah status): mode miring memakai 100% untuk hero
    var viewH by remember { mutableIntStateOf(0) }
    val bannerH = when {
        land -> (if (viewH > 0) viewH.toFloat() else cfg.screenHeightDp.toFloat()).coerceAtLeast(320f)
        // tablet tegak: hero (gambar + tombol Tonton + titik ±84 dp di bawahnya) mengisi ±92% layar; rak pertama baru tampak setelah digulir
        wide -> ((if (viewH > 0) viewH.toFloat() else cfg.screenHeightDp.toFloat()) * 0.92f - 84f).coerceAtLeast(480f)
        else -> (cfg.screenHeightDp * 0.68f).coerceIn(480f, 540f)
    }.dp
    // tunggu data utama (banner + rak pertama), siapkan sampul yang langsung terlihat, baru buka layar (maks. 8 dtk + 1,5 dtk + 1 dtk)
    val ctx = LocalContext.current
    val bannerNow = rememberUpdatedState(bannerH)
    LaunchedEffect(Unit) {
        if (!fresh) return@LaunchedEffect
        val first = DramaShelf.values().first { it != DramaShelf.TRENDING }
        withTimeoutOrNull(8_000) { snapshotFlow { DramaHubStore.shelves[DramaShelf.TRENDING] != null }.first { it } }
        withTimeoutOrNull(1_500) { snapshotFlow { DramaHubStore.shelves[first] != null }.first { it } }
        val dm = ctx.resources.displayMetrics
        prefetchHubCovers(
            ctx, DramaHubStore.shelves[DramaShelf.TRENDING].orEmpty().firstOrNull(), DramaHubStore.shelves[first].orEmpty().take(6),
            heroPx = coil.size.Size(dm.widthPixels, (bannerNow.value.value * dm.density).toInt().coerceAtLeast(1)), land = land,
            posterW = (112 * dm.density).toInt(),
        )
        ready = true
    }
    val list = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { (bannerH * 0.4f).toPx() } } }

    val shelves = DramaHubStore.shelves
    val allEmpty = DramaShelf.values().all { shelves[it]?.isEmpty() == true }

    Box(Modifier.fillMaxSize().background(Nn.Bg).onSizeChanged { viewH = with(density) { it.height.toDp().value.toInt() } }) {
        AnimatedVisibility(
            visible = ready, modifier = Modifier.fillMaxSize(),
            enter = fadeIn(tween(380)) + slideInVertically(tween(420, easing = FastOutSlowInEasing)) { it / 40 },
        ) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; load(force = true); refreshing = false } },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 120.dp)) {
                if (allEmpty) item(key = "empty") {
                    Text(
                        "Drama belum bisa dimuat. Tarik ke bawah untuk coba lagi.", fontSize = 13.sp, color = Nn.Mu,
                        modifier = Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 80.dp, bottom = 30.dp),
                    )
                }
                val trend = shelves[DramaShelf.TRENDING]
                when {
                    trend == null -> item(key = "ban_sk") { Box(Modifier.fillMaxWidth().height(bannerH).background(Nn.S1)) }
                    trend.isNotEmpty() -> item(key = "ban") { TrendHero(trend.take(DramaShelf.BANNER), bannerH, wide, land, heroA, heroS, glow, st) }
                }
                DramaShelf.values().filter { it != DramaShelf.TRENDING }.forEachIndexed { idx, s ->
                    val l = shelves[s]
                    when {
                        l == null -> item(key = "sk_${s.key}") { HubSkeleton() }
                        l.isNotEmpty() -> item(key = "sh_${s.key}") {
                            RevealOnShow(st[5 + idx], 70L * idx) { HubShelf(s, l, Modifier.reveal(st[5 + idx])) }
                        }
                    }
                }
                val genres = DramaHubStore.genres
                if (!genres.isNullOrEmpty()) item(key = "genres") {
                    RevealOnShow(st[10], 0L) { HubGenres(genres, Modifier.reveal(st[10])) { openCat(DramaShelf.GENRE, 0, it.name) } }
                }
                item(key = "countries") { HubCountries(DramaCountries.ALL, Modifier.reveal(st[11])) { openCat(DramaShelf.COUNTRY, 0, it.code) } }
            }
        }
        }
        AnimatedVisibility(visible = !ready, enter = fadeIn(tween(150)), exit = fadeOut(tween(320))) { HubLoading(bannerH) }
        FloatingTopBar(scrolled, onBack) { searchOpen = true }
    }

    if (searchOpen) DramaSearchSheet(
        popular = shelves[DramaShelf.TRENDING].orEmpty().take(8),
        onDismiss = { searchOpen = false },
        onOpen = { a -> searchOpen = false; open(a, "dh-search") },
        onAll = { q -> searchOpen = false; openCat(DramaShelf.SEARCH, 0, q) },
    )
}

/**
 * Top Bar mengambang: transparan di paling atas (ikon di atas lingkaran gelap tipis agar tetap terbaca di atas sampul); setelah digulir
 * berubah halus menjadi gelap hampir solid dengan garis bawah tipis, dan tetap menempel di atas layar.
 */
@Composable
private fun FloatingTopBar(scrolled: Boolean, onBack: () -> Unit, onSearch: () -> Unit) {
    val bg by animateColorAsState(if (scrolled) Nn.Bg.copy(alpha = 0.94f) else Color.Transparent, tween(220), label = "dhBar")
    val line by animateColorAsState(if (scrolled) Nn.Line else Color.Transparent, tween(220), label = "dhLine")
    Box(Modifier.fillMaxWidth().background(bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BarBtn("back", "Kembali", onBack)
            Text("Drama & Film", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 1, modifier = Modifier.weight(1f))
            BarBtn("search", "Cari drama", onSearch)
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(line))
    }
}

@Composable
private fun BarBtn(icon: String, desc: String, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(Color(0x59000000)).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2.3f), desc, tint = Color.White, modifier = Modifier.size(20.dp))
    }
}

/** Judul rak + tombol "Lihat semua" → grid kategori `drama-<key>`. */
@Composable
private fun ShelfHead(s: DramaShelf) {
    val openCat = LocalOpenCategory.current
    Row(
        Modifier.fillMaxWidth().padding(start = 20.dp, end = 14.dp, top = 22.dp, bottom = 10.dp),
        verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Column(Modifier.weight(1f)) {
            Text(s.title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(s.sub, fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Row(
            Modifier.clip(RoundedCornerShape(10.dp)).clickable { openCat(s.kind, 0, s.title) }.padding(horizontal = 6.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("Lihat semua", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
            Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(14.dp))
        }
    }
}

/** Satu rak horizontal: kartu sama dengan rak Beranda; film diberi label "Film". */
@Composable
private fun HubShelf(s: DramaShelf, l: List<Anime>, modifier: Modifier = Modifier) {
    Column(modifier) {
        ShelfHead(s)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            // from unik per rak: judul yang sama di dua rak tidak berebut kunci sampul bersama
            items(l.distinctBy { it.id }.take(12), key = { it.id }) { a ->
                PosterItem(a, null, Modifier.width(shelfWidth()), from = "dh-${s.key}", label = if (a.type.equals("Movie", true)) "Film" else null)
            }
        }
    }
}

/** Jelajahi Negara: deretan kartu horizontal (bendera + nama), gaya sama dengan chip genre; diketuk → grid Drama negara itu (berhalaman). */
@Composable
private fun HubCountries(countries: List<DramaCountry>, modifier: Modifier, onPick: (DramaCountry) -> Unit) {
    Column(modifier.fillMaxWidth().padding(top = 28.dp, bottom = 8.dp)) {
        Text("Jelajahi Negara", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, modifier = Modifier.padding(horizontal = 20.dp))
        Text("Film & drama dari berbagai negara", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 12.dp))
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            items(countries, key = { it.code }) { c ->
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.clip(shape).background(Brush.linearGradient(listOf(Nn.S2, Nn.S1))).border(1.dp, Nn.Line, shape).clickable { onPick(c) }
                        .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(c.flag, fontSize = 20.sp)
                    Text(c.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/** Genre Pilihan: chip yang membungkus rapi; diketuk → grid Drama dengan genre itu aktif. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HubGenres(genres: List<DramaGenre>, modifier: Modifier, onPick: (DramaGenre) -> Unit) {
    Column(modifier.fillMaxWidth().padding(horizontal = 20.dp).padding(top = 28.dp)) {
        Text("Genre Pilihan", fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
        Text("Jelajahi sesuai selera", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(bottom = 12.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            genres.forEach { g ->
                val shape = RoundedCornerShape(14.dp)
                Row(
                    Modifier.clip(shape).background(Brush.linearGradient(listOf(Nn.S2, Nn.S1))).border(1.dp, Nn.Line, shape).clickable { onPick(g) }
                        .padding(start = 12.dp, end = 16.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp),
                ) {
                    Icon(NnIcons.get("tag", 2.1f), null, tint = Nn.RedT, modifier = Modifier.size(16.dp))
                    Text(g.name, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

/**
 * Hero Trending: banner penuh lebar (tanpa padding & sudut) setinggi [h]; judul, info, dan genre rata tengah menyatu dengan latar di
 * bawahnya, lalu tombol Tonton lebar penuh dan titik halaman. Geser sendiri tiap 5 detik; berhenti selama disentuh/digeser, hitungan
 * mulai ulang setelah dilepas. Ketuk sampul/judul = Detail; Tonton = langsung ke pemutar (episode pertama).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrendHero(l: List<Anime>, h: androidx.compose.ui.unit.Dp, wide: Boolean, land: Boolean, heroA: Reveal, heroS: Reveal, glow: Reveal, st: List<Reveal>) {
    val scope = rememberCoroutineScope()
    val pager = rememberPagerState { l.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val pressed by pager.interactionSource.collectIsPressedAsState()
    var touchTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(dragged, pressed) { if (!dragged && !pressed) touchTick++ }
    LaunchedEffect(touchTick, pager.settledPage, l.size) {
        if (l.size < 2) return@LaunchedEffect
        delay(5_000)
        if (!dragged && !pressed) pager.animateScrollToPage((pager.currentPage + 1) % l.size)
    }
    if (land) {
        LandscapeHero(l, h, pager, heroA, heroS, glow, st) { scope.launch { playFirst(l[pager.currentPage]) } }
        return
    }
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(h)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { "${l[it].id}#$it" }) { i -> HeroPage(l[i], wide, heroA, heroS, st) }
            // kilasan cahaya merah tipis saat masuk
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = glow.value }
                    .background(Brush.radialGradient(listOf(Color(0xFFE0242B), Color.Transparent))),
            )
        }
        Box(Modifier.fillMaxWidth().reveal(st[3]), contentAlignment = Alignment.Center) {
            Row(
                Modifier.widthIn(max = if (wide) 400.dp else 560.dp).fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(14.dp)).background(Nn.Red)
                    .clickable { scope.launch { playFirst(l[pager.currentPage]) } }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text("  Tonton", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
        HeroDots(l.size, pager.currentPage, Modifier.fillMaxWidth().padding(top = 14.dp).reveal(st[4]), Arrangement.Center)
    }
}

/** Titik halaman banner: pill merah = aktif, titik abu-abu = lainnya. */
@Composable
private fun HeroDots(n: Int, cur: Int, modifier: Modifier, arrangement: Arrangement.Horizontal) {
    Row(modifier, horizontalArrangement = arrangement, verticalAlignment = Alignment.CenterVertically) {
        repeat(n) { i ->
            val on = i == cur
            val w by animateDpAsState(if (on) 22.dp else 6.dp, label = "dot")
            val c by animateColorAsState(if (on) Nn.Red else Color(0xFF5A6070), label = "dotc")
            Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(w).clip(CircleShape).background(c))
        }
    }
}

/** Ruang di bawah teks banner miring untuk tombol Tonton + titik halaman yang menetap (tidak ikut bergeser bersama halaman). */
private val LAND_ACTIONS = 92.dp

/**
 * Banner mode miring: sampul penuh setinggi [h], scrim kiri→kanan pekat di sisi teks dan scrim bawah ke warna latar. Teks tiap halaman
 * (badge, judul, info, sinopsis) rata kiri maksimal ±52% lebar; tombol Tonton kompak dan titik halaman menetap di bawahnya, rata kiri.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LandscapeHero(
    l: List<Anime>, h: androidx.compose.ui.unit.Dp, pager: androidx.compose.foundation.pager.PagerState,
    heroA: Reveal, heroS: Reveal, glow: Reveal, st: List<Reveal>, onPlay: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Box(Modifier.fillMaxWidth().height(h)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { "${l[it].id}#$it" }) { i -> HeroPage(l[i], wide = true, heroA, heroS, st, land = true) }
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = glow.value }
                    .background(Brush.radialGradient(listOf(Color(0xFFE0242B), Color.Transparent))),
            )
            Column(
                Modifier.align(Alignment.BottomStart).navigationBarsPadding().padding(start = 40.dp, bottom = 18.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(
                    Modifier.reveal(st[3]).clip(RoundedCornerShape(12.dp)).background(Nn.Red).clickable(onClick = onPlay)
                        .padding(horizontal = 28.dp, vertical = 11.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(16.dp))
                    Text("  Tonton", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
                }
                HeroDots(l.size, pager.currentPage, Modifier.reveal(st[4]).padding(start = 1.dp), Arrangement.Start)
            }
        }
        // hero sudah setinggi layar; rak pertama baru tampak setelah digulir
        Spacer(Modifier.height(20.dp))
    }
}

@Composable
private fun HeroPage(a: Anime, wide: Boolean, heroA: Reveal, heroS: Reveal, st: List<Reveal>, land: Boolean = false) {
    val open = LocalOpenAnime.current
    val scope = rememberCoroutineScope()
    // efek tekan singkat (90 ms) sebelum Detail dibuka; opening = penjaga anti-ketuk-ganda
    val press = remember { Animatable(0f) }
    var opening by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().clickable {
        if (opening) return@clickable
        opening = true
        scope.launch {
            press.animateTo(1f, tween(90))
            DramaTransition.markFromBanner()          // hanya banner yang memicu fade blur di Detail
            open(a, "dh-ban")
            delay(700); press.snapTo(0f); opening = false   // pulih kalau Hub tetap tampil / kembali dari Detail
        }
    }) {
        // sampul penuh; hanya lapisan gambar yang ikut fade-in + zoom-out saat masuk (dan meredup tipis saat ditekan)
        Box(Modifier.fillMaxSize().graphicsLayer {
            val p = press.value
            alpha = heroA.value * (1f - 0.15f * p); scaleX = heroS.value * (1f - 0.015f * p); scaleY = scaleX
        }) {
            if (land) LandHeroArt(a) else DramaFillCover(a, Modifier.fillMaxSize())
        }
        if (land) { LandscapeText(a, st); return@Box }
        // scrim atas (ikon Top Bar tetap terbaca) dan bawah (menyatu mulus ke warna latar halaman)
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(130.dp).background(Brush.verticalGradient(0f to Color(0xB3000000), 1f to Color.Transparent)))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xB30B1018), 0.9f to Nn.Bg, 1f to Nn.Bg)),
        )
        Column(
            Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 24.dp).padding(bottom = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                a.title, fontSize = if (wide) 32.sp else 28.sp, lineHeight = if (wide) 36.sp else 32.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
                textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.reveal(st[0]),
            )
            Row(Modifier.reveal(st[1]), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center) {
                val score = a.score?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f", it) }
                if (score != null) {
                    Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(15.dp))
                    Text(" $score", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("  ", fontSize = 13.5.sp)
                }
                Text(infoLine(a), fontSize = 13.5.sp, color = Color(0xE6FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val genres = a.genres.take(3).joinToString(", ")
            if (genres.isNotEmpty()) Text(genres, fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.reveal(st[2]))
        }
    }
}

/** Pusat pandang backdrop sedikit di atas tengah: wajah/kepala subjek tidak terpotong saat dipangkas ke rasio layar. */
private val BACKDROP_ALIGN = androidx.compose.ui.BiasAlignment(0f, -0.35f)

/**
 * Gambar hero mode miring. Ada [Anime.backdrop] (16:9, w1280): penuh layar, dipangkas dengan pusat agak ke atas, tanpa downsample.
 * Hanya poster (atau backdrop gagal dimuat): latar = poster yang sama dimuat sangat kecil lalu diperbesar (lembut seperti blur di semua
 * versi Android; Android 12+ ditambah blur sungguhan) dan diredupkan, lalu poster utuh tajam di sisi kanan — tidak melar atau terpotong.
 */
@Composable
private fun LandHeroArt(a: Anime) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    var bdFailed by remember(a.backdrop) { mutableStateOf(false) }
    if (a.backdrop.isNotBlank() && !com.ninonime.app.BuildConfig.DEMO_DATA && !bdFailed) {
        val req = remember(a.backdrop) {
            coil.request.ImageRequest.Builder(ctx).data(a.backdrop).size(coil.size.Size.ORIGINAL).crossfade(true).build()
        }
        coil.compose.AsyncImage(
            req, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            alignment = BACKDROP_ALIGN, filterQuality = androidx.compose.ui.graphics.FilterQuality.High, onError = { bdFailed = true },
        )
        return
    }
    val cover = uprightCover(a)
    if (cover.isBlank() || com.ninonime.app.BuildConfig.DEMO_DATA) { DramaFillCover(a, Modifier.fillMaxSize()); return }
    val poster = remember(cover) { heroPosterUrl(cover) }
    Box(Modifier.fillMaxSize()) {
        val soft = remember(cover) { coil.request.ImageRequest.Builder(ctx).data(cover).size(48, 72).build() }
        coil.compose.AsyncImage(
            soft, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.Low,
            onError = { com.ninonime.app.data.source.drama.DramaCovers.failed(cover) },
            modifier = Modifier.fillMaxSize().blur(28.dp),
        )
        Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .45f)))
        val sharp = remember(poster) { coil.request.ImageRequest.Builder(ctx).data(poster).size(780, 1170).crossfade(true).build() }
        coil.compose.AsyncImage(
            sharp, contentDescription = null, contentScale = ContentScale.Crop, filterQuality = androidx.compose.ui.graphics.FilterQuality.High,
            modifier = Modifier.align(Alignment.CenterEnd).statusBarsPadding().padding(end = 64.dp, top = 24.dp).fillMaxHeight(0.74f)
                .aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp)),
        )
    }
}

/** Poster untuk hero: versi besar dari CDN (tanpa parameter resize), TMDB dinaikkan ke w780 (cukup tajam, tidak seberat original). */
private fun heroPosterUrl(url: String): String =
    com.ninonime.app.data.source.hdCoverUrl(url).replace(Regex("""(image\.tmdb\.org/t/p/)w\d+/"""), "$1w780/")

/** Lapisan scrim + teks rata kiri banner mode miring (di dalam halaman pager, ikut bergeser bersama sampulnya). */
@Composable
private fun androidx.compose.foundation.layout.BoxScope.LandscapeText(a: Anime, st: List<Reveal>) {
    // scrim atas tipis untuk Top Bar, scrim kiri pekat (±85%) memudar ke kanan, dan scrim bawah menyatu ke latar halaman
    Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(110.dp).background(Brush.verticalGradient(0f to Color(0x99000000), 1f to Color.Transparent)))
    Box(
        Modifier.fillMaxSize().background(
            Brush.horizontalGradient(0f to Nn.Bg.copy(alpha = .85f), 0.35f to Nn.Bg.copy(alpha = .62f), 0.62f to Nn.Bg.copy(alpha = .18f), 0.8f to Color.Transparent),
        ),
    )
    Box(
        Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.35f)
            .background(Brush.verticalGradient(0f to Color.Transparent, 0.7f to Nn.Bg.copy(alpha = .75f), 1f to Nn.Bg)),
    )
    Column(
        Modifier.align(Alignment.BottomStart).fillMaxWidth(0.52f).widthIn(max = 620.dp).navigationBarsPadding()
            .padding(start = 40.dp, end = 12.dp, bottom = 18.dp + LAND_ACTIONS),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val movie = a.type.equals("Movie", true)
        Text(
            if (movie) "FILM" else "SERIES", fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, letterSpacing = 1.sp,
            modifier = Modifier.reveal(st[0]).clip(RoundedCornerShape(6.dp)).background(Nn.Red).padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Text(
            a.title, fontSize = 34.sp, lineHeight = 38.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
            maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.reveal(st[0]),
        )
        Row(Modifier.reveal(st[1]), verticalAlignment = Alignment.CenterVertically) {
            val score = a.score?.takeIf { it > 0 }?.let { String.format(java.util.Locale.US, "%.1f", it) }
            if (score != null) {
                Text("★", fontSize = 14.sp, color = Nn.Gold)
                Text(" $score  ", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
            }
            val genres = a.genres.take(2).joinToString(", ")
            Text(
                infoLine(a) + if (genres.isNotEmpty()) " • $genres" else "", fontSize = 13.5.sp, color = Color(0xE6FFFFFF),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
        val syn = a.synopsis.trim()
        if (syn.isNotEmpty()) Text(
            syn, fontSize = 13.sp, lineHeight = 18.sp, color = Color.White.copy(alpha = .82f),
            maxLines = 3, overflow = TextOverflow.Ellipsis, modifier = Modifier.reveal(st[2]),
        )
    }
}

/** "2026 • Series · 16 eps" atau "2024 • Film · 1 j 58 m". */
private fun infoLine(a: Anime): String {
    val movie = a.type.equals("Movie", true)
    val tail = if (movie) {
        val m = Regex("\\d+").find(a.duration)?.value?.toIntOrNull()
        "Film" + (m?.takeIf { it > 0 }?.let { " · ${if (it >= 60) "${it / 60} j " else ""}${it % 60} m" } ?: "")
    } else "Series" + (a.eps?.takeIf { it > 0 }?.let { " · $it eps" } ?: "")
    return listOfNotNull(a.year?.toString(), tail).joinToString(" • ")
}

/** Putar episode pertama (film: satu-satunya) langsung dari banner; daftar episode diambil sekali dari sumber. */
internal suspend fun playFirst(a: Anime, resume: Boolean = false) {
    AnimeCache.put(a)
    runCatching { SourceRegistry.episodes(a) }
        .onSuccess { eps ->
            // [resume]: sudah pernah ditonton → lanjut dari episode terakhir (sama dengan tombol di Info), bukan mulai lagi dari episode 1
            val last = if (resume) com.ninonime.app.data.WatchHistory.entries.firstOrNull { it.animeId == a.id }?.episode else null
            val first = eps.firstOrNull { it.n == last } ?: eps.minByOrNull { it.n }
            if (first == null) NnToast.show("Belum ada episode untuk judul ini.")
            else PlayerHost.open(a, first.n, eps.size, eps.associateBy { it.n })
        }
        .onFailure { NnToast.show(it.message ?: "Episode belum bisa dimuat.") }
}

/** Mulai animasi masuk elemen [a] begitu elemennya tampil (rak yang datang belakangan atau baru terlihat setelah digulir); sudah 1 → tidak ada animasi. */
@Composable
private fun RevealOnShow(a: Reveal, delayMs: Long, content: @Composable () -> Unit) {
    LaunchedEffect(a) { if (a.value < 1f) { delay(delayMs); a.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) } }
    content()
}

/**
 * Siapkan sampul yang langsung terlihat sebelum Hub dibuka: banner utama + beberapa poster rak pertama, paralel lewat Coil.
 * Menunggu paling lama 1 dtk; unduhan yang lebih lambat tetap jalan di belakang (tidak dibatalkan), Hub tidak tertahan.
 */
private suspend fun prefetchHubCovers(ctx: android.content.Context, hero: Anime?, posters: List<Anime>, heroPx: coil.size.Size, land: Boolean, posterW: Int) {
    if (com.ninonime.app.BuildConfig.DEMO_DATA) return
    val loader = coil.Coil.imageLoader(ctx)
    val ds = ArrayList<coil.request.Disposable>()
    fun req(url: String, size: coil.size.Size) = coil.request.ImageRequest.Builder(ctx).data(url).size(size).build()
    if (hero != null) {
        // sama dengan yang digambar TrendHero: miring + backdrop → backdrop ukuran asli; selain itu sampul sebesar banner
        if (land && hero.backdrop.isNotBlank()) ds += loader.enqueue(req(hero.backdrop, coil.size.Size.ORIGINAL))
        else if (hero.cover.isNotBlank()) ds += loader.enqueue(req(hero.cover, heroPx))
    }
    posters.filter { it.cover.isNotBlank() }.forEach { ds += loader.enqueue(req(it.cover, coil.size.Size(posterW, posterW * 285 / 200))) }
    withTimeoutOrNull(1_000) { ds.forEach { runCatching { it.job.await() } } }
}

/** Layar muat sebelum Hub dibuka: banner & rak berkilau halus (shimmer) dengan lingkaran aksen merah NinoNime berdenyut di tengah banner. */
@Composable
private fun HubLoading(bannerH: Dp) {
    val inf = rememberInfiniteTransition(label = "dhLoad")
    val t by inf.animateFloat(0f, 1f, infiniteRepeatable(tween(1400, easing = LinearEasing)), label = "dhShimmer")
    val pulse by inf.animateFloat(0.55f, 1f, infiniteRepeatable(tween(900, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "dhPulse")
    fun shimmer(): Brush {
        val x = -500f + t * 2200f
        return Brush.linearGradient(listOf(Nn.S1, Nn.S2, Nn.S1), start = Offset(x, 0f), end = Offset(x + 500f, 220f))
    }
    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        Box(Modifier.fillMaxWidth().height(bannerH).background(shimmer()), contentAlignment = Alignment.Center) {
            Box(
                Modifier.size(96.dp).graphicsLayer { alpha = pulse * 0.55f; scaleX = 0.8f + pulse * 0.35f; scaleY = 0.8f + pulse * 0.35f }
                    .background(Brush.radialGradient(listOf(Nn.Red.copy(alpha = 0.55f), Color.Transparent)), CircleShape),
            )
            CircularProgressIndicator(color = Nn.Red, strokeWidth = 2.5.dp, modifier = Modifier.size(34.dp).graphicsLayer { alpha = 0.6f + pulse * 0.4f })
        }
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(Modifier.width(150.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(shimmer()))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                repeat(3) { Box(Modifier.width(112.dp).height(160.dp).clip(RoundedCornerShape(12.dp)).background(shimmer())) }
            }
        }
    }
}

@Composable
private fun HubSkeleton() {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(150.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(Nn.S1))
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { Box(Modifier.width(112.dp).height(158.dp).clip(RoundedCornerShape(12.dp)).background(Nn.S1)) }
        }
    }
}
