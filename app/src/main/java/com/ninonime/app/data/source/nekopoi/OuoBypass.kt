package com.ninonime.app.data.source.nekopoi

import kotlinx.coroutines.delay
import org.jsoup.Jsoup
import java.net.URI
import java.util.Locale

/**
 * Shortlink `ouo.io` / `ouo.press` → URL tujuan tanpa solver CAPTCHA (alur terverifikasi Sep 2026):
 * 1. `GET https://ouo.io/{code}` → form `#form-captcha` (`_token`, `x-token` boleh kosong, `v-token`).
 * 2. `POST` action form itu → halaman countdown berisi form `#form-go`.
 * 3. `POST` action `#form-go` (`/xreallcygo/{code}`) → `302 Location` tujuan, kadang `200` berisi
 *    `<meta http-equiv="refresh">` atau `<title>Redirecting to …</title>`.
 *
 * Murni Jsoup + URI (tanpa API Android); jaringan lewat [Net] supaya bisa diuji di JVM dengan balasan tiruan.
 */
object OuoBypass {
    /** Balasan minimal yang dibutuhkan alur. [location] = header `Location` (relatif/absolut). */
    data class Response(
        val code: Int,
        val body: String,
        val location: String? = null,
        val setCookies: List<String> = emptyList(),
    )

    interface Net {
        /** [fields] hanya untuk POST (application/x-www-form-urlencoded); [cookie] jadi header `Cookie`. */
        suspend fun request(
            method: String,
            url: String,
            fields: Map<String, String> = emptyMap(),
            headers: Map<String, String> = emptyMap(),
            cookie: String = "",
        ): Response
    }

    /** Kegagalan beserta tahap dan kode HTTP supaya bisa dicatat singkat di log pemanggil. */
    class Failure(val stage: String, val status: Int, message: String) : Exception(message)

    data class Endpoint(val host: String, val code: String)

    /** UA Firefox desktop (profil yang paling jarang ditantang Cloudflare pada alur ini). */
    const val UA = "Mozilla/5.0 (Windows NT 10.0; Win64; x64; rv:133.0) Gecko/20100101 Firefox/133.0"

    private const val MAX_HOPS = 4
    private const val GO_RETRIES = 2
    private const val GO_RETRY_DELAY_MS = 1000L

    private val HOSTS = listOf("ouo.io", "ouo.press")
    private val CODE_RE = Regex("""^[A-Za-z0-9_-]{3,64}$""")
    private val META_URL_RE = Regex("""url\s*=\s*['"]?([^'";\s]+)""", RegexOption.IGNORE_CASE)
    private val TITLE_REDIRECT_RE = Regex("""^\s*Redirecting to\s+(\S+)\s*$""", RegexOption.IGNORE_CASE)

    private val ACCEPT_HTML =
        "text/html,application/xhtml+xml,application/xml;q=0.9,image/avif,image/webp,*/*;q=0.8"

    private data class Form(val action: String, val inputs: Map<String, String>)

    /** Ambil host + kode dari tautan `ouo.io/{code}` / `ouo.press/{code}` (juga `ouo.io/fbc/{code}`). */
    fun parse(url: String): Endpoint? {
        val u = runCatching { URI(url.trim()) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return null
        val host = u.host?.lowercase(Locale.ROOT)?.removePrefix("www.") ?: return null
        if (HOSTS.none { host == it || host.endsWith(".$it") }) return null
        val code = u.path.orEmpty().split('/').filter { it.isNotEmpty() }.lastOrNull() ?: return null
        if (!CODE_RE.matches(code)) return null
        return Endpoint(host, code)
    }

    fun looksLikeCloudflare(res: Response): Boolean =
        (res.code == 403 || res.code == 503) && (
            res.body.contains("Just a moment", ignoreCase = true) ||
                res.body.contains("challenge-platform", ignoreCase = true) ||
                res.body.contains("cf_chl_opt", ignoreCase = true)
            )

    /**
     * Buka tautan ouo dan kembalikan URL tujuannya. Melempar [Failure] bila gagal (stage/status untuk log).
     * Bila tujuan masih tautan ouo (mirror `ouo.io ↔ ouo.press`), ikuti sampai [MAX_HOPS] hop.
     */
    suspend fun resolve(url: String, net: Net, retryDelayMs: Long = GO_RETRY_DELAY_MS): String {
        var current = parse(url) ?: throw Failure("url", 0, "bukan tautan ouo.io/ouo.press: $url")
        val visited = HashSet<String>()
        repeat(MAX_HOPS) {
            val key = "${current.host}/${current.code}"
            if (!visited.add(key)) throw Failure("hop", 0, "redirect ouo berulang di $key")
            val dest = flowOnce(current, net, retryDelayMs)
            val next = parse(dest)
            if (next != null) {
                current = next
                return@repeat
            }
            return dest
        }
        throw Failure("hop", 0, "terlalu banyak hop ouo (${MAX_HOPS})")
    }

    private suspend fun flowOnce(ep: Endpoint, net: Net, retryDelayMs: Long): String {
        val base = "https://${ep.host}"
        val pageUrl = "$base/${ep.code}"
        val jar = HashMap<String, String>()

        val first = call(net, jar, "GET", pageUrl, headers = navHeaders())
        if (looksLikeCloudflare(first)) throw Failure("cloudflare", first.code, "Cloudflare challenge saat GET (HTTP ${first.code})")
        if (first.code in 300..399) {
            val loc = resolveUrl(pageUrl, first.location)
                ?: throw Failure("redirect", first.code, "redirect GET tanpa Location")
            return loc
        }
        if (first.code !in 200..299) throw Failure("http", first.code, "GET ${ep.code} membalas HTTP ${first.code}")

        val captcha = form(first.body, pageUrl, "form-captcha")
        val start = captcha ?: form(first.body, pageUrl, "form-go")
        if (start == null) {
            destination(first.body, pageUrl)?.let { return it }
            throw Failure("form-captcha", first.code, "form #form-captcha tidak ada (${first.body.length} byte)")
        }

        val startFields = LinkedHashMap(start.inputs)
        if ("x-token" !in startFields) startFields["x-token"] = ""
        if (captcha != null && startFields["v-token"].isNullOrEmpty()) startFields["v-token"] = "vm"

        val startAction = start.action.ifEmpty {
            if (captcha != null) "$base/go/${ep.code}" else "$base/xreallcygo/${ep.code}"
        }
        val second = call(net, jar, "POST", startAction, startFields, postHeaders(base, pageUrl))
        if (looksLikeCloudflare(second)) throw Failure("cloudflare", second.code, "Cloudflare challenge saat POST pertama (HTTP ${second.code})")
        if (second.code in 300..399) {
            val loc = resolveUrl(startAction, second.location)
                ?: throw Failure("redirect", second.code, "redirect POST pertama tanpa Location")
            return loc
        }
        if (second.code !in 200..299) throw Failure("post-captcha", second.code, "POST form-captcha membalas HTTP ${second.code}")

        val go = form(second.body, startAction, "form-go")
        if (go == null) {
            destination(second.body, startAction)?.let { return it }
            throw Failure("form-go", second.code, "form #form-go tidak ada (${second.body.length} byte)")
        }
        val goAction = go.action.ifEmpty { "$base/xreallcygo/${ep.code}" }
        val goFields = LinkedHashMap(go.inputs)
        if ("x-token" !in goFields) goFields["x-token"] = ""

        var lastCode = 0
        for (attempt in 0 until GO_RETRIES) {
            if (attempt > 0) delay(retryDelayMs)
            val r = call(net, jar, "POST", goAction, goFields, postHeaders(base, startAction))
            lastCode = r.code
            if (looksLikeCloudflare(r)) throw Failure("cloudflare", r.code, "Cloudflare challenge saat POST kedua (HTTP ${r.code})")
            if (r.code in 300..399) {
                return resolveUrl(goAction, r.location)
                    ?: throw Failure("redirect", r.code, "redirect POST kedua tanpa Location")
            }
            if (r.code in 200..299) {
                destination(r.body, goAction)?.let { return it }
                continue // kadang halaman countdown masih dikembalikan; coba sekali lagi setelah jeda
            }
            if (r.code != 403 || attempt == GO_RETRIES - 1) {
                throw Failure("post-go", r.code, "POST form-go membalas HTTP ${r.code}")
            }
        }
        throw Failure("destination", lastCode, "tujuan tidak ditemukan setelah POST form-go")
    }

    private suspend fun call(
        net: Net,
        jar: MutableMap<String, String>,
        method: String,
        url: String,
        fields: Map<String, String> = emptyMap(),
        headers: Map<String, String>,
    ): Response {
        val res = net.request(method, url, fields, headers, cookieHeader(jar))
        updateJar(jar, res.setCookies)
        return res
    }

    private fun navHeaders(): Map<String, String> = linkedMapOf(
        "User-Agent" to UA,
        "Accept" to ACCEPT_HTML,
        "Accept-Language" to "en-US,en;q=0.9",
        "Upgrade-Insecure-Requests" to "1",
        "Sec-Fetch-Dest" to "document",
        "Sec-Fetch-Mode" to "navigate",
        "Sec-Fetch-Site" to "none",
        "Sec-Fetch-User" to "?1",
    )

    private fun postHeaders(base: String, referer: String): Map<String, String> = linkedMapOf(
        "User-Agent" to UA,
        "Accept" to ACCEPT_HTML,
        "Accept-Language" to "en-US,en;q=0.9",
        "Content-Type" to "application/x-www-form-urlencoded",
        "Origin" to base,
        "Referer" to referer,
        "Upgrade-Insecure-Requests" to "1",
        "Sec-Fetch-Dest" to "document",
        "Sec-Fetch-Mode" to "navigate",
        "Sec-Fetch-Site" to "same-origin",
        "Sec-Fetch-User" to "?1",
    )

    private fun form(html: String, pageUrl: String, id: String): Form? {
        val doc = Jsoup.parse(html, pageUrl)
        val el = doc.selectFirst("form#$id") ?: return null
        val action = el.absUrl("action").ifEmpty { pageUrl }
        val inputs = LinkedHashMap<String, String>()
        for (input in el.select("input[name]")) inputs[input.attr("name")] = input.attr("value")
        return Form(action, inputs)
    }

    private fun destination(html: String, baseUrl: String): String? {
        if (html.isBlank()) return null
        val doc = Jsoup.parse(html, baseUrl)
        doc.selectFirst("meta[http-equiv=refresh]")?.attr("content")?.let { content ->
            META_URL_RE.find(content)?.groupValues?.getOrNull(1)?.let { raw ->
                resolveUrl(baseUrl, decodeEntities(raw))?.let { return it }
            }
        }
        TITLE_REDIRECT_RE.find(doc.title())?.groupValues?.getOrNull(1)?.let { raw ->
            resolveUrl(baseUrl, raw)?.let { return it }
        }
        return null
    }

    private fun resolveUrl(baseUrl: String, loc: String?): String? {
        val raw = loc?.trim().orEmpty()
        if (raw.isEmpty()) return null
        return runCatching { URI(baseUrl).resolve(raw).toString() }.getOrNull()
            ?.takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) }
    }

    private fun decodeEntities(s: String): String = s
        .replace("&amp;", "&")
        .replace("&lt;", "<")
        .replace("&gt;", ">")
        .replace("&quot;", "\"")
        .replace(Regex("&#0?39;"), "'")
        .replace(Regex("&#x2F;", RegexOption.IGNORE_CASE), "/")

    private fun cookieHeader(jar: Map<String, String>): String =
        jar.entries.joinToString("; ") { "${it.key}=${it.value}" }

    private fun updateJar(jar: MutableMap<String, String>, setCookies: List<String>) {
        for (line in setCookies) {
            val pair = line.substringBefore(';').trim()
            val eq = pair.indexOf('=')
            if (eq <= 0) continue
            val name = pair.substring(0, eq).trim()
            val value = pair.substring(eq + 1).trim()
            if (name.isEmpty()) continue
            val expired = value.isEmpty() ||
                line.contains("Max-Age=0", ignoreCase = true) ||
                line.contains("01 Jan 1970", ignoreCase = true)
            if (expired) jar.remove(name) else jar[name] = value
        }
    }
}
