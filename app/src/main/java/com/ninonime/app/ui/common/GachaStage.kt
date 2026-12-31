package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GachaMotion
import com.ninonime.app.ui.theme.Nn
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** BACK = menunggu, CLOSE = sampul lama ditutup, SPIN = mengacak, REVEAL = terbuka (dan tetap terbuka). */
internal enum class GachaScene { BACK, CLOSE, SPIN, REVEAL }

internal const val GACHA_CLOSE_S = .34f
private val CardShape = RoundedCornerShape(14.dp)
private val Gold = Color(0xFFFFD36B)
private val Bits = listOf(Gold, Color.White, Color(0xFFFF6B70), Color(0xFFFFB03A), Color(0xFF8FD3FF))

/**
 * Panggung Gacha: kartu utama, empat kartu samping bersampul, sinar, gelombang, dan percikan. Geraknya dihitung [GachaMotion] dari [clock] (detik)
 * dan [at] (awal adegan). Keduanya hanya dibaca saat menggambar, jadi animasinya tidak menyusun ulang tampilan.
 */
@Composable
internal fun <T : Any> GachaStage(
    scene: GachaScene, at: Float, clock: () -> Float, front: T?, sides: List<T>, art: @Composable (T, Modifier) -> Unit,
    tap: String, onTap: (() -> Unit)?, modifier: Modifier = Modifier,
) {
    val age = { (clock() - at).coerceAtLeast(0f) }
    Box(
        modifier.drawWithCache {
            val c = Offset(size.width / 2f, size.height / 2f); val far = size.width.coerceAtLeast(size.height) * .8f
            val rays = Path().apply {
                for (i in 0 until 14) {
                    val a = i * 6.2832f / 14f; val w = if (i % 2 == 0) .20f else .11f
                    moveTo(c.x, c.y); lineTo(c.x + cos(a) * far, c.y + sin(a) * far); lineTo(c.x + cos(a + w) * far, c.y + sin(a + w) * far); close()
                }
            }
            val light = Brush.radialGradient(listOf(Gold.copy(alpha = .75f), Gold.copy(alpha = .22f), Color.Transparent), c, far)
            val warm = Brush.radialGradient(listOf(Color(0xFFE0242B).copy(alpha = .75f), Color.Transparent), c, size.height * .78f)
            val gold = Brush.radialGradient(listOf(Gold.copy(alpha = .8f), Color.Transparent), c, size.height * .70f)
            val white = Brush.radialGradient(listOf(Color.White, Color.White.copy(alpha = .5f), Color.Transparent), c, far)
            onDrawWithContent {
                // lingkaran, bukan kotak: cahayanya memudar sampai ke balik tulisan di bawah panggung, tidak terpotong lurus
                val t = clock(); val a = age(); val open = scene == GachaScene.REVEAL
                val beat = .5f + .5f * sin(t * if (scene == GachaScene.SPIN) 14f else 1.6f)
                drawCircle(warm, size.height * .78f, c, when (scene) { GachaScene.SPIN -> .55f + .25f * beat; GachaScene.REVEAL -> .28f; else -> .30f + .08f * beat })
                if (open) {
                    val k = GachaMotion.rays(a)
                    if (k > 0f) {
                        drawCircle(gold, size.height * .70f, c, k)
                        rotate(t * 14f, c) { drawPath(rays, light, k) }
                        rotate(-t * 9f + 11f, c) { drawPath(rays, light, k * .55f) }
                    }
                    for (n in 0..2) GachaMotion.ring(a, n).let { p ->
                        if (p > 0f && p < 1f) drawCircle(if (n == 1) Color.White else Gold, (70.dp.toPx() + 170.dp.toPx() * (1f - (1f - p) * (1f - p))), c, (1f - p) * .85f, Stroke(((1f - p) * 7f + 1f).dp.toPx()))
                    }
                }
                stars(t)
                drawContent()
                if (open) { sparks(a - GachaMotion.POP, c); val f = GachaMotion.flash(a); if (f > .01f) drawCircle(white, far, c, f * .8f) }
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        // terluar dulu, supaya yang lebih dekat ke tengah menutupinya
        for (i in listOf(0, 3, 1, 2)) SideCard(i, scene, clock, age, sides.getOrNull(i), art)
        MainCard(scene, clock, age, front, art, tap, onTap)
    }
}

/** Kartu samping ke-[i] (0..3 dari kiri), mengintip di belakang kartu utama dan ikut dikocok. */
@Composable
private fun <T : Any> BoxScope.SideCard(i: Int, scene: GachaScene, clock: () -> Float, age: () -> Float, item: T?, art: @Composable (T, Modifier) -> Unit) {
    val outer = i == 0 || i == 3; val side = if (i < 2) -1f else 1f
    Box(
        Modifier.align(Alignment.Center).size(150.dp, 225.dp).graphicsLayer {
            val a = age(); val spin = scene == GachaScene.SPIN
            val k = when (scene) { GachaScene.SPIN -> GachaMotion.spread(a); GachaScene.REVEAL -> GachaMotion.spreadPop(a); else -> 1f }
            val s = if (spin && GachaMotion.swapped(a)) -side else side
            translationX = s * (if (outer) 132f else 78f) * k * density
            translationY = ((if (outer) 16f else 7f) + 3f * GachaMotion.idleFloat(clock() + i * 1.3f)) * density
            rotationZ = s * (if (outer) 15f else 8f) * k + if (spin) GachaMotion.shakeTurn(a + i * .19f) * .5f else 0f
            val z = if (outer) .70f else .84f; scaleX = z; scaleY = z
        }.clip(CardShape).background(Brush.linearGradient(listOf(Color(0xFF232D3F), Color(0xFF121926)))).border(1.dp, Color.White.copy(alpha = .16f), CardShape),
        contentAlignment = Alignment.Center,
    ) {
        if (item != null) art(item, Modifier.fillMaxSize()) else Text("?", color = Color.White.copy(alpha = .5f), fontSize = 46.sp, fontWeight = FontWeight.ExtraBold)
        Box(Modifier.fillMaxSize().background(Color(0xFF0B1018).copy(alpha = if (outer) .66f else .48f)))
    }
}

@Composable
private fun <T : Any> BoxScope.MainCard(scene: GachaScene, clock: () -> Float, age: () -> Float, front: T?, art: @Composable (T, Modifier) -> Unit, tap: String, onTap: (() -> Unit)?) {
    val turn = {
        when (scene) {
            GachaScene.REVEAL -> GachaMotion.flip(age())
            GachaScene.CLOSE -> (age() / GACHA_CLOSE_S).coerceIn(0f, 1f).let { 180f * (1f - it * it * (3f - 2f * it)) }
            else -> 0f
        }
    }
    Box(
        Modifier.align(Alignment.Center).size(150.dp, 225.dp).graphicsLayer {
            val a = age(); var k = 1f
            when (scene) {
                GachaScene.SPIN -> { rotationZ = GachaMotion.shakeTurn(a); translationX = GachaMotion.shakeX(a) * density; translationY = GachaMotion.shakeY(a) * density; k = GachaMotion.shakeScale(a) }
                GachaScene.REVEAL -> { rotationZ = GachaMotion.chargeTurn(a); k = GachaMotion.popScale(a) }
                else -> translationY = 4f * GachaMotion.idleFloat(clock()) * density
            }
            scaleX = k; scaleY = k
        }.clickable(remember { MutableInteractionSource() }, null, enabled = onTap != null) { onTap?.invoke() }.semantics { contentDescription = tap },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { val d = turn(); rotationY = d; cameraDistance = 14f * density; alpha = if (GachaMotion.front(d)) 0f else 1f }) {
            Box(
                Modifier.fillMaxSize().clip(CardShape).background(Brush.linearGradient(listOf(Color(0xFF2B3850), Color(0xFF131B2A), Color(0xFF222D42))))
                    .border(1.5.dp, Brush.linearGradient(listOf(Gold.copy(alpha = .9f), Color.White.copy(alpha = .25f), Gold.copy(alpha = .6f))), CardShape)
                    .drawWithContent { drawContent(); if (scene != GachaScene.REVEAL) sheen(GachaMotion.idleShine(clock()), .30f) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxSize().padding(9.dp).border(1.dp, Gold.copy(alpha = .22f), RoundedCornerShape(9.dp)))
                Text("?", color = Color.White, fontSize = 60.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (front != null) Box(Modifier.fillMaxSize().graphicsLayer { val d = turn(); rotationY = d - 180f; cameraDistance = 14f * density; alpha = if (GachaMotion.front(d)) 1f else 0f }) {
            Box(
                Modifier.fillMaxSize().clip(CardShape).background(Nn.S2)
                    .drawWithContent {
                        drawContent()
                        if (scene == GachaScene.REVEAL) { val a = age(); sheen(GachaMotion.shine(a), .55f); val f = GachaMotion.flash(a); if (f > .01f) drawRect(Color.White, alpha = f * .9f) }
                    }
                    .border(2.dp, Brush.linearGradient(listOf(Gold, Color.White, Gold, Color(0xFFFF9F45))), CardShape),
            ) { art(front, Modifier.fillMaxSize()) }
        }
    }
}

/** Pita cahaya miring yang menyapu kartu; [x] = 0..1, di bawah nol = tidak digambar. */
private fun DrawScope.sheen(x: Float, power: Float) {
    if (x < 0f) return
    val w = size.width * .42f; val at = -w + (size.width + w * 2.4f) * x
    rotate(16f) { drawRect(Brush.horizontalGradient(listOf(Color.Transparent, Color.White.copy(alpha = power), Color.Transparent), at - w / 2, at + w / 2), Offset(at - w / 2, -size.height * .3f), Size(w, size.height * 1.6f)) }
}

/** Bintang kecil berkelip di latar. */
private fun DrawScope.stars(t: Float) {
    for (i in 0 until 16) {
        val on = (.5f + .5f * sin(t * (1.1f + i % 5 * .33f) + i * 1.7f)).let { it * it * it }
        if (on < .04f) continue
        val p = Offset(size.width * ((i * .618f + .09f) % 1f), size.height * ((i * .379f + .06f) % 1f)); val r = (2.2f + i % 3 * 1.5f) * on * density
        val ink = (if (i % 3 == 0) Gold else Color.White).copy(alpha = on * .85f)
        drawLine(ink, p - Offset(r, 0f), p + Offset(r, 0f), 1.2f * density, StrokeCap.Round); drawLine(ink, p - Offset(0f, r), p + Offset(0f, r), 1.2f * density, StrokeCap.Round)
    }
}

/** Percikan dan serpihan yang terlempar saat kartunya terbuka, lalu jatuh. [x] = detik sejak meletup. */
private fun DrawScope.sparks(x: Float, c: Offset) {
    if (x < 0f || x > 1.9f) return
    for (i in 0 until 54) {
        val life = 1.0f + i % 6 * .16f; val p = x / life
        if (p >= 1f) continue
        val a = i * 2.39996f; val dir = Offset(cos(a), sin(a) * .9f)
        val go = (120f + i * 37 % 150) * (1f - exp(-3.4f * x)) * density
        val at = c + dir * (54f * density + go) + Offset(0f, 95f * x * x * density)
        val ink = Bits[i % Bits.size].copy(alpha = (1f - p * p).coerceIn(0f, 1f))
        when (i % 3) {
            0 -> drawLine(ink, at, at - dir * (16f * (1f - p) * density), 2.4f * density, StrokeCap.Round)
            1 -> rotate(i * 40f + x * 420f, at) { drawRect(ink, at - Offset(3f, 1.8f) * density, Size(6f * density, 3.6f * density)) }
            else -> drawCircle(ink, (1.4f + i % 4 * .6f) * density, at)
        }
    }
}
