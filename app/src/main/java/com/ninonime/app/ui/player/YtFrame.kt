package com.ninonime.app.ui.player

import android.annotation.SuppressLint
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.view.ViewGroup
import android.webkit.JavascriptInterface
import android.webkit.WebResourceRequest
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.compose.runtime.Composable
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.viewinterop.AndroidView

/**
 * Pemutar resmi YouTube (IFrame Player API) untuk lagu di tab Soundtrack, dipakai saat jalur audio langsung ditolak. Selalu TERLIHAT dan memakai
 * kontrol YouTube sendiri: ketentuan YouTube tidak membolehkan pemutar yang disembunyikan atau hanya diambil suaranya. Keadaannya diteruskan
 * ke [ThemeAudio] sehingga tombol dan bilah progres di kartu lagu tetap berfungsi; kartu tergulir keluar layar = lagunya berhenti.
 */
internal class YtControl(private val web: WebView, val id: String) {
    private fun js(s: String) = web.evaluateJavascript("try{$s}catch(e){}", null)
    fun play() = js("p.playVideo()")
    fun pause() = js("p.pauseVideo()")
    fun seek(ms: Long) = js("p.seekTo(${ms / 1000.0},true)")
}

private const val HOME = "${com.ninonime.app.data.OwnDomain.SITE}/"

private fun page(id: String) = """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body,#v{margin:0;width:100%;height:100%;background:#000;overflow:hidden;border:0}</style></head>
<body><div id="v"></div><script>
var p;function onYouTubeIframeAPIReady(){p=new YT.Player('v',{width:'100%',height:'100%',videoId:'$id',
playerVars:{autoplay:1,playsinline:1,rel:0,fs:0,origin:'${HOME.trimEnd('/')}'},
events:{onReady:function(e){NN.ready();e.target.playVideo()},onStateChange:function(e){NN.state(e.data)},onError:function(e){NN.error(e.data)}}});
setInterval(function(){try{NN.time(p.getCurrentTime()||0,p.getDuration()||0)}catch(e){}},250)}
</script><script src="https://www.youtube.com/iframe_api" onerror="NN.error(-1)"></script></body></html>"""

@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun YtFrame(id: String, modifier: Modifier = Modifier) = key(id) {
    AndroidView(
        modifier = modifier,
        factory = { ctx ->
            WebView(ctx).apply {
                // tinggi WRAP_CONTENT membuat halamannya dihitung setinggi 0 (kotak hitam), lihat TrailerFrame
                layoutParams = ViewGroup.LayoutParams(ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.MATCH_PARENT)
                val main = Handler(Looper.getMainLooper())
                val control = YtControl(this, id)
                settings.javaScriptEnabled = true
                settings.domStorageEnabled = true
                settings.mediaPlaybackRequiresUserGesture = false       // lagunya sudah diminta lewat tombol di kartu
                settings.allowFileAccess = false; settings.allowContentAccess = false
                setBackgroundColor(android.graphics.Color.BLACK)
                addJavascriptInterface(object {
                    @JavascriptInterface fun ready() { main.post { ThemeAudio.ytReady(control) } }
                    @JavascriptInterface fun state(s: Int) { main.post { ThemeAudio.ytState(control, s) } }
                    @JavascriptInterface fun time(at: Double, total: Double) { main.post { ThemeAudio.ytTime(control, (at * 1000).toLong(), (total * 1000).toLong()) } }
                    @JavascriptInterface fun error(code: Int) { main.post { ThemeAudio.ytError(id, code) } }
                }, "NN")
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
                tag = control
                loadDataWithBaseURL(HOME, page(id), "text/html", "utf-8", null)
            }
        },
        onRelease = { w -> (w.tag as? YtControl)?.let { ThemeAudio.ytGone(it) }; w.removeJavascriptInterface("NN"); w.stopLoading(); w.destroy() },
    )
}
