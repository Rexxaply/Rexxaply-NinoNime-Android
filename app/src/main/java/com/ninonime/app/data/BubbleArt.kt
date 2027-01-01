package com.ninonime.app.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Gambar bubble gratis (murni, satuannya dp, `t` = detik). Tiap bubble adalah adegan kecil: yang bergerak ada di tepi dan sudutnya, sedangkan di belakang
 * tulisan selalu redup. Urutannya [under], isi, [inside] (dipotong mengikuti [outline]), garis tepi, lalu [over] (boleh keluar sampai 12 dp di atas).
 */
object BubbleArt {
    /** Saat yang dipakai bila gerakan dimatikan; semua adegannya sedang lengkap. */
    const val STILL = 2.2f
    private const val TAU = (2 * PI).toFloat()
    private const val HEART = "M12 20.500C5 15.500 2.500 12 2.500 8.400A4.900 4.900 0 0 1 12 6.700a4.900 4.900 0 0 1 9.500 1.700c0 3.600-2.500 7.100-9.500 12.100z"
    private const val SPARK = "M12 2c.9 6 3.100 9.100 10 10-6.900.9-9.100 4-10 10-.9-6-3.100-9.100-10-10 6.900-.9 9.100-4 10-10z"
    private const val BOLT = "M14.500 1.500L4.500 13.500h6l-2 9 11-13h-6.500z"

    private fun rnd(i: Int, k: Int): Float { val v = sin(i * 12.9898 + k * 78.233 + 2.9) * 43758.5453; return (v - floor(v)).toFloat() }
    /** Bagian putaran 0..1 dari gerakan yang berulang tiap [every] detik. */
    private fun turn(t: Float, every: Float, shift: Float = 0f): Float { val v = t / every + shift; return v - floor(v) }
    private fun sway(t: Float, every: Float, shift: Float = 0f) = sin(TAU * (t / every + shift))
    private fun bell(u: Float) = sin(PI.toFloat() * u.coerceIn(0f, 1f)).coerceIn(0f, 1f)

    /** 1 di tepi bubble, turun sampai seperempatnya di tengah tempat tulisannya berada. */
    private fun rim(x: Float, y: Float, w: Float, h: Float): Float = (1f - minOf(x, w - x, y, h - y).coerceAtLeast(0f) / 12f).coerceIn(.24f, 1f)

    private fun oval(p: WallPen, x: Float, y: Float, rx: Float, ry: Float, color: Int, a: Float = 1f, turn: Float = 0f) {
        val c = cos(turn); val s = sin(turn)
        p.area(FloatArray(36) { i -> val g = (i / 2) * TAU / 18; val ox = cos(g) * rx; val oy = sin(g) * ry; if (i % 2 == 0) x + ox * c - oy * s else y + ox * s + oy * c }, color, a)
    }
    private fun tri(p: WallPen, x1: Float, y1: Float, x2: Float, y2: Float, x3: Float, y3: Float, color: Int, a: Float = 1f) = p.area(floatArrayOf(x1, y1, x2, y2, x3, y3), color, a)
    /** Pita dari dasar [base] sampai tinggi [top] di tiap x; dipakai untuk ombak, api, gunung, dan salju. */
    private inline fun band(p: WallPen, w: Float, base: Float, step: Float, color: Int, a: Float, top: (Float) -> Float) {
        val n = (w / step).toInt().coerceIn(4, 80); val l = FloatArray((n + 3) * 2); l[0] = -2f; l[1] = base
        for (i in 0..n) { val x = -2f + (w + 4f) * i / n; l[2 + i * 2] = x; l[3 + i * 2] = top(x) }
        l[l.size - 2] = w + 2f; l[l.size - 1] = base; p.area(l, color, a)
    }

    /** Tepi bubble sebagai titik-titik (x, y bergantian), searah jarum jam dari kiri atas. */
    fun outline(shape: BubbleShape, w: Float, h: Float): FloatArray = when (shape) {
        BubbleShape.ROUND -> round(w, h, 14f)
        BubbleShape.SQUARE -> round(w, h, 5f)
        BubbleShape.CUT -> floatArrayOf(10f, 0f, w, 0f, w, h - 10f, w - 10f, h, 0f, h, 0f, 10f)
        BubbleShape.PANEL -> floatArrayOf(0f, 2.500f, w, 0f, w - 1.500f, h, 2f, h - 1.500f)
        BubbleShape.BRUSH -> round(w, h, 9f).let { c ->
            val l = ArrayList<Float>(); var k = 0
            for (i in 0 until c.size / 2) {
                val j = (i + 1) % (c.size / 2); val x1 = c[i * 2]; val y1 = c[i * 2 + 1]; val dx = c[j * 2] - x1; val dy = c[j * 2 + 1] - y1; val len = sqrt(dx * dx + dy * dy); val n = (len / 11f).toInt().coerceIn(1, 44)
                for (q in 0 until n) { val o = if (len < 6f) 0f else (rnd(k, 31) - .5f) * 2.100f; l += x1 + dx * q / n + dy / len.coerceAtLeast(.01f) * o; l += y1 + dy * q / n - dx / len.coerceAtLeast(.01f) * o; k++ }
            }
            l.toFloatArray()
        }
    }
    private fun round(w: Float, h: Float, radius: Float): FloatArray {
        val r = min(radius, min(w, h) / 2); val n = 7; val l = FloatArray((n + 1) * 8); var k = 0
        for ((x, y, from) in listOf(Triple(r, r, 2), Triple(w - r, r, 3), Triple(w - r, h - r, 0), Triple(r, h - r, 1))) for (i in 0..n) { val g = TAU / 4 * (from + i.toFloat() / n); l[k++] = x + cos(g) * r; l[k++] = y + sin(g) * r }
        return l
    }

    /** Di balik bubble: bayangan dan benda yang mengintip dari belakangnya. */
    fun under(f: BubbleFeat, p: WallPen, w: Float, h: Float, t: Float) {
        when (f) {
            BubbleFeat.MANGA -> { val l = outline(f.shape, w, h); for (i in l.indices) l[i] += 3.200f; p.area(l, 0x05060A, .9f) }
            BubbleFeat.WAVE -> { val x = w - min(34f, w * .3f); p.glow(x, 0f, 26f, 0xFF6B4A, .35f); p.dot(x, 1f + .6f * sway(t, 7f), 11.500f, 0xE9452F, 1f) }
            BubbleFeat.MOON -> { p.glow(w - 15f, 1f, 30f, 0xFFEBB8, .34f + .08f * sway(t, 5f)); p.dot(w - 15f, 0f, 11.500f, 0xFFF0C8, 1f); p.dot(w - 19f, -4f, 2.100f, 0xE8D296, .8f); p.dot(w - 11f, -6.500f, 1.300f, 0xE8D296, .8f) }
            BubbleFeat.FIRE -> for (i in 0..2) p.glow(w * (.2f + .3f * i), h - 4f, min(30f, w * .3f), 0xFF6A1F, .22f + .07f * sway(t, 1.7f, i * .3f))
            BubbleFeat.STORM -> { val b = flash(t); if (b > .02f) p.glow(w * .8f, 0f, 46f, 0x9FB0FF, .5f * b) }
            else -> {}
        }
    }

    /** Kilat: dua kedipan cepat tiap 3,4 detik. */
    private fun flash(t: Float): Float { val u = turn(t, 3.4f) * 3.4f; return when { u < .12f -> 1f - u / .12f * .6f; u < .2f -> .1f; u < .55f -> (1f - (u - .2f) / .35f) * .9f; else -> 0f } }

    fun inside(f: BubbleFeat, p: WallPen, w: Float, h: Float, t: Float) {
        when (f) {
            BubbleFeat.POPCORN -> {
                var x = 0f; while (x < w) { p.box(x, 0f, 10f, h, 0xFFFFFF, .05f); x += 20f }
                p.glow(w, 0f, 80f, 0xFFC46B, .26f)
                // bibir ember di bawah
                x = 0f; var i = 0; while (x < w) { p.box(x, h - 5.500f, 9f, 5.500f, if (i % 2 == 0) 0xF4E9D2 else 0xD62F3A, .92f); x += 9f; i++ }
                p.box(0f, h - 6.300f, w, .9f, 0x24060B, .55f)
            }
            BubbleFeat.FILM -> {
                val beam = .13f + .03f * sway(t, .47f) + .02f * sway(t, .21f)
                p.area(floatArrayOf(w, 2f, w, 9f, -10f, h * 1.25f, -10f, h * .25f), 0xDCE8FF, beam.coerceIn(0f, 1f)); p.area(floatArrayOf(w, 4f, w, 7f, -10f, h * .95f, -10f, h * .5f), 0xFFFFFF, beam * .6f)
                for (i in 0 until 12) { val u = turn(t, 9f + 6f * rnd(i, 1), rnd(i, 2)); val x = w * (1f - rnd(i, 3) * .9f) - 8f * u; p.dot(x, h * rnd(i, 4) + 6f * sway(t, 5f, rnd(i, 5)), .5f + .5f * rnd(i, 6), 0xFFFFFF, .5f * bell(u)) }
                p.box(0f, 0f, w, 6f, 0x08090D, .85f); p.box(0f, h - 6f, w, 6f, 0x08090D, .85f)
                var x = -11f + turn(t, 1.6f) * 11f; while (x < w) { p.box(x + 2f, 1.500f, 6f, 3f, 0xDDE4F2, .55f); p.box(x + 2f, h - 4.500f, 6f, 3f, 0xDDE4F2, .55f); x += 11f }
            }
            BubbleFeat.OWL -> {
                p.glow(w - 16f, 0f, 90f, 0x7F92FF, .30f)
                for (i in 0 until (w * h / 430f).toInt().coerceIn(6, 54)) p.dot(rnd(i, 1) * w, rnd(i, 2) * h, .5f + rnd(i, 3) * .7f, 0xFFFFFF, (.12f + .4f * rnd(i, 4)) * (.55f + .45f * sway(t, 2.5f + 3f * rnd(i, 5), rnd(i, 6))))
                val u = turn(t, 6.5f) * 6.5f; if (u < .9f) { val k = u / .9f; val x = w * (.75f - .7f * k); val y = h * (.05f + .55f * k); p.line(x, y, x + 20f, y - 9f, 1.100f, 0xFFFFFF, .6f * bell(k)) }
                // pucuk hutan
                band(p, w, h + 1f, 4f, 0x070A22, .85f) { x -> h - 2.500f - 5.500f * abs(sin(x * .24f + 1f)).pow(1.5f) * (.6f + .4f * sin(x * .051f)) }
            }
            BubbleFeat.FESTIVAL -> {
                p.glow(w / 2, -6f, w * .55f, 0xFF9A4A, .26f)
                for (k in 0..1) { // kembang api di kejauhan
                    val u = turn(t, 3.2f, k * .47f); val n = floor(t / 3.2f + k * .47f).toInt(); val x = w * (.55f + .38f * rnd(n + 40, 7 + k)); val y = h * (.38f + .25f * rnd(n + 40, 9 + k)); val r = (4f + 17f * (1f - (1f - u) * (1f - u))); val c = if ((n + k) % 2 == 0) 0xFFD27A else 0xFF7FA8
                    for (i in 0 until 12) { val g = i * TAU / 12; val a = .5f * (1f - u); p.line(x + cos(g) * r * .7f, y + sin(g) * r * .7f + 3f * u, x + cos(g) * r, y + sin(g) * r + 4f * u, .9f, c, a) }
                }
                band(p, w, h + 1f, 3f, 0x12060F, .7f) { x -> h - 3f - 2.200f * abs(sin(x * .33f)) }
            }
            BubbleFeat.MANGA -> {
                // digambar 8 kali per detik seperti gambar tangan
                val q = floor(t * 8f).toInt(); val s = 5.200f; val grow = 1f + .08f * sway(t, 3.5f)
                for (j in 0..(min(h, 90f) / s * 2).toInt()) for (i in 0..(min(w, 130f) / s).toInt()) { val x = w - i * s - if (j % 2 == 1) s / 2 else 0f; val y = h - j * s / 2; val k = (1f - (w - x) / 104f - (h - y) / 62f) * grow; if (k > .07f) p.dot(x, y, s * .40f * k.coerceAtMost(1f), 0x14161D, .30f) }
                for (i in 0 until 11) { val g = (4f + i * 8.200f) / 180f * PI.toFloat(); val l = 16f + rnd(i, 8 + q % 4) * 26f; p.line(cos(g) * 6f, 2f + sin(g) * 6f, cos(g) * l, 2f + sin(g) * l, 1f, 0x14161D, .22f) }
            }
            BubbleFeat.BOOKS -> {
                var y = 7f; var i = 0; while (y < h) { p.line(0f, y, w * .5f, y + (rnd(i, 9) - .5f) * 4f, .8f, 0xF6CF9C, .05f + .06f * rnd(i, 10)); p.line(w * .5f, y + (rnd(i, 9) - .5f) * 4f, w, y + (rnd(i, 12) - .5f) * 3f, .8f, 0xF6CF9C, .05f + .06f * rnd(i, 10)); y += 6f + 5f * rnd(i, 11); i++ }
                p.area(floatArrayOf(w * .55f, 0f, w * .82f, 0f, w * .52f, h, w * .16f, h), 0xFFE2B0, .07f + .015f * sway(t, 6f))
                for (k in 0 until 9) { val u = turn(t, 11f + 5f * rnd(k, 1), rnd(k, 2)); p.dot(w * (.25f + .5f * rnd(k, 3)) + 7f * sway(t, 7f, rnd(k, 4)), h * (1f - u), .7f, 0xFFEBC4, .5f * bell(u)) }
                p.glow(w, 0f, 76f, 0xFFD79A, .20f)
            }
            BubbleFeat.FIRE -> {
                val k = min(1f, h / 70f + .35f)
                for ((n, c) in listOf(0xC22E0C, 0xFF6A1F, 0xFFC04A).withIndex()) { val tall = (13f - n * 3.900f) * k; band(p, w, h + 1f, 2.400f, c, .62f - n * .06f) { x -> val a = abs(sin(x * (.125f + n * .03f) + t * (1.9f + n * .7f))); val b = abs(sin(x * (.071f + n * .02f) - t * (1.3f + n * .5f) + n)); h + 1f - tall * (.22f + .78f * a * (.45f + .55f * b)) } }
                for (i in 0 until (w / 17f).toInt().coerceIn(3, 16)) { val u = turn(t, 2.6f + 2.4f * rnd(i, 12), rnd(i, 13)); p.dot(rnd(i, 14) * w + 5f * sway(t, 1.9f, rnd(i, 15)), h - u * (h + 4f), .6f + .8f * rnd(i, 16), 0xFFC46B, .8f * (1f - u) * bell(min(1f, u * 4f) * .5f)) }
            }
            BubbleFeat.MOON -> {
                p.glow(w - 15f, 0f, 92f, 0xFFEBB8, .34f)
                for (i in 0 until 4) { val x = turn(t, 46f + 9f * i, rnd(i, 17)) * (w + 90f) - 45f; val y = h * (.22f + .22f * i); for (q in 0..2) oval(p, x + (q - 1) * 13f, y - if (q == 1) 2f else 0f, 13f, 4f, 0xE6E4FF, .055f) }
                for (i in 0 until 9) { // rumput susuki di kiri bawah; jamnya selalu di kanan
                    val x = 6f + i * 5.400f; if (x > w * .5f) break; val tall = (9f + 8f * rnd(i, 18)) * min(1f, h / 60f + .25f); val b = -(3f + 2f * sway(t, 3.6f, i * .06f)) * (.6f + .5f * rnd(i, 19))
                    p.line(x, h, x - b * .4f, h - tall * .6f, .9f, 0xCDBB8C, .5f); p.line(x - b * .4f, h - tall * .6f, x - b * 1.5f, h - tall, 1.900f, 0xFFF0CC, .55f)
                }
            }
            BubbleFeat.LETTER -> {
                // pinggiran surat udara, berjalan pelan
                val go = turn(t, 5f) * 24f; val b = 4f
                var x = -30f + go; var i = 0; while (x < w + 24f) { val c = if (i % 2 == 0) 0xE8506E else 0x5B82D9; p.area(floatArrayOf(x + 3f, 0f, x + 10f, 0f, x + 7f, b, x, b), c, .95f); val z = w - x; p.area(floatArrayOf(z, h - b, z + 7f, h - b, z + 4f, h, z - 3f, h), c, .95f); x += 12f; i++ }
                var y = -30f + go; i = 0; while (y < h + 24f) { val c = if (i % 2 == 0) 0xE8506E else 0x5B82D9; p.area(floatArrayOf(w - b, y, w, y + 3f, w, y + 10f, w - b, y + 7f), c, .95f); val z = h - y; p.area(floatArrayOf(0f, z, b, z + 3f, b, z + 10f, 0f, z + 7f), c, .95f); y += 12f; i++ }
                p.box(b, b, w - b * 2, h - b * 2, 0xFFF9F4, .96f)
                val m = (h * .55f).coerceAtMost(44f); p.line(b, b, w / 2, b + m, .9f, 0xE9A9B8, .34f); p.line(w - b, b, w / 2, b + m, .9f, 0xE9A9B8, .34f)
                for (k in 0 until 3) { val u = turn(t, 6f, k / 3f); p.art(HEART, w - 16f - 12f * k + 4f * sway(t, 3f, k * .3f), h - 4f - u * (h - 8f), 10f * sway(t, 2.6f, k * .2f), .34f + .12f * k, 0xF2869F, .42f * bell(u)) }
            }
            BubbleFeat.INK -> {
                for (i in 0 until 4) { val u = turn(t, 9f, i * .25f); val n = floor(t / 9f + i * .25f).toInt(); p.glow(w * (.1f + .85f * rnd(n + 50, 20 + i)), h * rnd(n + 50, 24 + i), 8f + 34f * sqrt(u), 0x9CC9D6, .20f * (1f - u) * min(1f, u * 8f)) }
                // bambu di kanan
                for (s in 0..1) {
                    val x = w - 9f - s * 9f; val b = (1.500f + s) * sway(t, 5f, s * .2f); var y = h; var k = 0
                    while (y > 0f) { val up = min(y, 15f); p.line(x + b * (1f - y / h), y - 1f, x + b * (1f - (y - up) / h), y - up + 1f, 2.600f - s, 0xC4DEE6, .20f - .06f * s); y -= up; k++
                        if (k % 2 == s) { val lx = x + b; val g = .12f * sway(t, 3.1f, k * .17f); for (d in listOf(2.55f, 2.95f)) { val e = 11f - 2f * s; oval(p, lx + cos(d + g) * e * .6f, y + sin(d + g) * e * -.6f + 4f, e * .55f, 1.500f, 0xD7ECF2, .24f, d + g - PI.toFloat()) } } }
                }
            }
            BubbleFeat.SAKURA -> {
                p.glow(w, 0f, 96f, 0xFF9CC4, .32f); p.glow(0f, h, 70f, 0xFF9CC4, .12f)
                for (i in 0 until (w / 24f).toInt().coerceIn(3, 12)) { val u = turn(t, 6f + 4f * rnd(i, 1), rnd(i, 2)); val x = w * (.25f + .95f * rnd(i, 3)) - 46f * u + 6f * sway(t, 2.8f, rnd(i, 4)); oval(p, x, u * (h + 10f) - 5f, 3f, (1.700f * abs(cos(t * 1.3f + i))).coerceAtLeast(.5f), 0xFFC9DD, .62f * bell(min(1f, u * 3f) * .5f), t * .9f + i) }
            }
            BubbleFeat.RAIN -> {
                for (i in 0 until (w / 26f).toInt().coerceIn(3, 11)) p.glow(rnd(i, 5) * w, h * (.55f + .5f * rnd(i, 6)), 10f + 12f * rnd(i, 7), intArrayOf(0xFFB36B, 0x7FD0FF, 0xFF8FA3)[i % 3], .20f + .05f * sway(t, 4f, rnd(i, 8)))
                for (i in 0 until (w * h / 300f).toInt().coerceIn(8, 60)) { val x = rnd(i, 9) * w; val y = rnd(i, 10) * h; p.dot(x, y, .5f + .8f * rnd(i, 11), 0xDDF1FF, .28f * rim(x, y, w, h)) }
                for (i in 0 until (w / 30f).toInt().coerceIn(2, 9)) { // tetes yang meluncur tersendat di kaca
                    val u = turn(t, 4.5f + 4f * rnd(i, 12), rnd(i, 13)); val z = u + .05f * sin(u * TAU * 3f); val x = (i + .2f + .6f * rnd(i, 14)) * w / (w / 30f).toInt().coerceIn(2, 9); val y = z * (h + 16f) - 6f
                    val a = rim(x, y, w, h); p.line(x, y - 15f * bell(u) - 2f, x, y, 1.100f, 0xDDF1FF, .22f * a); p.dot(x, y, 1.900f, 0xE9F7FF, .62f * a); p.dot(x - .5f, y - .6f, .6f, 0xFFFFFF, .9f * a)
                }
            }
            BubbleFeat.STORM -> {
                p.glow(w * .8f, 0f, 110f, 0x6C7BFF, .30f); val b = flash(t); if (b > 0f) p.box(0f, 0f, w, h, 0xB9C4FF, .16f * b)
                for (i in 0 until 5) { val x = turn(t, 30f + 6f * i, rnd(i, 1)) * (w + 80f) - 40f; for (q in 0..2) oval(p, x + (q - 1) * 14f, (if (q == 1) 2f else 0f) + 3f * rnd(i, 2), 13f, 5f, 0x0B0E2A, .34f) }
                if (b > .03f) { val n = floor(t / 3.4f).toInt(); var x = w * (.68f + .24f * rnd(n + 60, 3)); var y = 0f; var k = 0; while (y < h && k < 12) { val nx = x + (rnd(n * 13 + k, 4) - .5f) * 20f; val ny = y + h / 6f; p.line(x, y, nx, ny, 3.600f, 0x8FA2FF, .35f * b); p.line(x, y, nx, ny, 1.200f, 0xFFFFFF, .9f * b); if (k == 2) p.line(nx, ny, nx + 13f, ny + h / 7f, .9f, 0xFFFFFF, .6f * b); x = nx; y = ny; k++ } }
            }
            BubbleFeat.AURORA -> {
                for (i in 0 until (w / 11f).toInt().coerceIn(4, 26)) p.dot(rnd(i, 1) * w, rnd(i, 2) * h * .8f, .5f + .6f * rnd(i, 3), 0xFFFFFF, .25f + .3f * rnd(i, 4))
                for (n in 0..1) for (q in 0 until 7) { // tirai cahaya: lapis-lapis tipis yang makin tinggi makin pudar
                    val m = (w / 7f).toInt().coerceIn(6, 60); val l = FloatArray((m + 1) * 4)
                    for (i in 0..m) { val x = -2f + (w + 4f) * i / m; val y = h * (.24f + .15f * n) + h * .11f * sin(x * .030f + t * (.5f + .2f * n) + n * 2f); val tall = h * (.26f + .13f * sin(x * .05f - t * .6f + n)) * (.35f + .65f * sin(x * .021f + t * .45f + n * 1.7f).pow(2)); l[i * 2] = x; l[i * 2 + 1] = y - tall * (.12f + .14f * q); val j = m * 2 + 1 - i; l[j * 2] = x; l[j * 2 + 1] = y + tall * .22f * (1f - q / 7f) }
                    p.area(l, if (q < 3) 0x54F5B8 else if (n == 0) 0x9B7BFF else 0x4FC8FF, .085f)
                }
                band(p, w, h + 1f, 7f, 0x12324A, .9f) { x -> h - 4f - 6f * abs(sin(x * .043f + .6f)) - 1.500f * abs(sin(x * .21f)) }
                band(p, w, h + 1f, 5f, 0x040A14, .95f) { x -> h - 1.500f - 4f * abs(sin(x * .071f + 2f)) }
                val x = w * .16f; p.glow(x, h - 3f, 9f, 0xFFC46B, .55f + .1f * sway(t, 1.3f)); p.box(x - 1.200f, h - 4f, 2.400f, 2f, 0xFFE2A0, 1f)
            }
            BubbleFeat.WAVE -> {
                val k = min(1f, h / 80f + .3f); p.glow(w - 30f, 0f, 70f, 0xFF8A6B, .18f)
                for ((n, c) in listOf(0x2F7DB8, 0x17508A, 0x0C3263).withIndex()) {
                    val top = { x: Float -> h - (9f - 2.800f * n) * k - 1.700f * k * sin(x * (.085f - n * .012f) + t * (1.1f + .35f * n) * (if (n % 2 == 0) 1 else -1) + n * 2f) }
                    band(p, w, h + 1f, 4f, intArrayOf(0xBFE0F2, 0x7FB4DA, 0x4F8FC2)[n], 1f) { x -> top(x) - 1.100f }; band(p, w, h + 1f, 4f, c, 1f, top)
                }
                for (i in 0 until 8) { val u = turn(t, 2.8f, rnd(i, 1)); p.dot(rnd(i, 2) * w, h - 13f * k - 9f * bell(u), .9f, 0xFFFFFF, .6f * (1f - u)) }
            }
            BubbleFeat.KOI -> {
                for (i in 0 until 3) { val u = turn(t, 5.5f, i / 3f); val n = floor(t / 5.5f + i / 3f).toInt(); val x = w * (.1f + .8f * rnd(n + 70, 1 + i)); val y = h * (.15f + .7f * rnd(n + 70, 5 + i)); for (q in 0..1) { val r = 19f * u - q * 5f; if (r > 1f) p.ring(x, y, r, .8f, 0xC9FFF4, .28f * (1f - u)) } }
                for (k in 0..1) { // ikan berenang mengelilingi tepinya
                    val g = TAU * turn(t, 15f + 4f * k, k * .5f + .08f) * if (k == 0) 1f else -1f; val rx = w / 2 - 11f; val ry = h / 2 - 5f
                    val x = w / 2 + cos(g) * rx; val y = h / 2 + sin(g) * ry; val d = kotlin.math.atan2(cos(g) * ry, -sin(g) * rx) + if (k == 0) 0f else PI.toFloat()
                    fish(p, x, y, d, min(1f, h / 52f) * (1f - .15f * k), t + k, if (k == 0) 0xFF7A3C else 0xF2B33D)
                }
            }
        }
    }

    private fun fish(p: WallPen, x: Float, y: Float, d: Float, s: Float, t: Float, color: Int) {
        fun at(k: Float, side: Float): Pair<Float, Float> { val bend = 1.700f * sin(t * 4.5f - k * .35f) * (.15f + (-k + 7f).coerceAtLeast(0f) / 16f); val o = side + bend; return (x + (cos(d) * k - sin(d) * o) * s) to (y + (sin(d) * k + cos(d) * o) * s) }
        val (ax, ay) = at(-7f, 0f); val (bx, by) = at(-14f, 3.600f); val (cx, cy) = at(-11.500f, 0f); val (ex, ey) = at(-14f, -3.600f)
        p.area(floatArrayOf(ax, ay, bx, by, cx, cy, ex, ey), 0xFFE9DC, .55f)
        for (q in listOf(1f, -1f)) { val (fx, fy) = at(2f, 2.400f * q); val (gx, gy) = at(-1.500f, 6f * q); val (hx, hy) = at(-1.500f, 2.400f * q); tri(p, fx, fy, gx, gy, hx, hy, 0xFFE9DC, .5f) }
        for (i in 0..7) { val k = 7f - i * 2f; val (ox, oy) = at(k, 0f); p.dot(ox, oy, (3.100f - abs(i - 2.500f) * .46f).coerceAtLeast(.8f) * s, if (i in 1..2 || i == 5) color else 0xFFF1E6, .62f) }
    }

    fun over(f: BubbleFeat, p: WallPen, w: Float, h: Float, t: Float) {
        when (f) {
            BubbleFeat.POPCORN -> {
                for (i in 0..3) { val u = turn(t, 1.9f, i * .27f); val n = floor(t / 1.9f + i * .27f).toInt(); val far = (rnd(n + 30, i) - .7f) * 46f; val x = w - 20f + far * u; val y = 3f - 13f * bell(u) ; if (x > 4f) puff(p, x, y, (.34f + .5f * min(1f, u * 3f)) * (1f - .25f * u), min(1f, (1f - u) * 4f)) }
                for ((x, y, s) in listOf(Triple(w - 35f, 1.500f, .78f), Triple(w - 7f, 3f, .86f), Triple(w - 27f, -1f, .95f), Triple(w - 13f, -2f, 1f), Triple(w - 20f, -3.500f, 1.100f))) if (x > 6f) puff(p, x, y + .7f * abs(sway(t, .9f, x * .07f)), s, 1f)
            }
            BubbleFeat.FILM -> {
                val x = w - 11f; val y = 1f; p.dot(x, y, 11.500f, 0x111319, 1f); p.dot(x, y, 10.200f, 0xC4CEE2, 1f); p.dot(x, y, 9f, 0xA4B0C8, 1f)
                for (i in 0 until 5) { val g = i * TAU / 5 + t * 1.5f; p.dot(x + cos(g) * 5.600f, y + sin(g) * 5.600f, 2.250f, 0x171A22, 1f) }; p.dot(x, y, 1.500f, 0x171A22, 1f)
                p.glow(w - 1f, 5.500f, 12f, 0xFFFFFF, .5f + .2f * sway(t, .47f)); if (turn(t, 1.2f) < .6f) p.dot(9f, 0f, 2.200f, 0xFF4B4B, 1f) else p.dot(9f, 0f, 2.200f, 0x5A1C1C, 1f)
            }
            BubbleFeat.OWL -> {
                val x = w - 21f; p.line(w - 40f, 7.500f, w + 2f, 4.500f, 2.400f, 0x5B3E2B, 1f); p.line(w - 12f, 5.600f, w - 5f, .5f, 1.500f, 0x5B3E2B, 1f); oval(p, w - 4f, -.5f, 3f, 1.400f, 0x4E8B5A, 1f, -.5f); oval(p, w - 38f, 6f, 3f, 1.300f, 0x4E8B5A, 1f, .4f)
                val b = .35f * sway(t, 3f); val look = if (turn(t, 7f) < .5f) -.9f else .9f; val lean = .10f * look
                oval(p, x, .5f - b * .5f, 7.200f, 7.400f + b, 0x8D6A4E, 1f); oval(p, x, 2.600f - b * .5f, 4.400f, 4.800f, 0xE9D3B4, 1f); for (i in 0..2) p.line(x - 2f + i * 2f, 2.400f + (i % 2), x - 2f + i * 2f, 3.600f + (i % 2), .9f, 0xB08D69, 1f)
                oval(p, x - 6.400f, 1.500f, 2f, 4.600f, 0x6F5039, 1f, .15f); oval(p, x + 6.400f, 1.500f, 2f, 4.600f, 0x6F5039, 1f, -.15f)
                tri(p, x - 6.300f + lean * 8, -5.500f, x - 5.400f + lean * 8, -11.500f, x - 1.500f + lean * 8, -7f, 0x6F5039); tri(p, x + 6.300f + lean * 8, -5.500f, x + 5.400f + lean * 8, -11.500f, x + 1.500f + lean * 8, -7f, 0x6F5039)
                oval(p, x + lean * 8, -4.200f, 6.900f, 4.700f, 0x8D6A4E, 1f); val shut = turn(t, 4.1f) * 4.1f < .16f
                for (e in listOf(-2.900f, 2.900f)) { val ex = x + e + lean * 8; p.dot(ex, -4f, 2.700f, 0xF6E3C4, 1f); if (shut) p.line(ex - 1.500f, -4f, ex + 1.500f, -4f, .9f, 0x3A281C, 1f) else { p.dot(ex, -4f, 2f, 0xFFC93C, 1f); p.dot(ex + look * .45f, -4f, 1.150f, 0x15100C, 1f); p.dot(ex + look * .45f - .4f, -4.500f, .4f, 0xFFFFFF, 1f) } }
                tri(p, x - 1f + lean * 8, -2.900f, x + 1f + lean * 8, -2.900f, x + lean * 8, -1f, 0xF08A3C); for (e in listOf(-2.200f, 2.200f)) p.line(x + e, 6.800f, x + e, 8.300f, 1.700f, 0xF08A3C, 1f)
            }
            BubbleFeat.FESTIVAL -> {
                val n = ((w - 10f) / 25f).toInt().coerceIn(1, 11); val step = (w - 10f) / n
                for (i in 0 until n) { val a = 5f + i * step; for (q in 0 until 4) { val u = q / 4f; val v = (q + 1) / 4f; p.line(a + step * u, -10f + 3f * 4 * u * (1 - u), a + step * v, -10f + 3f * 4 * v * (1 - v), .9f, 0xC9905A, .95f) } }
                for (i in 0 until n) {
                    val g = .9f * sway(t, 2.8f, i * .13f); val x = 5f + (i + .5f) * step + g; val y = -1.800f; val red = i % 2 == 0; val lit = .8f + .2f * sway(t, 1.9f, i * .29f)
                    p.glow(x, y, 15f, if (red) 0xFF6A3C else 0xFFD27A, .50f * lit); p.line(x - g, -7f, x, y - 4.500f, .8f, 0x2A1216, 1f)
                    oval(p, x, y, 4.800f, 4.700f, if (red) 0xE5402F else 0xFFE3A6, 1f); oval(p, x, y, 2.500f, 4.300f, if (red) 0xFF7A4A else 0xFFF4D6, .85f * lit); for (q in -1..1) p.line(x - 4f + abs(q) * .6f, y + q * 2.100f, x + 4f - abs(q) * .6f, y + q * 2.100f, .5f, if (red) 0x8E1E18 else 0xC98F45, .7f)
                    p.box(x - 2.200f, y - 5.700f, 4.400f, 1.400f, 0x2A1216, 1f); p.box(x - 2.200f, y + 4.300f, 4.400f, 1.300f, 0x2A1216, 1f); p.line(x, y + 5.600f, x + g * .6f, y + 8.200f, 1f, 0xF2B33D, 1f)
                }
            }
            BubbleFeat.MANGA -> {
                val q = floor(t * 8f).toInt(); val beat = turn(t, 1.6f) * 1.6f; val s = 1f + if (beat < .25f) .16f * bell(beat / .25f) else 0f; val x = w - 12f; val y = 1.500f; val spin = (q % 3) * .07f
                fun star(r1: Float, r2: Float, dx: Float) = FloatArray(44) { i -> val k = i / 2; val g = k * TAU / 22 + spin; val r = (if (k % 2 == 0) r1 + 1.500f * rnd(k + q % 3, 33) else r2) * s; if (i % 2 == 0) x + dx + cos(g) * r else y + dx * .7f + sin(g) * r * .88f }
                p.area(star(11.800f, 7.700f, 1.800f), 0x05060A, .9f); p.area(star(12.300f, 8f, 0f), 0x14161D, 1f); p.area(star(10.400f, 6.700f, 0f), 0xFFD23F, 1f)
                p.area(floatArrayOf(x - .2f, y - 6f * s, x + 3.300f, y - 5.600f * s, x + 1.300f, y + 1.300f, x - 1f, y + 1.300f), 0xE0242B, 1f); p.dot(x - .4f, y + 3.800f, 1.500f, 0xE0242B, 1f)
                for (i in 0..2) { val g = 3.5f + i * .42f; p.line(x + cos(g) * 14f, y + sin(g) * 5f - 3f, x + cos(g) * (17f + 2f * rnd(i + q % 3, 34)), y + sin(g) * 7f - 4f, 1.500f, 0x14161D, 1f) }
            }
            BubbleFeat.BOOKS -> {
                var x = w - 31f
                for ((i, b) in listOf(Triple(5f, 10f, 0xC8553D), Triple(4f, 8f, 0xF2D0A4), Triple(6f, 11f, 0x4F8A8B), Triple(4.500f, 9f, 0xE0A458)).withIndex()) { val (bw, bh, c) = b; p.box(x, -bh, bw, bh + .8f, c, 1f); p.box(x, -bh + 2f, bw, 1f, 0xFFF4DD, .75f); if (i % 2 == 0) p.box(x + bw / 2 - .5f, -bh + 4.500f, 1f, 2.500f, 0xFFF4DD, .6f); x += bw + .5f }
                if (w < 78f) return
                // kucing tidur di samping buku: napasnya naik turun, ekornya menjuntai dan mengibas
                val cx = w - 47f; val br = .5f * sway(t, 3.4f); val fur = 0xF0A35A; val g = sway(t, 2.7f)
                var tx = cx - 9f; var ty = -1.500f; for (i in 0 until 7) { val d = 2.5f - i * .30f + .24f * g * i / 3f; val nx = tx + cos(d) * 2f; val ny = ty + sin(d) * 1.900f; p.line(tx, ty, nx, ny, 2.700f - i * .12f, if (i % 3 == 2) 0xC97A36 else fur, 1f); tx = nx; ty = ny }
                oval(p, cx, -3.600f - br * .4f, 11f, 4.700f + br, fur); for (i in 0..2) p.line(cx - 5f + i * 3.600f, -8f - br, cx - 4.200f + i * 3.600f, -5.400f, 1.300f, 0xC97A36, .9f)
                val hx = cx + 8.500f; tri(p, hx - 4f, -5.500f, hx - 3.200f, -10.800f, hx - .2f, -7.500f, fur); val ear = if (turn(t, 5f) * 5f < .18f) 1.200f else 0f; tri(p, hx + 4f, -5.500f, hx + 3.600f + ear, -10.800f + ear, hx + .4f, -7.500f, fur)
                oval(p, hx, -4f, 5.100f, 4.200f, fur); for (e in listOf(-2f, 2f)) { p.line(hx + e - 1f, -4.300f, hx + e, -3.700f, .8f, 0x4A2A14, 1f); p.line(hx + e, -3.700f, hx + e + 1f, -4.300f, .8f, 0x4A2A14, 1f) }; p.dot(hx, -2.600f, .65f, 0xE06A6A, 1f)
            }
            BubbleFeat.FIRE -> {
                for (i in 0 until 7) { val u = turn(t, 2.2f + rnd(i, 21), rnd(i, 22)); val x = w * rnd(i, 23) + 7f * sway(t, 1.6f, rnd(i, 24)); p.dot(x, 6f - 16f * u, 1.300f * (1f - .5f * u), 0xFFB347, bell(u)) }
                // marshmallow dipanggang di sudut
                val x = w - 16f; val g = .6f * sway(t, 2.3f); p.line(w + 1f, 13f, x - 7f, -8f + g, 1.500f, 0x9A6A40, 1f)
                for (i in 0..1) { val mx = x - 4.500f + i * 6.300f; val my = -5f + i * 8f + g * (1 - i); oval(p, mx, my, 4.400f, 5f, 0xB9692F, 1f, .87f); oval(p, mx - .3f, my - .4f, 3.800f, 4.400f, 0xFFEBD2, 1f, .87f); oval(p, mx - 1f, my - 1.200f, 1.600f, 2f, 0xFFFFFF, .8f, .87f); oval(p, mx + 1.700f, my + 1.800f, 1.500f, 2.200f, 0xE0A266, .6f, .87f) }
                p.glow(x, 2f, 15f, 0xFF8A3C, .28f + .1f * sway(t, .7f))
            }
            BubbleFeat.MOON -> {
                val u = turn(t, 3.8f) * 3.8f; val jump = if (u < .5f) 2.800f * bell(u / .5f) else if (u < .9f) 1.400f * bell((u - .5f) / .4f) else 0f; val x = w - 41f; val y = -jump; if (w < 62f) return
                val ear = .12f * sway(t, 1.9f); val c = 0xFFFDF6
                oval(p, x - 1f, y - 3.400f, 5.700f, 4f, c); p.dot(x - 6.400f, y - 3.400f, 1.800f, c, 1f); oval(p, x + 4f, y - 6f, 3.400f, 3f, c); oval(p, x + 2.700f - ear * 6, y - 8.800f + jump * .3f, 1.200f, 2.900f, c, 1f, -.35f + ear); oval(p, x + 4.700f - ear * 4, y - 9f + jump * .3f, 1.200f, 2.900f, c, 1f, .05f + ear); oval(p, x + 4.700f - ear * 4, y - 9f + jump * .3f, .5f, 1.900f, 0xFFB7C5, 1f, .05f + ear)
                p.dot(x + 5.200f, y - 6.300f, .75f, 0xC23A4F, 1f); oval(p, x + 2f, y - .6f, 2.200f, 1f, c); oval(p, x - 3.500f, y - .6f, 2.700f, 1.100f, c)
                for ((sx, sy, s) in listOf(Triple(7f, 1f, .42f), Triple(w * .45f, 0f, .30f))) p.art(SPARK, sx, sy, 0f, s * (.75f + .25f * sway(t, 2.4f, sx)), 0xFFEBB8, 1f)
            }
            BubbleFeat.LETTER -> {
                val u = turn(t, 1.5f) * 1.5f; val s = 1f + if (u < .2f) .13f * bell(u / .2f) else if (u > .28f && u < .5f) .08f * bell((u - .28f) / .22f) else 0f; val x = w - 13f; val y = 2f
                val l = FloatArray(56) { i -> val g = (i / 2) * TAU / 28; val r = 10.300f + .9f * sin(g * 7f) + .5f * sin(g * 3f + 1f); if (i % 2 == 0) x + cos(g) * r else y + sin(g) * r }
                p.dot(x + .8f, y + 1.200f, 10.500f, 0x5A0F26, .30f); p.area(l, 0xB91F45, 1f); p.ring(x, y, 7.600f, .9f, 0x8A1232, .9f); p.art(HEART, x, y + .3f, 0f, .58f * s, 0xFF7E98, 1f); p.line(x - 6f, y - 5.800f, x - 3.200f, y - 7.600f, 1.200f, 0xFFB3C2, .8f)
            }
            BubbleFeat.INK -> {
                // lingkaran kuas yang dilukis ulang pelan-pelan, dan cap merah di bawahnya
                val x = w - 14f; val y = 0f; val u = turn(t, 7f); val draw = min(1f, u / .32f); val a = if (u > .86f) (1f - u) / .14f else 1f; val n = 26
                for (i in 0 until (n * draw).toInt()) { val g = -2.2f + i * 5.7f / n; val d = -2.2f + (i + 1) * 5.7f / n; val b = 3.200f - 2.300f * i / n; p.line(x + cos(g) * 8.500f, y + sin(g) * 8.500f, x + cos(d) * 8.500f, y + sin(d) * 8.500f, b, 0xEAF6FA, a) }
                val hx = 9f; val hy = h - 7f; p.box(hx, hy, 9f, 9f, 0xC8352B, 1f); p.box(hx + 1.600f, hy + 1.700f, 5.800f, .9f, 0xFFE9DF, .95f); p.box(hx + 1.600f, hy + 4.100f, 5.800f, .9f, 0xFFE9DF, .95f); p.box(hx + 4.100f, hy + 1.700f, .9f, 5.800f, 0xFFE9DF, .95f); p.box(hx + 1.600f, hy + 6.600f, 5.800f, .8f, 0xFFE9DF, .95f)
            }
            BubbleFeat.SAKURA -> {
                val g = .8f * sway(t, 4f); val far = min(92f, w * .5f)
                val l = listOf(w + 2f to 9f, w - far * .22f to 1.500f, w - far * .5f to -2f + g * .4f, w - far * .78f to -2.500f + g * .8f, w - far to -6f + g)
                for (i in 0 until 4) p.line(l[i].first, l[i].second, l[i + 1].first, l[i + 1].second, 3.200f - i * .65f, 0x6B4436, 1f); p.line(l[1].first, l[1].second, l[1].first + 5f, -6.500f + g * .5f, 1.300f, 0x6B4436, 1f); p.line(l[2].first, l[2].second, l[2].first - 7f, 4f + g, 1.200f, 0x6B4436, 1f)
                for ((i, b) in listOf(Triple(w - 7f, 2f, 1.15f), Triple(w - far * .22f + 5f, -6.500f + g * .5f, .85f), Triple(w - far * .36f, 0f + g * .2f, 1f), Triple(w - far * .5f - 7f, 4f + g, .75f), Triple(w - far * .68f, -3f + g * .7f, .9f), Triple(w - far, -5.500f + g, .7f)).withIndex()) bloom(p, b.first, b.second, b.third, i * .5f + .1f * sway(t, 4f, i * .1f), i % 2 == 0)
            }
            BubbleFeat.RAIN -> {
                // katak berteduh di bawah daun
                val x = w - 22f; val b = .35f * sway(t, 2.2f); val g = .5f * sway(t, 3.1f)
                for (i in 0 until 5) { val u = turn(t, .9f, rnd(i, 25)); val rx = w * (.06f + .7f * rnd(i + floor(t / .9f + rnd(i, 25)).toInt(), 26)); if (u < .5f) p.line(rx, -12f + 24f * u, rx - .6f, -9f + 22f * u, .9f, 0xCDEBFF, .8f) else { val k = (u - .5f) * 2; p.dot(rx - 4f * k - .5f, -1f - 3f * bell(k), .7f, 0xCDEBFF, 1f - k); p.dot(rx + 4f * k, -1f - 3f * bell(k), .7f, 0xCDEBFF, 1f - k) } }
                p.line(x + 8f, 2f, x + 6.500f + g, -9f, 1.300f, 0x3F7F46, 1f)
                oval(p, x, -.6f - b * .3f, 6.800f, 4.300f + b * .5f, 0x6CC24A); oval(p, x, .8f, 4.600f, 2.700f, 0xD9F2B4); for (e in listOf(-3.300f, 3.300f)) { p.dot(x + e, -4.600f - b * .5f, 2.400f, 0x6CC24A, 1f); if (turn(t, 3.7f) * 3.7f < .15f) p.line(x + e - 1.300f, -4.700f, x + e + 1.300f, -4.700f, .9f, 0x24481A, 1f) else { p.dot(x + e, -4.800f - b * .5f, 1.700f, 0xFFFFFF, 1f); p.dot(x + e - .3f, -4.700f - b * .5f, 1f, 0x16240F, 1f) } }
                p.line(x - 2f, -1.600f, x, -1f, .8f, 0x2F5E22, 1f); p.line(x, -1f, x + 2f, -1.600f, .8f, 0x2F5E22, 1f); p.dot(x - 4.600f, -1f, .9f, 0xFF9C9C, .8f); p.dot(x + 4.600f, -1f, .9f, 0xFF9C9C, .8f); oval(p, x - 5.600f, 3f, 2.300f, 1.200f, 0x57A83B); oval(p, x + 5.600f, 3f, 2.300f, 1.200f, 0x57A83B)
                val lx = x + 4f + g; p.area(floatArrayOf(lx - 13f, -6.500f, lx - 9f, -9.800f, lx - 2f, -11.800f, lx + 6f, -11f, lx + 11f, -7.500f, lx + 12f, -5f, lx + 5f, -7f, lx - 4f, -7.200f), 0x4FAF57, 1f); p.line(lx - 11f, -7f, lx + 10f, -7.600f, .8f, 0x8FDD8A, .9f)
            }
            BubbleFeat.STORM -> {
                // arus yang berlari mengelilingi tepinya
                val l = outline(f.shape, w, h); val whole = 2 * (w + h)
                for (k in 0..1) { val from = turn(t, 2.9f, k * .5f); var last: Pair<Float, Float>? = null; for (i in 0..9) { val (x, y) = along(l, (from + i * 5.200f / whole) % 1f); val q = floor(t * 18f).toInt() + i * 7 + k * 50; val now = (x + (rnd(q, 27) - .5f) * 4.200f) to (y + (rnd(q, 28) - .5f) * 4.200f).coerceAtLeast(-11f); last?.let { p.line(it.first, it.second, now.first, now.second, 3.200f, 0x7F8FFF, .35f * bell(i / 9f)); p.line(it.first, it.second, now.first, now.second, 1.100f, 0xFFFFFF, .25f + .7f * bell(i / 9f)) }; last = now } }
                val b = flash(t); p.glow(w - 13f, 0f, 20f, 0xFFE45C, .40f + .45f * b); p.art(BOLT, w - 13f, -.5f, 8f, 1.050f, 0x0A0C22, 1f); p.art(BOLT, w - 13f, -.5f, 8f, .88f, if (b > .5f) 0xFFFFFF else 0xFFE45C, 1f)
            }
            BubbleFeat.AURORA -> {
                // tumpukan salju di atas bubble
                val n = (w / 3f).toInt().coerceIn(8, 90); val l = FloatArray((n + 1) * 4); val from = 9f; val to = w - 9f
                for (i in 0..n) { val x = from + (to - from) * i / n; val e = bell(i / n.toFloat()).pow(.3f); l[i * 2] = x; l[i * 2 + 1] = .8f - e * (3f + 1.300f * sin(x * .085f) + .8f * sin(x * .19f)); val j = n * 2 + 1 - i; l[j * 2] = x; l[j * 2 + 1] = .8f + e * (1.700f + 1.700f * sin(x * .23f + 1f)) }
                p.area(l, 0xF4FAFF, 1f); val x = w - 22f // manusia salju
                p.dot(x, -3.800f, 4.200f, 0xFFFFFF, 1f); p.dot(x, -8.300f, 3f, 0xFFFFFF, 1f); p.dot(x - 1f, -8.800f, .5f, 0x1B2330, 1f); p.dot(x + 1f, -8.800f, .5f, 0x1B2330, 1f); tri(p, x, -8.300f, x + 3f, -7.700f, x, -7.300f, 0xFF8A3C); p.line(x - 2.700f, -6.200f, x + 2.700f, -6.200f, 1.500f, 0xE5484D, 1f); p.line(x + 1.800f, -6f, x + 3f + .6f * sway(t, 1.7f), -3.300f, 1.400f, 0xE5484D, 1f); p.dot(x, -3.300f, .5f, 0x1B2330, 1f)
                for (i in 0 until (w / 26f).toInt().coerceIn(3, 10)) { val u = turn(t, 7f + 4f * rnd(i, 29), rnd(i, 30)); p.dot(w * rnd(i, 31) + 6f * sway(t, 4f, rnd(i, 32)), -10f + u * (h + 9f), .7f + .8f * rnd(i, 33), 0xFFFFFF, .8f * bell(u)) }
            }
            BubbleFeat.WAVE -> {
                val top = { x: Float -> -1f - 1.700f * sin(x * .17f + t * 1.5f) * bell(((x - 6f) / (w - 12f))) }
                val n = (w / 4f).toInt().coerceIn(6, 80); val l = FloatArray((n + 1) * 4); for (i in 0..n) { val x = 7f + (w - 14f) * i / n; l[i * 2] = x; l[i * 2 + 1] = top(x) - 1.300f * bell(i / n.toFloat()); val j = n * 2 + 1 - i; l[j * 2] = x; l[j * 2 + 1] = 1f }; p.area(l, 0xF2F8FC, 1f)
                val bx = 20f + (w - 40f) * turn(t, 26f, .12f); val y = top(bx); val g = (top(bx + 5f) - top(bx - 5f)) * .09f; val c = cos(g); val s = sin(g); if (w < 60f) return
                fun at(px: Float, py: Float) = floatArrayOf(bx + px * c - py * s, y + px * s + py * c)
                fun shape(vararg v: Float) = FloatArray(v.size) { i -> at(v[i / 2 * 2], v[i / 2 * 2 + 1])[i % 2] }
                p.area(shape(-7f, -2.400f, 7.500f, -2.400f, 4.800f, 1.200f, -4.800f, 1.200f), 0x7A4A2A, 1f); p.area(shape(-7f, -2.400f, 7.500f, -2.400f, 7f, -1.500f, -6.400f, -1.500f), 0xE9C48F, 1f); p.area(shape(-.4f, -10.500f, .5f, -10.500f, .5f, -2f, -.4f, -2f), 0x5B3620, 1f); p.area(shape(.9f, -10f, 6.600f, -3.300f, .9f, -3.300f), 0xFFFDF6, 1f); p.area(shape(-.9f, -8.600f, -5f, -3.300f, -.9f, -3.300f), 0xE5543F, 1f)
            }
            BubbleFeat.KOI -> {
                val g = .5f * sway(t, 4.2f); for ((x, r, d) in listOf(Triple(w - 32f, 6.500f, .2f), Triple(w - 12f, 8.500f, -.1f), Triple(13f, 5f, .1f))) { if (x < 8f) continue; val y = (if (x < w / 2) h - 2f else 2f) + g * .5f; oval(p, x, y + .8f, r, r * .44f, 0x0A3A2C, .6f, d); oval(p, x, y, r, r * .42f, 0x4FAE63, 1f, d); tri(p, x, y, x + r * .95f, y - r * .24f, x + r * .98f, y + r * .05f, 0x17474A); p.line(x, y, x - r * .8f, y, .6f, 0x93DB8E, .9f) }
                val x = w - 14f; val y = 1f + g * .5f; for (i in listOf(0, 6, 1, 5, 2, 4, 3)) { val d = (i - 3) * .42f; val tall = 9.500f - abs(i - 3) * .8f; oval(p, x + sin(d) * tall * .55f, y - cos(d) * tall * .55f, 2f, tall * .56f, if (i % 2 == 0) 0xFF9DBE else 0xFFC7DA, 1f, d) }; p.dot(x, y - 1.300f, 1.800f, 0xFFD96B, 1f)
            }
        }
    }

    /** Titik pada bagian [u] (0..1) dari keliling [l]. */
    private fun along(l: FloatArray, u: Float): Pair<Float, Float> {
        val n = l.size / 2; var all = 0f; fun len(i: Int): Float { val j = (i + 1) % n; val dx = l[j * 2] - l[i * 2]; val dy = l[j * 2 + 1] - l[i * 2 + 1]; return sqrt(dx * dx + dy * dy) }
        for (i in 0 until n) all += len(i); var d = u * all
        for (i in 0 until n) { val e = len(i); if (d <= e && e > 0f) { val j = (i + 1) % n; val k = d / e; return (l[i * 2] + (l[j * 2] - l[i * 2]) * k) to (l[i * 2 + 1] + (l[j * 2 + 1] - l[i * 2 + 1]) * k) }; d -= e }
        return l[0] to l[1]
    }

    private fun bloom(p: WallPen, x: Float, y: Float, s: Float, turn: Float, pale: Boolean) {
        for (i in 0 until 5) { val g = i * TAU / 5 + turn; oval(p, x + cos(g) * 2.700f * s, y + sin(g) * 2.700f * s, 2.700f * s, 2f * s, if (pale) 0xFFDCE9 else 0xFFB6D0, 1f, g) }
        for (i in 0 until 5) { val g = i * TAU / 5 + turn + .6f; p.line(x, y, x + cos(g) * 1.900f * s, y + sin(g) * 1.900f * s, .5f * s, 0xE0537F, .9f) }; p.dot(x, y, 1f * s, 0xFFE08A, 1f)
    }

    private fun puff(p: WallPen, x: Float, y: Float, s: Float, a: Float) {
        val l = listOf(Triple(-3.200f, .6f, 3.400f), Triple(2.800f, 1.200f, 3.300f), Triple(.4f, -2.800f, 3.700f), Triple(-.6f, 2.600f, 2.700f))
        for ((dx, dy, r) in l) p.dot(x + dx * s, y + dy * s + .7f, (r + .5f) * s, 0x8A4A1C, .55f * a)
        for ((dx, dy, r) in l) p.dot(x + dx * s, y + dy * s, r * s, 0xFFF6DF, a); for ((dx, dy, r) in l) p.dot(x + dx * s - .6f * s, y + dy * s - .7f * s, r * s * .55f, 0xFFFFFF, .8f * a)
        p.dot(x + .3f * s, y + .5f * s, 1.700f * s, 0xF2B84B, a)
    }
}
