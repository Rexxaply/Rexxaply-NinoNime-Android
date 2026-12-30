package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.net.URLEncoder

/** Jenis isi di tab GIPHY. [path] = bagian alamat API-nya. */
enum class GiphyKind(val path: String, val label: String) { STICKER("stickers", "Stiker"), GIF("gifs", "GIF") }

/** Satu hasil GIPHY: [preview] kecil untuk kisi, [url] yang dikirim (lebar 200 piksel). [w] x [h] = ukuran [url]. */
data class GiphyItem(val id: String, val preview: String, val url: String, val w: Int, val h: Int, val title: String)

/** Satu halaman hasil. [next] = letak halaman berikutnya, null = habis. */
data class GiphyPage(val items: List<GiphyItem>, val next: Int?)

/**
 * Aturan GIPHY yang murni (uji: GiphyRulesTest), dipakai HP dan PC. Permintaannya di [Giphy].
 * Syarat GIPHY: aplikasi memanggilnya langsung (tanpa perantara dan cache), alamatnya tidak diubah, dan "Powered by GIPHY" selalu tampil.
 */
object GiphyRules {
    /** Jeda sesudah berhenti mengetik sebelum mencari. Kunci gratis dijatah 100 panggilan per jam untuk semua pengguna. */
    const val TYPING_MS = 700L
    const val MIN_QUERY = 2
    const val MAX_QUERY = 50
    const val PAGE = 48
    /** GIPHY menolak letak di atas angka ini untuk kunci gratis. */
    private const val MAX_OFFSET = 499
    const val CREDIT = "Powered by GIPHY"

    const val FULL = "GIPHY sedang ramai, jatah pencariannya penuh untuk sementara. Coba lagi nanti, ya. Stiker di tab lain tetap bisa dikirim."
    const val OFF = "GIPHY belum aktif. Stiker di tab lain tetap bisa dikirim."
    const val OFFLINE = "GIPHY belum terjangkau. Periksa internetmu, lalu coba lagi."
    const val LATER = "GIPHY belum bisa dibuka. Coba lagi nanti."

    /** Hanya server gambar GIPHY dan ukuran kecilnya. Sama dengan nn_giphy_ok di supabase/nn-stiker-giphy.sql; ubah keduanya bersama. */
    private val MEDIA = Regex("""https://(media[0-9]{0,2}|i)\.giphy\.com/media/(v1\.[A-Za-z0-9_=-]{1,250}/)?[A-Za-z0-9]{5,40}/(100|100w|200|200w|200_d|200w_d)\.(webp|gif)(\?[A-Za-z0-9_.=&%-]{1,250})?""")

    /** Kunci stiker ini GIF dari GIPHY (alamat penuh), bukan stiker buatan pengguna. */
    fun isGif(key: String?): Boolean = key != null && key.length <= 600 && MEDIA.matches(key)

    /** Sebutan singkat di kutipan dan bilah balas. */
    fun label(key: String?): String = if (isGif(key)) "GIF" else "Stiker"

    /** Lebar banding tinggi untuk menyiapkan tempatnya sebelum gambarnya termuat; 1 bila tidak diketahui. */
    fun ratio(w: Int, h: Int): Float = if (w > 0 && h > 0) (w.toFloat() / h).coerceIn(.5f, 2.2f) else 1f

    /** Yang benar-benar dicari dari ketikan [typed]; kosong = tampilkan trending. */
    fun query(typed: String): String = typed.trim().replace(Regex("\\s+"), " ").take(MAX_QUERY).let { if (it.length < MIN_QUERY) "" else it }

    fun request(kind: GiphyKind, q: String, offset: Int, key: String): String {
        fun e(s: String) = URLEncoder.encode(s, "UTF-8")
        return "https://api.giphy.com/v1/${kind.path}/" + (if (q.isEmpty()) "trending?" else "search?q=${e(q)}&lang=id&") +
            "limit=$PAGE&offset=$offset&rating=pg-13&bundle=messaging_non_clips&api_key=${e(key)}"
    }

    /** Pesan untuk kode HTTP yang bukan 200. */
    fun message(code: Int): String = if (code == 429) FULL else LATER

    /** Kode di dalam jawabannya (`meta.status`); 200 bila tidak disebut. */
    fun status(o: JsonObject): Int = ((o["meta"] as? JsonObject)?.get("status") as? JsonPrimitive)?.contentOrNull?.toIntOrNull() ?: 200

    fun json(text: String): JsonObject? = runCatching { Json.parseToJsonElement(text) as? JsonObject }.getOrNull()

    /** Hasil yang alamatnya di luar [isGif] dilewati: server kita juga akan menolaknya. */
    fun parse(o: JsonObject, offset: Int): GiphyPage {
        fun JsonObject.obj(k: String) = this[k] as? JsonObject
        fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull?.takeIf { it.isNotBlank() }
        val data = (o["data"] as? JsonArray).orEmpty().mapNotNull { it as? JsonObject }
        val items = data.mapNotNull { g ->
            val img = g.obj("images") ?: return@mapNotNull null
            fun pick(name: String) = img.obj(name)?.let { listOf(it.text("webp"), it.text("url")) }.orEmpty().firstOrNull(::isGif)
            val big = img.obj("fixed_width")
            val url = pick("fixed_width") ?: return@mapNotNull null
            GiphyItem(g.text("id") ?: url, pick("fixed_width_small") ?: url, url, big?.text("width")?.toIntOrNull() ?: 0, big?.text("height")?.toIntOrNull() ?: 0, g.text("title").orEmpty())
        }.distinctBy { it.id }
        val end = offset + data.size
        val total = o.obj("pagination")?.text("total_count")?.toIntOrNull() ?: 0
        return GiphyPage(items, end.takeIf { data.isNotEmpty() && end < total && end <= MAX_OFFSET })
    }
}
