package com.ninonime.app.data.source

/**
 * Tanda sebuah situs sumber sedang menolak permintaan (Cloudflare, pembatasan laju, blokir wilayah). Mencoba lagi halaman berikutnya percuma,
 * jadi sumbernya dilewati dulu dan sumber lain yang mengisi. Berkas MURNI (dites di jvm-tests).
 */
object SourceBlock {
    private val CODES = setOf(403, 429, 451, 503)
    private val TITLE = Regex("""<title>\s*(?:just a moment|attention required!\s*\|\s*cloudflare)""", RegexOption.IGNORE_CASE)

    fun isBlocked(status: Int): Boolean = status in CODES

    /** Halaman tantangan Cloudflare yang dikirim dengan HTTP 200. Hanya judulnya yang dilihat: skrip Cloudflare juga ada di halaman yang sehat. */
    fun isChallenge(html: String): Boolean = TITLE.containsMatchIn(html.take(4_096))
}
