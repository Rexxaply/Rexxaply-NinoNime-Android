package com.ninonime.app.data

/**
 * Warna halaman Info yang mengikuti sampulnya (murni, uji CoverToneTest). [back] = latar halaman, hampir hitam; [card] = kartu dan kotak di atasnya; [glow] = cahaya di belakang kepala halaman;
 * [button] dan [onButton] = tombol utama dan tulisannya; [mark] = garis dan ikon yang menyala. Sampul hitam putih memakai warna NinoNime.
 */
data class CoverTone(val back: Int, val card: Int, val glow: Int, val button: Int, val onButton: Int, val mark: Int) {
    companion object {
        val PLAIN = CoverTone(0x0B1018, S1, 0x0B1018, 0xE0242B, 0xFFFFFF, 0xFF6B70)
        /** Sama dengan `Nn.S1`. */
        private const val S1 = 0x141B27
        private const val WHITE = 0xFFFFFF
        private const val INK = 0x14100A

        fun of(s: ProfilePalette.Seed?): CoverTone {
            val c = ProfilePalette.lch(s?.accent ?: return PLAIN)
            if (c.c < .035) return PLAIN
            fun tone(l: Double, most: Double) = ProfilePalette.rgb(ProfilePalette.Lch(l, minOf(c.c, most), c.h))
            // kuning dan hijau muda kusam bila digelapkan, jadi tombolnya terang bertulisan gelap
            val sunny = c.h in 62.0..135.0
            var l = if (sunny) .82 else .56; val on = if (sunny) INK else WHITE
            while (ProfileThemeMath.contrast(tone(l, .19), on) < 4.5 && l > .3 && l < .95) l += if (sunny) .01 else -.01
            return CoverTone(tone(.168, .019), tone(.225, .026), tone(.40, .11), tone(l, .19), on, tone(.78, .13))
        }
    }
}
