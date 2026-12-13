package com.ninonime.app.ui.screens

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import kotlin.math.PI
import kotlin.math.sin

/**
 * Bingkai rank v3 (ornate RPG): bingkai vektor `bg_rank_frame_*` (tinggi alami 60 satuan, badan dalam y 17,5–44,5) yang MELEBAR mengikuti teks
 * dengan teknik regang-bagian (bagian ornamen/ujung tetap, hanya rentang [stretch] yang diregangkan). Tumpukan gambar:
 * bingkai → efek latar (aura / sinar / api / petir, layer `fx_rank_*`) → kilau diagonal → partikel → emblem + teks → efek luar (meteor, gem naga).
 * Seluruh animasi memakai SATU transisi tak hingga dan hanya dibaca di fase gambar (tanpa recompose per frame).
 */
internal class FrameSpec(
    val frame: Int, val w: Float, val stretch: List<Pair<Float, Float>>, val xl: Float, val xr: Float,
    val aura: Int = 0, val rays: Int = 0, val boltTop: Int = 0, val boltBottom: Int = 0, val flameUp: Int = 0, val flameDown: Int = 0,
    val sparks: List<Spark> = emptyList(), val shimmerN: Int = 2, val glow: Color = Color.White,
) {
    /** segmen (awal, akhir, faktor-regang-relatif) dalam satuan frame; faktor 0 = tetap, 1 = ikut meregang. */
    val segs: List<Triple<Float, Float, Boolean>> = buildList {
        var p = 0f
        for ((a, b) in stretch) { if (a > p) add(Triple(p, a, false)); add(Triple(a, b, true)); p = b }
        add(Triple(p, w, false))
    }
    val stretchLen = stretch.sumOf { (a, b) -> (b - a).toDouble() }.toFloat()
}

private const val BODY_T = 17.5f
private const val BODY_B = 44.5f
private const val FR_H = 60f

private fun gold(a: Float = 1f) = Color(0xFFFDE047).copy(alpha = a)
private val RED = Color(0xFFF87171)
private val GREEN = Color(0xFF6EE7B7)
private val CYAN = Color(0xFF67E8F9)
private val VIOLET = Color(0xFFC084FC)
private val MAGENTA = Color(0xFFF0ABFC)

internal val FRAMES: List<FrameSpec> = listOf(
    FrameSpec(R.drawable.bg_rank_frame_peasant, 135f, listOf(45f to 90f), 14.2f, 120.8f, shimmerN = 2, glow = Color(0xFF94A3B8),
        sparks = listOf(Spark(0f, 0f, 1, .05f, WIND, y = .32f), Spark(0f, .5f, 1, .04f, WIND, y = .70f), Spark(.45f, .2f, 1, .04f, MOTE), Spark(.75f, .7f, 1, .04f, MOTE))),
    FrameSpec(R.drawable.bg_rank_frame_apprentice, 155f, listOf(50f to 72f, 92f to 118f), 16.2f, 138.8f, aura = R.drawable.fx_rank_apprentice_aura, shimmerN = 2, glow = GREEN,
        sparks = listOf(Spark(.20f, .0f, 1, .05f, LEAF, GREEN), Spark(.50f, .4f, 1, .045f, LEAF, Color(0xFF34D399)), Spark(.72f, .75f, 1, .05f, LEAF, GREEN), Spark(.62f, .1f, 1, .05f, STAR, GREEN))),
    FrameSpec(R.drawable.bg_rank_frame_adventure, 159f, listOf(50f to 70f, 92f to 112f), 17.5f, 141.5f, aura = R.drawable.fx_rank_adventure_aura, shimmerN = 3, glow = Color(0xFF38BDF8),
        sparks = listOf(Spark(0f, .0f, 1, .045f, WIND, y = .30f), Spark(0f, .55f, 1, .04f, WIND, y = .72f), Spark(.38f, .3f, 1, .055f, STAR), Spark(.70f, .8f, 1, .05f, STAR))),
    FrameSpec(R.drawable.bg_rank_frame_fighter, 142f, listOf(38f to 56f, 86f to 104f), 17.4f, 122.6f, aura = R.drawable.fx_rank_fighter_aura, shimmerN = 3, glow = RED,
        sparks = listOf(Spark(.35f, .0f, 3, .04f, EMBER, RED), Spark(.55f, .4f, 2, .045f, EMBER, Color(0xFFFB923C)), Spark(.72f, .7f, 3, .04f, EMBER, RED))),
    FrameSpec(R.drawable.bg_rank_frame_paladin, 151f, listOf(44f to 58f, 94f to 108f), 20.5f, 126.5f, aura = R.drawable.fx_rank_paladin_aura, rays = R.drawable.fx_rank_paladin_rays, shimmerN = 3, glow = Color(0xFFF2B33D), sparks = PALADIN_SPARKS),
    FrameSpec(R.drawable.bg_rank_frame_archmage, 165f, listOf(40f to 64f, 104f to 128f), 19.2f, 143.8f, aura = R.drawable.fx_rank_archmage_aura,
        boltTop = R.drawable.fx_rank_archmage_bolt_top, boltBottom = R.drawable.fx_rank_archmage_bolt_bottom, shimmerN = 4, glow = VIOLET,
        sparks = listOf(Spark(.80f, .00f, 1, .09f, METEOR, CYAN, y = -.1f), Spark(.95f, .45f, 1, .08f, METEOR, VIOLET, y = -.2f), Spark(.60f, .75f, 1, .07f, METEOR, CYAN, y = -.1f),
            Spark(.40f, .00f, 1, .06f, STAR), Spark(.70f, .5f, 1, .06f, STAR))),
    FrameSpec(R.drawable.bg_rank_frame_hero_of_legend, 208f, listOf(56f to 88f, 132f to 152f), 25f, 181f, aura = R.drawable.fx_rank_hero_of_legend_aura,
        flameUp = R.drawable.fx_rank_hero_of_legend_flame_up, flameDown = R.drawable.fx_rank_hero_of_legend_flame_down, shimmerN = 4, glow = Color(0xFFF59E0B),
        sparks = HERO_SPARKS + listOf(Spark(.90f, .30f, 1, .09f, METEOR, gold(), y = -.2f))),
    FrameSpec(R.drawable.bg_rank_frame_dragon_emperor, 223f, listOf(60f to 88f, 144f to 164f), 25.8f, 195.2f, aura = R.drawable.fx_rank_dragon_emperor_aura,
        boltTop = R.drawable.fx_rank_dragon_emperor_bolt_top, boltBottom = R.drawable.fx_rank_dragon_emperor_bolt_bottom,
        flameUp = R.drawable.fx_rank_dragon_emperor_flame_up, flameDown = R.drawable.fx_rank_dragon_emperor_flame_down, shimmerN = 5, glow = VIOLET,
        sparks = listOf(Spark(.85f, .00f, 2, .09f, METEOR, gold(), y = -.2f), Spark(.95f, .25f, 2, .08f, METEOR, VIOLET, y = -.1f), Spark(.70f, .50f, 2, .09f, METEOR, gold(), y = -.2f),
            Spark(.60f, .75f, 2, .08f, METEOR, MAGENTA, y = -.1f), Spark(.38f, .10f, 3, .04f, EMBER, gold()), Spark(.52f, .60f, 3, .04f, EMBER, gold()),
            Spark(.12f, .0f, 1, .06f, TWINKLE, gold(), y = .25f), Spark(.88f, .5f, 1, .06f, TWINKLE, MAGENTA, y = .75f))),
)

@Composable
private fun painterOrNull(id: Int): Painter? = if (id != 0) painterResource(id) else null

/**
 * Gambar [painter] pada bingkai dengan lebar [widthU] satuan (>= lebar alami): segmen tetap 1:1, segmen regang dilebarkan. [s] = piksel per satuan.
 * Painter SELALU digambar pada ukuran alaminya (cache bitmap VectorPainter tidak berganti ukuran di tengah satu frame — dulu itu membuat
 * segmen tengah ikut menampilkan isi segmen lain, bingkai tampak terpotong); peregangan dilakukan dengan transformasi skala horizontal.
 */
private fun DrawScope.drawStretched(painter: Painter, spec: FrameSpec, widthU: Float, s: Float, alpha: Float = 1f) {
    val f = if (spec.stretchLen > 0f) 1f + (widthU - spec.w).coerceAtLeast(0f) / spec.stretchLen else 1f
    val natural = Size(spec.w * s, size.height)
    var dx = 0f
    for ((a, b, st) in spec.segs) {
        val k = if (st) f else 1f
        val x0 = dx * s; val x1 = (dx + (b - a) * k) * s
        // tumpang tindih 0,5 px supaya tidak ada garis celah di sambungan
        clipRect(left = x0 - .5f, top = -size.height, right = x1 + .5f, bottom = size.height * 2) {
            translate(left = x0) {
                scale(scaleX = k, scaleY = 1f, pivot = Offset.Zero) {
                    translate(left = -a * s) { with(painter) { draw(natural, alpha) } }
                }
            }
        }
        dx += (b - a) * k
    }
}

private fun breath(t: Float, n: Int) = .5f + .5f * sin(2.0 * PI * t * n).toFloat()
/** Kilat: sebagian besar redup, 2 kedipan cepat per putaran (periode = 12 dtk / n). */
private fun flick(t: Float, n: Int, off: Float = 0f): Float {
    val p = (t * n + off) % 1f
    return when { p < .04f -> 1f; p in .08f..0.11f -> .85f; p in .55f..0.58f -> .7f; else -> .12f }
}

@Composable
internal fun RankFrame(tierIdx: Int, label: String, modifier: Modifier = Modifier, height: Dp = 48.dp, animate: Boolean = true, sub: String? = null, emblem: Boolean = true, body: (@Composable () -> Unit)? = null) {
    val ti = tierIdx.coerceIn(0, FRAMES.size - 1)
    val spec = FRAMES[ti]; val tier = RankTier.ALL[ti]
    val u = height.value / FR_H                      // dp per satuan
    val frame = painterResource(spec.frame)
    val aura = painterOrNull(spec.aura); val rays = painterOrNull(spec.rays)
    val bt = painterOrNull(spec.boltTop); val bb = painterOrNull(spec.boltBottom)
    val fu = painterOrNull(spec.flameUp); val fd = painterOrNull(spec.flameDown)
    val tr = if (animate) rememberInfiniteTransition(label = "rankFrame") else null
    val fx: State<Float>? = tr?.animateFloat(0f, 1f, infiniteRepeatable(tween(12000, easing = LinearEasing)), "fx")
    val sp: State<Float>? = tr?.animateFloat(0f, 1f, infiniteRepeatable(tween(SPARK_CYCLE_MS, easing = LinearEasing)), "spark")
    val dragon = ti == 7
    Box(
        modifier
            .height(height)
            .widthIn(min = (spec.w * u).dp)
            .drawBehind {
                val s = size.height / FR_H
                val wu = size.width / s
                val t = fx?.value ?: 0f
                val on = fx != null
                // 1) efek latar di belakang bingkai
                if (aura != null) drawStretched(aura, spec, wu, s, if (on) .55f + .45f * breath(t, if (dragon) 6 else 4) else 1f)
                if (rays != null) drawStretched(rays, spec, wu, s, if (on) .6f + .4f * breath(t, 3) else 1f)
                if (fu != null) {
                    val ph = if (on) breath(t, 6) else .5f
                    scale(1f, .93f + .14f * ph, Offset(size.width / 2, 21f * s)) { drawStretched(fu, spec, wu, s, if (on) .8f + .2f * ph else 1f) }
                }
                if (fd != null) {
                    val ph = if (on) breath(t, 5) else .5f
                    scale(1f, .93f + .14f * ph, Offset(size.width / 2, 40f * s)) { drawStretched(fd, spec, wu, s, if (on) .8f + .2f * ph else 1f) }
                }
                // 2) bingkai
                drawStretched(frame, spec, wu, s)
                // 3) kilau + partikel di dalam badan bingkai
                val bl = spec.xl * s; val br = (wu - (spec.w - spec.xr)) * s
                val bT = BODY_T * s; val bB = BODY_B * s
                if (on) {
                    val body = Path().apply { addRoundRect(RoundRect(bl, bT, br, bB, CornerRadius(6f * s))) }
                    clipPath(body) {
                        val p = ((t * spec.shimmerN) % 1f) * 3f - .6f
                        if (p in -.5f..1.5f) {
                            val bw = br - bl; val x = bl + bw * p; val band = bw * .34f; val slant = (bB - bT) * .6f
                            drawRect(
                                Brush.linearGradient(
                                    0f to Color.Transparent, .6f to spec.glow.copy(alpha = .12f), .92f to Color.White.copy(alpha = .26f), .95f to Color.White.copy(alpha = .5f), 1f to Color.Transparent,
                                    start = Offset(x - band, (bT + bB) / 2 + slant), end = Offset(x, (bT + bB) / 2 - slant),
                                ),
                                topLeft = Offset(bl, bT), size = Size(bw, bB - bT),
                            )
                        }
                        inset(bl, bT, size.width - br, size.height - bB) { drawSparkles(spec.sparks, spec.glow, sp!!.value) }
                    }
                }
                // 4) efek luar: petir & denyut mata naga
                if (bt != null) drawStretched(bt, spec, wu, s, if (on) flick(t, if (dragon) 5 else 7) else .85f)
                if (bb != null) drawStretched(bb, spec, wu, s, if (on) flick(t, if (dragon) 4 else 6, .37f) else .85f)
                if (dragon) { // Dragon-Eye Gem: kilau berdenyut di kedua permata ujung
                    val g = if (on) .25f + .55f * breath(t, 4) else .4f
                    for (gx in floatArrayOf(24.5f * s, (wu - 24.5f) * s)) {
                        drawCircle(Brush.radialGradient(listOf(MAGENTA.copy(alpha = g), Color.Transparent), Offset(gx, 31f * s), 11f * s), 11f * s, Offset(gx, 31f * s))
                    }
                }
            }
            .padding(start = ((spec.xl + 6f) * u).dp, end = ((spec.w - spec.xr + 8f) * u).dp),
        contentAlignment = Alignment.Center,
    ) {
        // [body] != null: isi badan bingkai diganti isi sendiri (mis. strip nameplate); bingkai tetap jadi latar/ornamennya
        if (body != null) { body(); return@Box }
        val fs = (14f * u).sp
        val shadow = Shadow(Color.Black.copy(alpha = .65f), Offset(0f, 1.5f * u * 2f), 2f * u * 2f)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy((4f * u).dp)) {
            if (emblem) AnimatedRankEmblem(tier, animate, Modifier.size((24f * u).dp), label)
            Text(
                label.uppercase(), color = tier.textColor, fontWeight = FontWeight.ExtraBold, fontSize = fs, letterSpacing = (.6f * u).sp,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, style = TextStyle(shadow = shadow),
            )
            if (sub != null) Text(
                sub, color = tier.textColor.copy(alpha = .72f), fontWeight = FontWeight.Bold, fontSize = fs,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip, style = TextStyle(shadow = shadow),
            )
        }
    }
}
