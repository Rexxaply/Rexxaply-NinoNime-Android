package com.ninonime.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenCategory
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Isi rak Hub Drama yang sudah dimuat, disimpan selama sesi (hemat data: satu permintaan per rak sampai ditarik untuk segarkan).
 * null = belum dimuat; daftar kosong = gagal atau memang kosong (rak disembunyikan).
 */
private object DramaHubStore {
    val shelves = mutableStateMapOf<DramaShelf, List<Anime>>()
}

/**
 * Hub Drama (ala beranda mini streaming): banner "Lagi Trend Sekarang" yang bergeser sendiri tiap 5 detik, lalu rak horizontal
 * Top Drama Jepang/Korea, Box Movies, Series Terbaru, Film Terbaru. Setiap rak punya "Lihat semua" → grid kategori yang sama dengan Anime
 * (kind `drama-<key>`, lihat [DramaShelf]). Dibuka dari "Lihat semua" rak Drama di Beranda (kind "drama") lewat [CategoryScreen].
 * Rak yang gagal atau kosong disembunyikan, bukan galat satu halaman.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DramaHubScreen(onBack: () -> Unit) {
    val scope = rememberCoroutineScope()
    var refreshing by remember { mutableStateOf(false) }

    suspend fun load(force: Boolean) = coroutineScope {
        DramaShelf.values().filter { force || DramaHubStore.shelves[it] == null }.map { s ->
            async { DramaHubStore.shelves[s] = runCatching { SourceRegistry.dramaShelf(s).items }.getOrDefault(emptyList()) }
        }.awaitAll()
    }
    LaunchedEffect(Unit) { load(force = false) }

    val shelves = DramaHubStore.shelves
    val allEmpty = DramaShelf.values().all { shelves[it]?.isEmpty() == true }

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        PullToRefreshBox(
            isRefreshing = refreshing,
            onRefresh = { scope.launch { refreshing = true; load(force = true); refreshing = false } },
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 120.dp)) {
                item(key = "head") { HubHeader(onBack) }
                if (allEmpty) item(key = "empty") {
                    Text(
                        "Belum ada drama yang bisa ditampilkan. Tarik ke bawah untuk coba lagi.", fontSize = 13.sp, color = Nn.Mu,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 30.dp),
                    )
                }
                val trend = shelves[DramaShelf.TRENDING]
                when {
                    trend == null -> item(key = "ban_sk") { HubSkeleton(banner = true) }
                    trend.isNotEmpty() -> item(key = "ban") {
                        Column {
                            ShelfHead(DramaShelf.TRENDING)
                            TrendBanner(trend.take(DramaShelf.BANNER))
                        }
                    }
                }
                DramaShelf.values().filter { it != DramaShelf.TRENDING }.forEach { s ->
                    val l = shelves[s]
                    when {
                        l == null -> item(key = "sk_${s.key}") { HubSkeleton(banner = false) }
                        l.isNotEmpty() -> item(key = "sh_${s.key}") { HubShelf(s, l) }
                    }
                }
            }
        }
    }
}

@Composable
private fun HubHeader(onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().padding(start = 12.dp, end = 20.dp, top = 6.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.size(44.dp).clip(CircleShape).background(Nn.S1).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("back", 2.4f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        }
        Column {
            Text("Drama & Film", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx)
            Text("Seri dan film non-anime", fontSize = 12.sp, color = Nn.Mu)
        }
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
private fun HubShelf(s: DramaShelf, l: List<Anime>) {
    Column {
        ShelfHead(s)
        LazyRow(contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            // from unik per rak: judul yang sama di dua rak tidak berebut kunci sampul bersama
            items(l.take(12), key = { it.id }) { a ->
                GridItem(a, null, Modifier.width(112.dp), from = "dh-${s.key}", label = if (a.type.equals("Movie", true)) "Film" else null)
            }
        }
    }
}

/**
 * Banner Trending: geser sendiri tiap 5 detik, berhenti selama disentuh/digeser, hitungan mulai ulang setelah dilepas.
 * Indikator titik di bawah; ketuk banner = Info, tombol Putar = langsung ke pemutar (episode pertama).
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TrendBanner(l: List<Anime>) {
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
    Column {
        HorizontalPager(pager, contentPadding = PaddingValues(horizontal = 20.dp), pageSpacing = 12.dp, key = { l[it].id }) { i ->
            BannerCard(l[i], i + 1)
        }
        Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.Center) {
            repeat(l.size) { i ->
                val on = i == pager.currentPage
                val w by animateDpAsState(if (on) 18.dp else 6.dp, label = "dot")
                val c by animateColorAsState(if (on) Nn.Red else Nn.Line, label = "dotc")
                Box(Modifier.padding(horizontal = 3.dp).height(6.dp).width(w).clip(CircleShape).background(c))
            }
        }
    }
}

@Composable
private fun BannerCard(a: Anime, rank: Int) {
    val open = LocalOpenAnime.current
    val scope = rememberCoroutineScope()
    val shape = RoundedCornerShape(18.dp)
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(shape).background(Nn.S2).border(1.dp, Nn.Line, shape).clickable { open(a, "dh-ban") }) {
        CoverImage(a.cover, a.title, Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(0f to Color.Transparent, 0.45f to Color(0x33000000), 1f to Color(0xE6000000))))
        Text(
            "#$rank Trending", fontSize = 11.sp, fontWeight = FontWeight.ExtraBold, color = Color.White,
            modifier = Modifier.align(Alignment.TopStart).padding(10.dp).clip(RoundedCornerShape(8.dp)).background(Nn.Red).padding(horizontal = 8.dp, vertical = 3.dp),
        )
        Column(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(a.title, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val meta = listOfNotNull(if (a.type.equals("Movie", true)) "Film" else "Series", a.year?.toString(), a.genres.take(2).joinToString(", ").ifEmpty { null })
            Text(meta.joinToString(" · "), fontSize = 12.sp, color = Color(0xD9FFFFFF), maxLines = 1, overflow = TextOverflow.Ellipsis)
            Spacer(Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    Modifier.clip(CircleShape).background(Nn.Red).clickable { scope.launch { playFirst(a) } }.padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(14.dp))
                    Text("Putar", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White)
                }
                Text(
                    "Info", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Color.White,
                    modifier = Modifier.clip(CircleShape).background(Color(0x40FFFFFF)).clickable { open(a, "dh-ban") }.padding(horizontal = 16.dp, vertical = 8.dp),
                )
            }
        }
    }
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
private fun HubSkeleton(banner: Boolean) {
    Column(Modifier.padding(horizontal = 20.dp).padding(top = 22.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Box(Modifier.width(150.dp).height(18.dp).clip(RoundedCornerShape(6.dp)).background(Nn.S1))
        if (banner) Box(Modifier.fillMaxWidth().aspectRatio(16f / 10f).clip(RoundedCornerShape(18.dp)).background(Nn.S1))
        else Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            repeat(3) { Box(Modifier.width(112.dp).aspectRatio(2f / 2.85f).clip(RoundedCornerShape(12.dp)).background(Nn.S1)) }
        }
    }
}
