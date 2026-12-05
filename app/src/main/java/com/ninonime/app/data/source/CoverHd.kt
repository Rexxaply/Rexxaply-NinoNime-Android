package com.ninonime.app.data.source

/**
 * Mengubah URL sampul ukuran kecil (thumbnail) menjadi versi lebih besar/asli untuk kartu yang digambar besar (Top 10, Tamat, Movie).
 * Hanya menebak dari pola URL yang umum; pemanggil WAJIB punya cadangan ke URL asli bila yang ditebak gagal dimuat (lihat HdCoverImage).
 *  - WordPress: `nama-225x330.jpg` → `nama.jpg` (hanya di /wp-content/uploads/)
 *  - Jetpack Photon / CDN WordPress (`*.wp.com`): buang parameter resize/fit/w/h/quality/ssl
 *  - Parameter `?resize=…`, `?w=…`, `?width=…` umum
 *  - MyAnimeList: `…/images/anime/1/2.jpg` / `2t.jpg` → `2l.jpg` (versi large)
 * Mengembalikan [url] apa adanya bila tidak ada pola yang cocok.
 */
fun hdCoverUrl(url: String): String {
    if (url.isBlank() || !url.startsWith("http")) return url
    var u = url
    val q = u.indexOf('?')
    var base = if (q >= 0) u.substring(0, q) else u
    var query = if (q >= 0) u.substring(q + 1) else ""
    if (query.isNotEmpty()) {
        val drop = setOf("resize", "fit", "w", "h", "width", "height", "quality", "ssl", "crop")
        query = query.split('&').filter { it.isNotEmpty() && it.substringBefore('=').lowercase() !in drop }.joinToString("&")
    }
    if (base.contains("/wp-content/uploads/")) base = WP_SIZE.replace(base, "$1")
    if (base.contains("cdn.myanimelist.net/images/anime/")) base = MAL_SIZE.replace(base, "$1l$2")
    u = if (query.isEmpty()) base else "$base?$query"
    return u
}

private val WP_SIZE = Regex("""-\d{2,4}x\d{2,4}(\.(?:jpe?g|png|webp))$""", RegexOption.IGNORE_CASE)
private val MAL_SIZE = Regex("""(/images/anime/\d+/\d+)[tl]?(\.(?:jpe?g|webp))$""", RegexOption.IGNORE_CASE)
