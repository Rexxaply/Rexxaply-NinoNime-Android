package com.ninonime.app.data

/** Kode "Masuk di PC" (logika murni, dipakai HP dan PC). Bentuk kodenya harus sama dengan supabase/nn-pc-login.sql. */
object PcLoginCode {
    private const val PREFIX = "ninonime://masuk-pc/"
    private val CODE = Regex("^[A-HJ-NP-Z2-9]{8}$")

    /** Isi QR yang ditampilkan PC. */
    fun qr(code: String) = PREFIX + code

    /** "ABCD2345" → "ABCD-2345", supaya mudah dibaca dan ditulis ulang. */
    fun pretty(code: String) = code.chunked(4).joinToString("-")

    /** Kode dari isi QR atau dari ketikan pengguna; null bila bukan kode NinoNime PC. */
    fun parse(text: String): String? {
        val t = text.trim()
        val raw = if (t.startsWith(PREFIX, true)) t.substring(PREFIX.length) else if ("://" in t) return null else t
        return raw.uppercase().filter { it != '-' && !it.isWhitespace() }.takeIf { CODE.matches(it) }
    }
}
