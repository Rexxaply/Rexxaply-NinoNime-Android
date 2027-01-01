package com.ninonime.app.ui.common

import com.ninonime.app.data.Enters
import com.ninonime.app.data.CosmeticItem
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EnterFx
import com.ninonime.app.data.Entrance
import com.ninonime.app.data.EntranceGate
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.sin

/* Efek masuk Chat Publik. Berkas ini juga dipakai PC (bersama.txt), jadi tidak boleh memakai apa pun yang hanya ada di Android. */

private fun rgb(c: Int) = Color(0xFF000000.toInt() or c)
private val Ease = CubicBezierEasing(.22f, 1f, .36f, 1f)

/** Kartu orang yang baru masuk, satu per satu di atas daftar pesan. [onShown] = sudah selesai tampil. */
@Composable
internal fun EnterHost(line: List<Entrance>, still: Boolean, onShown: (Entrance) -> Unit, modifier: Modifier = Modifier, face: @Composable (Entrance) -> Unit, plate: @Composable (CosmeticItem) -> Unit = {}, name: @Composable (Entrance) -> Unit) {
    val e = line.firstOrNull() ?: return
    key(e) {
        val at = remember { Animatable(if (still) 1f else 0f) }
        LaunchedEffect(Unit) {
            at.animateTo(1f, tween(620, easing = Ease)); kotlinx.coroutines.delay(EntranceGate.SHOW_MS)
            at.animateTo(0f, tween(460)); onShown(e)
        }
        EnterCard(e, still, modifier.graphicsLayer { val k = at.value; alpha = k; translationY = (k - 1) * 34.dp.toPx(); scaleX = .94f + .06f * k; scaleY = scaleX }, { face(e) }, Enters.plateOf(e.plate), plate) { name(e) }
    }
}

/** [item] bukan null = nameplate itu, digambar [plate], menggantikan efeknya. */
@Composable
internal fun EnterCard(e: Entrance, still: Boolean, modifier: Modifier = Modifier, face: @Composable () -> Unit, item: CosmeticItem? = null, plate: @Composable (CosmeticItem) -> Unit = {}, name: @Composable () -> Unit) {
    val shape = RoundedCornerShape(20.dp); val light = if (item != null) Color(0xFFD5DBEA) else rgb(e.fx.light)
    Box(modifier.widthIn(max = 460.dp).fillMaxWidth().shadow(14.dp, shape).clip(shape).background(Brush.horizontalGradient(listOf(rgb(e.fx.a), rgb(e.fx.b)))).border(1.dp, light.copy(alpha = .4f), shape)) {
        if (item != null) Box(Modifier.matchParentSize()) { plate(item) } else EnterArt(e.fx, still, Modifier.matchParentSize())
        Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 11.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Box(Modifier.size(46.dp).border(2.5.dp, light, CircleShape).padding(4.dp), Alignment.Center) { face() }
            Column(Modifier.weight(1f)) { name(); Text("masuk ke chat", color = lerp(light, Color.White, .6f), fontSize = 12.5.sp, lineHeight = 17.sp, maxLines = 1) }
        }
    }
}

private fun fr(x: Float) = x - floor(x)
private fun rnd(i: Int, k: Int): Float { val v = sin(i * 12.9898 + k * 78.233 + 1.7) * 43758.5453; return (v - floor(v)).toFloat() }
private fun sw(x: Float) = sin(x * 2 * PI).toFloat()

/** Hiasan di dalam kartunya. Di kiri, tempat nama berada, hiasannya lebih samar. */
@Composable
internal fun EnterArt(fx: EnterFx, still: Boolean, modifier: Modifier = Modifier) {
    val time = remember { mutableFloatStateOf(.8f) }; val path = remember { Path() }
    LaunchedEffect(still) { if (!still) { var start = 0L; while (true) withFrameNanos { if (start == 0L) start = it; time.floatValue = (it - start) / 1_000_000_000f } } }
    Canvas(modifier) { paint(fx, time.floatValue, path) }
}

private val PAPER = listOf(0xFFD36B, 0xFF6B9E, 0x6FD3FF, 0x8CF0B0, 0xC9A2FF)

private fun DrawScope.paint(fx: EnterFx, t: Float, p: Path) {
    val w = size.width; val h = size.height; val u = 1.dp.toPx(); val light = rgb(fx.light)
    fun dim(x: Float) = if (x < w * .58f) .38f else 1f
    fun glow(x: Float, y: Float, r: Float, c: Color, a: Float) { if (r > 0f) drawCircle(Brush.radialGradient(listOf(c.copy(alpha = a.coerceIn(0f, 1f)), c.copy(alpha = 0f)), Offset(x, y), r), r, Offset(x, y)) }
    fun star(x: Float, y: Float, r: Float, c: Color, a: Float) {
        p.reset(); p.moveTo(x, y - r); p.quadraticTo(x, y, x + r, y); p.quadraticTo(x, y, x, y + r); p.quadraticTo(x, y, x - r, y); p.quadraticTo(x, y, x, y - r); p.close(); drawPath(p, c, a.coerceIn(0f, 1f))
    }
    when (fx) {
        EnterFx.NONE -> {}
        EnterFx.SAKURA -> for (i in 0 until 24) {
            val q = fr(t * (.10f + .08f * rnd(i, 1)) + rnd(i, 2)); val x = fr(rnd(i, 3) + q * .25f) * w + sw(t * .3f + rnd(i, 4)) * 6 * u; val y = -10 * u + q * (h + 20 * u); val s = (8 + 6 * rnd(i, 5)) * u
            p.reset(); p.moveTo(-s / 2, 0f); p.quadraticTo(0f, -s * .6f, s / 2, 0f); p.quadraticTo(0f, s * .45f, -s / 2, 0f); p.close()
            withTransform({ translate(x, y); rotate(t * (20 + 40 * rnd(i, 6)) + i * 40f, Offset.Zero) }) { drawPath(p, lerp(light, Color.White, rnd(i, 7) * .5f), .9f * dim(x)) }
        }
        EnterFx.LIGHTNING -> {
            val beat = t % 1.7f; val on = beat < .34f || beat in .5f..0.62f; val step = floor(t * 14).toInt()
            glow(w * .82f, h * .2f, w * .4f, light, if (on) .55f else .18f)
            if (on) for (n in 0 until 3) {
                val x0 = w * (.62f + .34f * rnd(step + n, 1)); p.reset(); p.moveTo(x0, -4 * u); var x = x0
                for (k in 1..6) { x += (rnd(step * 7 + n * 11 + k, 2) - .52f) * 26 * u; p.lineTo(x, h * k / 5.5f) }
                drawPath(p, light, .3f, Stroke(6 * u, cap = StrokeCap.Round)); drawPath(p, Color.White, .95f, Stroke(1.6f * u, cap = StrokeCap.Round))
            }
            for (i in 0 until 9) { val a = (sw(t * .8f + rnd(i, 4)) + 1) / 2; val x = w * (.5f + .5f * rnd(i, 5)); drawCircle(light, (1 + 1.3f * rnd(i, 6)) * u, Offset(x, h * rnd(i, 7)), a * .8f) }
        }
        EnterFx.FLAME -> {
            glow(w * .8f, h * 1.1f, w * .5f, rgb(0xFF4A1C), .55f)
            for (i in 0 until 46) {
                val q = fr(t * (.5f + .5f * rnd(i, 1)) + rnd(i, 2)); val x = w * rnd(i, 3) + sw(t * .7f + rnd(i, 4)) * 5 * u; val y = h * 1.08f - q * h * (.5f + .6f * rnd(i, 5)) * (if (x < w * .58f) .55f else 1f)
                glow(x, y, (15 - 11 * q) * u, lerp(rgb(0xFFD27A), rgb(0xF0401A), q), .8f * (1 - q) * dim(x))
            }
            for (i in 0 until 12) { val q = fr(t * .45f + rnd(i, 8)); val x = w * rnd(i, 9); drawCircle(rgb(0xFFC46B), 1.3f * u, Offset(x + sw(q + rnd(i, 4)) * 7 * u, h * (1 - q)), alpha = (1 - q) * dim(x)) }
        }
        EnterFx.STARDUST -> {
            glow(w * .85f, h * .3f, w * .35f, rgb(0x8E6BFF), .42f); glow(w * .55f, h, w * .3f, rgb(0xFF6BC8), .22f)
            for (i in 0 until 34) { val a = ((sw(t * (.25f + .35f * rnd(i, 1)) + rnd(i, 2)) + 1) / 2); val x = fr(rnd(i, 3) + t * .012f * (1 + rnd(i, 4))) * w; val y = h * rnd(i, 5); if (i % 4 == 0) star(x, y, (3 + 5 * rnd(i, 6)) * u * a, Color.White, a * dim(x)) else drawCircle(light, (.7f + 1.1f * rnd(i, 7)) * u, Offset(x, y), a * dim(x)) }
            val q = fr(t * .42f); if (q < .5f) { val k = q * 2; val x = w * (.45f + .6f * k); val y = h * (.05f + .6f * k); drawLine(Brush.linearGradient(listOf(Color.Transparent, Color.White), Offset(x - 46 * u, y - 18 * u), Offset(x, y)), Offset(x - 46 * u, y - 18 * u), Offset(x, y), 2 * u, StrokeCap.Round, alpha = sin(k * PI).toFloat()) }
        }
        EnterFx.CONFETTI -> for (i in 0 until 34) {
            val q = fr(t * (.22f + .16f * rnd(i, 1)) + rnd(i, 2)); val x = w * rnd(i, 3) + sw(t * .5f + rnd(i, 4)) * 8 * u; val y = -8 * u + q * (h + 16 * u); val s = (4 + 4 * rnd(i, 5)) * u; val c = rgb(PAPER[i % PAPER.size])
            withTransform({ translate(x, y); rotate(t * 130 * (rnd(i, 6) - .5f) + i * 33f, Offset.Zero); scale(1f, .25f + .75f * kotlin.math.abs(sw(t * .6f + rnd(i, 7))), Offset.Zero) }) { if (i % 3 == 0) drawCircle(c, s * .5f, Offset.Zero, .95f * dim(x)) else drawRect(c, Offset(-s / 2, -s * .32f), androidx.compose.ui.geometry.Size(s, s * .64f), .95f * dim(x)) }
        }
        EnterFx.BUBBLE -> for (i in 0 until 20) {
            val q = fr(t * (.14f + .14f * rnd(i, 1)) + rnd(i, 2)); val r = (3 + 9 * rnd(i, 3)) * u; val x = w * rnd(i, 4) + sw(t * .25f + rnd(i, 5)) * 7 * u; val y = h + r - q * (h + 2 * r); val a = dim(x)
            drawCircle(light, r, Offset(x, y), .14f * a); drawCircle(light, r, Offset(x, y), .7f * a, Stroke(1.1f * u)); drawCircle(Color.White, r * .2f, Offset(x - r * .35f, y - r * .38f), .9f * a)
        }
        EnterFx.PORTAL -> {
            val c = Offset(w * .84f, h * .5f); glow(c.x, c.y, h * 1.15f, light, .42f + .1f * sw(t * .4f))
            for (i in 0 until 4) withTransform({ rotate(t * (if (i % 2 == 0) 70f else -52f) + i * 47f, c); scale(1f, .62f + .09f * i, c) }) { val r = h * (.24f + .11f * i); drawArc(if (i == 1) Color.White else light, 0f, 210f - i * 22f, false, Offset(c.x - r, c.y - r), androidx.compose.ui.geometry.Size(r * 2, r * 2), .9f - .16f * i, Stroke((2.8f - .4f * i) * u, cap = StrokeCap.Round)) }
            for (i in 0 until 20) { val q = fr(t * (.35f + .3f * rnd(i, 1)) + rnd(i, 2)); val an = rnd(i, 3) * 2 * PI + q * 2.4; val r = h * 1.25f * (1 - q); drawCircle(lerp(light, Color.White, q), (1 + 1.2f * rnd(i, 4)) * u, Offset(c.x + (cos(an) * r).toFloat(), c.y + (sin(an) * r * .7).toFloat()), q) }
        }
    }
}

/** Pilihan efek masuk di pengaturan chat; yang dipilih langsung diperagakan. [now] null = sedang memakai nameplate. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun EnterPicker(now: EnterFx?, modifier: Modifier = Modifier, sample: @Composable () -> Unit, onPick: (EnterFx) -> Unit) = Column(modifier.fillMaxWidth()) {
    Text(if (now == EnterFx.NONE) "Kamu masuk chat tanpa diumumkan." else "Terlihat oleh yang sedang di chat saat kamu masuk, paling sering sekali dalam 5 menit.", color = Color(0xFFA3ACBD), fontSize = 12.sp, lineHeight = 17.sp, modifier = Modifier.padding(top = 1.dp))
    if (now != EnterFx.NONE) Box(Modifier.padding(top = 12.dp)) { sample() }
    FlowRow(Modifier.padding(top = 12.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) {
        EnterFx.entries.forEach { f ->
            val on = f == now
            Box(Modifier.heightIn(min = 40.dp).semantics { selected = on }.clip(CircleShape).background(Brush.horizontalGradient(listOf(rgb(f.a), rgb(f.b)))).border(if (on) 2.dp else 1.dp, if (on) Color(0xFFF2B33D) else rgb(f.light).copy(alpha = .3f), CircleShape).clickable { onPick(f) }.padding(horizontal = 15.dp), Alignment.Center) {
                Text(f.title, color = if (on) Color.White else lerp(rgb(f.light), Color.White, .45f), fontSize = 13.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            }
        }
    }
}
