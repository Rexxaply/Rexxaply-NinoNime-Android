package com.ninonime.app.data.komik

import kotlin.math.abs
import kotlin.math.sign

/**
 * Matematika murni zoom pembaca (tanpa Android/Compose, diuji di jvm-tests).
 * Konvensi: transformasi berpusat di TENGAH kontainer; posisi layar = tengah + (titik − tengah) × skala + offset.
 */
object ZoomMath {
    const val MIN_SCALE = 1f
    const val MAX_SCALE = 8f
    /** Batas bawah elastis saat mencubit keluar: tidak mengecil jauh (tak ada bingkai hitam tebal). */
    const val MIN_ELASTIC = 0.95f
    const val DOUBLE_TAP_SCALE = 2.5f

    /** Batas geser satu sumbu: gambar yang diperbesar tidak boleh terlepas dari tepi kontainer. */
    fun maxOffset(viewport: Float, scale: Float): Float = (viewport * (scale - 1f)).coerceAtLeast(0f) / 2f

    fun clampOffset(offset: Float, viewport: Float, scale: Float): Float { val m = maxOffset(viewport, scale); return offset.coerceIn(-m, m) }

    /**
     * Offset baru setelah skala berubah dengan faktor [k] (= skala baru / skala lama) supaya titik di bawah [focal] (koordinat layar)
     * tetap di tempatnya, sehingga bagian yang dicubit tetap berada di bawah jari.
     */
    fun focalOffset(offset: Float, focal: Float, viewport: Float, k: Float): Float = (focal - viewport / 2f) * (1f - k) + offset * k

    /** Kurva resistensi karet: makin jauh ditarik makin berat, tak pernah melewati [cap]. Nol di titik nol, ganjil terhadap tanda. */
    fun rubber(overshoot: Float, cap: Float): Float {
        if (overshoot == 0f || cap <= 0f) return 0f
        return sign(overshoot) * (1f - 1f / ((abs(overshoot) * 0.55f) / cap + 1f)) * cap
    }

    /** Skala yang boleh sedikit keluar [lo]..[hi] saat mencubit (elastis, maks [loSlack]/[hiSlack] di luar batas). */
    fun elasticScale(raw: Float, lo: Float = MIN_SCALE, hi: Float = MAX_SCALE, loSlack: Float = lo - MIN_ELASTIC, hiSlack: Float = 0.6f): Float = when {
        raw < lo -> lo + rubber(raw - lo, loSlack)
        raw > hi -> hi + rubber(raw - hi, hiSlack)
        else -> raw
    }

    /** Skala yang dikunci ke rentang sah (tujuan pantulan spring saat jari dilepas). */
    fun settleScale(scale: Float, lo: Float = MIN_SCALE, hi: Float = MAX_SCALE): Float = scale.coerceIn(lo, hi)

    /** Skala tujuan ketuk dua kali: zoom ke [DOUBLE_TAP_SCALE] bila belum diperbesar, selain itu kembali ke 1×. */
    fun doubleTapTarget(scale: Float, tapScale: Float = DOUBLE_TAP_SCALE): Float = if (scale > 1.05f) 1f else tapScale
}
