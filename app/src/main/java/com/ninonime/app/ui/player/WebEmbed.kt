package com.ninonime.app.ui.player

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoStream
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Aturan keamanan & pemblokir iklan WebView pemutar embed:
 * - hanya http/https; skema lain (intent://, file://, content://, javascript:, market://, dll.) diblokir,
 * - navigasi bingkai utama hanya boleh tetap di domain dasar embed (mendukung suffix TLD ganda seperti .co.id / .my.id),
 * - iframe CDN pemutar resmi diizinkan sementara host iklan/CBOX/banner dijawab kosong, jendela baru (window.open) ditolak,
 * - auto-sniff `.m3u8` (mengabaikan decoy Mux) untuk mempromosikan stream ke ExoPlayer secara otomatis.
 */
internal object EmbedGuard {
    private val TWO_PART_TLDS = setOf(
        "co.id", "my.id", "web.id", "ac.id", "or.id", "sch.id", "go.id", "biz.id", "desa.id", "ponpes.id",
        "com.br", "co.uk", "org.uk", "gov.uk", "ac.uk", "co.jp", "ne.jp", "or.jp", "com.au", "com.sg", "com.my",
    )

    private val PLAYER_HOSTS = listOf(
        "animeku.org", "kuroplayer.xyz", "dailymotion.com", "dmcdn.net", "ok.ru", "mycdn.me",
        "rumble.com", "rmbl.ws", "odysee.com", "lbryplayer.xyz", "streamruby.net", "rubystm.com",
        "vidhide.com", "vidhidepre.com", "morencius.com", "minochinos.com", "bingezove.com",
        "playmogo.com", "nunadrama.sbs",
    )

    private val AD_HOSTS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "popads.net", "popcash.net",
        "propellerads.com", "adsterra.com", "exoclick.com", "juicyads.com", "juicyads.me", "onclickads.net", "adcash.com",
        "hilltopads.net", "a-ads.com", "a-ads.org", "clickadu.com", "trafficstars.com", "mgid.com", "revcontent.com",
        "taboola.com", "outbrain.com", "highperformanceformat.com", "profitablegatecpm.com", "effectivegatecpm.com",
        "topcreativeformat.com", "displayvertising.com", "histats.com", "cbox.ws", "adskeeper.com", "adskeeper.co.uk",
        "galaksion.com", "tsyndicate.com", "tsyndicate.net", "bidgear.com", "bidvertiser.com", "yllix.com", "evadav.com",
        "monetag.com", "richads.com", "rollerads.com", "aclib.net", "acscdn.com", "onmarshtompor.com", "alwingulla.com",
        "whos.amung.us", "dtscout.com", "rtmark.net", "cdn4ads.com", "twinrdsyn.com",
    )

    private val AD_PATH_RE = Regex(
        """(?:/ads/|/adserver/|/popunder|popads\.js|aclib\.js|cbox\.ws|banner[-_]iklan|/iklan/)""",
        RegexOption.IGNORE_CASE,
    )
    private val M3U8_RE = Regex("""\.m3u8(\?|#|$)""", RegexOption.IGNORE_CASE)
    private val DECOY_M3U8_RE = Regex("""test-streams\.mux\.dev|mux\.dev/""", RegexOption.IGNORE_CASE)
    private val PIXELDRAIN_PAGE_RE = Regex("""pixeldrain\.com/(?:u|e)/([A-Za-z0-9]+)""", RegexOption.IGNORE_CASE)
    private val PIXELDRAIN_FILE_RE = Regex("""pixeldrain\.com/api/file/[A-Za-z0-9]+""", RegexOption.IGNORE_CASE)
    private val DIRECT_VIDEO_RE = Regex("""\.(?:mp4|webm|m4v)(\?|#|$)""", RegexOption.IGNORE_CASE)
    private val DIRECT_PREVIEW_RE = Regex("""(?:preview|thumb|poster|sprite|vtt|storyboard|mux\.dev)""", RegexOption.IGNORE_CASE)

    fun isPlayerCdn(host: String?): Boolean {
        val h = host?.lowercase(Locale.ROOT)?.trim('.') ?: return false
        return PLAYER_HOSTS.any { h == it || h.endsWith(".$it") }
    }

    fun isAd(host: String?): Boolean {
        val h = host?.lowercase(Locale.ROOT)?.trim('.') ?: return false
        if (isPlayerCdn(h)) return false
        return AD_HOSTS.any { h == it || h.endsWith(".$it") } ||
            com.ninonime.app.data.config.RemoteConfig.extraAdHosts().any { h == it || h.endsWith(".$it") }
    }

    fun isAdRequest(uri: Uri?): Boolean {
        if (uri == null) return false
        val host = uri.host
        if (isAd(host)) return true
        if (isPlayerCdn(host)) return false
        return AD_PATH_RE.containsMatchIn(uri.toString())
    }

    fun isSniffableHls(url: String, uri: Uri?): Boolean {
        if (url.isEmpty() || isAdRequest(uri)) return false
        return M3U8_RE.containsMatchIn(url) && !DECOY_M3U8_RE.containsMatchIn(url)
    }

    /**
     * Alamat media langsung yang layak dipromosikan ke ExoPlayer dari dalam WebView:
     * halaman/berkas PixelDrain (`/u/`, `/e/`, `/api/file/`) dan berkas `.mp4/.webm/.m4v`
     * (mengabaikan pratinjau/thumbnail/storyboard/Mux). Null bila bukan media langsung.
     */
    fun directMediaUrl(url: String, uri: Uri? = null): String? {
        if (url.isEmpty() || isAdRequest(uri)) return null
        PIXELDRAIN_PAGE_RE.find(url)?.let { return "https://pixeldrain.com/api/file/${it.groupValues[1]}" }
        if (PIXELDRAIN_FILE_RE.containsMatchIn(url)) return url
        val clean = url.substringBefore('?').substringBefore('#')
        if (!DIRECT_VIDEO_RE.containsMatchIn(clean)) return null
        if (DIRECT_PREVIEW_RE.containsMatchIn(url) || DECOY_M3U8_RE.containsMatchIn(url)) return null
        return url
    }

    /** Domain dasar situs dengan dukungan TLD ganda (3 label untuk .co.id/.my.id/.co.uk, 2 label untuk TLD biasa). */
    fun base(host: String?): String {
        val parts = host?.lowercase(Locale.ROOT)?.trim('.')?.split('.')?.filter { it.isNotEmpty() } ?: return ""
        if (parts.size <= 2) return parts.joinToString(".")
        val lastTwo = "${parts[parts.size - 2]}.${parts.last()}"
        val takeCount = if (lastTwo in TWO_PART_TLDS) 3 else 2
        return parts.takeLast(takeCount.coerceAtMost(parts.size)).joinToString(".")
    }

    fun allowNav(origin: Uri, target: Uri): Boolean {
        val scheme = target.scheme?.lowercase(Locale.ROOT)
        if (scheme != "http" && scheme != "https") return false
        if (isAdRequest(target)) return false
        return base(target.host) == base(origin.host)
    }

    const val COSMETIC_AND_SCROLL_JS = """
        (function() {
            try {
                var cssId = 'nn-embed-clean-style';
                var baseCss = [
                    'iframe[src*="cbox.ws"], #cboxdiv, [id*="cbox"], [class*="cbox"],',
                    '.iklan, [id*="iklan"], [class*="iklan"], #floatads, .floatads,',
                    '.blox.mlb, .kln, .adsbox, .ad-banner, .banner-ads, .jadwal-iklan,',
                    'ins.adsbygoogle, a[href*="bit.ly"] img { display: none !important; visibility: hidden !important; height: 0 !important; }'
                ].join(' ');
                var st = document.getElementById(cssId);
                if (!st) {
                    st = document.createElement('style');
                    st.id = cssId;
                    st.textContent = baseCss;
                    (document.head || document.documentElement).appendChild(st);
                }

                // Pemutar mengisi seluruh layar WebView; banner "Server VIP…" & overlay loading tidak menutupi video.
                var fillId = 'nn-player-fill-style';
                if (!document.getElementById(fillId)) {
                    var fs = document.createElement('style');
                    fs.id = fillId;
                    fs.textContent = [
                        '#pembed, #embed_holder, .player-embed, .megavid { position: fixed !important; inset: 0 !important;',
                        'width: 100vw !important; height: 100vh !important; margin: 0 !important; padding: 0 !important;',
                        'background: #000 !important; z-index: 9990 !important; }',
                        '#pembed iframe, #embed_holder iframe, #iframedc, .player-embed iframe, .megavid iframe {',
                        'position: absolute !important; inset: 0 !important; width: 100% !important; height: 100% !important;',
                        'border: 0 !important; margin: 0 !important; }',
                        '#vip-notice, #vip-error, .vip-notice, .vip-error, .loading, .loading-overlay,',
                        '.player-loading, #loading { display: none !important; visibility: hidden !important; pointer-events: none !important; }'
                    ].join(' ');
                    (document.head || document.documentElement).appendChild(fs);
                }

                function cleanAndFocus() {
                    var player = document.getElementById('embed_holder')
                        || document.getElementById('pembed')
                        || document.querySelector('.player-embed, .megavid')
                        || document.getElementById('play-asu');

                    if (player) {
                        var siteCssId = 'nn-site-chrome-style';
                        if (!document.getElementById(siteCssId)) {
                            var s2 = document.createElement('style');
                            s2.id = siteCssId;
                            s2.textContent = [
                                'header, footer, nav, #header, #footer, .main-header, #sidebar,',
                                '.announcement, .naveps, .soraddl, #comments, .comments-area,',
                                '.bixbox.synp, .sosmed { display: none !important; }',
                                'body { background: #000 !important; overflow-x: hidden !important; }'
                            ].join(' ');
                            (document.head || document.documentElement).appendChild(s2);
                        }
                        var all = document.querySelectorAll('div, aside, section, a, iframe');
                        for (var i = 0; i < all.length; i++) {
                            var el = all[i];
                            if (el === player || el.contains(player) || player.contains(el)) continue;
                            if (el.id === 'pembed' || el.id === 'embed_holder') continue;
                            var cs = window.getComputedStyle(el);
                            if ((cs.position === 'fixed' || cs.position === 'sticky') && !el.querySelector('video') && !el.querySelector('iframe')) {
                                el.style.setProperty('display', 'none', 'important');
                            }
                        }
                        player.scrollIntoView({ behavior: 'instant', block: 'center' });
                    } else {
                        var fixed = document.querySelectorAll('div, aside, a');
                        for (var j = 0; j < fixed.length; j++) {
                            var f = fixed[j];
                            var fcs = window.getComputedStyle(f);
                            if (fcs.position === 'fixed' && !f.querySelector('video') && !f.querySelector('iframe') && f.querySelector('a[target="_blank"]')) {
                                f.style.setProperty('display', 'none', 'important');
                            }
                        }
                    }
                }

                cleanAndFocus();
                setTimeout(cleanAndFocus, 500);
                setTimeout(cleanAndFocus, 1500);
            } catch (e) {}
        })();
    """
}

private val mainHandler = Handler(Looper.getMainLooper())

/** WebView khusus pemutar untuk stream embed: JS & DOM Storage aktif, layar penuh video, pembersih iklan & auto-sniff HLS. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WebEmbed(s: VideoStream, modifier: Modifier = Modifier) {
    val origin = remember(s.url) { Uri.parse(s.url) }
    val ua = s.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: SourceHttp.UA
    val extra = remember(s) { s.headers.filterKeys { !it.equals("User-Agent", true) } }
    val activeStreamUrl = remember { AtomicReference(s.url) }
    val activeOrigin = remember { AtomicReference(origin) }
    val activeUa = remember { AtomicReference(ua) }
    val activeReferer = remember { AtomicReference(s.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value) }
    val sniffedInSession = remember { AtomicBoolean(false) }
    val pageFailed = remember(s.url) { AtomicBoolean(false) }

    activeOrigin.set(origin)
    activeUa.set(ua)
    activeReferer.set(s.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value)

    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
                CookieManager.getInstance().setAcceptCookie(true)
                CookieManager.getInstance().setAcceptThirdPartyCookies(this, true)
                settings.apply {
                    javaScriptEnabled = true
                    domStorageEnabled = true
                    mediaPlaybackRequiresUserGesture = false
                    allowFileAccess = false
                    allowContentAccess = false
                    javaScriptCanOpenWindowsAutomatically = false
                    setSupportMultipleWindows(true)          // window.open ditangkap onCreateWindow lalu ditolak
                    mixedContentMode = WebSettings.MIXED_CONTENT_NEVER_ALLOW
                    safeBrowsingEnabled = true
                    userAgentString = ua
                    loadWithOverviewMode = true
                    useWideViewPort = true
                }
                webViewClient = object : WebViewClient() {
                    // true = diblokir. Bingkai utama: hanya domain dasar embed. Iframe di dalamnya: boleh http/https CDN pemutar, iklan/skema lain diblokir.
                    override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                        val curOrigin = activeOrigin.get()
                        if (req.isForMainFrame) return !EmbedGuard.allowNav(curOrigin, req.url)
                        val sc = req.url.scheme?.lowercase(Locale.ROOT)
                        return (sc != "http" && sc != "https") || EmbedGuard.isAdRequest(req.url)
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        view.evaluateJavascript(EmbedGuard.COSMETIC_AND_SCROLL_JS, null)
                        if (!pageFailed.get()) PlayerHost.embedLoaded(s.url)      // halaman terbuka tanpa galat → server ini boleh jadi bawaan
                    }

                    // halaman utama embed gagal (HTTP 4xx/5xx atau galat jaringan) → pindah otomatis ke server berikutnya, bukan layar hitam bergaris 404
                    override fun onReceivedHttpError(view: WebView, req: WebResourceRequest, errorResponse: WebResourceResponse) {
                        super.onReceivedHttpError(view, req, errorResponse)
                        if (req.isForMainFrame && errorResponse.statusCode >= 400 && pageFailed.compareAndSet(false, true)) {
                            PlayerHost.embedFailed(s.url, "Server ini tidak bisa dibuka (HTTP ${errorResponse.statusCode}).")
                        }
                    }

                    override fun onReceivedError(view: WebView, req: WebResourceRequest, error: android.webkit.WebResourceError) {
                        super.onReceivedError(view, req, error)
                        if (req.isForMainFrame && pageFailed.compareAndSet(false, true)) {
                            PlayerHost.embedFailed(s.url, "Server ini tidak bisa dibuka.")
                        }
                    }

                    override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                        if (EmbedGuard.isAdRequest(req.url)) {
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        val reqUrl = req.url?.toString().orEmpty()
                        val embedUrl = activeStreamUrl.get()
                        val direct = EmbedGuard.directMediaUrl(reqUrl, req.url)
                        val hls = if (direct == null && EmbedGuard.isSniffableHls(reqUrl, req.url)) reqUrl else null
                        val target = direct ?: hls
                        if (target != null && PlayerHost.canSniff(embedUrl, target)) {
                            if (sniffedInSession.compareAndSet(false, true)) {
                                val reqHeaders = req.requestHeaders ?: emptyMap()
                                fun hdr(name: String): String? = reqHeaders.entries.firstOrNull { it.key.equals(name, true) }?.value
                                val curOrig = activeOrigin.get()
                                val outHeaders = LinkedHashMap<String, String>()
                                outHeaders["User-Agent"] = hdr("User-Agent") ?: activeUa.get()
                                val isPixelDrain = target.contains("pixeldrain.com", ignoreCase = true)
                                val ref = if (isPixelDrain) "https://pixeldrain.com/" else {
                                    hdr("Referer") ?: activeReferer.get()
                                        ?: "${curOrig.scheme ?: "https"}://${curOrig.host.orEmpty()}/"
                                }
                                if (ref.isNotBlank()) outHeaders["Referer"] = ref
                                if (isPixelDrain) outHeaders["Origin"] = "https://pixeldrain.com"
                                else hdr("Origin")?.takeIf { it.isNotBlank() }?.let { outHeaders["Origin"] = it }
                                runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull()
                                    ?.takeIf { it.isNotBlank() }?.let { outHeaders["Cookie"] = it }

                                val label = when {
                                    isPixelDrain -> "PixelDrain"
                                    direct != null -> "Direct"
                                    else -> "HLS"
                                }
                                mainHandler.post {
                                    PlayerHost.promoteSniffedStream(target, outHeaders, fromEmbedUrl = embedUrl, labelSuffix = label)
                                }
                            }
                        }
                        return null
                    }
                }
                webChromeClient = object : WebChromeClient() {
                    override fun onShowCustomView(view: View, callback: CustomViewCallback) {
                        PlayerHost.webCustomHide = { callback.onCustomViewHidden() }
                        PlayerHost.webCustom = view
                        PlayerHost.fullscreen = true
                    }
                    override fun onHideCustomView() {
                        PlayerHost.webCustom = null; PlayerHost.webCustomHide = null
                        PlayerHost.fullscreen = false
                    }
                    override fun onCreateWindow(view: WebView, isDialog: Boolean, isUserGesture: Boolean, resultMsg: Message?) = false
                }
                tag = s.url
                activeStreamUrl.set(s.url)
                sniffedInSession.set(false)
                loadUrl(s.url, extra)
            }
        },
        update = { w ->
            if (w.tag != s.url) {
                w.tag = s.url
                activeStreamUrl.set(s.url)
                sniffedInSession.set(false)
                w.settings.userAgentString = ua
                w.loadUrl(s.url, extra)
            }
        },
        onRelease = { w -> w.stopLoading(); w.destroy() },
    )
    DisposableEffect(Unit) { onDispose { PlayerHost.webCustomHide?.invoke(); PlayerHost.webCustom = null } }
}
