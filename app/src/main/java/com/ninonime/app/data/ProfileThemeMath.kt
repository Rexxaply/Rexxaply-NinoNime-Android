package com.ninonime.app.data

/**
 * Hitungan warna murni (tanpa API Android/Compose) untuk tema profil kustom: validasi #RRGGBB, luminans & kontras WCAG,
 * serta penjaga keterbacaan (permukaan kartu otomatis digelapkan bila warna pilihan terlalu terang). Diuji di jvm-tests.
 * Warna di sini = Int 0xRRGGBB (tanpa alfa).
 */
object ProfileThemeMath {
    private val HEX = Regex("^#[0-9A-Fa-f]{6}$")
    const val TEXT = 0xF2F4F8        // teks utama aplikasi (Nn.Tx)
    const val BG = 0x0B1018          // latar aplikasi (Nn.Bg)
    const val BASE = 0x141B27        // permukaan kartu bawaan (Nn.S1)
    const val INK = 0x0B1018         // teks gelap di atas warna terang

    fun isHex(s: String?) = s != null && HEX.matches(s)

    /** "#RRGGBB" → 0xRRGGBB; null bila formatnya salah. */
    fun parse(s: String?): Int? = if (isHex(s)) s!!.substring(1).toInt(16) else null

    fun hex(rgb: Int): String = "#%06X".format(rgb and 0xFFFFFF)

    private fun ch(v: Int): Double { val c = v / 255.0; return if (c <= 0.03928) c / 12.92 else Math.pow((c + 0.055) / 1.055, 2.4) }

    fun luminance(rgb: Int): Double = 0.2126 * ch((rgb shr 16) and 255) + 0.7152 * ch((rgb shr 8) and 255) + 0.0722 * ch(rgb and 255)

    fun contrast(a: Int, b: Int): Double {
        val la = luminance(a); val lb = luminance(b)
        return (maxOf(la, lb) + 0.05) / (minOf(la, lb) + 0.05)
    }

    /** Campuran a→b sebesar t (0..1) per kanal. */
    fun mix(a: Int, b: Int, t: Double): Int {
        val k = t.coerceIn(0.0, 1.0)
        fun m(s: Int) = Math.round(((a shr s) and 255) * (1 - k) + ((b shr s) and 255) * k).toInt().coerceIn(0, 255)
        return (m(16) shl 16) or (m(8) shl 8) or m(0)
    }

    /** Gelapkan [base] seperlunya sampai teks [text] di atasnya berkontras ≥ [min] (scrim otomatis agar tulisan tetap terbaca di warna terang). */
    fun readable(base: Int, text: Int = TEXT, min: Double = 4.5): Int {
        var c = base; var i = 0
        while (contrast(c, text) < min && i < 40) { c = mix(c, 0x000000, 0.08); i++ }
        return c
    }

    /** Permukaan kartu: warna pilihan dicampur ke permukaan bawaan lalu dijaga keterbacaannya. */
    fun surface(color: Int, strength: Double): Int = readable(mix(BASE, color, strength))

    /** Warna aksen yang cukup kelihatan di latar gelap (≥ 3:1); bila terlalu gelap dicerahkan. */
    fun visibleOnDark(color: Int): Int {
        var c = color; var i = 0
        while (contrast(c, BG) < 3.0 && i < 40) { c = mix(c, 0xFFFFFF, 0.08); i++ }
        return c
    }

    /** Warna teks (gelap/terang) paling terbaca di atas [bg], dipakai untuk tombol beraksen. */
    fun onColor(bg: Int): Int = if (contrast(bg, INK) >= contrast(bg, 0xFFFFFF)) INK else 0xFFFFFF
}
