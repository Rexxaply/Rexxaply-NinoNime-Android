package com.ninonime.app.data.config

import java.net.URI

enum class ProbeStatus { OK, MOVED, BLOCKED, ERROR }

data class ProbeResult(
    val status: ProbeStatus,
    val detectedUrl: String? = null,
    val reason: String = "",
    val elapsedMs: Long = 0L,
)

/**
 * Evaluasi murni hasil uji koneksi domain sumber (tanpa Android/OkHttp, diuji di jvm-tests):
 * mendeteksi perpindahan domain lewat HTTP redirect maupun soft redirect HTML (`meta refresh`, `canonical`, `og:url`, JS redirect),
 * sekaligus menyaring false positive halaman blokir ISP / challenge Cloudflare / domain pihak ketiga tidak relevan.
 */
object DomainProbe {
    const val MAX_REDIRECTS = 5

    private val BLOCKED_HOST_TOKENS = listOf(
        "internetpositif", "trustpositif", "kominfo", "komdigi", "nawala", "uzone",
        "blockpage", "blocked", "safesearch", "mercure",
        "telkomsel", "indihome", "xl.co.id", "tri.co.id", "biznet", "myrepublic", "firstmedia",
        "challenges.cloudflare.com", "cloudflare.com",
    )

    private val IRRELEVANT_THIRD_PARTY_HOSTS = listOf(
        "google.com", "google.co.id", "googleapis.com", "gstatic.com", "googlesyndication.com",
        "googleadservices.com", "doubleclick.net", "googletagmanager.com",
        "facebook.com", "fb.com", "instagram.com", "twitter.com", "x.com", "youtube.com", "youtu.be",
        "t.me", "telegram.me", "telegram.org", "wa.me", "whatsapp.com", "discord.gg", "discord.com",
        "bit.ly", "tinyurl.com", "t.co",
        "adsterra.com", "popads.net", "propellerads.com", "exoclick.com", "juicyads.com", "histats.com",
        "jsdelivr.net", "cdnjs.cloudflare.com", "unpkg.com", "wp.com", "gravatar.com",
    )

    private val BLOCKED_BODY_MARKERS = listOf(
        "internet positif", "internet sehat", "trustpositif", "situs diblokir", "akses diblokir",
        "peraturan menteri komunikasi", "kominfo.go.id", "komdigi.go.id",
        "just a moment...", "cf-browser-verification", "cf_chl_opt", "challenge-platform",
        "attention required! | cloudflare", "checking your browser", "enable javascript and cookies to continue",
    )

    private val SHORT_ERROR_MARKERS = listOf(
        "404 not found", "403 forbidden", "502 bad gateway", "503 service unavailable",
        "504 gateway time-out", "521 web server is down", "522 connection timed out",
        "523 origin is unreachable", "524 a timeout occurred", "error establishing a database connection",
        "this site can't be reached", "page not found",
    )

    private val META_REFRESH_RE = Regex(
        """<meta\b[^>]*http-equiv\s*=\s*["']?refresh["']?[^>]*content\s*=\s*["'][^"']*?url\s*=\s*([^"'\s>]+)""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val META_REFRESH_REV_RE = Regex(
        """<meta\b[^>]*content\s*=\s*["'][^"']*?url\s*=\s*([^"'\s>]+)[^>]*http-equiv\s*=\s*["']?refresh["']?""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val CANONICAL_RE = Regex(
        """<link\b[^>]*rel\s*=\s*["']?canonical["']?[^>]*href\s*=\s*["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val CANONICAL_REV_RE = Regex(
        """<link\b[^>]*href\s*=\s*["']([^"']+)["'][^>]*rel\s*=\s*["']?canonical["']?""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val OG_URL_RE = Regex(
        """<meta\b[^>]*property\s*=\s*["']?og:url["']?[^>]*content\s*=\s*["']([^"']+)["']""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val OG_URL_REV_RE = Regex(
        """<meta\b[^>]*content\s*=\s*["']([^"']+)["'][^>]*property\s*=\s*["']?og:url["']?""",
        setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL),
    )
    private val JS_REDIRECT_RE = Regex(
        """(?:window|top|self|document)?\.?location(?:\.href)?\s*=\s*["'](https?://[^"'\s]+)["']|(?:window|top|self)?\.?location\.(?:replace|assign)\(\s*["'](https?://[^"'\s]+)["']\s*\)""",
        RegexOption.IGNORE_CASE,
    )

    fun normalizeHost(host: String): String = host.trim().lowercase().removePrefix("www.")

    fun extractHost(url: String): String? {
        val raw = url.trim()
        if (raw.isEmpty()) return null
        val u = runCatching { URI(raw) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null
        return u.host?.lowercase()?.takeIf { it.isNotBlank() && '.' in it }
    }

    fun extractOrigin(url: String): String? {
        val raw = url.trim()
        val u = runCatching { URI(raw) }.getOrNull() ?: return null
        val scheme = u.scheme?.lowercase() ?: return null
        if (scheme != "https" && scheme != "http") return null
        val host = u.host?.lowercase()?.takeIf { it.isNotBlank() && '.' in it } ?: return null
        val port = if (u.port > 0 && u.port != 80 && u.port != 443) ":${u.port}" else ""
        return "$scheme://$host$port"
    }

    fun isSameHost(hostA: String, hostB: String): Boolean =
        normalizeHost(hostA) == normalizeHost(hostB)

    fun isBlockedHost(host: String): Boolean {
        val h = normalizeHost(host)
        return BLOCKED_HOST_TOKENS.any { tok -> h == tok || h.endsWith(".$tok") || tok in h }
    }

    fun isIrrelevantHost(host: String): Boolean {
        val h = normalizeHost(host)
        return IRRELEVANT_THIRD_PARTY_HOSTS.any { bad -> h == bad || h.endsWith(".$bad") }
    }

    fun isBlockedBody(html: String): Boolean {
        val head = html.take(32_768).lowercase()
        if (BLOCKED_BODY_MARKERS.any { it in head }) return true
        if ("cloudflare" in head && "ray id" in head && head.length < 16_000) return true
        return false
    }

    fun isEmptyOrErrorBody(html: String): Boolean {
        val trimmed = html.trim()
        if (trimmed.length < 40) return true
        if (trimmed.length < 4_000) {
            val low = trimmed.lowercase()
            if (SHORT_ERROR_MARKERS.any { it in low }) return true
        }
        return false
    }

    /**
     * Deteksi soft redirect pada halaman `200 OK`.
     * Mengembalikan pasangan `(originBaru, isBlockedTarget)`:
     * - `null` bila tidak ada pengalihan ke host lain (atau hanya domain pihak ketiga tidak relevan).
     * - `(origin, true)` bila mengarah ke halaman blokir ISP/Cloudflare.
     * - `(origin, false)` bila mengarah ke domain tujuan baru yang valid.
     */
    fun detectSoftRedirect(configuredHost: String, html: String): Pair<String, Boolean>? {
        val head = html.take(65_536)
        // Prioritas 1: pengalihan aktif (meta refresh & JS redirect)
        val activeUrls = buildList {
            META_REFRESH_RE.find(head)?.groupValues?.getOrNull(1)?.let(::add)
            META_REFRESH_REV_RE.find(head)?.groupValues?.getOrNull(1)?.let(::add)
            JS_REDIRECT_RE.findAll(head).forEach { m ->
                val u = m.groupValues.getOrNull(1)?.ifEmpty { m.groupValues.getOrNull(2).orEmpty() }.orEmpty()
                if (u.isNotEmpty()) add(u)
            }
        }
        for (raw in activeUrls) {
            val clean = raw.trim().trim('\'', '"')
            val host = extractHost(clean) ?: continue
            if (isSameHost(configuredHost, host)) continue
            val origin = extractOrigin(clean) ?: continue
            if (isBlockedHost(host)) return origin to true
            if (isIrrelevantHost(host)) continue
            return origin to false
        }
        // Prioritas 2: canonical & og:url
        val metaUrls = buildList {
            CANONICAL_RE.find(head)?.groupValues?.getOrNull(1)?.let(::add)
            CANONICAL_REV_RE.find(head)?.groupValues?.getOrNull(1)?.let(::add)
            OG_URL_RE.find(head)?.groupValues?.getOrNull(1)?.let(::add)
            OG_URL_REV_RE.find(head)?.groupValues?.getOrNull(1)?.let(::add)
        }
        for (raw in metaUrls) {
            val clean = raw.trim()
            val host = extractHost(clean) ?: continue
            if (isSameHost(configuredHost, host)) continue
            if (isBlockedHost(host) || isIrrelevantHost(host)) continue
            val origin = extractOrigin(clean) ?: continue
            return origin to false
        }
        return null
    }

    /** Evaluasi hasil uji koneksi satu domain secara murni. */
    fun evaluate(
        configuredUrl: String,
        finalUrl: String,
        statusCode: Int,
        html: String,
        elapsedMs: Long = 0L,
    ): ProbeResult {
        val cfgHost = extractHost(configuredUrl)
            ?: return ProbeResult(ProbeStatus.ERROR, reason = "Alamat tidak valid", elapsedMs = elapsedMs)

        if (statusCode in setOf(403, 429, 503)) {
            return ProbeResult(ProbeStatus.BLOCKED, reason = "HTTP $statusCode (kemungkinan diblokir/Cloudflare)", elapsedMs = elapsedMs)
        }
        if (statusCode !in 200..299) {
            return ProbeResult(ProbeStatus.ERROR, reason = "HTTP $statusCode", elapsedMs = elapsedMs)
        }

        val finHost = extractHost(finalUrl) ?: cfgHost
        val finOrigin = extractOrigin(finalUrl) ?: configuredUrl.trimEnd('/')

        if (isBlockedHost(finHost)) {
            return ProbeResult(ProbeStatus.BLOCKED, reason = "Dialihkan ke halaman blokir ($finHost)", elapsedMs = elapsedMs)
        }
        if (isBlockedBody(html)) {
            return ProbeResult(ProbeStatus.BLOCKED, reason = "Halaman blokir ISP / challenge Cloudflare", elapsedMs = elapsedMs)
        }

        // 1. Cek HTTP redirect ke host berbeda (abaikan www.)
        if (!isSameHost(cfgHost, finHost)) {
            if (isIrrelevantHost(finHost)) {
                return ProbeResult(ProbeStatus.BLOCKED, reason = "Redirect ke domain tidak relevan ($finHost)", elapsedMs = elapsedMs)
            }
            if (isEmptyOrErrorBody(html)) {
                return ProbeResult(ProbeStatus.ERROR, reason = "Halaman tujuan kosong/error ($finOrigin)", elapsedMs = elapsedMs)
            }
            return ProbeResult(ProbeStatus.MOVED, detectedUrl = finOrigin, reason = "Redirect HTTP", elapsedMs = elapsedMs)
        }

        // 2. Cek soft redirect pada respons 200 OK
        val soft = detectSoftRedirect(cfgHost, html)
        if (soft != null) {
            val (targetOrigin, blocked) = soft
            if (blocked) {
                return ProbeResult(ProbeStatus.BLOCKED, reason = "Pengalihan ke halaman blokir ($targetOrigin)", elapsedMs = elapsedMs)
            }
            return ProbeResult(ProbeStatus.MOVED, detectedUrl = targetOrigin, reason = "Pengalihan HTML", elapsedMs = elapsedMs)
        }

        // 3. Validasi isi tidak kosong / bukan halaman error
        if (isEmptyOrErrorBody(html)) {
            return ProbeResult(ProbeStatus.ERROR, reason = "Respons kosong atau halaman error", elapsedMs = elapsedMs)
        }

        return ProbeResult(ProbeStatus.OK, elapsedMs = elapsedMs)
    }
}
