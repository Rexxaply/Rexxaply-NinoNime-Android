package com.ninonime.app.ui.common

import androidx.compose.animation.core.AnimationVector1D
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Satu halaman banner Beranda. [art] menggambar sampul (NinoNime & Ninokuu memuat gambar dengan cara berbeda) dan memanggil fungsi yang
 * diterimanya begitu gambarnya siap; [cover] = alamat gambarnya.
 */
class BannerItem(
    val key: String,
    val cover: String,
    val title: String,
    val info: String,
    val art: @Composable (Modifier, () -> Unit) -> Unit,
    val onOpen: () -> Unit,
    val onAction: () -> Unit,
    /** Keterangan pendek di banner lebar (tablet), mis. "Sedang tayang". */
    val chips: List<String> = emptyList(),
    /** Tampilkan tombol Detail di banner lebar. */
    val detail: Boolean = false,
)

const val BANNER_COUNT = 5
private const val BANNER_MS = 5_000
/** Perpindahan otomatis: pelan di awal dan akhir. */
private val GLIDE = tween<Float>(1_000, easing = CubicBezierEasing(.6f, 0f, .2f, 1f))
/** Setelah jari dilepas: mendarat halus tanpa memantul. */
private val SETTLE = spring<Float>(dampingRatio = 1f, stiffness = 260f)

/** Halaman dibuat berulang supaya banner berputar terus ke kanan, tidak mundur dari yang terakhir ke yang pertama. */
@Composable
private fun loopPager(n: Int, loop: Boolean): PagerState = rememberPagerState(initialPage = if (loop) n * 1_000 else 0) { if (loop) n * 2_000 else n }

/** Jarak halaman [p] ke posisi geser saat ini: 0 = aktif, 1 = berikutnya, -1 = baru lewat. Hanya dibaca saat menggambar. */
private fun PagerState.far(p: Int): Float = p - currentPage - currentPageOffsetFraction

/** Halaman yang sedang aktif dan kedua tetangganya. */
private fun PagerState.near(): IntRange = (currentPage - 1).coerceAtLeast(0)..(currentPage + 1).coerceAtMost(pageCount - 1)

/** Mulai lebar ini (tablet, atau HP miring) banner memakai susunan etalase [WideBanner]. */
internal val WIDE = 600.dp
/** Sampul yang belum giliran tampil lebih kecil. */
private const val SIDE = .82f

@Composable
fun homeBannerHeight(): Dp {
    val c = LocalConfiguration.current
    val h = c.screenHeightDp
    return when {
        c.screenWidthDp > h && h < 480 -> (h * 0.88f).coerceAtLeast(300f)      // HP miring
        // tablet: bagian berikutnya ikut terlihat di bawah banner
        c.screenWidthDp > h -> (h * 0.74f).coerceIn(400f, 640f)
        c.screenWidthDp >= 600 -> (h * 0.46f).coerceIn(440f, 620f)
        else -> (h * 0.62f).coerceIn(420f, 520f)
    }.dp
}

/** Penghitung geser otomatis: [of] = seberapa penuh pil titik halaman ke-i (0..1). */
private class BannerClock(val fill: Animatable<Float, AnimationVector1D>) {
    var page by mutableIntStateOf(0)      // halaman yang pilnya sedang terisi; halaman yang baru masuk mulai kosong
    fun of(i: Int) = if (i == page) fill.value else 0f
}

/** Menggeser [pager] tiap 5 detik. Jumlah halaman lebih banyak dari [n] = berputar terus ke kanan. */
@Composable
private fun bannerClock(pager: PagerState, n: Int): BannerClock {
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    val clock = remember { BannerClock(Animatable(0f)) }
    LaunchedEffect(n, dragged) {
        clock.fill.snapTo(0f)
        if (dragged || n < 2) return@LaunchedEffect
        while (true) {
            // diam selagi pemutar menutupi Beranda (hemat baterai & decoder)
            snapshotFlow { PlayerHost.mode != PlayerHost.Mode.FULL && !pager.isScrollInProgress }.first { it }
            clock.fill.snapTo(0f); clock.page = pager.currentPage % n
            // jeda dihitung delay, bukan lama animasi: bila animasi dimatikan di pengaturan HP, banner tidak bergeser tanpa henti
            val run = launch { clock.fill.animateTo(1f, tween(BANNER_MS, easing = LinearEasing)) }
            delay(BANNER_MS.toLong())
            run.cancel()
            if (PlayerHost.mode != PlayerHost.Mode.FULL) pager.animateScrollToPage((pager.currentPage + 1) % pager.pageCount, animationSpec = GLIDE)
        }
    }
    return clock
}

/**
 * Banner rekomendasi selebar layar, bergeser sendiri tiap 5 detik. [top] = logo & tombol yang menempel di atasnya.
 * Bergaya parallax: gambar, sampul, dan tulisan bergerak dengan kecepatan berbeda, mengikuti jari maupun gulir halaman.
 */
@Composable
fun HomeBanner(items: List<BannerItem>, action: String, modifier: Modifier = Modifier, top: @Composable () -> Unit) {
    var gone by remember { mutableFloatStateOf(0f) }      // px banner yang sudah tergulir ke atas layar
    val entry = remember { BannerEntry.of(action) }
    val covers = remember { BannerCovers() }
    LaunchedEffect(entry) { entry.play() }
    // lebar yang benar-benar tersedia: di tablet Beranda menyempit saat panel Info terbuka
    BoxWithConstraints(modifier.fillMaxWidth().height(homeBannerHeight()).onGloballyPositioned { gone = (-it.positionInRoot().y).coerceAtLeast(0f) }.background(Nn.Bg).clipToBounds()) {
        if (maxWidth >= WIDE) WideBanner(items, action, entry, covers, maxWidth, maxHeight) { gone } else TallBanner(items, action, entry, covers) { gone }
        Box(Modifier.matchParentSize().entryShine(entry))
        Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 20.dp)) { top() }
    }
}

/**
 * Tepi kiri gambar yang sedang masuk melebur ke gambar sebelumnya, jadi tidak ada garis tegas di antara keduanya. Gambar yang keluar
 * (di bawahnya) sengaja tidak dipotong supaya mengisi bagian yang masih tembus.
 */
private fun Modifier.meltIn(far: () -> Float): Modifier = graphicsLayer {
    val d = far()
    clip = d > .001f
    compositingStrategy = if (d > .001f && d < 1f) CompositingStrategy.Offscreen else CompositingStrategy.Auto
}.drawWithContent {
    drawContent()
    val d = far()
    // leburannya menyempit menjelang mendarat, jadi hilang tanpa terasa
    if (d > .001f && d < 1f) drawRect(Brush.horizontalGradient(0f to Color.Transparent, minOf((1f - d) * .48f, d * 1.6f).coerceAtLeast(.001f) to Color.Black), blendMode = BlendMode.DstIn)
}

/** HP tegak: satu sampul memenuhi banner. Sampul bergeser setengah kecepatan, tulisannya lebih cepat. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.TallBanner(items: List<BannerItem>, action: String, entry: BannerEntry, covers: BannerCovers, gone: () -> Float) {
    val n = items.size
    if (n == 0) return
    val pager = loopPager(n, n > 1)
    val clock = bannerClock(pager, n)
    HorizontalPager(pager, Modifier.fillMaxSize(), beyondViewportPageCount = 1, flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = SETTLE), key = { "${items.getOrNull(it % n)?.key}#$it" }) { p ->
        val item = items[p % n]
        Box(Modifier.fillMaxSize().clickable(onClick = item.onOpen)) {
            Box(Modifier.fillMaxSize().meltIn { pager.far(p) }) {
                BannerArt(item, covers, Modifier.fillMaxSize().graphicsLayer {
                    val d = pager.far(p).coerceIn(-1f, 1f)
                    val s = entry.at()
                    // saat muncul gambarnya diperbesar dulu, jadi geserannya tidak pernah menampakkan tepi kosong
                    translationX = -d * size.width * .5f + entry.side() * size.width * .09f
                    translationY = gone() * .4f
                    val k = (1f + .08f * abs(d)) * (1.2f - .2f * s); scaleX = k; scaleY = k
                    alpha = (s * 1.5f).coerceAtMost(1f)
                })
            }
            // menggelapkan bilah status, logo, dan baris salam supaya terbaca di sampul terang
            Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.verticalGradient(0f to Color(0xB3000000), 0.6f to Color(0x8C000000), 1f to Color.Transparent)))
            Box(
                Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                    .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xB30B1018), 0.9f to Nn.Bg, 1f to Nn.Bg)),
            )
            Column(
                Modifier.align(Alignment.BottomCenter).widthIn(max = 560.dp).fillMaxWidth().graphicsLayer {
                    val d = pager.far(p)
                    translationX = d * size.width * .3f
                    alpha = (1f - abs(d) * 1.8f).coerceIn(0f, 1f)
                }.padding(horizontal = 24.dp).padding(bottom = 34.dp),
                horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    item.title, Modifier.rise(entry, 1), color = Color.White, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold,
                    textAlign = TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                )
                if (item.info.isNotEmpty()) Text(item.info, Modifier.rise(entry, 2), color = Color(0xE6FFFFFF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Box(Modifier.rise(entry, 3)) { PlayPill(action, 11.dp, item.onAction) }
            }
        }
    }
    if (n > 1) BannerDots(n, pager, clock::of, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp).rise(entry, 4))
}

/**
 * Layar lebar: judul besar di kiri, sampul berjajar di kanan. Sampul yang aktif besar dan utuh, giliran berikutnya mengecil & redup,
 * dan yang sudah lewat memudar ke kiri. Mengetuk sampul berikutnya memajukannya.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BoxScope.WideBanner(items: List<BannerItem>, action: String, entry: BannerEntry, covers: BannerCovers, w: Dp, h: Dp, gone: () -> Float) {
    val n = items.size
    if (n == 0) return
    val pager = loopPager(n, n > 3)      // kurang dari itu sampul yang sama akan terlihat dua kali
    val clock = bannerClock(pager, n)
    val scope = rememberCoroutineScope()

    val low = h < 400.dp
    val textW = if (w >= 1_000.dp) w * .39f else w * .46f
    val bottom = if (low) 18.dp else 34.dp
    val room = h - bottom - WindowInsets.statusBars.asPaddingValues().calculateTopPadding() - if (low) 62.dp else 70.dp
    val artH = minOf(room, w * .57f).coerceAtLeast(120.dp)
    val artW = artH / 1.5f
    val y = h - bottom - artH

    // latar: sampul berikutnya menyusup di atas yang lama seiring geseran, sambil bergerak jauh lebih lambat dari sampulnya
    for (p in pager.near()) key(p) {
        BannerArt(
            items[p % n], covers, Modifier.matchParentSize().graphicsLayer {
                val d = pager.far(p)
                alpha = (if (d <= -1f) 0f else (1f - d).coerceIn(0f, 1f)) * entry.at()
                scaleX = 1.3f; scaleY = 1.3f
                translationX = d * size.width * .12f
                translationY = gone() * .45f
            }.blur(34.dp), ring = false,
        )
    }
    Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0xF20B1018), .45f to Color(0xB80B1018), 1f to Color(0x8C0B1018))))
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.55f).background(Brush.verticalGradient(0f to Color.Transparent, .92f to Nn.Bg, 1f to Nn.Bg)))

    val shape = RoundedCornerShape(18.dp)
    HorizontalPager(
        pager, Modifier.matchParentSize().graphicsLayer { translationY = gone() * .1f },
        contentPadding = PaddingValues(start = textW, end = (w - textW - artW).coerceAtLeast(0.dp), top = y, bottom = bottom),
        pageSize = PageSize.Fixed(artW), pageSpacing = 18.dp, beyondViewportPageCount = 2,
        flingBehavior = PagerDefaults.flingBehavior(pager, snapAnimationSpec = SETTLE), key = { "${items.getOrNull(it % n)?.key}#$it" },
    ) { p ->
        val item = items[p % n]
        Box(
            Modifier.fillMaxSize().graphicsLayer {
                val d = pager.far(p)
                val k = 1f - (1f - SIDE) * abs(d).coerceAtMost(1f)
                scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, .5f)
                val i = 1 + d.toInt().coerceIn(0, 3); val s = entry.at(i)      // saat muncul, sampulnya datang satu per satu
                translationX = (if (d > 1f) -(d - 1f) * (1f - SIDE) * size.width else 0f) +      // jarak antar sampul kecil tetap rapat
                    (1f - s) * 90.dp.toPx() + entry.side(i) * 60.dp.toPx()
                translationY = (1f - s) * 26.dp.toPx()
                alpha = (if (d < 0f) (1f + d * 1.7f).coerceIn(0f, 1f) else 1f) * s
            }.clip(shape).border(1.dp, Color(0x2EFFFFFF), shape)
                .drawWithContent { drawContent(); drawRect(Nn.Bg.copy(alpha = .4f * pager.far(p).coerceIn(0f, 1f))) }
                .clickable(enabled = p >= pager.currentPage) { if (p == pager.currentPage) item.onOpen() else scope.launch { pager.animateScrollToPage(p, animationSpec = GLIDE) } },
        ) {
            // gambar bergeser di dalam bingkainya; saat aktif tampil utuh
            BannerArt(item, covers, Modifier.fillMaxSize().graphicsLayer {
                val d = pager.far(p).coerceIn(-1f, 1f)
                val k = 1f + .2f * abs(d); scaleX = k; scaleY = k
                translationX = -d * size.width * .1f
            })
        }
    }

    val titleSize = when { low -> 24.sp; w >= 1_000.dp -> 42.sp; w >= 760.dp -> 32.sp; else -> 26.sp }
    val roomy = textW >= 340.dp
    Box(Modifier.padding(start = 20.dp, top = y).width(textW - 56.dp).height(artH).graphicsLayer { translationY = gone() * .2f }) {
        for (p in pager.near()) key(p) {
            val item = items[p % n]
            val on = p == pager.currentPage      // tulisan yang sedang memudar tidak menerima ketukan
            Column(
                Modifier.align(Alignment.CenterStart).fillMaxWidth().padding(bottom = if (low) 10.dp else 20.dp).graphicsLayer {
                    val d = pager.far(p)
                    translationX = d * 120.dp.toPx()
                    alpha = (1f - abs(d) * 2.2f).coerceIn(0f, 1f)
                },
                verticalArrangement = Arrangement.spacedBy(if (low) 7.dp else 13.dp),
            ) {
                Text(item.title, Modifier.rise(entry, 1), color = Color.White, fontSize = titleSize, lineHeight = titleSize * 1.14f, fontWeight = FontWeight.ExtraBold, maxLines = if (low) 2 else 3, overflow = TextOverflow.Ellipsis)
                if (item.info.isNotEmpty()) Text(item.info, Modifier.rise(entry, 2), color = Color(0xE6FFFFFF), fontSize = if (low) 13.sp else 15.sp, maxLines = if (low) 1 else 2, overflow = TextOverflow.Ellipsis)
                if (!low && item.chips.isNotEmpty()) Row(Modifier.rise(entry, 3), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    item.chips.take(if (roomy) 3 else 1).forEach {
                        Text(it, color = Nn.Soft, fontSize = 12.5.sp, maxLines = 1, modifier = Modifier.clip(CircleShape).background(Color(0x1AFFFFFF)).padding(horizontal = 12.dp, vertical = 6.dp))
                    }
                }
                Row(Modifier.rise(entry, 4).padding(top = if (low) 0.dp else 4.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    PlayPill(action, if (low) 9.dp else 14.dp, item.onAction, on)
                    if (item.detail && roomy) Text(
                        "Detail", color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold,
                        modifier = Modifier.clip(RoundedCornerShape(12.dp)).background(Color(0x14FFFFFF)).border(1.dp, Color(0x40FFFFFF), RoundedCornerShape(12.dp))
                            .clickable(enabled = on, onClick = item.onOpen).padding(horizontal = 26.dp, vertical = if (low) 9.dp else 14.dp),
                    )
                }
            }
        }
        if (n > 1) BannerDots(n, pager, clock::of, Modifier.align(Alignment.BottomStart).rise(entry, 5))
    }
}

@Composable
private fun PlayPill(text: String, pad: Dp, onClick: () -> Unit, enabled: Boolean = true) = Row(
    Modifier.clip(RoundedCornerShape(12.dp)).background(Nn.Red).clickable(enabled = enabled, onClick = onClick).padding(horizontal = 30.dp, vertical = pad),
    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    val icon = com.ninonime.app.ui.komik.KomikIcons.action(text)
    Icon(com.ninonime.app.ui.komik.KomikIcons.get(icon, 2.2f), null, tint = Color.White, modifier = Modifier.size(if (icon == com.ninonime.app.ui.komik.KomikIcons.READ) 18.dp else 15.dp))
    Text(text, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
}

/**
 * Titik halaman: pil memanjang & berpindah mengikuti geseran jari, lalu terisi merah sampai banner berikutnya.
 * Posisi & [fill] hanya dibaca saat menggambar, jadi animasinya tidak menyusun ulang tampilan.
 */
@Composable
private fun BannerDots(n: Int, pager: PagerState, fill: (Int) -> Float, modifier: Modifier) =
    Canvas(modifier.size(width = (n * 6 + 16 + (n - 1) * 6).dp, height = 6.dp)) {
        val d = size.height
        val r = CornerRadius(d / 2)
        val pos = pager.currentPage + pager.currentPageOffsetFraction
        var x = 0f
        repeat(n) { i ->
            // berputar terus: dari titik terakhir langsung ke titik pertama
            val gap = if (pager.pageCount > n) abs(pos.mod(n.toFloat()) - i).let { minOf(it, n - it) } else abs(pos - i)
            val on = (1f - gap).coerceIn(0f, 1f)      // 1 = halaman aktif, 0 = bukan
            val w = d + 16.dp.toPx() * on
            drawRoundRect(lerp(Color(0x66FFFFFF), Nn.Red.copy(alpha = .4f), on), Offset(x, 0f), Size(w, d), r)
            if (on > 0f) drawRoundRect(Nn.Red.copy(alpha = on), Offset(x, 0f), Size(d + (w - d) * fill(i), d), r)
            x += w + d
        }
    }

/** Salam satu baris di bawah logo Beranda, "Selamat Siang, Nama", dengan maskot yang posenya mengikuti jam. */
@Composable
fun GreetingLine(greeting: String, name: String) = Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically) {
    val hour = java.util.Calendar.getInstance().get(java.util.Calendar.HOUR_OF_DAY)
    val pose = com.ninonime.app.data.MascotPick.greet(hour)
    androidx.compose.runtime.key(pose) { MascotLive(pose, 42.dp, Modifier.padding(end = 8.dp)) }
    Text(
    buildAnnotatedString { append(greeting); if (name.isNotEmpty()) { append(", "); withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append(name) } }; if (greeting.startsWith("Belum")) append("?") },
    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = TextStyle(shadow = Shadow(Color(0xCC000000), blurRadius = 8f)),
    )
}

/** Latar bilah status: muncul setelah banner tergulir, supaya jam & baterai tetap terbaca. */
@Composable
fun StatusBarShade(visible: Boolean, modifier: Modifier = Modifier) {
    if (visible) Box(modifier.fillMaxWidth().windowInsetsTopHeight(WindowInsets.statusBars).background(Nn.Bg))
}

/** Melebar sampai tepi layar walau induknya punya padding horizontal [pad]. */
fun Modifier.edgeToEdge(pad: Dp): Modifier = layout { m, c ->
    val extra = (pad * 2).roundToPx()
    val p = m.measure(c.copy(minWidth = c.maxWidth + extra, maxWidth = c.maxWidth + extra))
    layout(c.maxWidth, p.height) { p.place(-extra / 2, 0) }
}
