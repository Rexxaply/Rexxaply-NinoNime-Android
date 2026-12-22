package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsDraggedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsTopHeight
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.layout.layout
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
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.pager.PagerState
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlin.math.abs

/** Satu halaman banner Beranda. [art] menggambar sampul (NinoNime & Ninokuu memuat gambar dengan cara berbeda). */
class BannerItem(
    val key: String,
    val title: String,
    val info: String,
    val art: @Composable (Modifier) -> Unit,
    val onOpen: () -> Unit,
    val onAction: () -> Unit,
)

const val BANNER_COUNT = 5
private const val BANNER_MS = 5_000

/** Layar lebar (tablet atau miring): sampul tegak ditampilkan utuh di kanan supaya tidak terpotong. */
@Composable
private fun bannerSplit(): Boolean {
    val c = LocalConfiguration.current
    return c.screenWidthDp >= 600 || c.screenWidthDp > c.screenHeightDp
}

@Composable
fun homeBannerHeight(): Dp {
    val c = LocalConfiguration.current
    val h = c.screenHeightDp
    return when {
        c.screenWidthDp > h -> (h * 0.88f).coerceAtLeast(300f)
        c.screenWidthDp >= 600 -> (h * 0.6f).coerceIn(480f, 720f)
        else -> (h * 0.62f).coerceIn(420f, 520f)
    }.dp
}

/** Banner rekomendasi selebar layar, bergeser sendiri tiap 5 detik. [top] = logo & tombol yang menempel di atasnya. */
@Composable
fun HomeBanner(items: List<BannerItem>, action: String, modifier: Modifier = Modifier, top: @Composable () -> Unit) {
    val split = bannerSplit()
    val pager = rememberPagerState { items.size }
    val dragged by pager.interactionSource.collectIsDraggedAsState()
    // isi pil titik halaman: 0 → 1 selama menunggu geser berikutnya
    val fill = remember { Animatable(0f) }
    var fillPage by remember { mutableIntStateOf(0) }      // halaman yang pilnya sedang terisi; halaman yang baru masuk mulai kosong
    LaunchedEffect(items.size, dragged) {
        fill.snapTo(0f)
        if (dragged || items.size < 2) return@LaunchedEffect
        while (true) {
            // diam selagi pemutar menutupi Beranda (hemat baterai & decoder)
            snapshotFlow { PlayerHost.mode != PlayerHost.Mode.FULL && !pager.isScrollInProgress }.first { it }
            fill.snapTo(0f); fillPage = pager.currentPage
            // jeda dihitung delay, bukan lama animasi: bila animasi dimatikan di pengaturan HP, banner tidak bergeser tanpa henti
            val run = launch { fill.animateTo(1f, tween(BANNER_MS, easing = LinearEasing)) }
            delay(BANNER_MS.toLong())
            run.cancel()
            if (PlayerHost.mode != PlayerHost.Mode.FULL) pager.animateScrollToPage((pager.currentPage + 1) % items.size)
        }
    }
    Box(modifier.fillMaxWidth().height(homeBannerHeight()).background(Nn.Bg)) {
        HorizontalPager(pager, Modifier.fillMaxSize(), key = { "${items.getOrNull(it)?.key}#$it" }) { i ->
            val item = items[i]
            Box(Modifier.fillMaxSize().clickable(onClick = item.onOpen)) {
                if (split) {
                    item.art(Modifier.fillMaxSize().blur(28.dp))
                    Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .68f)))
                    item.art(
                        Modifier.align(Alignment.CenterEnd).statusBarsPadding().padding(top = 58.dp, bottom = 24.dp, end = 40.dp)
                            .fillMaxHeight().aspectRatio(2f / 3f).clip(RoundedCornerShape(16.dp)).border(1.dp, Color(0x33FFFFFF), RoundedCornerShape(16.dp)),
                    )
                } else item.art(Modifier.fillMaxSize())
                // menggelapkan bilah status, logo, dan baris salam supaya terbaca di sampul terang
                Box(Modifier.fillMaxWidth().height(190.dp).background(Brush.verticalGradient(0f to Color(0xB3000000), 0.6f to Color(0x8C000000), 1f to Color.Transparent)))
                Box(
                    Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(0.6f)
                        .background(Brush.verticalGradient(0f to Color.Transparent, 0.55f to Color(0xB30B1018), 0.9f to Nn.Bg, 1f to Nn.Bg)),
                )
                Column(
                    Modifier.align(if (split) Alignment.BottomStart else Alignment.BottomCenter).widthIn(max = if (split) 400.dp else 560.dp)
                        .fillMaxWidth(if (split) 0.58f else 1f).padding(horizontal = 24.dp).padding(bottom = 34.dp),
                    horizontalAlignment = if (split) Alignment.Start else Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        item.title, color = Color.White, fontSize = 26.sp, lineHeight = 30.sp, fontWeight = FontWeight.ExtraBold,
                        textAlign = if (split) TextAlign.Start else TextAlign.Center, maxLines = 2, overflow = TextOverflow.Ellipsis,
                    )
                    if (item.info.isNotEmpty()) Text(item.info, color = Color(0xE6FFFFFF), fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Row(
                        Modifier.clip(RoundedCornerShape(12.dp)).background(Nn.Red).clickable(onClick = item.onAction).padding(horizontal = 30.dp, vertical = 11.dp),
                        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Icon(NnIcons.get("play", 2.2f), null, tint = Color.White, modifier = Modifier.size(15.dp))
                        Text(action, color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.ExtraBold)
                    }
                }
            }
        }
        if (items.size > 1) BannerDots(items.size, pager, { if (it == fillPage) fill.value else 0f }, Modifier.align(Alignment.BottomCenter).padding(bottom = 14.dp))
        Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 20.dp)) { top() }
    }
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
            val on = (1f - abs(pos - i)).coerceIn(0f, 1f)      // 1 = halaman aktif, 0 = bukan
            val w = d + 16.dp.toPx() * on
            drawRoundRect(lerp(Color(0x66FFFFFF), Nn.Red.copy(alpha = .4f), on), Offset(x, 0f), Size(w, d), r)
            if (on > 0f) drawRoundRect(Nn.Red.copy(alpha = on), Offset(x, 0f), Size(d + (w - d) * fill(i), d), r)
            x += w + d
        }
    }

/** Salam satu baris di bawah logo Beranda: "Selamat Siang, Nama". */
@Composable
fun GreetingLine(greeting: String, name: String) = Text(
    buildAnnotatedString { append(greeting); if (name.isNotEmpty()) { append(", "); withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.Bold)) { append(name) } } },
    color = Color.White, fontSize = 15.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis,
    style = TextStyle(shadow = Shadow(Color(0xCC000000), blurRadius = 8f)), modifier = Modifier.padding(top = 8.dp),
)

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
