package com.ninonime.app.data.source.samehadaku

/**
 * Tombol "VIP HD" / "VIP x265" Samehadaku (embed `sametv.online/embed/<hash>/<waktu>`). Berkas aslinya ada di
 * `/api/v1/media/<hash>/original/1/file.mkv` dan cukup diminta dengan Referer. Murni (diuji di jvm-tests).
 */
object SameTv {
    const val NAME_HD = "NinoNime VIP HD"
    const val NAME_X265 = "NinoNime VIP x265"
    const val REFERER = "https://sametv.online/"

    private val EMBED_RE = Regex("""^https?://(?:www\.)?sametv\.online/embed/([A-Za-z0-9_-]+)(?:[/?#]|$)""", RegexOption.IGNORE_CASE)

    fun hash(embedUrl: String): String? = EMBED_RE.find(embedUrl)?.groupValues?.get(1)
    fun mediaUrl(hash: String): String = "https://sametv.online/api/v1/media/$hash/original/1/file.mkv"
    fun name(label: String): String = if (label.contains("x265", true)) NAME_X265 else NAME_HD

    /** Urutan di antara server Direct: HD lalu x265, keduanya di atas server lain; null = bukan stream SameTV. */
    fun rank(serverName: String): Int? = when {
        serverName.startsWith(NAME_HD) -> -2
        serverName.startsWith(NAME_X265) -> -1
        else -> null
    }

    /**
     * [embeds] = URL embed ke label tombol. Pemutar bawaan halaman (label "player") bisa memuat hash yang sama dengan salah satu
     * tombol dengan angka waktu berbeda: hanya entri berlabel tombol yang disimpan, supaya nama HD / x265 tidak tertukar.
     */
    fun collapse(embeds: Map<String, String>): Map<String, String> {
        val keep = embeds.entries.filter { hash(it.key) != null }.groupBy { hash(it.key) }
            .mapValues { (_, same) -> (same.firstOrNull { it.value != "player" } ?: same.first()).key }
        return embeds.filterKeys { url -> hash(url)?.let { keep[it] == url } ?: true }
    }
}
