package com.ninonime.desktop.komik

import com.ninonime.app.data.komik.KiryuuDirect
import com.ninonime.app.data.komik.KomikDirect
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikSourceConfig
import com.ninonime.app.data.komik.KomikWestDirect
import com.ninonime.app.data.source.SourceHttp
import java.util.concurrent.ConcurrentHashMap
import okhttp3.Request

/** Gambar komik langsung dari situs asalnya. Tiap situs punya aturan Referer sendiri, jadi cara yang berhasil diingat per host. */
object ComicFetch {
    private const val MAX = 40L * 1024 * 1024
    private val referers = ConcurrentHashMap<String, String>()

    /** Alamat sampul yang siap dimuat; Referer situsnya dicatat untuk host itu. */
    fun cover(src: String, url: String): String {
        val u = KomikImg.direct(url)
        val ref = when (src) {
            "shinigami" -> KomikDirect.REFERER
            "westmanga" -> KomikWestDirect.referer
            "kiryuu" -> KomikImg.parts(url).second.ifEmpty { KiryuuDirect.site + "/" }
            "bacakomik" -> KomikImg.parts(url).second.ifEmpty { KomikSourceConfig.DEFS.firstOrNull { it.id == src }?.let { KomikSourceConfig.site(src, it.site) + "/" }.orEmpty() }
            else -> ""
        }
        if (ref.isNotEmpty()) note(u, ref)
        return u
    }

    fun note(url: String, ref: String) { val h = KomikImg.hostOf(url); if (h.isNotEmpty() && ref.isNotEmpty()) referers[h] = ref }
    fun refererOf(url: String): String? = referers[KomikImg.hostOf(url)]

    /** Header untuk satu gambar: host yang menolak Referer (gambar Kiryuu dan Komiku) diminta tanpa Referer sama sekali. */
    fun headers(url: String, plain: Boolean = KomikImg.prefersNoRef(url)): Map<String, String> =
        if (plain) mapOf(KomikImg.NO_REF_HEADER to "1") else refererOf(url)?.let { mapOf("Referer" to it) }.orEmpty()

    /** Halaman komik: dengan Referer, tanpa Referer, lalu lewat server Ninokuu sebagai jalan terakhir. */
    fun page(url: String): ByteArray? {
        val live = KomikImg.direct(url); val noRef = KomikImg.prefersNoRef(url)      // cermin yang sudah mati diganti penyimpanan aslinya
        for (plain in listOf(noRef, !noRef)) ask(live, headers(url, plain))?.let { KomikImg.learn(url, plain); return it }
        return KomikImg.proxyFor(url)?.let { ask(it, headers(it, false)) }
    }

    /** Diganti jawaban buatan saat uji. */
    internal var ask: (String, Map<String, String>) -> ByteArray? = ::get

    private fun get(url: String, headers: Map<String, String>): ByteArray? = runCatching {
        val b = Request.Builder().url(url).apply { headers.forEach { (k, v) -> header(k, v) } }
        SourceHttp.imageClient.newCall(b.build()).execute().use { r ->
            val body = r.body ?: return@use null
            if (!r.isSuccessful || body.contentLength() > MAX) null else body.source().run { request(MAX + 1); if (buffer.size > MAX) null else buffer.readByteArray() }
        }
    }.getOrNull()?.takeIf { it.size > 64 }
}
