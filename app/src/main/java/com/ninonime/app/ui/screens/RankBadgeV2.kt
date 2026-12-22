package com.ninonime.app.ui.screens

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.animateFloat
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.R
import kotlin.math.PI
import kotlin.math.sin

/**
 * Token warna & ritme animasi satu tema rank v2 (Fantasy Winged Crest). [ALL] berurutan sama dengan tangga rank di [com.ninonime.app.data.Level]
 * (indeks 0 = Peasant … 7 = Dragon Emperor), jadi indeks tema label (Style.label) bisa langsung dipakai.
 * [shimmerMs] = durasi satu putaran sapuan kilau (makin tinggi rank makin cepat); [hasBorderPulse] = border berdenyut (Paladin ke atas);
 * [halo] = cahaya tipis di luar lencana (Hero of Legend & Dragon Emperor).
 */
internal class RankTier(
    val emblemRes: Int, val wingsRes: Int, val baseRes: Int, val coreRes: Int, val motion: IconMotion,
    val bgStart: Color, val bgEnd: Color, val border1: Color, val border2: Color, val glow: Color, val textColor: Color,
    val shimmerMs: Int, val hasBorderPulse: Boolean, val halo: Float = 0f, val animated: Boolean = false, val base2Res: Int = 0, val sparks: List<Spark> = emptyList(), val runner: Boolean = false,
) {
    companion object {
        private fun c(v: Long) = Color(0xFF000000 or v)
        val ALL: List<RankTier> = listOf(
            RankTier(R.drawable.ic_rank_peasant, R.drawable.ic_rank_peasant_wings, R.drawable.ic_rank_peasant_base, R.drawable.ic_rank_peasant_core,
                IconMotion(wingBob = -1.2f, wingBobMs = 3200, coreRot = 5f, coreRotMs = 2800, coreRotPivotY = 32.5f), c(0x3A3735), c(0x1D1C1B), c(0xCBD5E1), c(0x6B7280), c(0x94A3B8), c(0xF1F5F9), 4800, false),
            RankTier(R.drawable.ic_rank_apprentice, R.drawable.ic_rank_apprentice_wings, R.drawable.ic_rank_apprentice_base, R.drawable.ic_rank_apprentice_core,
                IconMotion(wingDeg = 3f, wingMs = 3000, wingPivotL = 19f, wingPivotR = 29f, wingPivotY = 25f, coreFloat = -2.2f, coreFloatMs = 2400), c(0x0D3B32), c(0x0A1F22), c(0x6EE7B7), c(0x059669), c(0x34D399), c(0xECFDF5), 4400, false),
            RankTier(R.drawable.ic_rank_adventure, R.drawable.ic_rank_adventure_wings, R.drawable.ic_rank_adventure_base, R.drawable.ic_rank_adventure_core,
                IconMotion(wingDeg = 3.5f, wingMs = 2800, wingPivotL = 19f, wingPivotR = 29f, needle = Keys(listOf(0f, -18f, 14f, -5f, 0f, 0f), listOf(0f, .18f, .36f, .48f, .56f, 1f), 3600)), c(0x0D3252), c(0x0A192B), c(0x7DD3FC), c(0x0284C7), c(0x38BDF8), c(0xF0F9FF), 4000, false),
            RankTier(R.drawable.ic_rank_fighter, R.drawable.ic_rank_fighter_wings, R.drawable.ic_rank_fighter_base, R.drawable.ic_rank_fighter_core,
                IconMotion(wingDeg = 4f, wingMs = 2400, wingPivotL = 19f, wingPivotR = 29f, clash = Keys(listOf(0f, -6f, 3f, 0f, 0f), listOf(0f, .12f, .22f, .30f, 1f), 3000)), c(0x4B1320), c(0x210A11), c(0xFDA4AF), c(0xE0242B), c(0xFB7185), c(0xFFF1F2), 3600, false, base2Res = R.drawable.ic_rank_fighter_base2),
            RankTier(R.drawable.ic_rank_paladin, R.drawable.ic_rank_paladin_wings, R.drawable.ic_rank_paladin_base, R.drawable.ic_rank_paladin_core,
                IconMotion(wingDeg = 4.5f, wingMs = 2600, scaleMin = .94f, scaleMax = 1.08f, scaleMs = 2000), c(0x4E3411), c(0x24180B), c(0xFEF08A), c(0xD97706), c(0xF2B33D), c(0xFFFBEB), 3400, true, animated = true, sparks = PALADIN_SPARKS),
            RankTier(R.drawable.ic_rank_archmage, R.drawable.ic_rank_archmage_wings, R.drawable.ic_rank_archmage_base, R.drawable.ic_rank_archmage_core,
                IconMotion(wingDeg = 5f, wingMs = 2400, floatFrom = -1.3f, floatTo = 1.3f, floatMs = 2600, coreRot = 10f, coreRotMs = 3000, alphaMin = .6f, alphaMs = 1400), c(0x36185C), c(0x180C2B), c(0xE9D5FF), c(0x9333EA), c(0xC084FC), c(0xFAF5FF), 3100, true, animated = true, sparks = ARCHMAGE_SPARKS),
            RankTier(R.drawable.ic_rank_hero_of_legend, R.drawable.ic_rank_hero_of_legend_wings, R.drawable.ic_rank_hero_of_legend_base, R.drawable.ic_rank_hero_of_legend_core,
                IconMotion(wingDeg = 5.5f, wingMs = 2200, floatFrom = -1.2f, floatTo = .8f, floatMs = 2200, alphaMin = .7f, alphaMs = 1400), c(0x58240D), c(0x25100C), c(0xFEF08A), c(0xEA580C), c(0xF59E0B), c(0xFEFCE8), 2800, true, halo = .26f, animated = true, sparks = HERO_SPARKS, runner = true),
            RankTier(R.drawable.ic_rank_dragon_emperor, R.drawable.ic_rank_dragon_emperor_wings, R.drawable.ic_rank_dragon_emperor_base, R.drawable.ic_rank_dragon_emperor_core,
                IconMotion(wingDeg = 7f, wingMs = 2000, beat = Keys(listOf(1f, 1.10f, 1f, 1.08f, 1f, 1f), listOf(0f, .12f, .24f, .36f, .50f, 1f), 2000), alphaMin = .6f, alphaMs = 1100), c(0x3D1559), c(0x1F0D2E), c(0xFDE047), c(0xA855F7), c(0xC084FC), c(0xFFFBEB), 2500, true, halo = .4f, animated = true, sparks = DRAGON_SPARKS, runner = true),
        )
    }
}

/**
 * Lencana rank v2: pil double-bevel (border gradasi + bevel dalam) berisi emblem sayap + nama rank, ala tag Discord.
 *  • sapuan kilau diagonal ke semua rank (jeda diam di antara sapuan),
 *  • border bernapas (alpha berdenyut) untuk Paladin ke atas, plus halo tipis di Hero of Legend & Dragon Emperor.
 * [animate] hanya berefek di rank dengan [RankTier.animated] (Archmage). [animate] = false menggambar versi diam (tanpa transisi tak hingga sama sekali) supaya daftar yang digulir tetap ringan.
 * Seluruh animasi dibaca di fase gambar saja, jadi tidak ada recompose per frame.
 */
@Composable
internal fun RankBadgeV2(tier: RankTier, label: String, modifier: Modifier = Modifier, height: Dp = 26.dp, animate: Boolean = true, sub: String? = null) {
    if (animate && (tier.animated || tier.sparks.isNotEmpty())) { // garis kilau berjalan + border bernapas + partikel khas di Paladin ke atas; emblem semua rank bergerak sendiri
        val tr = rememberInfiniteTransition(label = "rankBadge")
        val spark = if (tier.sparks.isNotEmpty()) tr.animateFloat(
            0f, 1f, infiniteRepeatable(tween(SPARK_CYCLE_MS, easing = LinearEasing)), "sparkles",
        ) else null
        val shimmer = if (!tier.animated) null else tr.animateFloat(
            initialValue = -0.6f, targetValue = 2.4f, // > 1 = jeda alami di antara dua sapuan
            animationSpec = infiniteRepeatable(tween(tier.shimmerMs, easing = LinearEasing), RepeatMode.Restart), label = "shimmer",
        )
        val pulse = if (!tier.animated) null else tr.animateFloat(
            initialValue = 0.72f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(2400, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "borderPulse",
        )
        RankBadgeBody(tier, label, sub, modifier, height, shimmer, pulse, true, spark)
    } else RankBadgeBody(tier, label, sub, modifier, height, null, null, animate, null)
}

private val STATIC_ALPHA = 0.92f

@Composable
private fun RankBadgeBody(tier: RankTier, label: String, sub: String?, modifier: Modifier, height: Dp, shimmer: State<Float>?, pulse: State<Float>?, animateIcon: Boolean, spark: State<Float>?) {
    val shape = CircleShape
    val bg = remember(tier) { Brush.horizontalGradient(listOf(tier.bgStart, tier.bgEnd)) }
    val gloss = remember { Brush.verticalGradient(listOf(Color.White.copy(alpha = .16f), Color.White.copy(alpha = .02f), Color.Black.copy(alpha = .16f))) }
    Box(
        modifier
            .height(height)
            .drawBehind {
                // halo tipis di luar pil (Hero of Legend & Dragon Emperor); denyutnya mengikuti border
                if (tier.halo > 0f) {
                    val a = tier.halo * (if (pulse != null) pulse.value else STATIC_ALPHA)
                    val grow = size.height * .14f
                    drawRoundRect(
                        Brush.radialGradient(listOf(tier.glow.copy(alpha = a), Color.Transparent), center = center, radius = size.width * .62f),
                        topLeft = Offset(-grow, -grow), size = Size(size.width + grow * 2, size.height + grow * 2), cornerRadius = CornerRadius(size.height / 2 + grow),
                    )
                }
            }
            .clip(shape)
            .background(bg)
            .drawWithContent {
                drawRect(gloss)
                if (spark != null && tier.halo > 0f) { // cahaya hangat bernapas dari dasar pil (Hero & Dragon)
                    val br = .65f + .35f * sin(2.0 * PI * spark.value * 2.0).toFloat()
                    drawRect(Brush.verticalGradient(.35f to Color.Transparent, 1f to tier.glow.copy(alpha = .30f * br)))
                }
                if (spark != null) drawSparkles(tier.sparks, tier.glow, spark.value) // di belakang emblem & teks
                drawContent()
                val alpha = if (tier.hasBorderPulse && pulse != null) pulse.value else STATIC_ALPHA
                // border luar (gradasi 1,4dp) + bevel dalam tipis (0,75dp, alpha .35)
                val bw = 1.4.dp.toPx(); val ib = .75.dp.toPx()
                val r = size.height / 2
                drawRoundRect(
                    Brush.horizontalGradient(listOf(tier.border1.copy(alpha = alpha), tier.border2.copy(alpha = alpha), tier.border1.copy(alpha = alpha))),
                    topLeft = Offset(bw / 2, bw / 2), size = Size(size.width - bw, size.height - bw), cornerRadius = CornerRadius(r - bw / 2), style = Stroke(bw),
                )
                drawRoundRect(
                    tier.border1.copy(alpha = .35f),
                    topLeft = Offset(bw + ib / 2, bw + ib / 2), size = Size(size.width - 2 * bw - ib, size.height - 2 * bw - ib), cornerRadius = CornerRadius(r - bw - ib / 2), style = Stroke(ib),
                )
                // titik cahaya yang mengorbit border (Hero & Dragon): busur terang berjalan mengelilingi pil, memudar di ujung putaran
                if (tier.runner && spark != null) {
                    val ph = (spark.value * 2f) % 1f; val wd = .09f
                    val c = wd + ph * (1f - 2f * wd)
                    val env = sin(PI * ph).toFloat()
                    drawRoundRect(
                        Brush.sweepGradient(
                            0f to Color.Transparent, (c - wd) to Color.Transparent, c to Color.White.copy(alpha = .95f * env),
                            (c + wd) to Color.Transparent, 1f to Color.Transparent, center = center,
                        ),
                        topLeft = Offset(bw / 2, bw / 2), size = Size(size.width - bw, size.height - bw), cornerRadius = CornerRadius(r - bw / 2), style = Stroke(bw * 1.15f),
                    )
                }
                // sapuan kilau diagonal (meniru pil tier di video referensi): pita lembut lebar + garis tepi tajam di depannya,
                // dan border ikut menyala putih (terutama sisi bawah) di bagian yang sedang dilewati pita
                val p = shimmer?.value
                if (p != null && p in -0.5f..1.5f) {
                    val x = size.width * p; val band = size.width * 0.42f; val slant = size.height * .55f
                    val sA = Offset(x - band, size.height / 2 + slant); val sB = Offset(x, size.height / 2 - slant)
                    drawRect(
                        Brush.linearGradient(
                            0f to Color.Transparent, .55f to tier.glow.copy(alpha = .16f), .9f to Color.White.copy(alpha = .30f),
                            .94f to Color.White.copy(alpha = .62f), .96f to Color.White.copy(alpha = .10f), 1f to Color.Transparent,
                            start = sA, end = sB,
                        ),
                    )
                    drawRoundRect(
                        Brush.linearGradient(
                            0f to Color.Transparent, .8f to Color.White.copy(alpha = .25f), .94f to Color.White.copy(alpha = .95f), 1f to Color.Transparent,
                            start = sA, end = sB,
                        ),
                        topLeft = Offset(bw / 2, bw / 2), size = Size(size.width - bw, size.height - bw), cornerRadius = CornerRadius(r - bw / 2), style = Stroke(bw),
                    )
                }
            }
            .padding(start = height * .23f, end = height * .38f),
        contentAlignment = Alignment.Center,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(height * .19f)) {
            AnimatedRankEmblem(tier, animateIcon, Modifier.size(height * .73f), label)
            Text(
                label, color = tier.textColor, fontSize = (height.value * .385f).sp, fontWeight = FontWeight.ExtraBold,
                letterSpacing = (height.value * .023f).sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            )
            if (sub != null) Text( // level: lebih redup supaya nama rank tetap jadi fokus
                sub, color = tier.textColor.copy(alpha = .72f), fontSize = (height.value * .385f).sp, fontWeight = FontWeight.Bold,
                maxLines = 1, softWrap = false, overflow = TextOverflow.Clip,
            )
        }
    }
}

/** Hanya emblem rank (tanpa pil/teks), dipakai di daftar chat/diskusi supaya ringkas; [animate] menggerakkan emblem (di chat hanya Dragon Emperor). */
@Composable
internal fun RankEmblem(tierIdx: Int, rank: String, modifier: Modifier = Modifier, size: Dp = 20.dp, animate: Boolean = false) {
    AnimatedRankEmblem(RankTier.ALL[tierIdx.coerceIn(0, RankTier.ALL.size - 1)], animate && LocalFxOn.current.value, modifier.size(size), rank)
}

internal const val SPARK_CYCLE_MS = 7000

/**
 * Satu partikel: [x] posisi horizontal (0..1 lebar), [phase] geseran waktu, [speed] putaran per siklus (bulat supaya mulus berulang),
 * [r] jari-jari relatif tinggi pil, [kind] jenisnya, [tint] warna khusus (null = warna glow rank).
 */
internal class Spark(val x: Float, val phase: Float, val speed: Int, val r: Float, val kind: Int, val tint: Color? = null, val y: Float = 0f)

internal const val STAR = 0   // bintang kecil berkedip
internal const val BUBBLE = 1 // gelembung berongga
internal const val MOTE = 2   // titik cahaya lembut
internal const val EMBER = 3  // bara: naik cepat dengan ekor tipis
internal const val TWINKLE = 4 // bintang diam di posisi tetap ([Spark.y]) yang berkedip, mis. di sekitar emblem
internal const val WIND = 5   // garis angin: goresan tipis melintas mendatar di tinggi [Spark.y]
internal const val METEOR = 6 // bintang jatuh diagonal (dari kanan-atas ke kiri-bawah) dengan ekor; [Spark.x] = awal horizontal, [Spark.y] = awal vertikal
internal const val LEAF = 7   // daun/serpih kecil yang melayang miring

internal val RANK_GOLD = Color(0xFFFDE047)

// Tiap rank punya karakter partikel sendiri:
// Paladin = debu cahaya suci (titik lembut + bintang kecil, lambat), Archmage = bintang & gelembung arkana,
// Hero of Legend = bara api naik cepat, Dragon Emperor = bintang emas besar + gelembung ungu.
internal val PALADIN_SPARKS = listOf(
    Spark(.44f, .00f, 1, .055f, MOTE), Spark(.66f, .40f, 1, .075f, STAR), Spark(.84f, .75f, 1, .045f, MOTE),
)
internal val ARCHMAGE_SPARKS = listOf(
    Spark(.40f, .00f, 1, .075f, STAR), Spark(.60f, .35f, 2, .060f, BUBBLE), Spark(.78f, .65f, 1, .070f, STAR), Spark(.88f, .15f, 2, .050f, BUBBLE),
)
internal val HERO_SPARKS = listOf(
    Spark(.36f, .00f, 3, .045f, EMBER), Spark(.46f, .20f, 2, .055f, EMBER), Spark(.56f, .45f, 3, .040f, EMBER),
    Spark(.66f, .65f, 2, .050f, EMBER), Spark(.76f, .85f, 3, .045f, EMBER), Spark(.88f, .30f, 2, .040f, EMBER),
    Spark(.50f, .70f, 1, .070f, STAR), Spark(.82f, .10f, 1, .065f, STAR),
    Spark(.10f, .00f, 1, .060f, TWINKLE, y = .20f), Spark(.17f, .50f, 1, .045f, TWINKLE, y = .80f),
)
internal val DRAGON_SPARKS = listOf(
    Spark(.34f, .00f, 1, .090f, STAR, RANK_GOLD), Spark(.52f, .25f, 1, .100f, STAR, RANK_GOLD), Spark(.70f, .50f, 1, .095f, STAR, RANK_GOLD), Spark(.86f, .75f, 1, .085f, STAR, RANK_GOLD),
    Spark(.44f, .10f, 2, .055f, BUBBLE), Spark(.62f, .55f, 2, .050f, BUBBLE), Spark(.78f, .85f, 2, .055f, BUBBLE),
    Spark(.40f, .60f, 3, .040f, EMBER, RANK_GOLD), Spark(.58f, .90f, 3, .040f, EMBER, RANK_GOLD), Spark(.92f, .40f, 3, .040f, EMBER, RANK_GOLD),
    Spark(.10f, .00f, 1, .065f, TWINKLE, RANK_GOLD, y = .22f), Spark(.17f, .50f, 1, .050f, TWINKLE, y = .78f),
)

/**
 * Menggambar partikel rank ini yang naik pelan di dalam pil lalu memudar. Posisi tiap partikel hanya fungsi [t] (0..1),
 * tanpa alokasi, dan dipotong oleh bentuk pil.
 */
internal fun DrawScope.drawSparkles(sparks: List<Spark>, glow: Color, t: Float) {
    val h = size.height
    for (p in sparks) {
        if (p.kind == TWINKLE) { // diam di tempat, berkedip lembut (di sekitar emblem)
            val tw = sin(2.0 * PI * (t * p.speed + p.phase)).toFloat().coerceAtLeast(0f).let { it * it }
            val tx = size.width * p.x; val ty = h * p.y; val tr = h * p.r; val tt = p.tint ?: glow
            drawCircle(tt.copy(alpha = .5f * tw), tr * 1.6f, Offset(tx, ty))
            drawLine(Color.White.copy(alpha = .95f * tw), Offset(tx - tr * 2.4f, ty), Offset(tx + tr * 2.4f, ty), strokeWidth = tr * .55f, cap = StrokeCap.Round)
            drawLine(Color.White.copy(alpha = .95f * tw), Offset(tx, ty - tr * 2.4f), Offset(tx, ty + tr * 2.4f), strokeWidth = tr * .55f, cap = StrokeCap.Round)
            continue
        }
        val life = (t * p.speed + p.phase) % 1f
        val a = sin(PI * life).toFloat()
        when (p.kind) {
            WIND -> { // goresan angin mendatar
                val wx = size.width * (life * 1.5f - .25f); val wy = h * p.y; val len = h * p.r * 9f
                val c = (p.tint ?: glow).copy(alpha = .55f * a)
                drawLine(c, Offset(wx - len, wy), Offset(wx, wy), strokeWidth = h * .04f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = .5f * a), Offset(wx - len * .45f, wy), Offset(wx, wy), strokeWidth = h * .022f, cap = StrokeCap.Round)
                continue
            }
            METEOR -> { // bintang jatuh diagonal kanan-atas -> kiri-bawah
                val hx = size.width * (p.x - life * .55f); val hy = h * (p.y + life * 1.1f); val tl = h * p.r * 7f
                val c = p.tint ?: glow
                drawLine(c.copy(alpha = .35f * a), Offset(hx, hy), Offset(hx + tl, hy - tl * .5f), strokeWidth = h * .075f, cap = StrokeCap.Round)
                drawLine(Color.White.copy(alpha = .8f * a), Offset(hx, hy), Offset(hx + tl * .7f, hy - tl * .35f), strokeWidth = h * .03f, cap = StrokeCap.Round)
                drawCircle(Color.White.copy(alpha = .95f * a), h * .05f, Offset(hx, hy))
                continue
            }
            LEAF -> { // serpih/daun melayang miring
                val lx = size.width * (p.x + life * .3f); val ly = h * (.25f + .5f * life)
                rotate(-25f + 50f * life, Offset(lx, ly)) {
                    drawOval((p.tint ?: glow).copy(alpha = .75f * a), Offset(lx - h * p.r * 1.6f, ly - h * p.r * .7f), Size(h * p.r * 3.2f, h * p.r * 1.4f))
                }
                continue
            }
        }
        val cx = size.width * p.x + sin((life * 2f + p.phase) * PI).toFloat() * h * .07f
        val cy = h * (1.08f - life * 1.16f)
        val r = h * p.r
        val tint = p.tint ?: glow
        when (p.kind) {
            STAR -> {
                val tw = a * (.65f + .35f * sin((t * 6f * p.speed + p.phase * 5f) * PI).toFloat())
                val c = Color.White.copy(alpha = .9f * tw)
                val st = r * 0.55f
                drawCircle(tint.copy(alpha = .55f * tw), r * 1.5f, Offset(cx, cy))
                drawLine(c, Offset(cx - r * 2.2f, cy), Offset(cx + r * 2.2f, cy), strokeWidth = st, cap = StrokeCap.Round)
                drawLine(c, Offset(cx, cy - r * 2.2f), Offset(cx, cy + r * 2.2f), strokeWidth = st, cap = StrokeCap.Round)
            }
            BUBBLE -> {
                drawCircle(tint.copy(alpha = .22f * a), r * 1.6f, Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = .75f * a), r * 1.6f, Offset(cx, cy), style = Stroke(h * .028f))
                drawCircle(Color.White.copy(alpha = .9f * a), r * .45f, Offset(cx - r * .55f, cy - r * .55f))
            }
            MOTE -> {
                drawCircle(tint.copy(alpha = .35f * a), r * 2.4f, Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = .9f * a), r * .8f, Offset(cx, cy))
            }
            else -> { // EMBER
                drawLine(tint.copy(alpha = .55f * a), Offset(cx, cy), Offset(cx - r * .6f, cy + r * 4.2f), strokeWidth = r * .8f, cap = StrokeCap.Round)
                drawCircle(tint.copy(alpha = .45f * a), r * 2f, Offset(cx, cy))
                drawCircle(Color.White.copy(alpha = .95f * a), r * .75f, Offset(cx, cy))
            }
        }
    }
}
