package com.ninonime.desktop.layout

import kotlin.math.min

/** Letak satu sampul di banner rekomendasi (dp, dari sudut kiri atas banner). */
data class CoverSpot(val x: Float, val scale: Float, val visible: Boolean)

/**
 * Susunan banner: sampul utama utuh (2:3) lalu sampul berikutnya mengecil di kanannya.
 * Jumlah yang tampil = sebanyak yang muat utuh, dan semuanya dirapatkan ke tepi kanan.
 */
data class HeroLayout(val m: Metrics, val total: Int) {
    private val side = !m.compact
    val height = if (side) min(m.body * .74f, m.content * .5f).coerceIn(300f, 980f) else (m.body * .78f).coerceIn(400f, 620f)
    val coverH = if (side) height * .76f else min(height - 248f, m.content * .95f)      // 248 = tempat judul dua baris, keterangan, tombol, dan penanda giliran
    val coverW = coverH * 2 / 3
    val top = if (side) height * .1f else 14f
    private val gap = (m.content * .018f).coerceIn(12f, 40f)
    private val step = coverW * NEXT + gap
    private val textMin = m.pad + (m.content * (if (m.mode == WindowMode.SMALL) .4f else .34f)).coerceIn(270f, 1000f)

    /** Jumlah sampul berikutnya yang tampil. */
    val next: Int = if (!side) 0 else ((m.content - m.pad - coverW - textMin) / step).toInt().coerceIn(0, maxOf(0, total - 2))
    private val x0 = if (side) m.content - m.pad - coverW - next * step else (m.content - coverW) / 2

    /** Lebar tempat judul dan sinopsis di kiri sampul. */
    val textW = if (side) x0 - m.pad - (m.content * .025f).coerceIn(20f, 60f) else m.content - 2 * m.pad
    val textTop = if (side) 10f else top + coverH + 8
    val textBottom = if (side) height * .14f else 30f
    val title = if (side) min(m.content * .04f, height * .1f).coerceIn(26f, 92f) else 25f
    val showSynopsis = side && height > 380

    /** [d] = jarak dari sampul utama: 0 utama, 1.. berikutnya, total-1 yang baru saja lewat. */
    fun spot(d: Int): CoverSpot = when {
        d == 0 -> CoverSpot(x0, 1f, true)
        d <= next -> CoverSpot(x0 + coverW + gap + (d - 1) * step, NEXT, true)
        d == total - 1 -> CoverSpot(x0 - coverW * .1f, .86f, false)
        else -> CoverSpot(x0 + coverW + gap + next * step, NEXT, false)
    }

    companion object { const val NEXT = .62f }
}
