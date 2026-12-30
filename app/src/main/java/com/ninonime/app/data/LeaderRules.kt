package com.ninonime.app.data

/** Aturan halaman Leaderboard yang murni (uji `LeaderRulesTest`). */
object LeaderRules {
    /** Peringkat terbawah yang dimuat dan ditampilkan. Peringkat sendiri di luar ini tetap datang dari server lewat `me`. */
    const val MAX = 50

    /** Ukuran huruf nomor peringkat (sp) supaya tetap utuh di kolom 28 dp. Tiga angka ke atas hanya mungkin di baris sendiri. */
    fun rankSize(text: String): Float = when (text.length) { 0, 1, 2 -> 16f; 3 -> 14f; 4 -> 10.5f; else -> 8.5f }

    /** Pengganti EXP di baris sendiri selama peringkatnya tidak ada; null = peringkatnya ada, tampilkan EXP. */
    fun mineNote(ranked: Boolean, loaded: Boolean, failed: Boolean, role: String): String? = when {
        ranked -> null
        role == "developer" -> "Tidak ikut peringkat"
        loaded -> "Belum ada EXP"
        failed -> "Belum bisa dimuat"
        else -> "Memuat…"
    }
}
