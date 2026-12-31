package com.ninonime.app.data

/** Aturan halaman Leaderboard yang murni (uji `LeaderRulesTest`). */
object LeaderRules {
    /** Peringkat terbawah yang dimuat dan ditampilkan. Peringkat sendiri di luar ini tetap datang dari server lewat `me`. */
    const val MAX = 50

    /** Ukuran huruf nomor peringkat (sp) supaya tetap utuh di kolom 28 dp. Tiga angka ke atas hanya mungkin di baris sendiri. */
    fun rankSize(text: String): Float = when (text.length) { 0, 1, 2 -> 16f; 3 -> 14f; 4 -> 10.5f; else -> 8.5f }

    /**
     * Kalimat di baris peringkat sendiri: seberapa jauh ke peringkat di atasnya, atau kenapa peringkatnya tidak ada.
     * [rank] null = tidak ada peringkat. [above] = EXP peringkat tepat di atasnya, [last] = EXP peringkat terbawah yang tampil; null = tidak diketahui.
     */
    fun mineLine(rank: Int?, exp: Long, above: Long?, last: Long?, loaded: Boolean, failed: Boolean, role: String, fmt: (Long) -> String): String = when {
        rank == 1 -> "Kamu di puncak"
        rank != null && above != null -> "${fmt((above - exp).coerceAtLeast(1))} EXP lagi untuk naik ke #${rank - 1}"
        rank != null && rank > MAX && last != null -> "${fmt((last - exp).coerceAtLeast(1))} EXP lagi untuk masuk $MAX besar"
        rank != null -> "Peringkatmu saat ini"
        role == "developer" -> "Akun developer tidak ikut peringkat"
        loaded -> "Belum ada EXP di periode ini"
        failed -> "Peringkatmu belum bisa dimuat"
        else -> "Memuat peringkatmu…"
    }
}
