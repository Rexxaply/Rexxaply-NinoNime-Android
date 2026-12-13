package com.ninonime.app.data.source.drama

import java.net.URI
import java.util.Locale

/**
 * Pengambil alamat pemutar dari halaman episode NinoNime VIP (murni, tanpa Jsoup, supaya bisa diuji di `jvm-tests`).
 *
 * Halaman episode menyimpan pemutarnya di `<iframe id="main-player" src=…>` dan daftar servernya di tautan
 * `<a data-url=… data-server=p2p|cast|hydrax>`. Atribut `data-src` di halaman yang sama juga dipakai puluhan `<img>`
 * (poster malas muat), jadi hanya tag `<iframe>` dan `<a>` yang dipindai — bukan seluruh halaman — agar URL gambar tidak
 * ikut masuk sebagai "pemutar".
 */
internal object VipEmbeds {
    private val IFRAME = Regex("""<iframe\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val ANCHOR = Regex("""<a\b[^>]*>""", RegexOption.IGNORE_CASE)
    private val SRC = Regex("""\bsrc\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val DATA_SRC = Regex("""\bdata-src\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val DATA_URL = Regex("""\bdata-url\s*=\s*["']([^"']+)["']""", RegexOption.IGNORE_CASE)
    private val SCHEME = Regex("""^https?://""", RegexOption.IGNORE_CASE)

    /** Host pemutar yang dikenal; alamat dari host ini diurutkan paling depan. */
    private val PLAYER_HOSTS = listOf("videonode.de", "playhydrax.com", "abyssplayer.com", "hydrax.net")

    /**
     * Alamat pemutar di dalam [html], absolut terhadap [baseUrl]: seluruh `src`/`data-src` pada `<iframe>` lalu `data-url`
     * pada `<a>`. Duplikat (kueri dibuang untuk pembanding) hanya diambil sekali, server yang paling langsung diputar
     * didahulukan (lihat [rank]).
     */
    fun extract(html: String, baseUrl: String): List<String> {
        if (html.isEmpty()) return emptyList()
        val found = LinkedHashMap<String, String>()
        fun add(raw: String?) {
            val abs = resolve(baseUrl, raw ?: return) ?: return
            found.putIfAbsent(abs.substringBefore('?').substringBefore('#'), abs)
        }
        for (el in IFRAME.findAll(html)) add(attr(SRC, el.value) ?: attr(DATA_SRC, el.value))
        for (el in ANCHOR.findAll(html)) add(attr(DATA_URL, el.value))
        return found.values.sortedBy(::rank)
    }

    /**
     * Urutan coba server: `p2p` (playcdn, bisa jadi HLS langsung tanpa iklan) → `cast` → `hydrax` (abyssplayer, paling
     * sering hanya halaman) → sisanya. Tautan iklan di halaman episode tak memakai `data-url`, jadi tidak ikut.
     */
    fun rank(url: String): Int {
        val u = url.lowercase(Locale.ROOT)
        return when {
            u.contains("/iframe3/p2p/") || u.contains("playcdn.") -> 0
            u.contains("/iframe3/cast/") || u.contains("mfw") -> 1
            u.contains("/iframe3/hydrax/") || u.contains("abyssplayer") || u.contains("playhydrax") -> 2
            else -> 3
        }
    }

    /** true bila [url] berasal dari host pemutar yang dikenal. */
    fun isPlayer(url: String): Boolean {
        val host = runCatching { URI(url).host.orEmpty() }.getOrDefault("").lowercase(Locale.ROOT)
        return PLAYER_HOSTS.any { host == it || host.endsWith(".$it") }
    }

    private fun attr(re: Regex, tag: String): String? = re.find(tag)?.groupValues?.getOrNull(1)?.trim()?.ifBlank { null }

    /** Absolutkan [raw] terhadap [baseUrl]; null untuk alamat yang bukan halaman (about:, javascript:, data:, #). */
    private fun resolve(baseUrl: String, raw: String): String? {
        val u = raw.trim()
        if (u.isEmpty()) return null
        if (u.startsWith("#") || u.startsWith("about:", true) || u.startsWith("javascript:", true) || u.startsWith("data:", true)) return null
        if (SCHEME.containsMatchIn(u)) return u
        if (u.startsWith("//")) return "https:$u"
        val base = baseUrl.trim().ifBlank { return null }
        return runCatching { URI(base).resolve(u).toString() }.getOrNull()?.takeIf { it.startsWith("http", true) }
    }
}
