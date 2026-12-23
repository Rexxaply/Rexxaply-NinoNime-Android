package com.ninonime.desktop.images

import com.ninonime.app.data.source.SourceHttp
import com.ninonime.desktop.komik.ComicFetch
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Dari mana isi gambar diambil; diganti gambar buatan saat pengujian. */
fun interface ImageFetch { suspend fun bytes(url: String): ByteArray? }

/** Berkas tersimpan dulu, lalu internet lewat klien yang sama dengan HP (DNS aman, Referer situs asal). */
object NetFetch : ImageFetch {
    private const val MAX = 12L * 1024 * 1024
    private val gate = Semaphore(12)

    override suspend fun bytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("http")) return@withContext null
        ImageDisk.read(url) ?: gate.withPermit { runCatching { download(url) }.getOrNull() }?.also { ImageDisk.write(url, it) }
    }

    private fun download(url: String): ByteArray? = SourceHttp.imageClient.newCall(Request.Builder().url(url).apply { ComicFetch.refererOf(url)?.let { header("Referer", it) } }.build()).execute().use { r ->
        val body = r.body ?: return null
        if (!r.isSuccessful || body.contentLength() > MAX) return null
        body.source().run { request(MAX + 1); if (buffer.size > MAX) null else buffer.readByteArray() }
    }
}
