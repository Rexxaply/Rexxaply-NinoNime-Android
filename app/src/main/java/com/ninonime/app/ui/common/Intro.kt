package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.data.Preload
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

// Titik-titik logo N pada kotak 512 (sama dengan ikon aplikasi); pusatnya ±(277, 255), lebar logo ±330.
private val P_LEFT = listOf(148f to 116f, 197f to 116f, 172f to 394f, 112f to 394f)
private val P_GRAY = listOf(196f to 116f, 245f to 116f, 318f to 394f, 274f to 394f)
private val P_TOP = listOf(322f to 116f, 382f to 116f, 355f to 244f, 303f to 244f)
private val P_BOT = listOf(356f to 282f, 305f to 282f, 278f to 394f, 335f to 394f)
private val P_PLAY = listOf(376f to 192f, 442f to 252f, 355f to 318f)

private val QuintOut = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

/** Kemajuan 0..1 di jendela waktu [a, b] (detik) dari jam s, kurva keluar (cepat lalu mengerem). */
private fun win(s: Float, a: Float, b: Float): Float = QuintOut.transform(((s - a) / (b - a)).coerceIn(0f, 1f))

/**
 * Layar pembuka polos, tiap kali masuk ke aplikasi sekaligus pemuat awal: empat pita N naik menyusuri kemiringannya (selang 80 md),
 * segitiga emas keluar dari balik N, tulisan hanya memudar masuk, lalu seluruh layar memudar. Sambil jalan, data Beranda dimuat
 * ([Preload]); layar baru menutup setelah animasi minimal selesai DAN pemuatan selesai (atau batas waktu), jadi koneksi buruk tak menjebak.
 */
@Composable
fun IntroSplash(onReady: () -> Unit, onDone: () -> Unit) {
    val clock = remember { Animatable(0f) }      // detik
    val out = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        coroutineScope {
            val load = async(kotlinx.coroutines.Dispatchers.Default) { Preload.run() }
            clock.animateTo(1.65f, tween(1650, easing = LinearEasing))     // animasi logo sampai tulisan tampil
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
        Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Canvas(Modifier.size(280.dp)) { drawLogo(clock.value) }
            Text(
                buildAnnotatedString {
                    withStyle(SpanStyle(color = Nn.Tx)) { append("Nino") }
                    withStyle(SpanStyle(color = Nn.Gold)) { append("Nime") }
                },
                fontFamily = Jakarta, fontWeight = FontWeight.ExtraBold, fontSize = 30.sp, letterSpacing = 1.sp,
                modifier = Modifier.graphicsLayer { alpha = ((clock.value - 0.80f) / 0.30f).coerceIn(0f, 1f) },
            )
        }
    }
}

private fun DrawScope.poly(pts: List<Pair<Float, Float>>, dx: Float, dy: Float, k: Float, cx: Float, cy: Float): Path = Path().apply {
    pts.forEachIndexed { i, (x, y) ->
        val px = cx + (x - 277f) * k + dx * k; val py = cy + (y - 255f) * k + dy * k
        if (i == 0) moveTo(px, py) else lineTo(px, py)
    }
    close()
}

private fun DrawScope.drawLogo(s: Float) {
    val k = size.minDimension * 0.9f / 330f
    val cx = size.width / 2f; val cy = size.height / 2f
    val top = cy + (116f - 255f) * k; val bot = cy + (394f - 255f) * k
    val red = Color(0xFFDE2232); val redD = Color(0xFFC41A28); val gray = Color(0xFF50586A); val gold = Color(0xFFF0C054)
    // tiap pita naik menyusuri kemiringannya, dipotong di garis dasar & puncak huruf (muncul dari "lantai")
    val bands = listOf(P_LEFT to red, P_GRAY to gray, P_TOP to red, P_BOT to redD)
    clipRect(top = top, bottom = bot) {
        bands.forEachIndexed { j, (pts, col) ->
            val off = 1f - win(s, 0.10f + j * 0.08f, 0.10f + j * 0.08f + 0.45f)
            if (off < 1f) drawPath(poly(pts, -0.30f * off * 120f, off * 120f, k, cx, cy), col)
        }
    }
    // segitiga emas keluar dari balik N ke kanan
    val p = win(s, 0.52f, 0.92f)
    if (p > 0f) {
        val xr = cx + (355f - 277f) * k
        clipRect(left = xr) { drawPath(poly(P_PLAY, -(1f - p) * 70f, 0f, k, cx, cy), gold) }
    }
}
