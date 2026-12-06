package com.ninonime.app.ui.screens

import androidx.compose.animation.animateColorAsState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaGenre
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenCategory
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.DarkSystemBars
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnDark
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
        val jobs = DramaShelf.values().filter { force || DramaHubStore.shelves[it] == null }.map { s ->
            async { DramaHubStore.shelves[s] = runCatching { SourceRegistry.dramaShelf(s).items }.getOrDefault(emptyList()) }
        } + (if (force || DramaHubStore.genres == null) listOf(async { DramaHubStore.genres = runCatching { SourceRegistry.dramaGenres() }.getOrDefault(emptyList()) }) else emptyList())
        jobs.awaitAll()
    }
    LaunchedEffect(Unit) { load(force = false) }

    // ---- animasi masuk sinematik: sekali per masuk Hub (tidak berulang saat kembali dari Detail)
    val played = rememberSaveable { mutableStateOf(false) }
    val fresh = remember { !played.value }
    val heroA = remember { Animatable(if (fresh) 0f else 1f) }
    val heroS = remember { Animatable(if (fresh) 1.08f else 1f) }
    val glow = remember { Animatable(0f) }
    // 0 judul · 1 info · 2 genre · 3 tombol Tonton · 4 titik halaman · 5..9 rak · 10 Genre Pilihan
    val st = remember { List(11) { Animatable(if (fresh) 0f else 1f) } }
    LaunchedEffect(Unit) {
        if (!fresh) return@LaunchedEffect
        played.value = true
        launch { heroA.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch { heroS.animateTo(1f, tween(450, easing = FastOutSlowInEasing)) }
        launch { glow.snapTo(0.22f); glow.animateTo(0f, tween(300)) }
        delay(150)
        st.forEachIndexed { i, a -> launch { delay(70L * i); a.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) } }
    }

    val cfg = LocalConfiguration.current
    val wide = cfg.screenWidthDp >= 600
    val bannerH = (if (wide) (cfg.screenHeightDp * 0.60f).coerceAtMost(620f) else (cfg.screenHeightDp * 0.68f).coerceIn(480f, 540f)).dp
    val list = rememberLazyListState()
    val density = androidx.compose.ui.platform.LocalDensity.current
    val scrolled by remember { derivedStateOf { list.firstVisibleItemIndex > 0 || list.firstVisibleItemScrollOffset > with(density) { (bannerH * 0.4f).toPx() } } }

    val shelves = DramaHubStore.shelves
    val allEmpty = DramaShelf.values().all { shelves[it]?.isEmpty() == true }

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; load(force = true); refreshing = false } },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), state = list, contentPadding = PaddingValues(bottom = 120.dp)) {
                if (allEmpty) item(key = "empty") {
                    Text(
                        "Belum ada drama yang bisa ditampilkan. Tarik ke bawah untuk coba lagi.", fontSize = 13.sp, color = Nn.Mu,
                        modifier = Modifier.statusBarsPadding().padding(start = 20.dp, end = 20.dp, top = 80.dp, bottom = 30.dp),
                    )
                }
                val trend = shelves[DramaShelf.TRENDING]
                when {
                    trend == null -> item(key = "ban_sk") { Box(Modifier.fillMaxWidth().height(bannerH).background(Nn.S1)) }
                    trend.isNotEmpty() -> item(key = "ban") { TrendHero(trend.take(DramaShelf.BANNER), bannerH, wide, heroA, heroS, glow, st) }
                }
                DramaShelf.values().filter { it != DramaShelf.TRENDING }.forEachIndexed { idx, s ->
                    val l = shelves[s]
                    when {
                        l == null -> item(key = "sk_${s.key}") { HubSkeleton() }
                        l.isNotEmpty() -> item(key = "sh_${s.key}") { HubShelf(s, l, Modifier.reveal(st[5 + idx])) }
                    }
                }
                val genres = DramaHubStore.genres
                if (!genres.isNullOrEmpty()) item(key = "genres") { HubGenres(genres, Modifier.reveal(st[10])) { openCat(DramaShelf.GENRE, 0, it.name) } }
            }
        }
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
    // di atas poster: putih; setelah digulir (bar solid ikut tema): warna teks tema
    val fg by animateColorAsState(if (scrolled) Nn.Tx else Color.White, tween(220), label = "dhFg")
    val btnBg by animateColorAsState(if (scrolled) Nn.S2 else Color(0x59000000), tween(220), label = "dhBtn")
    DarkSystemBars(!scrolled)
    Box(Modifier.fillMaxWidth().background(bg)) {
        Row(
            Modifier.fillMaxWidth().statusBarsPadding().height(56.dp).padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            BarBtn("back", "Kembali", fg, btnBg, onBack)
            Text("Drama & Film", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = fg, maxLines = 1, modifier = Modifier.weight(1f))
            BarBtn("search", "Cari drama", fg, btnBg, onSearch)
        }
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(1.dp).background(line))
    }
}

@Composable
private fun BarBtn(icon: String, desc: String, fg: Color, bg: Color, onClick: () -> Unit) {
    Box(Modifier.size(42.dp).clip(CircleShape).background(bg).clickable(onClick = onClick), contentAlignment = Alignment.Center) {
        Icon(NnIcons.get(icon, 2.3f), desc, tint = fg, modifier = Modifier.size(20.dp))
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
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // from unik per rak: judul yang sama di dua rak tidak berebut kunci sampul bersama
            items(l.take(12), key = { it.id }) { a ->
                GridItem(a, null, Modifier.width(112.dp), from = "dh-${s.key}", label = if (a.type.equals("Movie", true)) "Film" else null)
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
private fun TrendHero(l: List<Anime>, h: androidx.compose.ui.unit.Dp, wide: Boolean, heroA: Reveal, heroS: Reveal, glow: Reveal, st: List<Reveal>) {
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
    // pulau gelap: banner, Tonton, dan titik selalu memakai palet gelap (teks putih di atas poster tetap terbaca di Mode Terang),
    // lalu strip pendek menyambung ke latar halaman
    Column(Modifier.fillMaxWidth().background(NnDark.Bg)) {
        Box(Modifier.fillMaxWidth().height(h)) {
            HorizontalPager(pager, Modifier.fillMaxSize(), key = { l[it].id }) { i -> HeroPage(l[i], wide, heroA, heroS, st) }
            // kilasan cahaya merah tipis saat masuk
            Box(
                Modifier.fillMaxSize().graphicsLayer { alpha = glow.value }
                    .background(Brush.radialGradient(listOf(Color(0xFFE0242B), Color.Transparent))),
            )
        }
        Box(Modifier.fillMaxWidth().reveal(st[3]), contentAlignment = Alignment.Center) {
            Row(
                Modifier.widthIn(max = 560.dp).fillMaxWidth().padding(horizontal = 20.dp).clip(RoundedCornerShape(14.dp)).background(NnDark.Red)
                    .clickable { scope.launch { playFirst(l[pager.currentPage]) } }.padding(vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.Center,
            ) {
                Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(18.dp))
                Text("  Tonton", fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 14.dp).reveal(st[4]), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
            repeat(l.size) { i ->
                val on = i == pager.currentPage
                val w by animateDpAsState(if (on) 22.dp else 6.dp, label = "dot")
                val c by animateColorAsState(if (on) NnDark.Red else Color(0xFF5A6070), label = "dotc")
                Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(w).clip(CircleShape).background(c))
            }
        }
        Box(Modifier.fillMaxWidth().height(28.dp).background(Brush.verticalGradient(listOf(NnDark.Bg, Nn.Bg))))
    }
}

@Composable
private fun HeroPage(a: Anime, wide: Boolean, heroA: Reveal, heroS: Reveal, st: List<Reveal>) {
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
            CoverImage(a.cover, a.title, Modifier.fillMaxSize())
        }
        // scrim atas (ikon Top Bar tetap terbaca) dan bawah (menyatu mulus ke warna latar halaman)
        Box(Modifier.align(Alignment.TopCenter).fillMaxWidth().height(130.dp).background(Brush.verticalGradient(0f to Color(0xB3000000), 1f to Color.Transparent)))
        Box(
            Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xB30B1018), 0.9f to NnDark.Bg, 1f to NnDark.Bg)),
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
                    Icon(NnIcons.get("star", 2f), null, tint = NnDark.Gold, modifier = Modifier.size(15.dp))
                    Text(" $score", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White)
                    Text("  ", fontSize = 13.5.sp)
                }
                Text(infoLine(a), fontSize = 13.5.sp, color = Color(0xE6FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            val genres = a.genres.take(3).joinToString(", ")
            if (genres.isNotEmpty()) Text(genres, fontSize = 12.5.sp, color = NnDark.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.reveal(st[2]))
        }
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
private suspend fun playFirst(a: Anime) {
    AnimeCache.put(a)
    runCatching { SourceRegistry.episodes(a) }
        .onSuccess { eps ->
            val first = eps.minByOrNull { it.n }
            if (first == null) NnToast.show("Belum ada episode untuk judul ini.")
            else PlayerHost.open(a, first.n, eps.size, eps.associateBy { it.n })
        }
        .onFailure { NnToast.show(it.message ?: "Episode belum bisa dimuat.") }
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
