package com.ninonime.desktop.komik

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
            "kiryuu", "bacakomik" -> KomikImg.parts(url).second.ifEmpty { KomikSourceConfig.DEFS.firstOrNull { it.id == src }?.let { KomikSourceConfig.site(src, it.site) + "/" }.orEmpty() }
            else -> ""
        }
        if (ref.isNotEmpty()) note(u, ref)
        return u
    }

    fun note(url: String, ref: String) { val h = KomikImg.hostOf(url); if (h.isNotEmpty() && ref.isNotEmpty()) referers[h] = ref }
    fun refererOf(url: String): String? = referers[KomikImg.hostOf(url)]

    /** Halaman komik: dengan Referer, tanpa Referer, lalu lewat server Ninokuu sebagai jalan terakhir. */
    fun page(url: String): ByteArray? {
        val noRef = KomikImg.prefersNoRef(url)
        for (plain in listOf(noRef, !noRef)) get(url, plain)?.let { KomikImg.learn(url, plain); return it }
        return KomikImg.proxyFor(url)?.let { get(it, false) }
    }

    private fun get(url: String, plain: Boolean): ByteArray? = runCatching {
        val b = Request.Builder().url(url)
        if (plain) b.header(KomikImg.NO_REF_HEADER, "1") else refererOf(url)?.let { b.header("Referer", it) }
        SourceHttp.imageClient.newCall(b.build()).execute().use { r ->
            val body = r.body ?: return@use null
            if (!r.isSuccessful || body.contentLength() > MAX) null else body.source().run { request(MAX + 1); if (buffer.size > MAX) null else buffer.readByteArray() }
        }
    }.getOrNull()?.takeIf { it.size > 64 }
}
