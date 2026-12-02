package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

// Titik-titik logo N pada kotak 512 (sama dengan ikon aplikasi); pusatnya ±(277, 255), lebar logo ±330.
private val P_LEFT = listOf(148f to 116f, 197f to 116f, 172f to 394f, 112f to 394f)
private val P_GRAY = listOf(196f to 116f, 245f to 116f, 318f to 394f, 274f to 394f)
private val P_TOP = listOf(322f to 116f, 382f to 116f, 355f to 244f, 303f to 244f)
private val P_BOT = listOf(356f to 282f, 305f to 282f, 278f to 394f, 335f to 394f)
private val P_PLAY = listOf(376f to 192f, 442f to 252f, 355f to 318f)

private val EaseOut = CubicBezierEasing(0.16f, 1f, 0.3f, 1f)
private val EaseIn = CubicBezierEasing(0.5f, 0f, 0.9f, 0.4f)

/** Kemajuan 0..1 sebuah potongan animasi di jendela waktu [a, b] dari garis waktu t (0..1), dengan kurva keluar-lembut. */
private fun win(t: Float, a: Float, b: Float): Float = EaseOut.transform(((t - a) / (b - a)).coerceIn(0f, 1f))

/**
 * Layar pembuka gaya Netflix, dipakai setiap kali masuk ke aplikasi (login / buka aplikasi dengan sesi): logo N tersusun potongan demi potongan
 * (pita kiri turun, diagonal abu-abu menyusul, blok kanan masuk dari samping, segitiga emas memantul), cahaya merah berdenyut di belakangnya,
 * tulisan NinoNime muncul, lalu logo membesar menembus layar sambil memudar dan menyingkap aplikasi. Ketuk untuk melewati.
 * Murni gambar Compose (tanpa video / berkas tambahan), jadi ringan.
 */
@Composable
fun IntroSplash(onDone: () -> Unit) {
    val t = remember { Animatable(0f) }
    val out = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        t.animateTo(1f, tween(1500, easing = LinearEasing))
        delay(350)
        out.animateTo(1f, tween(520, easing = EaseIn))
        onDone()
    }
    val tv = t.value
    val ov = out.value
    Box(
        Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = 1f - ov))
            .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null) { onDone() },
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.graphicsLayer { val s = 1f + ov * 7f; scaleX = s; scaleY = s; alpha = 1f - ov; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0.5f, 0.42f) },
            horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Canvas(Modifier.size(280.dp)) { drawLogo(tv) }
            val tw = win(tv, 0.62f, 0.95f)
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Nn.Tx)) { append("Nino") }
                    withStyle(SpanStyle(color = Nn.Gold)) { append("Nime") }
                },
                fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = 1.sp,
                modifier = Modifier.graphicsLayer { alpha = tw; translationY = (1f - tw) * 18.dp.toPx() },
            )
        }
    }
}

private fun DrawScope.poly(pts: List<Pair<Float, Float>>, map: (Float, Float) -> Offset): Path = Path().apply {
    pts.forEachIndexed { i, (x, y) -> val o = map(x, y); if (i == 0) moveTo(o.x, o.y) else lineTo(o.x, o.y) }
    close()
}

private fun DrawScope.drawLogo(t: Float) {
    val k = size.minDimension * 0.9f / 330f
    val cx = size.width / 2f; val cy = size.height / 2f
    val map = { x: Float, y: Float -> Offset(cx + (x - 277f) * k, cy + (y - 255f) * k) }
    // cahaya merah di belakang logo: membesar lalu berdenyut pelan
    val glow = win(t, 0f, 0.5f) * (0.85f + 0.15f * kotlin.math.sin(t * 9f))
    drawCircle(
        Brush.radialGradient(listOf(Color(0xFFE0242B).copy(alpha = 0.38f * glow), Color.Transparent), center = Offset(cx, cy), radius = 230f * k),
        radius = 230f * k, center = Offset(cx, cy),
    )
    val top = map(0f, 116f).y; val bot = map(0f, 394f).y
    val red = Brush.linearGradient(listOf(Color(0xFFEC2B3C), Color(0xFFB01826)), Offset(cx - 150f * k, top), Offset(cx + 100f * k, bot))
    val gray = Brush.linearGradient(listOf(Color(0xFF5E6579), Color(0xFF3B4150)), Offset(cx - 80f * k, top), Offset(cx + 60f * k, bot))
    val gold = Brush.linearGradient(listOf(Color(0xFFF2C65A), Color(0xFFD99F3A)), Offset(cx + 70f * k, cy - 60f * k), Offset(cx + 150f * k, cy + 60f * k))

    // pita kiri: terbuka dari atas ke bawah
    val pl = win(t, 0.02f, 0.38f)
    clipRect(top = top, bottom = top + (bot - top) * pl) { drawPath(poly(P_LEFT, map), red) }
    // diagonal abu-abu menyusul
    val pg = win(t, 0.16f, 0.52f)
    clipRect(top = top, bottom = top + (bot - top) * pg) { drawPath(poly(P_GRAY, map), gray) }
    // blok kanan masuk dari samping sambil memudar-masuk
    val pt = win(t, 0.34f, 0.62f)
    withTransform({ translate(left = (1f - pt) * 70f * k) }) { drawPath(poly(P_TOP, map), red, alpha = pt) }
    val pb = win(t, 0.42f, 0.70f)
    withTransform({ translate(left = (1f - pb) * 70f * k) }) { drawPath(poly(P_BOT, map), red, alpha = pb) }
    // segitiga emas memantul dari titik pusatnya
    val py = win(t, 0.58f, 0.86f)
    if (py > 0f) {
        val c = map(391f, 254f)
        val s = py * (1f + 0.14f * kotlin.math.sin(py * Math.PI.toFloat()))
        withTransform({ scale(s, s, c) }) { drawPath(poly(P_PLAY, map), gold, alpha = py.coerceIn(0f, 1f)) }
    }
}
