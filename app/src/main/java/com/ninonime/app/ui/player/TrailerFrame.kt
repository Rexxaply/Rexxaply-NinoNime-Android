package com.ninonime.app.ui.player

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.webkit.JavascriptInterface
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

private const val HOME = "${com.ninonime.app.data.OwnDomain.SITE}/"

private fun page(id: String) = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body,#v{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}</style></head>
<body><div id="v"></div><script>
function onYouTubeIframeAPIReady(){new YT.Player('v',{width:'100%',height:'100%',videoId:'$id',host:'https://www.youtube-nocookie.com',
playerVars:{autoplay:1,playsinline:1,rel:0,fs:0,origin:'${HOME.trimEnd('/')}'},events:{onReady:function(e){e.target.playVideo()},onError:function(){NN.error()}}})}
</script><script src="https://www.youtube.com/iframe_api" onerror="NN.error()"></script></body></html>"""

/** Membuka trailer di aplikasi YouTube atau browser. false = tidak ada yang bisa membukanya. */
internal fun openTrailer(ctx: android.content.Context, id: String): Boolean =
    runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, android.net.Uri.parse("https://www.youtube.com/watch?v=$id")).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }.isSuccess

/**
 * Pemutar resmi YouTube untuk trailer di halaman Segera Tayang; terpisah dari [YtFrame], yang keadaannya terikat ke tab Soundtrack. [id] wajib sudah berbentuk
 * id video 11 huruf (SoonLogic). [onBlocked] dipanggil bila videonya tidak boleh disematkan, dihapus, atau YouTube tidak terjangkau.
 */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun TrailerFrame(id: String, modifier: Modifier = Modifier, onBlocked: () -> Unit) = key(id) {
    val blocked by rememberUpdatedState(onBlocked)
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
                val main = Handler(Looper.getMainLooper())
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false       // sudah diminta lewat tombol Putar Trailer
                settings.allowFileAccess = false; settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.BLACK)
                addJavascriptInterface(object { @JavascriptInterface fun error() { main.post { blocked() } } }, "NN")
                webViewClient = object : WebViewClient() {
                    // "Tonton di YouTube" dibuka di luar; halaman kecil ini sendiri tidak pernah berpindah
                    override fun shouldOverrideUrlLoading(view: WebView, r: WebResourceRequest): Boolean {
                        val h = r.url.host.orEmpty()
                        if (!r.isForMainFrame && r.url.scheme == "https") return false
                        if (r.hasGesture() && r.url.scheme == "https" && (h == "youtu.be" || h == "youtube.com" || h.endsWith(".youtube.com")))
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, r.url).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }
                        return true
                    }
                }
                web = this
                loadDataWithBaseURL(HOME, page(id), "text/html", "utf-8", null)
            }
        },
        onRelease = { w -> web = null; w.removeJavascriptInterface("NN"); w.stopLoading(); w.destroy() },
    )
}
