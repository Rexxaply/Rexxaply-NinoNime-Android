package com.ninonime.app.data

import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cbrt
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.pow
import kotlin.math.sin

/**
 * Warna kartu profil ala Discord, dihitung murni (tanpa API Android/Compose; dipakai HP & PC, diuji di jvm-tests). Warna = Int 0xRRGGBB.
 *
 * Yang membuatnya enak dilihat: warna sumber (pilihan pengguna atau warna banner) hanya menyumbang RONA dan kepekatan; terang-gelapnya diatur
 * di sini memakai OKLCH, ruang warna yang terang-gelapnya sesuai mata. Jadi kuning, biru, atau merah sama nyamannya, dan teks selalu terbaca.
 */
object ProfilePalette {
    /** Tiga warna sumber: [top] atas kartu, [bottom] bawah kartu, [accent] tombol. [light] = kartu terang dengan teks gelap. */
    data class Seed(val top: Int, val bottom: Int, val accent: Int, val light: Boolean)

    /** Hasil siap pakai. [panel] ditumpuk di atas gradasi dengan kepekatan [panelAlpha]; [ring] = warna kartu di sekitar foto. */
    data class Skin(
        val light: Boolean, val top: Int, val mid: Int, val bottom: Int, val panel: Int, val panelAlpha: Float, val text: Int, val soft: Int, val mute: Int,
        val button: Int, val onButton: Int, val tint: Int,
    )

    /** Bawaan NinoNime (tanpa banner, foto, maupun pilihan warna). */
    val DEFAULT = Seed(0x8E2A31, 0x26344F, 0xE0242B, false)
    private const val LIGHT_FROM = .76          // warna pilihan
    private const val LIGHT_IMAGE = .72         // rata-rata terang gambar

    // ---- OKLCH
    data class Lch(val l: Double, val c: Double, val h: Double)

    private fun lin(v: Int): Double { val c = v / 255.0; return if (c <= .04045) c / 12.92 else ((c + .055) / 1.055).pow(2.4) }
    private fun gam(v: Double): Double = if (v <= .0031308) v * 12.92 else 1.055 * v.pow(1 / 2.4) - .055

    fun lch(rgb: Int): Lch {
        val r = lin((rgb shr 16) and 255); val g = lin((rgb shr 8) and 255); val b = lin(rgb and 255)
        val l = cbrt(.4122214708 * r + .5363325363 * g + .0514459929 * b)
        val m = cbrt(.2119034982 * r + .6806995451 * g + .1073969566 * b)
        val s = cbrt(.0883024619 * r + .2817188376 * g + .6299787005 * b)
        val a = 1.9779984951 * l - 2.4285922050 * m + .4505937099 * s
        val bb = .0259040371 * l + .7827717662 * m - .8086757660 * s
        return Lch(.2104542553 * l + .7936177850 * m - .0040720468 * s, hypot(a, bb), (Math.toDegrees(atan2(bb, a)) + 360) % 360)
    }

    private fun raw(x: Lch): DoubleArray {
        val a = x.c * cos(Math.toRadians(x.h)); val b = x.c * sin(Math.toRadians(x.h))
        val l = (x.l + .3963377774 * a + .2158037573 * b).pow(3); val m = (x.l - .1055613458 * a - .0638541728 * b).pow(3); val s = (x.l - .0894841775 * a - 1.2914855480 * b).pow(3)
        return doubleArrayOf(4.0767416621 * l - 3.3077115913 * m + .2309699292 * s, -1.2684380046 * l + 2.6097574011 * m - .3413193965 * s, -.0041960863 * l - .7034186147 * m + 1.7076147010 * s)
    }

    /** OKLCH → RGB; kepekatan diturunkan bila warnanya di luar jangkauan layar (ronanya tetap). */
    fun rgb(x: Lch): Int {
        var c = x.c; var v = raw(x); var n = 0
        while (n++ < 40 && v.any { it < -.0005 || it > 1.0005 }) { c *= .93; v = raw(x.copy(c = c)) }
        fun ch(d: Double) = Math.round(gam(d.coerceIn(0.0, 1.0)) * 255).toInt().coerceIn(0, 255)
        return (ch(v[0]) shl 16) or (ch(v[1]) shl 8) or ch(v[2])
    }

    // ---- sumber warna
    /** Warna pilihan pengguna: atas = primary, bawah & tombol = accent. Yang kosong mengikuti pasangannya. */
    fun picked(primary: Int?, accent: Int?): Seed? {
        val p = primary ?: accent ?: return null; val a = accent ?: p
        return Seed(p, a, a, lch(p).l > LIGHT_FROM)
    }

    /**
     * Warna dari gambar (piksel ARGB yang sudah dikecilkan, ±1.500 piksel). Rona dikelompokkan per 15°, dibobot kepekatan,
     * lalu diambil yang paling kuat dan rona kedua yang benar-benar berbeda. null = gambar kosong.
     */
    fun fromPixels(px: IntArray): Seed? {
        val bins = 24
        val w = DoubleArray(bins); val sl = DoubleArray(bins); val sc = DoubleArray(bins); val sx = DoubleArray(bins); val sy = DoubleArray(bins)
        var n = 0; var light = 0.0
        for (p in px) {
            if ((p ushr 24) < 128) continue
            val x = lch(p and 0xFFFFFF); n++; light += x.l
            if (x.c < .018 || x.l < .12 || x.l > .985) continue           // abu-abu, hitam, dan putih tidak punya rona
            val i = (x.h / (360.0 / bins)).toInt().coerceIn(0, bins - 1)
            val k = x.c.coerceAtMost(.18) * (1 - abs(x.l - .62) * .7)
            w[i] += k; sl[i] += x.l * k; sc[i] += x.c * k; sx[i] += cos(Math.toRadians(x.h)) * k; sy[i] += sin(Math.toRadians(x.h)) * k
        }
        if (n == 0) return null
        light /= n
        fun near(i: Int) = intArrayOf((i + bins - 1) % bins, i, (i + 1) % bins)
        fun mass(i: Int) = near(i).sumOf { w[it] }
        val best = (0 until bins).maxBy { mass(it) }
        val all = w.sum()
        if (all / n < .004) {                                             // gambar hitam-putih
            val g = rgb(Lch(light, .012, 265.0)); return Seed(g, g, rgb(Lch(.55, .02, 265.0)), light > LIGHT_IMAGE)
        }
        fun color(i: Int, l: Double? = null): Int {
            val m = mass(i); val h = (Math.toDegrees(atan2(near(i).sumOf { sy[it] }, near(i).sumOf { sx[it] })) + 360) % 360
            return rgb(Lch(l ?: (near(i).sumOf { sl[it] } / m), near(i).sumOf { sc[it] } / m, h))
        }
        val far = (0 until bins).filter { val d = abs(it - best); minOf(d, bins - d) >= 3 }.maxByOrNull { mass(it) }?.takeIf { mass(it) > mass(best) * .16 }
        return Seed(color(best, light.coerceIn(.3, .95)), color(far ?: best), color(best), light > LIGHT_IMAGE)
    }

    // ---- kulit kartu
    fun skin(s: Seed): Skin {
        val a = lch(s.top); val b = lch(s.bottom); val k = lch(s.accent)
        // kuning dan hijau muda kusam bila digelapkan, jadi tombolnya dibuat terang bertulisan gelap
        val sunny = k.h in 62.0..135.0 && k.c > .06
        if (s.light) {
            val top = Lch(.962, (a.c * .42).coerceIn(.004, .034), a.h); val bottom = Lch(.80, (b.c * .85).coerceIn(.006, .092), b.h)
            val low = rgb(bottom)
            fun ink(l: Double, c: Double, min: Double): Int { var x = Lch(l, minOf(c, a.c), a.h); while (ProfileThemeMath.contrast(rgb(x), low) < min && x.l > .1) x = x.copy(l = x.l - .015); return rgb(x) }
            val button = rgb(Lch(.41, (k.c * .75).coerceIn(.01, .11), k.h))
            return Skin(true, rgb(top), between(top, bottom), low, 0xFFFFFF, .42f, ink(.22, .04, 9.0), ink(.34, .05, 6.0), ink(.44, .06, 4.5), button, 0xFFFFFF, ink(.46, .16, 4.5))
        }
        val top = Lch(.315, (a.c * .62).coerceIn(.006, .098), a.h); // oranye dan kuning yang digelapkan jadi cokelat, jadi ronanya ditarik ke warna atas
        val warm = b.h in 30.0..115.0
        val bottom = Lch(.2, (b.c * .5).coerceIn(.006, .07), if (warm) turn(b.h, a.h, .7) else b.h)
        val high = mixOver(rgb(top), 0xFFFFFF, .08)
        fun pale(l: Double, c: Double, min: Double): Int { var x = Lch(l, minOf(c, a.c), a.h); while (ProfileThemeMath.contrast(rgb(x), high) < min && x.l < .99) x = x.copy(l = x.l + .015); return rgb(x) }
        val button = when {
            k.c < .03 -> Lch(.92, .008, k.h)
            sunny -> Lch(.82, k.c.coerceIn(.1, .16), k.h)
            else -> Lch(.555, k.c.coerceIn(.1, .19), k.h)
        }
        var bt = button; if (!sunny && k.c >= .03) while (ProfileThemeMath.contrast(rgb(bt), 0xFFFFFF) < 4.5) bt = bt.copy(l = bt.l - .01)
        return Skin(false, rgb(top), between(top, bottom), rgb(bottom), 0xFFFFFF, .08f, pale(.975, .008, 9.0), pale(.86, .02, 6.0), pale(.76, .03, 4.5), rgb(bt), if (sunny || k.c < .03) 0x14161C else 0xFFFFFF, pale(.82, .13, 4.5))
    }

    /** Rona [a] digeser ke [b] sebesar [t] lewat jalan terpendek. */
    private fun turn(a: Double, b: Double, t: Double): Double = (a + (((b - a + 540) % 360) - 180) * t + 360) % 360

    /** Titik tengah gradasi dihitung di OKLab, supaya peralihan dua rona tidak keruh. */
    private fun between(a: Lch, b: Lch): Int {
        fun ax(x: Lch) = x.c * cos(Math.toRadians(x.h))
        fun bx(x: Lch) = x.c * sin(Math.toRadians(x.h))
        val p = (ax(a) + ax(b)) / 2; val q = (bx(a) + bx(b)) / 2
        return rgb(Lch((a.l + b.l) / 2, hypot(p, q), (Math.toDegrees(atan2(q, p)) + 360) % 360))
    }

    private fun mixOver(base: Int, over: Int, alpha: Double) = ProfileThemeMath.mix(base, over, alpha)
}
