package com.ninonime.app.data.komik

import java.net.URI

/**
 * Tombol "Uji" domain komik (murni, uji `KomikProbeTest`): domain yang menjawab belum tentu situs bacanya, mis. `kiryuu.io` hanya halaman
 * portal. Jalannya di [KomikApi.probe].
 */
object KomikProbe {
    /** Jalur ringan yang hanya ada di situs bacanya dan menjawab JSON. Sumber lain cukup diuji domainnya. */
    fun path(src: String): String? = when (src) {
        "kiryuu" -> "/wp-json/wp/v2/manga?per_page=1&_fields=id,slug"
        "komiku" -> "/api/comics?sort=latest&page=1&per_page=1"
        else -> null
    }

    /** true = situs baca, false = jelas bukan, null = belum pasti (ditolak sementara, Cloudflare, atau galat server). */
    fun readable(code: Int, body: String): Boolean? = when (code) {
        in 200..299 -> body.trimStart().firstOrNull().let { it == '[' || it == '{' }
        404, 410 -> false
        else -> null
    }

    /** Alamat lain milik sumber yang sama di halaman [html] (portal menautkan ke situs bacanya), menurut urutannya. */
    fun links(src: String, url: String, html: String): List<String> {
        val self = runCatching { URI(url).host }.getOrNull()?.lowercase()
        return Regex("https://((?:[a-z0-9-]+\\.)*${Regex.escape(src)}\\.[a-z]{2,10})(?![a-z0-9.-])", RegexOption.IGNORE_CASE).findAll(html)
            .map { it.groupValues[1].lowercase() }.filter { it != self }.distinct().take(4).map { "https://$it" }.toList()
    }
}
