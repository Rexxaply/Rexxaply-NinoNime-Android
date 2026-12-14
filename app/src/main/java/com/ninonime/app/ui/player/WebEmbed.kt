package com.ninonime.app.ui.player

import android.annotation.SuppressLint
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.CookieManager
import android.webkit.JavascriptInterface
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
import com.ninonime.app.data.source.drama.DramaBackupLog
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.drama.DramaConfig
import com.ninonime.app.data.source.drama.StreamScope
import com.ninonime.app.data.source.drama.StreamSessions
import java.io.ByteArrayInputStream
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicReference

/**
 * Aturan keamanan & pemblokir iklan WebView pemutar embed:
 * - hanya http/https; skema lain (intent://, file://, content://, javascript:, market://, dll.) diblokir,
 * - navigasi bingkai utama hanya boleh tetap di domain dasar embed (mendukung suffix TLD ganda seperti .co.id / .my.id),
 * - iframe CDN pemutar resmi diizinkan sementara host iklan/CBOX/banner dijawab kosong, jendela baru (window.open) ditolak,
 * - auto-sniff `.m3u8` (mengabaikan decoy Mux) dan master HLS Pentos bertoken (`/v/…?t=`) untuk mempromosikan stream ke ExoPlayer otomatis.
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
        "videonode.de", "abyssplayer.com", "abysscdn.com", "abyss.to", "playhydrax.com", "hydrax.net", "short.icu", "iamcdn.net",
        "playcdn.de", "mfw09.org", "sssrr.org",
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
        // tujuan lapisan "THIS PLAYER CONTAINS ADS" & popunder pada pemutar p2p/hydrax/abyss
        "yellowishgather.com", "adtng.com", "realsrv.com", "magsrv.com", "exosrv.com", "exdynsrv.com",
        "wpadmngr.com", "dolohen.com", "popunder.net", "clkmon.com", "adspyglass.com",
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

    /** Host CDN Pentos (aturan bersama di [StreamScope.isPentosHost]). */
    fun isPentosHost(host: String?): Boolean = StreamScope.isPentosHost(host)

    /**
     * Halaman sumber drama IDLIX (`idlixku.com` & mirror `idlixian.com`/`idlix.com`, termasuk [DramaConfig.currentBase]).
     * Di halaman ini `.mp4`/`.m3u8` umum hampir selalu video iklan preroll, sedangkan episode asli hanya berupa master
     * Pentos bertoken — jadi hanya [pentosMasterUrl] yang boleh dipromosikan ke ExoPlayer.
     */
    fun isDramaSite(origin: Uri?): Boolean {
        val host = origin?.host ?: return false
        val h = base(host)
        if (h.isBlank()) return false
        if (h.contains("idlix")) return true
        val cur = runCatching { Uri.parse(DramaConfig.currentBase).host }.getOrNull() ?: return false
        val c = base(cur)
        return c.isNotBlank() && h == c
    }

    /** Master Pentos: `…/v/…/config-<n>.json?t=…&pm=browser` (host Pentos/majorplay, token `t`, bukan segmen). */
    private val PENTOS_MASTER_RE = Regex("""/v/.+/config-[^/?#]+\.json""", RegexOption.IGNORE_CASE)

    /**
     * Alamat master playlist HLS Pentos yang layak dipromosikan ke ExoPlayer: https, host [isPentosHost] atau
     * `*.majorplay.net`, jalur `/v/…/config-<n>.json` bertoken `t=`, dan bukan segmen/subtitle (.ts, .m4s, .vtt, gambar, kunci).
     * Pola ketat ini dipakai juga di halaman IDLIX supaya video iklan preroll (`.mp4`/`.m3u8` biasa) tidak ikut naik.
     */
    fun pentosMasterUrl(url: String, uri: Uri? = null): String? {
        if (url.isEmpty() || isAdRequest(uri)) return null
        val u = uri ?: runCatching { Uri.parse(url) }.getOrNull() ?: return null
        if (!u.scheme.equals("https", true)) return null
        val host = u.host?.lowercase(Locale.ROOT)?.trim('.') ?: return null
        if (!isPentosHost(host) && host != "majorplay.net" && !host.endsWith(".majorplay.net")) return null
        val path = u.path.orEmpty()
        if (!path.startsWith("/v/")) return null
        val lower = path.lowercase(Locale.ROOT)
        // master bertoken: `…/config-<n>.json` atau playlist `.m3u8` di CDN Pentos (bukan iklan jaringan ad)
        if (!PENTOS_MASTER_RE.containsMatchIn(path) && !lower.endsWith(".m3u8")) return null
        if (u.getQueryParameter("t").isNullOrBlank()) return null
        val notMedia = listOf(
            ".ts", ".m4s", ".mp4", ".webm", ".vtt", ".srt", ".key",
            ".jpg", ".jpeg", ".png", ".webp", ".gif", ".aac", ".m4a", ".mpd",
        )
        return url.takeIf { notMedia.none(lower::endsWith) }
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
        if (base(target.host) == base(origin.host)) return true
        // Izinkan pengalihan antar host pemutar resmi (mis. short.icu → abyssplayer.com / playhydrax.com), tetap blokir popunder asing.
        return isPlayerCdn(origin.host) && isPlayerCdn(target.host)
    }

    const val COSMETIC_AND_SCROLL_JS = """
        (function() {
            try {
                try { window.open = function() { return null; }; } catch (e) {}
                if (!window.__nnHook) {
                    window.__nnHook = true;
                    var nn = function(u) { try { if (u && typeof NN !== 'undefined') NN.hit(String(u)); } catch (e) {} };
                    var ns = function(j) { try { if (j && typeof NN !== 'undefined' && NN.session) NN.session(String(j)); } catch (e) {} };
                    var sess = {};
                    var of = window.fetch;
                    if (of) window.fetch = function(input) {
                        var url = typeof input === 'string' ? input : (input && input.url) || String(input);
                        nn(url);
                        var p = of.apply(this, arguments);
                        if (!/\/watch\/session\/|majorplay\.net\/api\/|\/api\/play/.test(String(url))) return p;
                        return p.then(function(res) {
                            // tunggu salinan JSON selesai: NN.session terkirim sebelum halaman lanjut meminta master
                            return res.clone().json().then(function(j) {
                                if (j && j.kind === 'pentos' && j.claim) {
                                    sess.claim = j.claim;
                                    sess.redeemUrl = j.redeemUrl;
                                    sess.renewalToken = j.renewalToken;
                                    sess.progressToken = j.progressToken;
                                } else if (j && j.url && j.mode === 'browser') {
                                    sess.url = j.url;
                                    sess.subtitles = j.subtitles || [];
                                    ns(JSON.stringify(sess));
                                }
                                return res;
                            }, function() { return res; });
                        });
                    };
                    var ox = XMLHttpRequest.prototype.open;
                    XMLHttpRequest.prototype.open = function(method, url) { nn(url); return ox.apply(this, arguments); };
                }
            } catch (e) {}
            try {
                var cssId = 'nn-embed-clean-style';
                if (!document.getElementById(cssId)) {
                    var st = document.createElement('style');
                    st.id = cssId;
                    st.textContent = [
                        'iframe[src*="cbox.ws"], #cboxdiv, [id*="cbox"], [class*="cbox"],',
                        '.iklan, [id*="iklan"], [class*="iklan"], #floatads, .floatads,',
                        '.blox.mlb, .kln, .adsbox, .ad-banner, .banner-ads, .jadwal-iklan,',
                        'ins.adsbygoogle, a[href*="bit.ly"] img,',
                        '.site-header, #header, header, footer, .mobile-header-shell, #header-mobile-panel, .np-bar,',
                        '.hero-player-titlebar, .hero-player-account, .detail-gradient { display: none !important; visibility: hidden !important; }',
                        'body { background: #000 !important; overflow: hidden !important; }',
                        '.turnstile-probe, .turnstile-widget, .turnstile-widget__host { display: block !important; visibility: visible !important;',
                        'width: 320px !important; min-height: 80px !important; }',
                        'html body > div.turnstile-probe:not(#__nn_none) { display: block !important; visibility: visible !important; }'
                    ].join(' ');
                    (document.head || document.documentElement).appendChild(st);
                }

                var fillId = 'nn-player-fill-style';
                if (!document.getElementById(fillId)) {
                    var fs = document.createElement('style');
                    fs.id = fillId;
                    fs.textContent = [
                        'html, body { background: #000 !important; }',
                        '.hero-player-playing, .detail-backdrop { background: #000 !important; }',
                        '.hero-player-frame, #embed_holder, #pembed { position: fixed !important; inset: 0 !important;',
                        'width: 100vw !important; height: 100vh !important; max-width: none !important; max-height: none !important;',
                        'margin: 0 !important; padding: 0 !important; z-index: 99999 !important; background: #000 !important; }',
                        '.hero-player-frame iframe, .hero-player-frame video, .hero-player-frame canvas,',
                        '.hero-player-frame #embed_holder, .hero-player-frame #pembed {',
                        'position: absolute !important; inset: 0 !important; width: 100% !important; height: 100% !important; border: 0 !important; }',
                        '.embed-container, .embed-container iframe, #video-iframe, #vstr {',
                        'position: fixed !important; inset: 0 !important; width: 100vw !important; height: 100vh !important;',
                        'max-width: none !important; max-height: none !important; margin: 0 !important; padding: 0 !important;',
                        'border: 0 !important; z-index: 3 !important; background: #000 !important; overflow: hidden !important; }',
                        // lapisan iklan "THIS PLAYER CONTAINS ADS" menutup seluruh pemutar sampai diklik; klik hanya menghapus kelasnya
                        'a#uyeouyeo, .message-box, #adContainer, #skipAds { display: none !important; visibility: hidden !important; }',
                        '.turnstile-widget, .turnstile-probe, .turnstile-widget__host, .cf-turnstile, [id*="turnstile"], [class*="turnstile"] {',
                        'position: relative !important; z-index: 100000 !important;',
                        'display: block !important; visibility: visible !important; width: 320px !important; min-height: 80px !important;',
                        'margin: 0 auto !important; }',
                        '.loading, .loading-overlay, .player-loading, #loading { display: none !important; visibility: hidden !important; pointer-events: none !important; }',
                        '.detail-synopsis, .detail-actions, .detail-episodes, .episode-list, .detail-tabs, .season-tabs { display: none !important; }'
                    ].join(' ');
                    (document.head || document.documentElement).appendChild(fs);
                }

                function hideLooseOverlays() {
                    var player = document.querySelector('.hero-player-playing')
                        || document.querySelector('.hero-player-frame')
                        || document.getElementById('embed_holder')
                        || document.getElementById('pembed');
                    var all = document.querySelectorAll('div, aside, section, a, iframe');
                    for (var i = 0; i < all.length; i++) {
                        var el = all[i];
                        if (player && (el === player || el.contains(player))) continue;
                        var cs = window.getComputedStyle(el);
                        if (cs.position === 'fixed' && !el.querySelector('video') && !el.querySelector('iframe')) {
                            el.style.setProperty('display', 'none', 'important');
                        }
                    }
                }

                // Penjara DOM: sisakan hanya pemutar (atau poster + tombol Putar selagi menunggu), sembunyikan
                // judul episode, rating, "Mulai Nonton Bareng"/"Bagikan", sinopsis, dan daftar episode di sekitarnya.
                var TS_SEL = '.turnstile-widget, .turnstile-probe, .turnstile-widget__host, .cf-turnstile, [id*="turnstile"], [class*="turnstile"], iframe[src*="challenges.cloudflare.com"]';

                function isTurnstile(el) {
                    try {
                        if (el.matches && el.matches(TS_SEL)) return true;
                        return !!(el.querySelector && el.querySelector(TS_SEL));
                    } catch (e) { return false; }
                }

                function restoreHidden() {
                    var marked = document.querySelectorAll('[data-nn-hidden]');
                    for (var i = 0; i < marked.length; i++) {
                        marked[i].style.removeProperty('display');
                        marked[i].removeAttribute('data-nn-hidden');
                    }
                }

                function isolate() {
                    // kontainer pemutar lebih dulu (isinya — kontrol/iklan — jangan diutak-atik), lalu elemen lain
                    var target = document.querySelector('.hero-player-frame')
                        || document.getElementById('embed_holder')
                        || document.getElementById('pembed')
                        || document.querySelector('.hero-player-playing video')
                        || document.querySelector('video')
                        || document.querySelector('button.group.cursor-pointer.z-10')
                        || document.querySelector('button[aria-label="Putar"]')
                        || document.querySelector('.detail-backdrop button')
                        || document.querySelector('.detail-backdrop')
                        || document.querySelector('.turnstile-widget')
                        || document.querySelector('.turnstile-probe');
                    if (!target) return;
                    restoreHidden();
                    var el = target;
                    for (var depth = 0; el && el !== document.body && depth < 24; depth++) {
                        var parent = el.parentElement;
                        if (!parent) break;
                        for (var i = 0; i < parent.children.length; i++) {
                            var sib = parent.children[i];
                            if (sib === el || sib.contains(target) || isTurnstile(sib)) continue;
                            sib.style.setProperty('display', 'none', 'important');
                            sib.setAttribute('data-nn-hidden', '1');
                        }
                        parent.style.setProperty('background', '#000', 'important');
                        parent.style.setProperty('overflow', 'hidden', 'important');
                        el = parent;
                    }
                    document.body.style.setProperty('background', '#000', 'important');
                    document.body.style.setProperty('overflow', 'hidden', 'important');
                }

                function focusPlayer() {
                    hideLooseOverlays();
                    try { isolate(); } catch (e) {}
                    var frame = document.querySelector('.hero-player-frame');
                    if (frame) { frame.scrollIntoView({ behavior: 'instant', block: 'center' }); return; }
                    var poster = document.querySelector('.detail-backdrop button');
                    if (poster) poster.scrollIntoView({ behavior: 'instant', block: 'center' });
                }

                focusPlayer();
                setTimeout(focusPlayer, 500);
                setTimeout(focusPlayer, 1500);

                // Pemutar situs: tekan tombol Play sendiri, lalu lewati iklan begitu hitungannya habis.
                if (!window.__nnAuto) {
                    window.__nnAuto = true;
                    setInterval(function() {
                        try { isolate(); } catch (e) {}
                        var play = document.querySelector('button.group.cursor-pointer.z-10')
                            || document.querySelector('button[aria-label="Putar"]');
                        if (play && !play.disabled) { try { play.click(); } catch (e) {} }
                        var btns = document.querySelectorAll('button');
                        for (var i = 0; i < btns.length; i++) {
                            var b = btns[i];
                            var t = (b.innerText || b.textContent || '').trim();
                            if (!b.disabled && /^(skip ad|lewati iklan)/i.test(t)) { try { b.click(); } catch (e) {} }
                        }
                    }, 300);
                }
            } catch (e) {}
        })();
    """
}

private val mainHandler = Handler(Looper.getMainLooper())

/** Cookie halaman (domain drama) untuk claim/redeem berikutnya; dipakai juga saat memperbarui token CDN. */
private fun pageCookie(url: String): String? =
    runCatching { CookieManager.getInstance().getCookie(url) }.getOrNull()?.takeIf { it.isNotBlank() }

/** WebView khusus pemutar untuk stream embed: JS & DOM Storage aktif, layar penuh video, pembersih iklan & auto-sniff HLS. */
@SuppressLint("SetJavaScriptEnabled")
@Composable
internal fun WebEmbed(s: VideoStream, modifier: Modifier = Modifier) {
    val ua = s.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: SourceHttp.UA
    val extra = remember(s) { s.headers.filterKeys { !it.equals("User-Agent", true) } }
    val activeStreamUrl = remember { AtomicReference(s.url) }
    val activeOrigin = remember { AtomicReference(Uri.parse(s.url)) }
    val activeUa = remember { AtomicReference(ua) }
    val activeReferer = remember { AtomicReference(s.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value) }
    val promotedUrl = remember { AtomicReference<String?>(null) }
    // Satu penanda per WebView (bukan per URL): WebView dipakai ulang saat pengguna berpindah server, jadi penanda harus
    // direset bersama URL-nya — kalau tidak, galat halaman lama menutupi halaman baru dan semua callback berikutnya mati.
    val pageFailed = remember { AtomicBoolean(false) }
    // Host yang sudah tercatat diblokir (sekali per host) supaya log tidak dibanjiri permintaan iklan berulang.
    val blockedHosts = remember { HashSet<String>() }

    /** Catat host yang ditahan [EmbedGuard] ke logcat `NinoBackup` (sekali per host, per WebView). */
    fun logBlocked(url: String?, why: String) {
        val host = runCatching { Uri.parse(url.orEmpty()).host }.getOrNull() ?: return
        if (!blockedHosts.add(host)) return
        DramaBackupLog.step("web", activeStreamUrl.get(), "blokir $host ($why)")
    }

    /** Semua keadaan mengikuti stream yang BENAR-BENAR tampil (dipakai juga saat WebView dipakai ulang untuk server lain). */
    fun adopt(stream: VideoStream) {
        val changed = activeStreamUrl.get() != stream.url
        activeStreamUrl.set(stream.url)
        activeOrigin.set(Uri.parse(stream.url))
        activeUa.set(stream.headers.entries.firstOrNull { it.key.equals("User-Agent", true) }?.value ?: SourceHttp.UA)
        activeReferer.set(stream.headers.entries.firstOrNull { it.key.equals("Referer", true) }?.value)
        if (changed) { promotedUrl.set(null); pageFailed.set(false) }
    }

    /**
     * Satu jalur promosi ke ExoPlayer: hanya berlaku untuk halaman yang masih tampil, dan URL yang sama tidak dipromosikan
     * dua kali. Penanda disimpan sebagai URL (bukan boolean) supaya bila pemutar kembali ke WebView setelah gagal
     * (`PlayerHost.canSniff` dibuka lagi) master baru dengan token segar tetap bisa naik.
     */
    fun promoteWith(
        target: String, headers: Map<String, String>, embed: String, label: String,
        isHls: Boolean = true, subtitles: List<VideoSubtitle> = emptyList(),
    ) {
        if (embed.isEmpty() || embed != activeStreamUrl.get()) return
        if (!PlayerHost.canSniff(embed, target)) return
        if (promotedUrl.getAndSet(target) == target) return
        mainHandler.post {
            PlayerHost.promoteSniffedStream(target, headers, fromEmbedUrl = embed, labelSuffix = label, isHls = isHls, subtitles = subtitles)
        }
    }

    /** Promosi tertunda: balasan redeem (`NN.session`, lengkap dengan subtitle) biasanya tiba lebih dulu. */
    fun promoteLater(target: String, headers: Map<String, String>, embed: String, label: String, isHls: Boolean = true) {
        mainHandler.postDelayed({ promoteWith(target, headers, embed, label, isHls) }, 350)
    }

    /** Header CDN untuk master yang hanya tertangkap dari URL (bukan dari permintaan WebView). */
    fun playbackHeaders(cookieUrl: String): Map<String, String> {
        val curOrig = activeOrigin.get()
        val out = LinkedHashMap<String, String>()
        out["User-Agent"] = activeUa.get()
        out["Referer"] = activeReferer.get() ?: "https://majorplay.net/"
        out["Origin"] = "${curOrig.scheme ?: "https"}://${curOrig.host.orEmpty()}"
        pageCookie(cookieUrl)?.let { out["Cookie"] = it }
        return out
    }

    // Jembatan JS halaman: rekam claim/redeem (token + subtitle) dan master Pentos walau lolos dari shouldInterceptRequest.
    val bridge = remember {
        object {
            @JavascriptInterface
            fun hit(url: String) {
                if (!url.startsWith("https://", true)) return
                val target = EmbedGuard.pentosMasterUrl(url, Uri.parse(url)) ?: return
                val embed = activeStreamUrl.get()
                StreamSessions.registerBare(target, activeUa.get(), pageCookie(embed))
                promoteLater(target, playbackHeaders(embed), embed, "HLS")
            }

            @JavascriptInterface
            fun session(payload: String) {
                val obj = runCatching { org.json.JSONObject(payload) }.getOrNull() ?: return
                // hanya master Pentos bertoken (pola sama dengan sniff); URL lain dari skrip halaman/iframe diabaikan
                val master = obj.optString("url").let { EmbedGuard.pentosMasterUrl(it) } ?: return
                val pageUrl = activeStreamUrl.get()
                StreamSessions.register(
                    master = master,
                    claim = obj.optString("claim").ifBlank { null },
                    redeemUrl = obj.optString("redeemUrl").ifBlank { null },
                    renewalToken = obj.optString("renewalToken").ifBlank { null },
                    progressToken = obj.optString("progressToken").ifBlank { null },
                    userAgent = activeUa.get(),
                    cookie = pageCookie(pageUrl),
                )
                val subs = ArrayList<VideoSubtitle>()
                obj.optJSONArray("subtitles")?.let { arr ->
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val path = o.optString("path")
                        if (path.isBlank()) continue
                        val label = o.optString("label").ifBlank { o.optString("lang") }.ifBlank { "Subtitle ${i + 1}" }
                        val abs = (if (path.startsWith("http", true)) path
                        else runCatching { java.net.URI(master).resolve(path).toString() }.getOrNull())
                            ?.takeIf { it.startsWith("https://", true) } ?: continue
                        subs += VideoSubtitle(label, abs, o.optString("lang"))
                    }
                }
                // balasan redeem datang sebelum permintaan master: promosi di sini menang dan membawa subtitle
                promoteWith(master, playbackHeaders(pageUrl), pageUrl, "HLS", subtitles = subs)
            }
        }
    }

    /**
     * Buka halaman embed: hanya `https://` (javascript:, intent:, file:, http: ditolak → server berikutnya), dan jembatan `NN`
     * hanya dipasang di halaman sumber drama (IDLIX) yang memang memakainya. Jembatan berlaku mulai halaman yang dimuat sesudahnya.
     */
    fun openPage(w: WebView, url: String) {
        val u = runCatching { Uri.parse(url) }.getOrNull()
        if (u == null || !u.scheme.equals("https", true) || u.host.isNullOrBlank()) {
            pageFailed.set(true)
            mainHandler.post { PlayerHost.embedFailed(url, "Server ini tidak bisa dibuka.") }
            return
        }
        if (EmbedGuard.isDramaSite(u)) w.addJavascriptInterface(bridge, "NN") else w.removeJavascriptInterface("NN")
        w.loadUrl(url, extra)
    }

    adopt(s)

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
                        if (req.isForMainFrame) {
                            val ok = EmbedGuard.allowNav(curOrigin, req.url)
                            if (!ok) logBlocked(req.url.toString(), "navigasi bingkai utama")
                            return !ok
                        }
                        val sc = req.url.scheme?.lowercase(Locale.ROOT)
                        val blocked = (sc != "http" && sc != "https") || EmbedGuard.isAdRequest(req.url)
                        if (blocked) logBlocked(req.url.toString(), "bingkai ${sc ?: "?"}")
                        return blocked
                    }

                    override fun onPageStarted(view: WebView, url: String?, favicon: android.graphics.Bitmap?) {
                        super.onPageStarted(view, url, favicon)
                        view.evaluateJavascript(EmbedGuard.COSMETIC_AND_SCROLL_JS, null)      // hook fetch sebelum skrip situs berjalan
                    }

                    override fun onPageFinished(view: WebView, url: String?) {
                        super.onPageFinished(view, url)
                        val cur = activeStreamUrl.get()
                        if (url != cur) return          // halaman lama yang telat selesai tidak boleh menandai server baru
                        view.evaluateJavascript(EmbedGuard.COSMETIC_AND_SCROLL_JS, null)
                        if (!pageFailed.get()) PlayerHost.embedLoaded(cur)      // halaman terbuka tanpa galat → server ini boleh jadi bawaan
                    }

                    // halaman utama embed gagal (HTTP 4xx/5xx atau galat jaringan) → pindah otomatis ke server berikutnya, bukan layar hitam bergaris 404
                    override fun onReceivedHttpError(view: WebView, req: WebResourceRequest, errorResponse: WebResourceResponse) {
                        super.onReceivedHttpError(view, req, errorResponse)
                        val cur = activeStreamUrl.get()
                        if (req.isForMainFrame && req.url.toString() == cur && errorResponse.statusCode >= 400 && pageFailed.compareAndSet(false, true)) {
                            PlayerHost.embedFailed(cur, "Server ini tidak bisa dibuka (HTTP ${errorResponse.statusCode}).")
                        }
                    }

                    override fun onReceivedError(view: WebView, req: WebResourceRequest, error: android.webkit.WebResourceError) {
                        super.onReceivedError(view, req, error)
                        val cur = activeStreamUrl.get()
                        // `cur` dibandingkan, bukan URL closure: permintaan halaman lama yang dibatalkan (ERROR_UNKNOWN) sering
                        // dilaporkan sebagai galat bingkai utama dan dulu langsung membuang server yang baru dipilih.
                        if (req.isForMainFrame && req.url.toString() == cur && pageFailed.compareAndSet(false, true)) {
                            PlayerHost.embedFailed(cur, "Server ini tidak bisa dibuka (kode ${error.errorCode}).")
                        }
                    }

                    override fun shouldInterceptRequest(view: WebView, req: WebResourceRequest): WebResourceResponse? {
                        if (EmbedGuard.isAdRequest(req.url)) {
                            logBlocked(req.url?.toString(), "iklan")
                            return WebResourceResponse("text/plain", "utf-8", ByteArrayInputStream(ByteArray(0)))
                        }
                        val reqUrl = req.url?.toString().orEmpty()
                        val embedUrl = activeStreamUrl.get()
                        val pentos = EmbedGuard.pentosMasterUrl(reqUrl, req.url)
                        val drama = EmbedGuard.isDramaSite(activeOrigin.get())
                        // IDLIX: `.mp4`/`.m3u8` umum hampir selalu video iklan preroll — hanya master Pentos bertoken
                        // (atau balasan redeem lewat NN.session) yang boleh naik ke ExoPlayer
                        val direct = if (pentos == null && !drama) EmbedGuard.directMediaUrl(reqUrl, req.url) else null
                        val hls = if (direct == null && pentos == null && !drama && EmbedGuard.isSniffableHls(reqUrl, req.url)) reqUrl else null
                        val target = direct ?: pentos ?: hls
                        if (target != null && PlayerHost.canSniff(embedUrl, target)) {
                            val reqHeaders = req.requestHeaders ?: emptyMap()
                            fun hdr(name: String): String? = reqHeaders.entries.firstOrNull { it.key.equals(name, true) }?.value
                            val curOrig = activeOrigin.get()
                            val outHeaders = LinkedHashMap<String, String>()
                            outHeaders["User-Agent"] = hdr("User-Agent") ?: activeUa.get()
                            val isPixelDrain = target.contains("pixeldrain.com", ignoreCase = true)
                            val ref = when {
                                isPixelDrain -> "https://pixeldrain.com/"
                                pentos != null -> hdr("Referer") ?: activeReferer.get() ?: "https://majorplay.net/"
                                else -> hdr("Referer") ?: activeReferer.get()
                                    ?: "${curOrig.scheme ?: "https"}://${curOrig.host.orEmpty()}/"
                            }
                            if (ref.isNotBlank()) outHeaders["Referer"] = ref
                            if (isPixelDrain) outHeaders["Origin"] = "https://pixeldrain.com"
                            else (hdr("Origin") ?: if (pentos != null) "${curOrig.scheme ?: "https"}://${curOrig.host.orEmpty()}" else null)
                                ?.takeIf { it.isNotBlank() }?.let { outHeaders["Origin"] = it }
                            runCatching { CookieManager.getInstance().getCookie(reqUrl) }.getOrNull()
                                ?.takeIf { it.isNotBlank() }?.let { outHeaders["Cookie"] = it }

                            val label = when {
                                isPixelDrain -> "PixelDrain"
                                direct != null -> "Direct"
                                else -> "HLS"
                            }
                            if (pentos != null) {
                                StreamSessions.registerBare(pentos, outHeaders["User-Agent"], pageCookie(embedUrl))
                                // master Pentos: beri kesempatan balasan redeem (NN.session, ber-subtitle) memenangkan promosi
                                promoteLater(pentos, outHeaders, embedUrl, label, isHls = true)
                            } else {
                                promoteWith(target, outHeaders, embedUrl, label, isHls = hls != null)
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
                adopt(s)
                openPage(this, s.url)
            }
        },
        update = { w ->
            if (w.tag != s.url) {
                w.tag = s.url
                adopt(s)
                w.settings.userAgentString = activeUa.get()
                openPage(w, s.url)
            }
        },
        onRelease = { w -> w.stopLoading(); w.destroy() },
    )
    DisposableEffect(Unit) { onDispose { PlayerHost.webCustomHide?.invoke(); PlayerHost.webCustom = null } }
}
