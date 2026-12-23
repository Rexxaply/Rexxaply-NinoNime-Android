package com.ninonime.app.data

import kotlin.math.abs
import kotlin.math.roundToInt

/** Hitungan pemilih warna profil: ubah antara RGB dan rona/kepekatan/terang, serta tulis dan baca kode HEX, RGB, HSL. Murni, dipakai HP dan PC. */
object ColorPick {
    enum class Format { HEX, RGB, HSL }

    /** [h] rona 0..360, [s] kepekatan dan [v] terang 0..1. */
    data class Hsv(val h: Float, val s: Float, val v: Float)

    fun hsv(rgb: Int): Hsv {
        val r = ((rgb shr 16) and 255) / 255f; val g = ((rgb shr 8) and 255) / 255f; val b = (rgb and 255) / 255f
        val max = maxOf(r, g, b); val d = max - minOf(r, g, b)
        return Hsv(hue(r, g, b, max, d), if (max == 0f) 0f else d / max, max)
    }

    fun rgb(c: Hsv): Int = mix(c.h, c.v * c.s, c.v * (1 - c.s))

    /** Posisi penunjuk untuk warna [rgb]. Abu-abu dan hitam tidak punya rona, jadi rona [old] dipertahankan supaya penunjuknya tidak melompat. */
    fun follow(old: Hsv, rgb: Int): Hsv {
        if (rgb(old) == rgb and 0xFFFFFF) return old
        val n = hsv(rgb)
        return if (n.v == 0f) Hsv(old.h, old.s, 0f) else if (n.s == 0f) Hsv(old.h, 0f, n.v) else n
    }

    /** Isi kolom kode. */
    fun text(rgb: Int, f: Format): String = when (f) {
        Format.HEX -> ProfileThemeMath.hex(rgb)
        Format.RGB -> "${(rgb shr 16) and 255}, ${(rgb shr 8) and 255}, ${rgb and 255}"
        Format.HSL -> hsl(rgb).joinToString(", ")
    }

    /** Yang disalin: bentuk yang langsung bisa ditempel di CSS atau aplikasi desain. */
    fun code(rgb: Int, f: Format): String = when (f) {
        Format.HEX -> text(rgb, f)
        Format.RGB -> "rgb(${text(rgb, f)})"
        Format.HSL -> hsl(rgb).let { "hsl(${it[0]}, ${it[1]}%, ${it[2]}%)" }
    }

    /** Hanya huruf yang mungkin ada di kode [f]; kode lengkap yang ditempel (mis. "rgb(…)") ikut dirapikan. */
    fun clean(t: String, f: Format): String =
        if (f == Format.HEX) t.uppercase().filter { it in '0'..'9' || it in 'A'..'F' }.take(6).let { if (it.isEmpty()) "" else "#$it" }
        else t.filter { it in '0'..'9' || it == ',' || it == ' ' }.trimStart().take(15)

    /** null = belum lengkap atau di luar batas. */
    fun parse(t: String, f: Format): Int? {
        if (f == Format.HEX) return ProfileThemeMath.parse(t)
        val n = t.split(',', ' ').filter { it.isNotEmpty() }.map { it.toIntOrNull() ?: return null }
        if (n.size != 3) return null
        if (f == Format.RGB) return if (n.all { it <= 255 }) (n[0] shl 16) or (n[1] shl 8) or n[2] else null
        if (n[0] > 360 || n[1] > 100 || n[2] > 100) return null
        val l = n[2] / 100f; val c = (1 - abs(2 * l - 1)) * n[1] / 100f
        return mix(n[0].toFloat(), c, l - c / 2)
    }

    private fun hsl(rgb: Int): List<Int> {
        val r = ((rgb shr 16) and 255) / 255f; val g = ((rgb shr 8) and 255) / 255f; val b = (rgb and 255) / 255f
        val max = maxOf(r, g, b); val d = max - minOf(r, g, b); val l = max - d / 2
        val s = if (d == 0f) 0f else d / (1 - abs(2 * l - 1))
        return listOf(hue(r, g, b, max, d).roundToInt() % 360, (s * 100).roundToInt().coerceAtMost(100), (l * 100).roundToInt())
    }

    private fun hue(r: Float, g: Float, b: Float, max: Float, d: Float): Float {
        if (d == 0f) return 0f
        val x = when (max) { r -> (g - b) / d; g -> (b - r) / d + 2; else -> (r - g) / d + 4 }
        return ((x + 6) % 6) * 60
    }

    /** Warna berona [h] dengan rentang [c] di atas dasar [m]. */
    private fun mix(h: Float, c: Float, m: Float): Int {
        val p = (h % 360) / 60; val x = c * (1 - abs(p % 2 - 1))
        val (r, g, b) = when (p.toInt()) { 0 -> Triple(c, x, 0f); 1 -> Triple(x, c, 0f); 2 -> Triple(0f, c, x); 3 -> Triple(0f, x, c); 4 -> Triple(x, 0f, c); else -> Triple(c, 0f, x) }
        fun k(v: Float) = ((v + m) * 255).roundToInt().coerceIn(0, 255)
        return (k(r) shl 16) or (k(g) shl 8) or k(b)
    }
}
