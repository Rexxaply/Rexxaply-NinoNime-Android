package com.ninonime.app.ui.screens

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State as AnimState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.painterResource

/** Easing sinus (ease-in-out sine): kecepatan berubah mulus tanpa "berhenti-lalu-tancap" di ujung ayunan, lebih halus daripada FastOutSlowIn. */
private val Sine = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)

/** Deret nilai bergaya keyframe: [v] nilai pada tiap [t] (0..1 dari [ms]); dipakai untuk gerakan yang punya jeda (jarum kompas, benturan pedang, detak naga). */
internal class Keys(val v: List<Float>, val t: List<Float>, val ms: Int)

/**
 * Gerakan khas satu emblem rank. Semua satuan posisi memakai koordinat viewBox 48×48 (diskalakan ke ukuran emblem saat digambar).
 *  • sayap: dikepakkan berlawanan arah ([wingDeg] derajat, tumpuan di [wingPivotL]/[wingPivotR]) atau digeser naik-turun ([wingBob]),
 *  • badan + inti: melayang bersama ([floatFrom]→[floatTo]); inti saja bisa melayang lagi ([coreFloat]), berputar ([coreRot]/[needle]),
 *    berdenyut skala ([scaleMin]→[scaleMax] atau [beat]) dan alpha ([alphaMin]→1),
 *  • [clash]: dua pedang (base + base2) berputar berlawanan di tengah (Fighter).
 */
internal class IconMotion(
    val wingDeg: Float = 0f, val wingMs: Int = 2400, val wingPivotL: Float = 18f, val wingPivotR: Float = 30f, val wingPivotY: Float = 24f,
    val wingBob: Float = 0f, val wingBobMs: Int = 3200,
    val floatFrom: Float = 0f, val floatTo: Float = 0f, val floatMs: Int = 2400,
    val coreFloat: Float = 0f, val coreFloatMs: Int = 2400,
    val coreRot: Float = 0f, val coreRotMs: Int = 2800, val coreRotPivotY: Float = 24f,
    val needle: Keys? = null, val clash: Keys? = null, val beat: Keys? = null,
    val scaleMin: Float = 1f, val scaleMax: Float = 1f, val scaleMs: Int = 2000,
    val alphaMin: Float = 1f, val alphaMs: Int = 1500,
)

@Composable
private fun androidx.compose.animation.core.InfiniteTransition.swing(from: Float, to: Float, ms: Int, label: String): AnimState<Float> =
    animateFloat(from, to, infiniteRepeatable(tween(ms, easing = Sine), RepeatMode.Reverse), label)

@Composable
private fun androidx.compose.animation.core.InfiniteTransition.keys(k: Keys, label: String): AnimState<Float> =
    animateFloat(
        k.v.first(), k.v.first(),
        infiniteRepeatable(keyframes {
            durationMillis = k.ms
            k.v.forEachIndexed { i, x -> x at (k.t[i] * k.ms).toInt() using Sine }
        }),
        label,
    )

/** Memutar hanya separuh kiri/kanan emblem (untuk satu sayap) di sekitar titik tumpu; [dy] menggeser dalam satuan 48 dp. */
private fun Modifier.halfLayer(left: Boolean, px: Float, py: Float, deg: () -> Float, dy: () -> Float = { 0f }): Modifier =
    graphicsLayer {
        rotationZ = deg(); translationY = dy() * size.height / 48f
        transformOrigin = TransformOrigin(px / 48f, py / 48f)
    }.drawWithContent {
        clipRect(left = if (left) 0f else size.width / 2f, right = if (left) size.width / 2f else size.width) { this@drawWithContent.drawContent() }
    }

private fun Modifier.layer(px: Float = 24f, py: Float = 24f, block: androidx.compose.ui.graphics.GraphicsLayerScope.() -> Unit): Modifier =
    graphicsLayer { transformOrigin = TransformOrigin(px / 48f, py / 48f); block() }

/**
 * Emblem rank berlapis: sayap, badan, inti ditumpuk dan digerakkan terpisah sesuai [RankTier.motion].
 * [animate] = false memakai drawable gabungan statis (tanpa transisi). Nilai animasi hanya dibaca di fase gambar (graphicsLayer),
 * jadi tidak ada recompose per frame.
 */
@Composable
internal fun AnimatedRankEmblem(tier: RankTier, animate: Boolean, modifier: Modifier = Modifier, description: String? = null) {
    if (!animate) {
        Image(painterResource(tier.emblemRes), description, modifier)
        return
    }
    val m = tier.motion
    val tr = rememberInfiniteTransition(label = "rankEmblem")
    val wing = if (m.wingDeg != 0f) tr.swing(-1f, 1f, m.wingMs, "wing") else null
    val bob = if (m.wingBob != 0f) tr.swing(0f, 1f, m.wingBobMs, "wingBob") else null
    val flt = if (m.floatFrom != m.floatTo) tr.swing(0f, 1f, m.floatMs, "float") else null
    val cflt = if (m.coreFloat != 0f) tr.swing(0f, 1f, m.coreFloatMs, "coreFloat") else null
    val rot = if (m.coreRot != 0f) tr.swing(-1f, 1f, m.coreRotMs, "coreRot") else null
    val ndl = m.needle?.let { tr.keys(it, "needle") }
    val cls = m.clash?.let { tr.keys(it, "clash") }
    val bt = m.beat?.let { tr.keys(it, "beat") }
    val sc = if (m.scaleMin != m.scaleMax) tr.swing(0f, 1f, m.scaleMs, "scale") else null
    val al = if (m.alphaMin != 1f) tr.swing(0f, 1f, m.alphaMs, "alpha") else null

    fun floatY() = if (flt == null) m.floatFrom else m.floatFrom + (m.floatTo - m.floatFrom) * flt.value
    Box(modifier, contentAlignment = Alignment.Center) {
        // sayap
        val wingsPainter = painterResource(tier.wingsRes)
        if (wing != null) {
            Image(wingsPainter, null, Modifier.fillMaxSize().halfLayer(true, m.wingPivotL, m.wingPivotY, { wing.value * m.wingDeg }))
            Image(wingsPainter, null, Modifier.fillMaxSize().halfLayer(false, m.wingPivotR, m.wingPivotY, { -wing.value * m.wingDeg }))
        } else {
            Image(wingsPainter, null, Modifier.fillMaxSize().layer { translationY = (bob?.value ?: 0f) * m.wingBob * size.height / 48f })
        }
        // badan
        if (cls != null) { // Fighter: dua pedang berputar berlawanan di tengah
            Image(painterResource(tier.baseRes), null, Modifier.fillMaxSize().layer { rotationZ = cls.value })
            Image(painterResource(tier.base2Res), null, Modifier.fillMaxSize().layer { rotationZ = -cls.value })
        } else {
            Image(painterResource(tier.baseRes), null, Modifier.fillMaxSize().layer { translationY = floatY() * size.height / 48f })
        }
        // inti
        Image(
            painterResource(tier.coreRes), description,
            Modifier.fillMaxSize().layer(24f, m.coreRotPivotY) {
                translationY = (floatY() + (cflt?.value ?: 0f) * m.coreFloat) * size.height / 48f
                rotationZ = ndl?.value ?: ((rot?.value ?: 0f) * m.coreRot)
                val s = bt?.value ?: if (sc != null) m.scaleMin + (m.scaleMax - m.scaleMin) * sc.value else 1f
                scaleX = s; scaleY = s
                alpha = if (al != null) m.alphaMin + (1f - m.alphaMin) * al.value else 1f
            },
        )
    }
}
