package com.ninonime.app.data

import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import okhttp3.Request

/** GIPHY belum bisa dipakai. Pesannya ramah dan siap tampil. [again] = layak dicoba lagi. */
class GiphyNotice(message: String, val again: Boolean = true) : Exception(message)

/**
 * GIPHY, dipakai HP dan PC. Aplikasi memanggilnya langsung; Worker stiker hanya menyerahkan kuncinya ke akun ber-keypass (`/giphy/key`).
 * Kuncinya hanya dipegang di memori. Hasil pencarian dan gambarnya tidak ditulis ke penyimpanan (syarat GIPHY).
 */
object Giphy {
    @Volatile private var held: Pair<String, String>? = null          // id akun → kunci
    @Volatile private var fullUntil = 0L
    /** Sesudah jatah habis, GIPHY tidak dipanggil dulu selama ini, supaya "Coba lagi" yang ditekan berulang tidak sia-sia. */
    private const val REST_MS = 60_000L

    private suspend fun get(url: String, token: String? = null): Pair<Int, String> {
        val b = Request.Builder().url(url); if (token != null) b.header("Authorization", "Bearer $token")
        return try { SourceHttp.await(SourceHttp.client.newCall(b.build())) { r -> r.code to r.body?.string().orEmpty() } }
        catch (e: CancellationException) { throw e } catch (_: Exception) { throw GiphyNotice(GiphyRules.OFFLINE) }      // isi galat aslinya bisa memuat alamat berkunci
    }

    private suspend fun key(fresh: Boolean): String {
        val me = Supa.session?.userId ?: throw GiphyNotice("Masuk dulu untuk memakai GIPHY.", again = false)
        if (!fresh) held?.takeIf { it.first == me }?.let { return it.second }
        val (code, text) = get("${StickerConfig.API}/giphy/key", Supa.accessToken() ?: throw GiphyNotice("Masuk dulu untuk memakai GIPHY.", again = false))
        val o: JsonObject? = GiphyRules.json(text)
        if (code == 404) throw GiphyNotice(GiphyRules.OFF, again = false)
        if (code == 403) throw GiphyNotice(o?.str("error") ?: GiphyRules.LATER, again = false)
        val k = o?.str("key")?.takeIf { code == 200 && it.isNotBlank() } ?: throw GiphyNotice(GiphyRules.LATER)
        held = me to k
        return k
    }

    /** [q] kosong = trending. Gagal = [GiphyNotice]. */
    suspend fun page(kind: GiphyKind, q: String, offset: Int = 0): GiphyPage {
        if (System.currentTimeMillis() < fullUntil) throw GiphyNotice(GiphyRules.FULL)
        for (fresh in listOf(false, true)) {
            val (http, text) = get(GiphyRules.request(kind, q, offset, key(fresh)))
            val o = GiphyRules.json(text)
            val code = if (http == 200 && o != null) GiphyRules.status(o) else http
            if (code == 200 && o != null) return withContext(Dispatchers.Default) { GiphyRules.parse(o, offset) }
            if ((code == 401 || code == 403) && !fresh) { held = null; continue }          // kuncinya mungkin baru diganti
            if (code == 429) fullUntil = System.currentTimeMillis() + REST_MS
            throw GiphyNotice(GiphyRules.message(code))
        }
        throw GiphyNotice(GiphyRules.LATER)
    }

    // ---------- gambar ----------
    private const val MAX_FILE = 4L * 1024 * 1024
    private const val MAX_HELD = 16L * 1024 * 1024
    private val files = LinkedHashMap<String, ByteArray>(32, .75f, true)
    private var size = 0L

    /** Yang baru saja tampil, supaya menggulir bolak-balik tidak mengunduh ulang. Hanya di memori, hilang saat aplikasi ditutup. */
    fun recent(url: String): ByteArray? = synchronized(files) { files[url] }

    /** Isi berkas gambar GIPHY; null bila gagal atau alamatnya bukan GIPHY. */
    suspend fun bytes(url: String): ByteArray? {
        if (!GiphyRules.isGif(url)) return null
        recent(url)?.let { return it }
        val got = try {
            SourceHttp.await(SourceHttp.client.newCall(Request.Builder().url(url).build())) { r ->
                val body = r.body
                if (!r.isSuccessful || body == null || body.contentLength() > MAX_FILE) null
                else { val s = body.source(); if (s.request(MAX_FILE + 1)) null else s.readByteArray() }
            }
        } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return null
        synchronized(files) {
            if (files.put(url, got) == null) size += got.size
            val old = files.entries.iterator()
            while (size > MAX_HELD && old.hasNext()) { size -= old.next().value.size; old.remove() }
        }
        return got
    }
}
