package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.theme.Nn

// Gerak banner Beranda: tampilan selagi sampulnya dimuat, dan kemunculannya saat aplikasi dibuka atau berpindah NinoNime dan Ninokuu.

/** Tanda banner Ninokuu; selain ini dianggap NinoNime. */
internal const val BANNER_READ = "Baca"
/** Bagian yang muncul belakangan menyusul sebanyak ini (dari lama satu bagian). */
private const val GAP = .1f
private const val PARTS = 5
private val LAND = CubicBezierEasing(.16f, 1f, .3f, 1f)

/**
 * Kemunculan banner. Hanya diputar saat pertama kali tampil dan saat berpindah antara NinoNime dan Ninokuu; kembali dari tab lain atau halaman
 * Info langsung tampil jadi. Ninokuu masuk dari kanan, NinoNime dari kiri. Nilainya hanya dibaca saat menggambar.
 */
internal class BannerEntry private constructor(play: Boolean, private val from: Float) {
    private val run = Animatable(if (play) 0f else 1f)
    /** 0..1 menurut waktu, tanpa pelunakan. */
    val part get() = run.value
    /** Bagian ke-[i]: 0 = belum tampil, 1 = sudah di tempatnya. */
    fun at(i: Int = 0): Float = LAND.transform((run.value * (1f + GAP * PARTS) - GAP * i.coerceAtMost(PARTS)).coerceIn(0f, 1f))
    /** Sisa jarak bagian ke-[i] dari arah datangnya, -1..1. */
    fun side(i: Int = 0): Float = from * (1f - at(i))
    suspend fun play() { if (run.value < 1f) run.animateTo(1f, tween(1_150, easing = LinearEasing)) }

    companion object {
        private var last: String? = null
        fun of(kind: String): BannerEntry {
            val was = last; last = kind
            return BannerEntry(was != kind, when { was == null || was == kind -> 0f; kind == BANNER_READ -> 1f; else -> -1f })
        }
    }
}

/** Bagian ke-[i] naik ke tempatnya sambil memudar masuk. */
internal fun Modifier.rise(e: BannerEntry, i: Int): Modifier = graphicsLayer {
    val s = e.at(i)
    alpha = s; translationY = (1f - s) * 30.dp.toPx(); translationX = e.side(i) * 44.dp.toPx()
}

/** Kilau yang menyapu banner sekali selagi muncul. */
internal fun Modifier.entryShine(e: BannerEntry): Modifier = drawBehind { val p = e.part; if (p > .12f && p < 1f) shine((p - .12f) / .88f, .16f * (1f - p)) }

private fun DrawScope.shine(p: Float, strength: Float) {
    val band = size.width * .55f; val x = -band + p * (size.width + band * 1.6f)
    drawRect(Brush.linearGradient(listOf(Color.Transparent, Color.White.copy(alpha = strength), Color.Transparent), Offset(x, 0f), Offset(x + band, band * .5f)))
}

/** Latar selagi sampul dimuat: cahaya merah yang bernapas dan kilau yang melintas. [ring] = lingkaran tunggu di tengahnya. */
internal fun Modifier.bannerLoading(ring: Boolean = true): Modifier = composed {
    val loop = rememberInfiniteTransition(label = "banner")
    val turn by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1_500, easing = LinearEasing)), label = "putar")
    val breath by loop.animateFloat(0f, 1f, infiniteRepeatable(tween(1_200, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "napas")
    drawBehind {
        val at = Offset(size.width / 2, size.height * .42f)
        drawRect(Brush.verticalGradient(listOf(Color(0xFF1D2738), Color(0xFF101722))))
        drawRect(Brush.radialGradient(listOf(Nn.Red.copy(alpha = .12f + .16f * breath), Color.Transparent), at, size.maxDimension * (.42f + .06f * breath)))
        shine(turn, .10f)
        if (ring) {
            val r = 19.dp.toPx(); val pen = Stroke(3.5.dp.toPx(), cap = StrokeCap.Round)
            val corner = Offset(at.x - r, at.y - r); val box = Size(r * 2, r * 2)
            drawArc(Color.White.copy(alpha = .14f), 0f, 360f, false, corner, box, style = pen)
            drawArc(Nn.Red, turn * 360f - 90f, 70f + 60f * breath, false, corner, box, style = pen)
        }
    }
}

/** Sampul mana saja yang sudah pernah tampil selama banner ini terbuka, supaya tidak memudar masuk lagi tiap kali gilirannya kembali. */
internal class BannerCovers { val ready = mutableStateMapOf<String, Boolean>() }

/** Sampul banner: animasi menunggu, lalu gambarnya memudar masuk sambil mengecil pas ke bingkainya. */
@Composable
internal fun BannerArt(item: BannerItem, covers: BannerCovers, modifier: Modifier, ring: Boolean = true) {
    val ready = covers.ready[item.cover] == true
    val show = animateFloatAsState(if (ready) 1f else 0f, tween(560, easing = FastOutSlowInEasing), label = "sampul")
    val waiting by remember { derivedStateOf { show.value < 1f } }
    Box(modifier) {
        if (waiting) Box(Modifier.matchParentSize().bannerLoading(ring))
        item.art(Modifier.fillMaxSize().graphicsLayer { val s = show.value; alpha = s; val k = 1.08f - .08f * s; scaleX = k; scaleY = k }) { covers.ready[item.cover] = true }
    }
}

/** Pengganti banner selama daftarnya sendiri belum ada: ukurannya sama, dengan bayangan judul dan tombolnya. */
@Composable
fun BannerLoading(modifier: Modifier = Modifier, top: @Composable () -> Unit) = BoxWithConstraints(modifier.fillMaxWidth().height(homeBannerHeight()).clipToBounds().bannerLoading()) {
    val wide = maxWidth >= WIDE
    Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.6f).background(Brush.verticalGradient(0f to Color.Transparent, .9f to Nn.Bg, 1f to Nn.Bg)))
    Column(
        Modifier.align(if (wide) Alignment.BottomStart else Alignment.BottomCenter).padding(horizontal = 24.dp).padding(bottom = 40.dp),
        Arrangement.spacedBy(12.dp), if (wide) Alignment.Start else Alignment.CenterHorizontally,
    ) { Bar(230.dp, 24.dp); Bar(150.dp, 12.dp); Bar(132.dp, 40.dp) }
    Box(Modifier.align(Alignment.TopCenter).statusBarsPadding().padding(horizontal = 20.dp)) { top() }
}

@Composable
private fun Bar(w: Dp, h: Dp) = Box(Modifier.size(w, h).background(Color(0x1FFFFFFF), RoundedCornerShape(if (h > 30.dp) 12.dp else h / 2)))
