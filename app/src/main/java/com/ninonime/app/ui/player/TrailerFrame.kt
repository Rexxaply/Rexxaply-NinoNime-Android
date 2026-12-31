package com.ninonime.app.ui.player

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebChromeClient
import android.webkit.WebResourceError
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView
import com.ninonime.app.data.TrailerPage

/** Membuka trailer di aplikasi YouTube atau browser. false = tidak ada yang bisa membukanya. */
internal fun openTrailer(ctx: android.content.Context, id: String): Boolean =
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/**
 * Pemutar resmi YouTube untuk trailer di halaman Segera Tayang; terpisah dari [YtFrame], yang keadaannya terikat ke tab Soundtrack. [id] wajib sudah berbentuk
 * id video 11 huruf (SoonLogic); halamannya di [TrailerPage]. [onReady] = pemutarnya sudah tampil, [onFail] = ditolak atau tidak terjangkau (kode [TrailerPage]).
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun TrailerFrame(id: String, modifier: Modifier = Modifier, onReady: () -> Unit, onFail: (Int) -> Unit) = key(id) {
    val shown by rememberUpdatedState(onReady)
    val fail by rememberUpdatedState(onFail)
    // aplikasi ke latar belakang: trailernya ikut berhenti
    var web by remember { mutableStateOf<WebView?>(null) }
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    DisposableEffect(owner) {
        val ob = androidx.lifecycle.LifecycleEventObserver { _, e ->
            if (e == androidx.lifecycle.Lifecycle.Event.ON_STOP) web?.onPause() else if (e == androidx.lifecycle.Lifecycle.Event.ON_START) web?.onResume()
        }
        owner.lifecycle.addObserver(ob)
        onDispose { owner.lifecycle.removeObserver(ob) }
    }
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                // tanpa ini tingginya WRAP_CONTENT, dan WebView menghitung tinggi halamannya 0: pemutarnya ada tetapi tidak terlihat (kotak hitam)
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                val main = Handler(Looper.getMainLooper())
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false       // sudah diminta lewat tombol Putar Trailer
                settings.allowFileAccess = false; settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.BLACK)
                addJavascriptInterface(object {
                    @JavascriptInterface fun ready() { main.post { shown() } }
                    @JavascriptInterface fun error(code: Int) { main.post { fail(code) } }
                }, "NN")
                webChromeClient = WebChromeClient()
                webViewClient = object : WebViewClient() {
                    // "Tonton di YouTube" dibuka di luar; halaman kecil ini sendiri tidak pernah berpindah
                    override fun shouldOverrideUrlLoading(view: WebView, r: WebResourceRequest): Boolean {
                        val h = r.url.host.orEmpty()
                        if (!r.isForMainFrame && (r.url.scheme == "https" || r.url.scheme == "about")) return false
                        if (r.hasGesture() && r.url.scheme == "https" && (h == "youtu.be" || h == "youtube.com" || h.endsWith(".youtube.com")))
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, r.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        return true
                    }
                    override fun onReceivedError(view: WebView, r: WebResourceRequest, e: WebResourceError) { if (r.url.path.orEmpty().startsWith("/embed/")) fail(-1) }
                    // proses halamannya dimatikan sistem (memori penuh): tanpa ini seluruh aplikasi ikut tertutup
                    override fun onRenderProcessGone(view: WebView, d: RenderProcessGoneDetail): Boolean { fail(-1); return true }
                }
                web = this
                val html = TrailerPage.html(id)
                if (html == null) main.post { fail(100) } else loadDataWithBaseURL(TrailerPage.HOME, html, "text/html", "utf-8", null)
            }
        },
        onRelease = { w -> web = null; w.removeJavascriptInterface("NN"); w.stopLoading(); w.destroy() },
    )
}
