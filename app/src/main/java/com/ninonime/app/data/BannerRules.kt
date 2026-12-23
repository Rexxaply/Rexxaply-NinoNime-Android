package com.ninonime.app.data

/** Info video sumber: [w]×[h] sudah memperhitungkan rotasi. */
class BannerInfo(val durMs: Long, val w: Int, val h: Int, val bytes: Long)

/** Batas foto dan banner profil serta hitungan pangkas video banner. Murni, dipakai HP dan PC supaya aturannya selalu sama. */
object BannerRules {
    /** Rasio banner yang disimpan (5:4). */
    const val ASPECT = 1.25f
    const val MAX_MS = 8_000L
    const val MIN_MS = 1_000L
    /** GIF dan video banner jadi. */
    const val MAX_BYTES = 15_000_000L
    /** Video sumber yang boleh dipilih untuk dipangkas (hasil akhir tetap ≤ [MAX_BYTES]). */
    const val SOURCE_MAX = 30_000_000L
    /** Avatar dimuat di banyak tempat, jadi GIF-nya dibatasi lebih kecil. */
    const val AVATAR_GIF_MAX = 3_000_000
    private const val OUT_MAX_W = 1080

    /** Ukuran bingkai hasil potong (px sumber) dan keluaran (px, genap). */
    fun geometry(info: BannerInfo): IntArray {
        val w = info.w.toFloat(); val h = info.h.toFloat()
        val cw = minOf(w, h * ASPECT); val ch = cw / ASPECT
        val ow = (minOf(cw, OUT_MAX_W.toFloat()).toInt() / 2 * 2).coerceAtLeast(2)
        val oh = ((ow / ASPECT).toInt() / 2 * 2).coerceAtLeast(2)
        return intArrayOf(cw.toInt(), ch.toInt(), ow, oh)
    }

    /**
     * Bitrate video target (bps). Dikodekan ulang, jadi harus lebih tinggi dari sumber supaya tidak pecah (blok/pita warna):
     * ≥ 1,7× bitrate sumber untuk piksel yang tetap tampil, dan minimal ~0,17 bit per piksel per frame (30 fps).
     * Batas atas: anggaran 15 MB (×0,85 untuk selisih encoder) dan 14 Mbps.
     */
    fun targetBps(info: BannerInfo, durMs: Long, scale: Float = 1f): Int {
        val sec = (durMs / 1000f).coerceAtLeast(0.5f)
        val budget = MAX_BYTES * 8f * 0.85f / sec
        val g = geometry(info)
        val px = (g[2] * g[3]).toFloat()
        val frac = (px / (info.w.toFloat() * info.h)).coerceAtMost(1f)
        val srcBps = if (info.bytes > 0) info.bytes * 8f / (info.durMs / 1000f) else 6_000_000f
        val want = maxOf(srcBps * frac * 1.7f, px * 30f * 0.17f)
        return (minOf(budget, want, 14_000_000f) * scale).toInt().coerceAtLeast(900_000)
    }

    /** Hasil [bytes] masih di atas batas: bitrate untuk percobaan berikutnya. */
    fun lower(bps: Int, bytes: Long): Int = (bps * MAX_BYTES * 0.9f / bytes.coerceAtLeast(1L)).toInt().coerceAtLeast(700_000)

    /** Perkiraan ukuran hasil (byte). */
    fun estimateBytes(info: BannerInfo, durMs: Long): Long = (targetBps(info, durMs).toLong() * durMs / 8000L * 1.03).toLong()

    /** Rentang setelah ujungnya digeser dari [s]..[e] ke [toS]..[toE]: paling lama 8 detik, paling pendek 1 detik (ms). */
    fun range(s: Float, e: Float, toS: Float, toE: Float, dur: Float): Pair<Float, Float> {
        var a = toS; var b = toE
        val max = MAX_MS.toFloat(); val min = minOf(MIN_MS.toFloat(), dur)
        if (b - a > max) { if (a != s) b = a + max else a = b - max }
        if (b - a < min) { if (a != s) a = b - min else b = a + min }
        return a.coerceIn(0f, dur) to b.coerceIn(0f, dur)
    }
}
