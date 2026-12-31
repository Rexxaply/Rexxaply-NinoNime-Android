package com.ninonime.app.data

/**
 * Halaman kecil berisi pemutar resmi YouTube untuk trailer (murni, uji TrailerPageTest). Dimuat dengan alamat dasar [HOME] supaya YouTube menerima Referer
 * yang sah (tanpanya: Error 153). Ukurannya dari LEBAR layar (vw), bukan persen tinggi: tinggi halaman WebView bisa terbaca 0.
 *
 * Yang dikabarkan ke aplikasi lewat `NN`: `ready()` = pemutarnya sudah tampil, `error(kode)` = ditolak YouTube (lihat [reason]); -1 = YouTube tidak terjangkau.
 */
object TrailerPage {
    const val HOME = "${OwnDomain.SITE}/"
    private val ID = Regex("^[A-Za-z0-9_-]{11}$")

    /** null = [id] bukan id video YouTube, jadi tidak boleh masuk ke halaman. */
    fun html(id: String): String? = if (!ID.matches(id)) null else """<!doctype html><html><head><meta name="viewport" content="width=device-width,initial-scale=1">
<meta name="referrer" content="strict-origin-when-cross-origin"><style>html,body{margin:0;background:#000;overflow:hidden}iframe{display:block;border:0;width:100vw;height:56.25vw}</style></head><body>
<iframe id="v" src="https://www.youtube.com/embed/$id?autoplay=1&playsinline=1&rel=0&fs=0&enablejsapi=1&origin=${OwnDomain.SITE}" referrerpolicy="strict-origin-when-cross-origin" allow="autoplay; encrypted-media; picture-in-picture"></iframe>
<script>
document.getElementById('v').addEventListener('load',function(){NN.ready()});
function onYouTubeIframeAPIReady(){new YT.Player('v',{events:{onReady:function(e){NN.ready();e.target.playVideo()},onError:function(e){NN.error(e.data)}}})}
</script><script src="https://www.youtube.com/iframe_api"></script></body></html>"""

    /** Penjelasan untuk pengguna. */
    fun reason(code: Int): String = when (code) {
        101, 150, 153 -> "Pemilik videonya tidak mengizinkan trailer ini diputar di dalam aplikasi."
        100 -> "Trailer ini sudah dihapus atau disembunyikan."
        else -> "Trailernya belum bisa dimuat."
    }
    /** Percuma dicoba lagi di dalam aplikasi: langsung tawarkan YouTube. */
    fun final(code: Int): Boolean = code == 100 || code == 101 || code == 150 || code == 153
}
