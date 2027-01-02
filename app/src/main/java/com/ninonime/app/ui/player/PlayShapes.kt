package com.ninonime.app.ui.player

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin

/**
 * Bentuk tombol putar, jeda, dan memuat. Ketiganya punya susunan titik yang sama (belahan kanan lalu kiri, masing-masing [HALF] titik searah jarum jam),
 * jadi yang satu bisa berubah menjadi yang lain hanya dengan mencampur titiknya. Koordinat -1..1 dengan pusat di tengah. Murni (diuji di JVM).
 */
internal object PlayShapes {
    private const val OUT = 56
    private const val IN = 8
    /** Banyaknya titik tiap belahan; larik bentuk berisi x,y bergantian untuk dua belahan. */
    const val HALF = OUT + IN
    const val SIZE = HALF * 2 * 2

    /** Lama satu bentuk memuat bertahan sebelum jadi bentuk berikutnya. */
    const val STEP_MS = 620L

    private class P(val x: Float, val y: Float, val r: Float = 0f)

    /** Segitiga membulat yang terbelah di tengah; potongannya menempel, jadi terlihat satu bentuk. */
    val play: FloatArray = run {
        val l = -.56f; val t = .92f; val h = .84f; val cut = h * t / (t - l); val r = .24f
        shape(listOf(P(0f, -cut), P(t, 0f, r), P(0f, cut)), listOf(P(0f, cut), P(l, h, r), P(l, -h, r), P(0f, -cut)))
    }

    /** Dua batang tebal membulat. */
    val pause: FloatArray = run {
        val a = .17f; val b = .62f; val h = .78f; val r = .17f
        shape(
            listOf(P(a, -h + r), P(a, -h, r), P(b, -h, r), P(b, h, r), P(a, h, r), P(a, h - r)),
            listOf(P(-a, h - r), P(-a, h, r), P(-b, h, r), P(-b, -h, r), P(-a, -h, r), P(-a, -h + r)),
        )
    }

    /** Bentuk memuat bergantian: (banyak tonjolan, tinggi tonjolan, jari-jari). */
    private val BLOBS = listOf(Triple(8, .075f, .84f), Triple(3, .13f, .80f), Triple(4, .16f, .78f), Triple(2, .20f, .76f), Triple(5, .10f, .82f))

    private fun radius(k: Int, th: Double): Float { val (n, amp, r) = BLOBS[k]; return r * (1f + amp * cos(n * th).toFloat()) }

    /** Titik bentuk memuat pada waktu [ms] sejak mulai, belum diputar ([spin]). Ditulis ke [out]. */
    fun loader(ms: Long, out: FloatArray) {
        val step = (ms.coerceAtLeast(0) / STEP_MS).toInt(); val f = smooth((ms.coerceAtLeast(0) % STEP_MS) / STEP_MS.toFloat())
        val a = step % BLOBS.size; val b = (step + 1) % BLOBS.size
        fun rad(th: Double) = mix(radius(a, th), radius(b, th), f)
        for (side in 0..1) {
            val from = if (side == 0) -PI / 2 else PI / 2; var o = side * HALF * 2
            for (i in 0 until OUT) { val th = from + PI * i / (OUT - 1); val r = rad(th); out[o++] = r * cos(th).toFloat(); out[o++] = r * sin(th).toFloat() }
            val y0 = rad(from + PI) * sin(from + PI).toFloat(); val y1 = rad(from) * sin(from).toFloat()
            for (i in 1..IN) { out[o++] = 0f; out[o++] = mix(y0, y1, i / (IN + 1f)) }
        }
    }

    /** Putaran bentuk memuat dalam derajat: terus berjalan, sedikit lebih cepat saat bentuknya berganti. */
    fun spin(ms: Long): Float { val t = ms.coerceAtLeast(0); return t * 360f / 4200f + (t / STEP_MS) * 50f + smooth((t % STEP_MS) / STEP_MS.toFloat()) * 50f }

    /** Sudut akhir terdekat yang searah putaran. Jeda sama saja bila terbalik, jadi cukup setengah putaran. */
    fun rest(now: Float, half: Boolean): Float { val s = if (half) 180f else 360f; val k = kotlin.math.floor(now / s); return if (now - k * s < 8f) k * s else (k + 1) * s }

    fun mix(a: Float, b: Float, t: Float) = a + (b - a) * t
    fun smooth(t: Float): Float { val x = t.coerceIn(0f, 1f); return x * x * x * (x * (x * 6f - 15f) + 10f) }

    private fun shape(right: List<P>, left: List<P>): FloatArray {
        val out = FloatArray(SIZE); var o = 0
        for (side in listOf(right, left)) {
            val line = resample(rounded(side), OUT); line.forEach { (x, y) -> out[o++] = x; out[o++] = y }
            val (ax, ay) = line.last(); val (bx, by) = line.first()
            for (i in 1..IN) { val t = i / (IN + 1f); out[o++] = mix(ax, bx, t); out[o++] = mix(ay, by, t) }
        }
        return out
    }

    /** Garis lewat titik-titik [pts] dengan sudut dilengkungkan sejauh r-nya. */
    private fun rounded(pts: List<P>): List<Pair<Float, Float>> {
        val out = ArrayList<Pair<Float, Float>>()
        for ((i, p) in pts.withIndex()) {
            if (p.r <= 0f || i == 0 || i == pts.lastIndex) { out += p.x to p.y; continue }
            fun toward(q: P): Pair<Float, Float> { val d = hypot(q.x - p.x, q.y - p.y); val k = (p.r / d).coerceAtMost(1f); return mix(p.x, q.x, k) to mix(p.y, q.y, k) }
            val (ax, ay) = toward(pts[i - 1]); val (bx, by) = toward(pts[i + 1])
            for (s in 0..14) { val t = s / 14f; val u = 1 - t; out += (u * u * ax + 2 * u * t * p.x + t * t * bx) to (u * u * ay + 2 * u * t * p.y + t * t * by) }
        }
        return out
    }

    /** [n] titik berjarak sama di sepanjang garis [l], ujungnya ikut. */
    private fun resample(l: List<Pair<Float, Float>>, n: Int): List<Pair<Float, Float>> {
        val seg = l.zipWithNext { a, b -> hypot(b.first - a.first, b.second - a.second) }; val total = seg.sum()
        val out = ArrayList<Pair<Float, Float>>(n); var i = 0; var done = 0f
        for (k in 0 until n) {
            val want = total * k / (n - 1)
            while (i < seg.lastIndex && done + seg[i] < want) { done += seg[i]; i++ }
            val t = if (seg[i] <= 0f) 0f else ((want - done) / seg[i]).coerceIn(0f, 1f)
            out += mix(l[i].first, l[i + 1].first, t) to mix(l[i].second, l[i + 1].second, t)
        }
        return out
    }
}
