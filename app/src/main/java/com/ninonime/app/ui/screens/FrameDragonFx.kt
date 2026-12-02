package com.ninonime.app.ui.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/** Pseudo-acak deterministik: nilai 0..1 dari dua bilangan, supaya bentuk petir sama di setiap perangkat. */
private fun rnd(a: Float, b: Float): Float = abs(sin((a * 127.1f + b * 311.7f).toDouble()) * 43758.5453).let { (it % 1.0).toFloat() }

private val ELEC = Color(0xFF73A6FF)
private val ELEC_CORE = Color(0xFFEAF2FF)

/**
 * (api kini mengalir naik & padam; petir berupa komet menyambar seperti nk-comet di Ninokuu)
 * Efek khusus Dragon Emperor di atas bingkai: lidah api bergoyang, petir yang menyambar keluar (ganti bentuk 12x per putaran),
 * dan busur petir yang merambat di tepi cincin. [t] 0..1 berulang mulus; [hole] jari-jari lubang; [half] setengah lebar gambar bingkai.
 */
internal fun DrawScope.frameDragonFx(ctr: Offset, hole: Float, half: Float, t: Float) {
    val tau = (2 * PI).toFloat()
    fun pt(r: Float, a: Float) = Offset(ctr.x + r * cos(a), ctr.y + r * sin(a))

    // api mengalir: 30 lidah api lahir di cincin, naik, membesar lalu padam (2 siklus per putaran)
    for (k in 0 until 30) {
        val ph = rnd(k.toFloat(), 3f)
        val q = t * 2f + ph
        val cyc = floor(q); val p = q - cyc
        val ang = tau * rnd(k.toFloat(), 5f) + rnd(cyc, k.toFloat()) * .25f
        val grow = sin(p * PI.toFloat()).pow(.8f)
        val hgt = half * .24f * (.35f + .9f * grow) * (.7f + .5f * rnd(k.toFloat(), 9f))
        val wd = half * .055f * (1f - .45f * p)
        val tilt = sin(2 * t * tau + ph * tau + k) * .35f
        val base = half * .68f + p * half * .10f
        for ((sc, col, al) in listOf(Triple(1f, Color(0xFFFF6010), .70f), Triple(.55f, Color(0xFFFFD84D), .62f))) {
            fun pp(x: Float, y: Float): Offset {            // x = menyamping, y = ke luar (radial)
                val xr = x * cos(tilt) - y * sin(tilt); val yr = x * sin(tilt) + y * cos(tilt)
                return Offset(ctr.x + (base + yr) * cos(ang) - xr * sin(ang), ctr.y + (base + yr) * sin(ang) + xr * cos(ang))
            }
            val path = Path().apply {
                val l = pp(-wd * sc, 0f); moveTo(l.x, l.y)
                val c1 = pp(-wd * .8f * sc, hgt * sc * .45f); val tip = pp(0f, hgt * sc)
                quadraticBezierTo(c1.x, c1.y, tip.x, tip.y)
                val c2 = pp(wd * .8f * sc, hgt * sc * .45f); val r = pp(wd * sc, 0f)
                quadraticBezierTo(c2.x, c2.y, r.x, r.y)
                close()
            }
            drawPath(path, col.copy(alpha = al * grow), blendMode = BlendMode.Plus)
        }
    }

    // bara api: percikan kecil naik dari cincin, melayang menyamping, mengecil lalu padam
    for (k in 0 until 44) {
        val q = t * (1f + floor(rnd(k.toFloat(), 21f) * 2f)) + rnd(k.toFloat(), 23f)   // 1-2 siklus per putaran
        val cyc = floor(q); val p = q - cyc
        val ang = tau * rnd(cyc + k * 3f, 25f)
        val r0 = half * (.70f + .22f * rnd(cyc, k + 27f))
        val rise = half * (.10f + .38f * rnd(k.toFloat(), 29f)) * p
        val sway = sin(p * tau * 1.5f + k) * half * .035f
        val x = ctr.x + cos(ang) * (r0 + rise) - sin(ang) * sway
        val y = ctr.y + sin(ang) * (r0 + rise) + cos(ang) * sway - p * half * .10f
        val a = (sin(p * PI.toFloat())).pow(.6f) * (.6f + .4f * sin(t * tau * 6f + k * 2f))
        val rad = half * (.007f + .010f * rnd(k.toFloat(), 31f)) * (1f - .5f * p)
        val hot = rnd(k.toFloat(), 33f) > .5f
        val c = if (hot) Color(0xFFFFD84D) else Color(0xFFFF7A1A)
        drawCircle(c.copy(alpha = .35f * a), rad * 4f, Offset(x, y), blendMode = BlendMode.Plus)
        drawCircle(c.copy(alpha = a), rad * 1.6f, Offset(x, y), blendMode = BlendMode.Plus)
        drawCircle(Color.White.copy(alpha = .8f * a), rad * .7f, Offset(x, y))
    }
}
