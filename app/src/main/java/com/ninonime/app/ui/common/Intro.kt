package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.ui.text.withStyle
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.lerp
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Preload
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

private val QuintOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val InOut = CubicBezierEasing(0.65f, 0f, 0.35f, 1f)
private val Smooth = CubicBezierEasing(0.4f, 0f, 0.2f, 1f)

/** Kemajuan 0..1 di jendela waktu [a, b] (detik) dari jam s dengan kurva e. */
private fun win(s: Float, a: Float, b: Float, e: CubicBezierEasing = Smooth): Float = e.transform(((s - a) / (b - a)).coerceIn(0f, 1f))

private const val T_END = 4.0f   // detik: seluruh animasi selesai

private class Piece(d: String, val fill: Color, val line: Color, val a: Float, val b: Float) {
    val path: Path = PathParser().parsePathString(d).toPath()
    private val m = PathMeasure().also { it.setPath(path, false) }
    private val len = m.length
    fun segment(p: Float): Path = Path().also { m.getSegment(0f, len * p, it, true) }
}

private class LogoPaths {
    val counter: Path = PathParser().parsePathString(LogoShape.COUNTER).toPath()
    // urutan gambar = urutan tumpukan: pita, bayangan, strip, ekor, segitiga; a..b = jendela waktu garis tepi tergambar (detik)
    val ribbon = Piece(LogoShape.RIBBON, Color(0xFFC72327), Color(0xFFFF5A5F), 0.15f, 1.35f)
    val shade = Piece(LogoShape.SHADE, Color(0xFF911820), Color(0xFFD04A52), 0.50f, 1.20f)
    val strip = Piece(LogoShape.STRIP, Color(0xFF42485B), Color(0xFF9AA3BF), 0.05f, 1.00f)
    val tail = Piece(LogoShape.TAIL, Color(0xFF42485C), Color(0xFF9AA3BF), 0.55f, 1.30f)
    val tri = Piece(LogoShape.TRI, Color(0xFFECAC3C), Color(0xFFFFD36B), 0.80f, 1.40f)
    val all = listOf(ribbon, shade, strip, tail, tri)
}

/**
 * Layar pembuka polos, tiap kali masuk ke aplikasi sekaligus pemuat awal. Urutan: garis tepi logo tergambar bagian demi bagian,
 * terisi warna, lalu logo mengecil & bergeser ke kiri sementara tulisan "NinoNime" terbuka dari sisinya ke kanan, dan garis emas di bawah
 * "Nime" tergambar. Sambil jalan, data Beranda dimuat ([Preload]); layar baru menutup setelah animasi selesai DAN pemuatan selesai
 * (atau batas waktu), jadi koneksi buruk tak menjebak.
 */
@Composable
fun IntroSplash(onReady: () -> Unit, onDone: () -> Unit) {
    val clock = remember { Animatable(0f) }      // detik
    val out = remember { Animatable(0f) }
    val shapes = remember { LogoPaths() }
    val slot = remember { mutableStateOf(Offset.Unspecified) }   // pusat tempat akhir logo (kiri tulisan), dalam piksel layar
    val haptic = LocalHapticFeedback.current
    LaunchedEffect(Unit) {      // getaran halus di dua momen: warna penuh & logo mendarat
        var a = false; var b = false
        snapshotFlow { clock.value }.collect {
            if (!a && it >= 1.95f) { a = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
            if (!b && it >= 2.9f) { b = true; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
        }
    }
    LaunchedEffect(Unit) {
        coroutineScope {
            val load = async(kotlinx.coroutines.Dispatchers.Default) { Preload.run() }
            clock.animateTo(T_END, tween((T_END * 1000).toInt(), easing = LinearEasing))
            load.await()                                                   // bila data belum siap, logo tetap tampil menunggu
            onReady(); kotlinx.coroutines.delay(220)                       // layar disusun di bawah intro yang masih pekat
            out.animateTo(1f, tween(280, easing = LinearEasing))
        }
        onDone()
    }
    Box(
        Modifier.fillMaxSize().graphicsLayer { alpha = 1f - out.value }.background(Nn.Bg),
        contentAlignment = Alignment.Center,
    ) {
        // cahaya lembut di belakang: merah mengikuti logo saat tergambar, emas di balik tulisan saat muncul
        Canvas(Modifier.fillMaxSize()) {
            val s = clock.value
            val mid = Offset(size.width / 2f, size.height / 2f)
            val end = if (slot.value != Offset.Unspecified) slot.value else mid
            val q = win(s, 2.00f, 2.90f, InOut)
            val pulse = 1f + 0.5f * (1f - ((s - 1.95f) / 0.35f).coerceIn(0f, 1f)) * win(s, 1.5f, 1.95f)   // denyut sesaat saat warna penuh
            val gr = win(s, 0.2f, 1.5f) * (1f - win(s, 2.0f, 2.9f)) * pulse
            if (gr > 0.01f) {
                val r = 330.dp.toPx(); val c0 = lerp(mid, end, q)
                drawCircle(Brush.radialGradient(listOf(Color(0xFFE0242B).copy(alpha = (0.15f * gr).coerceAtMost(0.26f)), Color.Transparent), center = c0, radius = r), radius = r, center = c0)
            }
            val rp = ((s - 1.95f) / 0.8f).coerceIn(0f, 1f)
            if (rp > 0f && rp < 1f) {
                val e = QuintOut.transform(rp)
                drawCircle(Color.White.copy(alpha = 0.16f * (1f - rp)), radius = (110.dp.toPx() + 190.dp.toPx() * e), center = lerp(mid, end, q), style = Stroke(width = 1.6.dp.toPx()))
            }
            val gg = win(s, 2.6f, 3.3f) * (1f - win(s, 3.3f, 4.0f))
            if (gg > 0.01f) {
                val r = 300.dp.toPx()
                drawCircle(Brush.radialGradient(listOf(Color(0xFFF2B33D).copy(alpha = 0.08f * gg), Color.Transparent), center = mid, radius = r), radius = r, center = mid)
            }
        }
        // susunan akhir (tulisan di kanan, tempat logo di kiri); logo digambar terpisah di atasnya supaya bisa bergeser mulus
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(
                Modifier.size(LOGO_W, LOGO_W * (LogoShape.H / LogoShape.W)).onGloballyPositioned {
                    slot.value = it.positionInRoot() + Offset(it.size.width / 2f, it.size.height / 2f)
                },
            )
            Spacer(Modifier.width(14.dp))
            Column(
                Modifier.width(IntrinsicSize.Max).graphicsLayer {
                    val p = win(clock.value, 2.65f, 3.35f, QuintOut)
                    alpha = p; translationX = (1f - p) * -22.dp.toPx()
                    compositingStrategy = CompositingStrategy.Offscreen
                }.drawWithContent {
                    val p = win(clock.value, 2.65f, 3.35f, QuintOut)
                    clipRect(right = size.width * p) { this@drawWithContent.drawContent() }
                    // kilau putih menyapu tulisan (hanya menempel di piksel huruf & garis emas)
                    val sp = ((clock.value - 3.35f) / 0.6f).coerceIn(0f, 1f)
                    if (sp > 0f && sp < 1f) {
                        val bw = size.width * 0.34f
                        val x = -bw + (size.width + 2f * bw) * sp
                        drawRect(
                            Brush.linearGradient(
                                listOf(Color.Transparent, Color.White.copy(alpha = 0.95f), Color.Transparent),
                                start = Offset(x, 0f), end = Offset(x + bw, size.height * 0.45f),
                            ),
                            blendMode = BlendMode.SrcAtop,
                        )
                    }
                },
            ) {
                androidx.compose.material3.Text(
                    androidx.compose.ui.text.buildAnnotatedString {
                        withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Tx)) { append("Nino") }
                        withStyle(androidx.compose.ui.text.SpanStyle(color = Nn.Gold)) { append("Nime") }
                    },
                    fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 34.sp,
                )
                Canvas(Modifier.fillMaxWidth().height(16.dp)) {
                    val p = win(clock.value, 3.30f, T_END, QuintOut)
                    if (p > 0f) {
                        val w = size.width; val x0 = w * 0.40f; val ww = w - x0; val y = size.height * 0.28f; val t = size.height * 0.2f
                        clipRect(right = x0 + ww * p) {
                            drawPath(Path().apply {
                                moveTo(x0, y)
                                cubicTo(x0 + ww * .26f, y + t * 1.1f, x0 + ww * .68f, y + t * 1.1f, x0 + ww, y - t * .9f)
                                cubicTo(x0 + ww * .76f, y + t * 2.35f, x0 + ww * .30f, y + t * 2.35f, x0, y)
                                close()
                            }, Nn.Gold)
                        }
                    }
                }
            }
        }
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            val s = clock.value
            val bigK = 230.dp.toPx() / LogoShape.W
            val smallK = LOGO_W.toPx() / LogoShape.W
            val q = win(s, 2.00f, 2.90f, InOut)
            val mid = Offset(size.width / 2f, size.height / 2f)
            val end = if (slot.value != Offset.Unspecified) slot.value else mid
            val dt = (s - 2.85f).coerceAtLeast(0f)
            val bump = if (s > 2.85f) (kotlin.math.exp(-7f * dt) * kotlin.math.sin(20f * dt) * 0.09f) else 0f   // pantulan kecil saat mendarat
            val k = (bigK + (smallK - bigK) * q) * (1f + bump)
            drawMark(s, shapes, lerp(mid, end, q), k)
        }
    }
}

private val LOGO_W = 74.dp

private fun DrawScope.drawMark(s: Float, sh: LogoPaths, c: Offset, k: Float) {
    val cxs = LogoShape.X + LogoShape.W / 2f; val cys = LogoShape.Y + LogoShape.H / 2f
    withTransform({ translate(c.x, c.y); scale(k, k, Offset.Zero); translate(-cxs, -cys) }) {
        val fa = win(s, 1.30f, 1.95f)                                  // warna isi memenuhi garis tepi
        if (fa > 0f) {
            for (pc in sh.all) {
                if (pc === sh.tri) {
                    drawPath(pc.path, Color.White, style = Stroke(width = 18f, join = StrokeJoin.Round), alpha = fa)
                }
                drawPath(pc.path, pc.fill, alpha = fa)
            }
        }
        // garis tepi tergambar sepanjang kontur; memudar saat logo mulai bergeser
        val sa = 1f - win(s, 1.95f, 2.45f)
        if (sa > 0f) {
            val sw = 2.4.dp.toPx() / k
            for (pc in sh.all) {
                val p = win(s, pc.a, pc.b)
                if (p > 0f) drawPath(pc.segment(p), pc.line, alpha = sa, style = Stroke(width = sw, cap = StrokeCap.Round, join = StrokeJoin.Round))
            }
        }
        // lubang transparan: rongga huruf & lubang strip film
        drawPath(sh.counter, Color.Black, blendMode = BlendMode.Clear)
        val hs = LogoShape.HOLES
        for (i in 0 until hs.size / 2) withTransform({ translate(hs[2 * i], hs[2 * i + 1]); rotate(12.7f, Offset.Zero) }) {
            drawRoundRect(Color.Black, Offset(-25f, -25f), Size(50f, 50f), CornerRadius(12f), blendMode = BlendMode.Clear)
        }
    }
    // kilau putih menyapu logo sesaat setelah warnanya penuh
    drawShine(((s - 1.95f) / 0.6f).coerceIn(0f, 1f), c, k)
}

private fun DrawScope.drawShine(sp: Float, c: Offset, k: Float) {
    if (sp > 0f && sp < 1f) {
        val wk = LogoShape.W * k; val hk = LogoShape.H * k; val bw = wk * 0.35f
        val x = c.x - wk / 2f - bw + (wk + 2f * bw) * sp
        drawRect(
            Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.55f), Color.Transparent),
                start = Offset(x, c.y - hk / 2f), end = Offset(x + bw, c.y - hk / 2f + hk * 0.35f),
            ),
            blendMode = BlendMode.SrcAtop,
        )
    }
}

/**
 * Logo untuk layar pembaruan: bagian bawah berwarna setinggi [fill] (0..1) dengan permukaan bergelombang ([wave] 0..1), sisanya redup.
 * [shine] 0..1 = posisi kilau yang menyapu logo.
 */
@Composable
internal fun LogoFill(fill: Float, wave: Float, shine: Float, modifier: Modifier = Modifier) {
    val shapes = remember { LogoPaths() }
    Canvas(modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val k = minOf(size.width / LogoShape.W, size.height / LogoShape.H)
        val c = Offset(size.width / 2f, size.height / 2f)
        drawMark(T_END, shapes, c, k)
        if (fill < 1f) {
            val h = size.height; val amp = h * .025f * (4f * fill * (1f - fill)).coerceIn(.15f, 1f)
            val y = h * (1f - fill)
            drawPath(Path().apply {
                moveTo(0f, 0f); lineTo(0f, y)
                for (i in 0..24) { val x = i / 24f; lineTo(size.width * x, y + amp * kotlin.math.sin((x * 1.5f + wave) * 2f * Math.PI.toFloat())) }
                lineTo(size.width, 0f); close()
            }, Nn.S2.copy(alpha = .93f), blendMode = BlendMode.SrcAtop)
        }
        drawShine(shine, c, k)
    }
}
