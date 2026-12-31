package com.ninonime.app.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.GachaDeck
import com.ninonime.app.data.GachaMotion
import com.ninonime.app.ui.theme.Nn
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/** BACK = menunggu, SPIN = dikocok, PICK = satu kartu diambil, REVEAL = terbuka (dan tetap terbuka). */
internal enum class GachaScene { BACK, SPIN, PICK, REVEAL }

/**
 * Susunan lima kartu untuk satu adegan. [from] = tempat tiap kartu di kipas saat pengambilan, [to] = tempat diamnya, [hero] = kartu yang terbuka.
 * Kocokannya mengikuti [deck]; [open] = kartu tengahnya masih terbuka saat mulai, [stop] = langkah terakhirnya, [take] = cara
 * mengambilnya, [dir] dan [flip] = arah memutar dan berbaliknya.
 */
internal class GachaHand(
    val scene: GachaScene, val at: Float, val to: IntArray, val hero: Int = to.indexOf(GachaMotion.MID), val from: IntArray = to,
    val deck: GachaDeck? = null, val open: Boolean = false, val stop: Int = Int.MAX_VALUE,
    val take: GachaMotion.Take = GachaMotion.Take.UP, val flip: Float = 1f, val dir: Int = 1,
) {
    fun pose(id: Int, t: Float): GachaMotion.Pose {
        val a = (t - at).coerceAtLeast(0f)
        return when (scene) {
            GachaScene.BACK -> GachaMotion.idle(to[id], t)
            GachaScene.SPIN -> deck?.let { GachaMotion.shuffle(it, id, to[id], a, open, stop) } ?: GachaMotion.idle(to[id], t)
            GachaScene.PICK -> GachaMotion.pick(from[id], to[id], from[hero], take, a, dir)
            GachaScene.REVEAL -> GachaMotion.reveal(to[id], a, t, flip)
        }
    }
    fun stopAt(n: Int) = GachaHand(scene, at, to, hero, from, deck, open, n, take, flip, dir)
}

private val CardShape = RoundedCornerShape(14.dp)
private val Gold = Color(0xFFFFD36B)
private val Bits = listOf(Gold, Color.White, Color(0xFFFF6B70), Color(0xFFFFB03A), Color(0xFF8FD3FF))

/**
 * Panggung Gacha: lima kartu, sinar, gelombang, dan percikan. Letak kartunya dihitung [GachaMotion] dari [clock] (detik), yang hanya dibaca saat
 * menata dan menggambar, jadi animasinya tidak menyusun ulang tampilan. [faces] = isi tiap kartu.
 */
@Composable
internal fun <T : Any> GachaStage(
    hand: GachaHand, clock: () -> Float, faces: List<T?>, art: @Composable (T, Modifier) -> Unit, tap: String, onTap: (() -> Unit)?, modifier: Modifier = Modifier,
) {
    val scene = hand.scene; val at = hand.at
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
                val beat = .5f + .5f * sin(t * if (scene == GachaScene.SPIN || scene == GachaScene.PICK) 2.6f else 1.6f)
                drawCircle(warm, size.height * .78f, c, when (scene) { GachaScene.SPIN, GachaScene.PICK -> .50f + .14f * beat; GachaScene.REVEAL -> .28f; else -> .30f + .08f * beat })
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
        for (id in 0 until GachaMotion.CARDS) StageCard(id, hand, clock, faces.getOrNull(id), art)
        // sentuhannya di tengah panggung, tidak ikut bergerak bersama kartunya
        Box(Modifier.zIndex(20f).size(150.dp, 225.dp).clickable(remember { MutableInteractionSource() }, null, enabled = onTap != null) { onTap?.invoke() }.semantics { contentDescription = tap })
    }
}

@Composable
private fun <T : Any> StageCard(id: Int, hand: GachaHand, clock: () -> Float, item: T?, art: @Composable (T, Modifier) -> Unit) {
    val hero = hand.scene == GachaScene.REVEAL && id == hand.hero
    Box(
        // tumpukannya (z) berganti selama dikocok, jadi ikut dihitung saat menempatkan
        Modifier.size(150.dp, 225.dp).layout { m, c ->
            val p = m.measure(c)
            layout(p.width, p.height) {
                p.placeWithLayer(0, 0, hand.pose(id, clock()).z) {
                    val a = hand.pose(id, clock())
                    translationX = a.x * density; translationY = a.y * density; rotationZ = a.rot; scaleX = a.scale; scaleY = a.scale
                }
            }
        },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { val d = hand.pose(id, clock()).turn; rotationY = d; cameraDistance = 14f * density; alpha = if (GachaMotion.front(d)) 0f else 1f }) {
            Box(
                Modifier.fillMaxSize().clip(CardShape).background(Brush.linearGradient(listOf(Color(0xFF2B3850), Color(0xFF131B2A), Color(0xFF222D42))))
                    .border(1.5.dp, Brush.linearGradient(listOf(Gold.copy(alpha = .9f), Color.White.copy(alpha = .25f), Gold.copy(alpha = .6f))), CardShape)
                    .drawWithContent { drawContent(); if (hand.scene == GachaScene.BACK) sheen(GachaMotion.idleShine(clock()), .30f); shade(hand.pose(id, clock()).dim) },
                contentAlignment = Alignment.Center,
            ) {
                Box(Modifier.fillMaxSize().padding(9.dp).border(1.dp, Gold.copy(alpha = .22f), RoundedCornerShape(9.dp)))
                Text("?", color = Color.White, fontSize = 60.sp, fontWeight = FontWeight.ExtraBold)
            }
        }
        if (item != null) Box(Modifier.fillMaxSize().graphicsLayer { val d = hand.pose(id, clock()).turn; rotationY = d - 180f; cameraDistance = 14f * density; alpha = if (GachaMotion.front(d)) 1f else 0f }) {
            Box(
                Modifier.fillMaxSize().clip(CardShape).background(Nn.S2)
                    .drawWithContent {
                        drawContent()
                        if (hero) { val a = clock() - hand.at; sheen(GachaMotion.shine(a), .55f); val f = GachaMotion.flash(a); if (f > .01f) drawRect(Color.White, alpha = f * .9f) }
                        else shade(hand.pose(id, clock()).dim)
                    }
                    .then(if (hero) Modifier.border(2.dp, Brush.linearGradient(listOf(Gold, Color.White, Gold, Color(0xFFFF9F45))), CardShape) else Modifier.border(1.dp, Color.White.copy(alpha = .16f), CardShape)),
            ) { art(item, Modifier.fillMaxSize()) }
        }
    }
}

private fun DrawScope.shade(dim: Float) { if (dim > .01f) drawRect(Color(0xFF0B1018), alpha = dim) }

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
