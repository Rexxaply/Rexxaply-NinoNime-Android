package com.ninonime.desktop.images

import com.ninonime.app.data.Giphy
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.desktop.komik.ComicFetch
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import okhttp3.Request

/** Dari mana isi gambar diambil; diganti gambar buatan saat pengujian. */
fun interface ImageFetch { suspend fun bytes(url: String): ByteArray? }

/** Berkas tersimpan dulu, lalu internet lewat klien yang sama dengan HP (DNS aman, Referer situs asal). */
object NetFetch : ImageFetch {
    private const val MAX = 16L * 1024 * 1024        // banner GIF boleh sampai 15 MB
    private val gate = Semaphore(12)
    private val busy = ConcurrentHashMap<String, Mutex>()

    override suspend fun bytes(url: String): ByteArray? = withContext(Dispatchers.IO) {
        if (!url.startsWith("http")) return@withContext null
        if (GiphyRules.isGif(url)) return@withContext Giphy.bytes(url)        // syarat GIPHY: gambarnya tidak disimpan di disk
        // GIF banner diminta sekaligus untuk diputar, untuk warnanya, dan untuk latarnya: diunduh sekali saja
        ImageDisk.read(url) ?: busy.computeIfAbsent(url) { Mutex() }.withLock {
            try { ImageDisk.read(url) ?: (if (Clips.owns(url)) Clips.still(url) else gate.withPermit { runCatching { download(url) }.getOrNull() })?.also { ImageDisk.write(url, it) } } finally { busy.remove(url) }
        }
    }

    private fun download(url: String): ByteArray? = SourceHttp.imageClient.newCall(Request.Builder().url(url).apply { ComicFetch.headers(url).forEach { (k, v) -> header(k, v) } }.build()).execute().use { r ->
        val body = r.body ?: return null
        if (!r.isSuccessful || body.contentLength() > MAX) return null
        body.source().run { request(MAX + 1); if (buffer.size > MAX) null else buffer.readByteArray() }
    }
}
