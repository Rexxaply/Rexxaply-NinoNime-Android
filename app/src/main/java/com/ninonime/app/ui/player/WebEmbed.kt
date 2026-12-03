package com.ninonime.app.ui.player

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Message
import android.view.View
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

/**
 * Aturan keamanan WebView pemutar embed:
 * - hanya http/https; skema lain (intent://, file://, content://, javascript:, market://, dll.) diblokir,
 * - navigasi bingkai utama hanya boleh tetap di domain embed (popup / redirect ke situs lain = iklan → diblokir),
 * - permintaan ke domain iklan yang dikenal dijawab kosong, jendela baru (window.open) ditolak,
 * - tanpa akses berkas/konten, tanpa @JavascriptInterface, konten campuran (http di https) ditolak.
 */
internal object EmbedGuard {
    private val AD_HOSTS = listOf(
        "doubleclick.net", "googlesyndication.com", "googleadservices.com", "adservice.google.com", "popads.net", "popcash.net",
        "propellerads.com", "adsterra.com", "exoclick.com", "juicyads.com", "onclickads.net", "adcash.com", "hilltopads.net",
        "a-ads.com", "clickadu.com", "trafficstars.com", "mgid.com", "revcontent.com", "taboola.com", "outbrain.com",
        "highperformanceformat.com", "profitablegatecpm.com", "displayvertising.com", "histats.com",
    )

    fun isAd(host: String?): Boolean { val h = host?.lowercase() ?: return false; return AD_HOSTS.any { h == it || h.endsWith(".$it") } }

    /** Domain dasar (dua label terakhir) untuk membandingkan "situs yang sama". */
    fun base(host: String?): String = host?.lowercase()?.split('.')?.takeLast(2)?.joinToString(".").orEmpty()

    fun allowNav(origin: Uri, target: Uri): Boolean {
        val scheme = target.scheme?.lowercase()
        if (scheme != "http" && scheme != "https") return false
        if (isAd(target.host)) return false
        return base(target.host) == base(origin.host)
    }
}

/** WebView khusus pemutar untuk stream embed: JS & DOM Storage aktif, layar penuh video, header sumber ikut di loadUrl. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WebEmbed(s: VideoStream, modifier: Modifier = Modifier) {
    val origin = remember(s.url) { Uri.parse(s.url) }
    val ua = s.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: SourceHttp.UA
    val extra = remember(s) { s.headers.filterKeys { !it.equals("User-Agent", true) } }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                setBackgroundColor(android.graphics.Color.BLACK)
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
                    // true = diblokir. Bingkai utama: hanya domain embed. Iframe di dalamnya: boleh http/https lain (CDN pemutar), skema lain diblokir.
                    override fun shouldOverrideUrlLoading(view: WebView, req: WebResourceRequest): Boolean {
                        if (req.isForMainFrame) return !EmbedGuard.allowNav(origin, req.url)
                        val sc = req.url.scheme?.lowercase()
                        return (sc != "http" && sc != "https") || EmbedGuard.isAd(req.url.host)
                    }
                    override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? =
                        if (EmbedGuard.isAd(req.url.host)) WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0))) else null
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
                loadUrl(s.url, extra)
            }
        },
        update = { w -> if (w.tag != s.url) { w.tag = s.url; w.settings.userAgentString = ua; w.loadUrl(s.url, extra) } },
        onRelease = { w -> w.stopLoading(); w.destroy() },
    )
    DisposableEffect(Unit) { onDispose { PlayerHost.webCustomHide?.invoke(); PlayerHost.webCustom = null } }
}
