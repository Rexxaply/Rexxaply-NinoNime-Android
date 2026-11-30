package com.ninonime.app.ui.common

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.spring
import androidx.compose.ui.unit.IntSize
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/** ease-out CSS (cubic-bezier(0, 0, .58, 1)), sama dengan `ease-out` di versi web. */
private val EaseOutCss = CubicBezierEasing(0f, 0f, 0.58f, 1f)

/**
 * Masuk bertahap seperti keyframe `anIn` di web (css/anime.css): muncul dari transparan, naik 14 dp, dan membesar dari 97% ke 100%.
 * [delayMs] = jeda sebelum mulai (judul 100, meta 160, genre 220, tombol 260, sinopsis 300; baris episode indeks × 35).
 * [enabled] = false → tampil langsung tanpa animasi (mis. item yang baru muncul setelah halaman selesai membuka).
 */
@Composable
fun Modifier.anIn(delayMs: Int = 0, enabled: Boolean = true, durationMs: Int = 450): Modifier {
    // nilai awal disetel sesuai [enabled] supaya item tanpa animasi tidak berkedip transparan di frame pertama
    val p = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) { delay(delayMs.toLong()); p.animateTo(1f, tween(durationMs, easing = EaseOutCss)) }
    }
    val dy = with(LocalDensity.current) { 14.dp.toPx() }
    return graphicsLayer {
        val v = p.value
        alpha = v; translationY = (1f - v) * dy
        val s = 0.97f + 0.03f * v; scaleX = s; scaleY = s
    }
}

/**
 * Masuk dari kanan ke kiri dengan pegas ala iPhone: geser 56 dp sambil muncul, mendarat lembut dengan sedikit membal.
 * Dipakai kartu di halaman "Lihat semua"; [delayMs] diatur bertingkat per baris agar mengalir dari atas ke bawah.
 */
@Composable
fun Modifier.slideInRight(delayMs: Int = 0, enabled: Boolean = true): Modifier {
    val p = remember { Animatable(if (enabled) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (p.value < 1f) { delay(delayMs.toLong()); p.animateTo(1f, IosSnappy) }
    }
    val dx = with(LocalDensity.current) { 56.dp.toPx() }
    return graphicsLayer {
        val v = p.value
        alpha = (v * 1.8f).coerceIn(0f, 1f); translationX = (1f - v) * dx
    }
}

/**
 * Pegas ala iPhone (SwiftUI): [IosSmooth] tanpa membal untuk perubahan ukuran (respons ±0,5 dtk),
 * [IosSnappy] dengan sedikit membal untuk elemen yang masuk.
 */
val IosSmooth = spring<IntSize>(dampingRatio = 1f, stiffness = 170f)
val IosSnappy = spring<Float>(dampingRatio = 0.86f, stiffness = 200f)

/**
 * Muncul memudar sambil naik 24 dp dan sedikit membesar (0,97 → 1), dengan pegas ala iPhone.
 * [delayMs] dipakai untuk efek bertingkat per baris (blok baru "Tampilkan lebih banyak").
 */
@Composable
fun Modifier.revealUp(delayMs: Int = 0): Modifier {
    val p = remember { Animatable(0f) }
    LaunchedEffect(Unit) { if (delayMs > 0) delay(delayMs.toLong()); p.animateTo(1f, IosSnappy) }
    val dy = with(LocalDensity.current) { 24.dp.toPx() }
    return graphicsLayer {
        val v = p.value
        alpha = (v * 1.4f).coerceIn(0f, 1f); translationY = (1f - v) * dy
        val sc = 0.97f + 0.03f * v; scaleX = sc; scaleY = sc
    }
}
