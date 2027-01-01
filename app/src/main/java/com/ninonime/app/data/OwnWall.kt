package com.ninonime.app.data

/** Pola di latar buatan sendiri. [id] disimpan di akun, jangan diganti. */
enum class WallPattern(val id: String, val title: String) { NONE("polos", "Polos"), DOODLE("coretan", "Coretan"), WAVE("ombak", "Ombak"), DOTS("titik", "Titik"), HEART("hati", "Hati"), STAR("bintang", "Bintang"), STRIPE("garis", "Garis"), GRID("kotak", "Kotak") }

/** Yang bergerak di latar buatan sendiri. [id] disimpan di akun, jangan diganti. */
enum class WallMotion(val id: String, val title: String) { NONE("diam", "Diam"), PETAL("kelopak", "Kelopak"), RAIN("hujan", "Hujan"), SNOW("salju", "Salju"), FIREFLY("kunang", "Kunang-kunang"), METEOR("meteor", "Bintang jatuh") }

/** Latar chat buatan sendiri (murni). [a] = warna atas, [b] = warna bawah (0xRRGGBB), [slant] = gradasinya miring. Digambar `ChatWallArt`, dan warna yang terlalu terang digelapkan di sana. */
data class OwnWall(val a: Int, val b: Int, val slant: Boolean, val pattern: WallPattern, val motion: WallMotion) {
    /** Bentuk yang disimpan: "1B2438.6B1B22.1.coretan.salju". */
    val code: String get() = "%06X.%06X.%d.%s.%s".format(a and 0xFFFFFF, b and 0xFFFFFF, if (slant) 1 else 0, pattern.id, motion.id)

    companion object {
        val START = OwnWall(0x2B2F6B, 0x6B2450, true, WallPattern.DOODLE, WallMotion.SNOW)
        /** Pasangan warna siap pakai. */
        val PAIRS = listOf(0x2B2F6B to 0x6B2450, 0x0F3B4A to 0x16213F, 0x5A1E2C to 0x1B1433, 0x1F4D3A to 0x0E1F2B, 0x6B4A1F to 0x2A1426, 0x3A2A6B to 0x10283F, 0x6B2A4F to 0x4A2A6B, 0x1E2532 to 0x0B1018)
        private val SHAPE = Regex("^([0-9A-F]{6})\\.([0-9A-F]{6})\\.([01])\\.([a-z]{3,12})\\.([a-z]{3,12})$")
        /** null = kosong, rusak, atau dari versi aplikasi yang lebih baru. */
        fun parse(s: String?): OwnWall? {
            val (a, b, l, p, m) = SHAPE.find(s.orEmpty())?.destructured ?: return null
            return OwnWall(a.toInt(16), b.toInt(16), l == "1", WallPattern.entries.firstOrNull { it.id == p } ?: return null, WallMotion.entries.firstOrNull { it.id == m } ?: return null)
        }
    }
}
