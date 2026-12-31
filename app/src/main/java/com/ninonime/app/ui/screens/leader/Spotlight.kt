package com.ninonime.app.ui.screens.leader

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.dp
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.rememberFxTick

/** Cahaya kebiruan dari tepi atas halaman, melebur sebelum daftarnya. */
internal val STAGE_GLOW = Brush.verticalGradient(0f to Color(0xFF3DD6EE).copy(alpha = .20f), .55f to Color(0xFF3DD6EE).copy(alpha = .07f), 1f to Color.Transparent)

private class Rise(val x: Float, val phase: Float, val speed: Float, val r: Float, val color: Color)
private val RISERS = listOf(
    Rise(.50f, .00f, .13f, 2.4f, Color.White), Rise(.42f, .18f, .10f, 1.8f, Color(0xFF7DE8F5)), Rise(.58f, .36f, .12f, 2.0f, Color(0xFFFFE08A)),
    Rise(.34f, .55f, .09f, 1.6f, Color.White), Rise(.66f, .72f, .11f, 2.2f, Color(0xFF7DE8F5)), Rise(.47f, .85f, .14f, 1.5f, Color(0xFFFFE08A)),
    Rise(.26f, .08f, .08f, 1.7f, Color(0xFF7DE8F5)), Rise(.74f, .28f, .09f, 1.9f, Color.White), Rise(.54f, .62f, .10f, 1.4f, Color.White),
    Rise(.16f, .45f, .07f, 1.5f, Color(0xFFFFE08A)), Rise(.84f, .66f, .08f, 1.6f, Color(0xFF7DE8F5)), Rise(.38f, .92f, .12f, 1.8f, Color.White),
)

/**
 * Latar panggung: sorot cahaya dari atas tepat ke juara 1 (kerucut melebar + inti terang, bernapas pelan, dengan kolam cahaya di blok juara 1)
 * dan bintang-bintang kecil yang naik pelan lalu memudar. [t] = detik (dari jam efek bersama); 0 = diam.
 */
internal fun DrawScope.spotlight(t: Float) {
    val w = size.width; val h = size.height
    val breath = .85f + .15f * kotlin.math.sin(t * 1.6f)
    val cone = Path().apply { moveTo(w * .43f, 0f); lineTo(w * .57f, 0f); lineTo(w * .86f, h); lineTo(w * .14f, h); close() }
    drawPath(cone, Brush.verticalGradient(listOf(Color(0x4D29D3E6).copy(alpha = .30f * breath), Color(0x1A29D3E6).copy(alpha = .12f * breath), Color.Transparent), 0f, h * .92f))
    val core = Path().apply { moveTo(w * .47f, 0f); lineTo(w * .53f, 0f); lineTo(w * .62f, h * .78f); lineTo(w * .38f, h * .78f); close() }
    drawPath(core, Brush.verticalGradient(listOf(Color.White.copy(alpha = .20f * breath), Color(0xFF7DE8F5).copy(alpha = .08f * breath), Color.Transparent), 0f, h * .78f))
    val pool = Offset(w / 2, h * .42f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFF29D3E6).copy(alpha = .26f * breath), Color.Transparent), pool, w * .36f), w * .36f, pool)
    val base = Offset(w / 2, h * .94f)
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF2B33D).copy(alpha = .22f * breath), Color.Transparent), base, w * .30f), w * .30f, base)
    // bintang diam kecil (hiasan)
    val dim = Color.White.copy(alpha = .30f)
    for ((x, y, r) in listOf(Triple(.08f, .20f, 2.0f), Triple(.92f, .14f, 2.4f), Triple(.12f, .55f, 1.5f), Triple(.90f, .50f, 1.7f))) {
        val cx = w * x; val cy = h * y; val d = r.dp.toPx()
        drawLine(dim, Offset(cx - d * 2, cy), Offset(cx + d * 2, cy), d * .5f); drawLine(dim, Offset(cx, cy - d * 2), Offset(cx, cy + d * 2), d * .5f)
    }
    // bintang yang naik dari dasar ke atas, kedip halus; posisi hanya fungsi t (tanpa alokasi)
    for (p in RISERS) {
        val life = (t * p.speed + p.phase) % 1f
        val a = kotlin.math.sin(Math.PI * life).toFloat()
        val cx = w * p.x + kotlin.math.sin((life * 2f + p.phase) * Math.PI).toFloat() * w * .015f
        val cy = h * (.96f - life * .92f)
        val tw = a * (.7f + .3f * kotlin.math.sin(t * 5f + p.phase * 9f))
        val d = p.r.dp.toPx()
        drawCircle(p.color.copy(alpha = .30f * tw), d * 2.2f, Offset(cx, cy))
        drawLine(p.color.copy(alpha = .95f * tw), Offset(cx - d * 2.2f, cy), Offset(cx + d * 2.2f, cy), d * .55f)
        drawLine(p.color.copy(alpha = .95f * tw), Offset(cx, cy - d * 2.2f), Offset(cx, cy + d * 2.2f), d * .55f)
    }
}

/** Lampu [spotlight] yang bergerak dan permata gantung [hangings], memenuhi tempatnya: ujung kerucutnya tepat di tepi atas. [gems] false = tanpa permata, untuk tempat yang bagian atasnya berisi tulisan. */
@Composable
internal fun Modifier.lamp(gems: Boolean = true): Modifier {
    val tick = rememberFxTick(); val fxOn = LocalFxOn.current // satu jam efek bersama; dibaca hanya saat menggambar
    return drawBehind { val t = fxTick(tick, fxOn) * 0.04f; spotlight(t); if (gems) hangings(t) }
}
