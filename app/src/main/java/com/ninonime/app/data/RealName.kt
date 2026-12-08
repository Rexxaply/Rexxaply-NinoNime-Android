package com.ninonime.app.data

/**
 * Aturan "Nama Asli" (logika murni, diuji di jvm-tests). Cermin supabase/nn-real-name.sql: server tetap penentu akhir,
 * ini hanya supaya kesalahan umum tertangkap sebelum dikirim. Nama asli hanya disimpan di database (tidak tampil ke pengguna lain).
 */
object RealName {
    const val MIN = 3
    const val MAX = 60

    /** Rapikan: spasi tepi dibuang, spasi/tab/baris baru beruntun menjadi satu spasi. */
    fun clean(raw: String): String = raw.trim().replace(Regex("\\s+"), " ")

    /** Pesan galat untuk [raw] (setelah dirapikan), atau null bila lolos. */
    fun error(raw: String): String? {
        val n = clean(raw)
        if (n.isEmpty()) return "Nama asli wajib diisi."
        if (n.length < MIN) return "Nama asli terlalu pendek (minimal $MIN karakter)."
        if (n.length > MAX) return "Nama asli terlalu panjang (maksimal $MAX karakter)."
        if (n.any { it.isDigit() }) return "Nama asli tidak boleh memuat angka."
        if (!n.first().isLetter() || !(n.last().isLetter() || n.last() == '.')) return "Nama asli harus diawali dan diakhiri huruf."
        if (n.any { !(it.isLetter() || it == ' ' || it == '.' || it == '\'' || it == '-') }) return "Nama asli hanya boleh huruf, spasi, titik, apostrof, dan tanda hubung."
        val letters = n.filter { it.isLetter() }
        if (letters.length < MIN) return "Nama asli terlalu pendek."
        if (letters.lowercase().toSet().size < 2) return "Tulis nama asli yang sebenarnya."
        return null
    }
}
