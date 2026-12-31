package com.ninonime.app.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Gerak kartu Gacha sebagai fungsi waktu (murni, diuji jvm-tests). `s` = detik sejak mulai mengacak, `r` = detik sejak kartunya mulai dibuka.
 * Urutan membuka: kartu menciut sambil bergetar ([POP] detik), berputar satu setengah kali sambil meletup membesar, kilat putih, lalu memantul diam.
 */
object GachaMotion {
    /** Saat sampulnya meletup: kilat, gelombang, dan percikan dimulai di sini. */
    const val POP = .72f
    private const val CHARGE = .42f
    private const val FLIP_END = 1.02f
    /** Saat judul dan tombolnya boleh muncul. */
    const val TEXT_AT = 1.05f

    private fun wave(hz: Float, t: Float, shift: Float = 0f) = sin(2f * PI.toFloat() * hz * t + shift)
    private fun part(x: Float, from: Float, to: Float) = ((x - from) / (to - from)).coerceIn(0f, 1f)
    private fun out(x: Float) = 1f - (1f - x).pow(3)

    /** Goyangan makin kencang selama mengacak. */
    private fun power(s: Float) = part(s, 0f, 1.7f)
    fun shakeTurn(s: Float): Float = (7f + 9f * power(s)) * wave(7.5f, s) + 2.5f * power(s) * wave(12.5f, s, 1f)
    fun shakeX(s: Float): Float = (3f + 6f * power(s)) * wave(9.3f, s)
    fun shakeY(s: Float): Float = (2f + 4f * power(s)) * wave(8.1f, s)
    fun shakeScale(s: Float): Float = 1f + .07f * power(s) * abs(wave(3.2f, s))

    /** Getaran pendek saat menahan, tepat sebelum terbuka; berhenti begitu kartunya berputar. */
    fun chargeTurn(r: Float): Float = if (r in 0f..CHARGE) 9f * (1f - .4f * r / CHARGE) * wave(15f, r) else 0f

    /** Sudut putar: 0 = "?", berakhir di 540 (sampul menghadap depan). */
    fun flip(r: Float): Float = 540f * out(part(r, CHARGE, FLIP_END))
    /** true = sisi sampul yang menghadap ke depan pada sudut [deg]. */
    fun front(deg: Float): Boolean = cos(deg * PI.toFloat() / 180f) < 0f

    fun popScale(r: Float): Float = when {
        r <= 0f -> 1f
        r < CHARGE -> 1f - .16f * out(r / CHARGE)
        r < POP -> .84f + .38f * out(part(r, CHARGE, POP))
        else -> (r - POP).let { 1f + .22f * exp(-4.6f * it) * cos(10f * it) }
    }

    /** Kilat putih di atas kartu dan pancarannya. */
    fun flash(r: Float): Float = if (r < POP) 0f else exp(-5.2f * (r - POP))
    /** Sinar berputar di belakang kartu: meledak saat terbuka, lalu tinggal redup. */
    fun rays(r: Float): Float = if (r < POP) 0f else .20f + .60f * exp(-1.5f * (r - POP))
    /** Umur gelombang ke-[n] (0..1); 1 = habis. */
    fun ring(r: Float, n: Int): Float = part(r, POP + n * .13f, POP + n * .13f + .75f)
    /** Letak kilau yang menyapu sampul (0..1), -1 = tidak ada: sekali saat terbuka, lalu berulang. */
    fun shine(r: Float): Float {
        val x = r - POP - .22f
        if (x < 0f) return -1f
        val y = x % 3.6f
        return if (y < .75f) y / .75f else -1f
    }
    /** Kilau pada kartu tertutup yang sedang menunggu diketuk. */
    fun idleShine(t: Float): Float = (t % 3.2f).let { if (it < .9f) it / .9f else -1f }
    fun idleFloat(t: Float): Float = wave(.32f, t)

    /** Jarak kartu samping dari tengah (1 = di tempatnya): bolak-balik ke belakang kartu utama seperti dikocok, melompat keluar saat terbuka. */
    fun spread(s: Float): Float = 1f - .85f * (.5f - .5f * cos(2f * PI.toFloat() * SHUFFLE * s))
    /** Sisi kartu samping tertukar tepat saat tersembunyi di belakang kartu utama. */
    fun swapped(s: Float): Boolean = floor(SHUFFLE * s + .5f).toInt() % 2 == 1
    fun spreadPop(r: Float): Float = when { r < CHARGE -> 1f - .85f * out(r / CHARGE); r < POP -> .15f; else -> 1f + (-.85f * exp(-5f * (r - POP)) * cos(8f * (r - POP))) }
    private const val SHUFFLE = 1.7f
}
