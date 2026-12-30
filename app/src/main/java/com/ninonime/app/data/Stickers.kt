package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Satu stiker. [wm] = watermark, hanya tampil di lembar opsi saat stiker diketuk (tidak menempel di gambar). */
data class Sticker(val id: Long, val key: String, val wm: String, val uid: String, val owner: String, val mine: Boolean, val fav: Boolean, val tags: String = "",
    /** Hanya untuk GIF dari GIPHY: ukurannya, supaya tempatnya di chat sudah pas sebelum termuat. */
    val w: Int = 0, val h: Int = 0,
) {
    val url: String get() = StickerConfig.url(key)
    companion object {
        /** GIF GIPHY dikirim lewat jalur stiker; kuncinya alamat gambarnya. */
        fun of(g: GiphyItem) = Sticker(0, g.url, "", "", "GIPHY", mine = false, fav = false, w = g.w, h = g.h)
    }
}

object Stickers {
    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
    private fun of(o: JsonObject) = Sticker(
        o.lng("id") ?: 0L, o.str("key").orEmpty(), o.str("wm").orEmpty(), o.str("uid").orEmpty(), o.str("owner").orEmpty(),
        o.bool("mine"), o.bool("fav"), o.str("tags").orEmpty(),
    )
    private fun list(e: JsonElement?) = (e as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::of) }.orEmpty().filter { it.key.isNotEmpty() }

    /** Tab "Semua": stiker yang kupakai/kufavoritkan, pemakaianku terbanyak dulu (maks 200). Perlu supabase/nn-sticker-use.sql. */
    suspend fun mineUsed(): List<Sticker> = list(Supa.rpc("nn_sticker_mine_used"))

    /** Tab "Populer": semua stiker yang dibagikan, total pemakaian semua pengguna terbanyak dulu; 60 per halaman. */
    suspend fun popular(offset: Int = 0, q: String = ""): List<Sticker> =
        list(Supa.rpc("nn_sticker_popular", buildJsonObject { put("p_offset", offset); if (q.isNotBlank()) put("p_q", q.trim()) }))

    /** Ubah kata kunci stiker milik sendiri. Mengembalikan pesan galat, atau null bila berhasil. */
    suspend fun setTags(key: String, tags: String): String? =
        Supa.rpc("nn_sticker_set_tags", buildJsonObject { put("p_key", key); put("p_tags", tags) }).obj()?.str("error")

    /** Terbaru dari semua pengguna, 60 per halaman (tidak dipakai tab lagi; dipertahankan untuk cadangan). */
    suspend fun recent(before: Long? = null): List<Sticker> =
        list(Supa.rpc("nn_sticker_recent", buildJsonObject { if (before != null) put("p_before", before) }))

    /** Buatan satu pengguna; [uid] null = buatanku. */
    suspend fun byUser(uid: String? = null, before: Long? = null): List<Sticker> =
        list(Supa.rpc("nn_sticker_by_user", buildJsonObject {
            if (uid != null) put("p_user", uid)
            if (before != null) put("p_before", before)
        }))

    suspend fun favs(): List<Sticker> = list(Supa.rpc("nn_sticker_favs"))

    /** Mengembalikan pesan galat, atau null bila berhasil. */
    suspend fun setFav(key: String, on: Boolean): String? =
        Supa.rpc("nn_sticker_fav_set", buildJsonObject { put("p_key", key); put("p_on", on) }).obj()?.str("error")

    /** Info terbaru (watermark, pembuat, favorit). null = stiker sudah dihapus pembuatnya. */
    suspend fun info(key: String): Sticker? =
        Supa.rpc("nn_sticker_info", buildJsonObject { put("p_key", key) }).obj()?.let(::of)?.takeIf { it.key.isNotEmpty() }

    /** Hapus stiker milik sendiri: katalog dulu, lalu berkas di R2 (gagal hapus berkas tidak mengganggu). */
    suspend fun delete(key: String) {
        Supa.rpc("nn_sticker_delete", buildJsonObject { put("p_key", key) })
        Media.remove(key)
    }

    /**
     * Unggah [webp] ke R2 lewat Worker, lalu daftarkan ke katalog. [wm] kosong → server memakai "Ninokuu • username".
     * Melempar [ApiError] berisi pesan yang siap ditampilkan.
     */
    suspend fun create(webp: ByteArray, wm: String, tags: String = "", onStage: (String) -> Unit = {}): Sticker {
        val key = Media.put(webp, "sticker")
        onStage("menyimpan ke daftar stiker")
        val o = try {
            Supa.rpc("nn_sticker_add", buildJsonObject { put("p_key", key); put("p_wm", wm.trim()); put("p_tags", tags.trim()) }).obj()
        } catch (e: Exception) { Media.remove(key); throw e }
        o?.str("error")?.let { Media.remove(key); throw ApiError(it) }
        return o?.let(::of)?.takeIf { it.key.isNotEmpty() } ?: throw ApiError("Gagal menyimpan stiker.")
    }

    /** Batas stiker animasi (harus sama dengan MAX_ANIM_BYTES di Worker). */
    const val MAX_ANIM_BYTES = 500_000

    /** Periksa berkas WebP animasi pilihan pengguna. Mengembalikan pesan galat, atau null bila layak diunggah. */
    fun checkAnimated(b: ByteArray): String? {
        if (b.size > MAX_ANIM_BYTES) return "Stiker animasi terlalu besar, maksimal 500 KB."
        if (!isAnimatedWebp(b.copyOf(minOf(b.size, 30)))) return "Pilih berkas WebP animasi (bukan gambar diam atau GIF)."
        val w = 1 + ((b[24].toInt() and 0xFF) or ((b[25].toInt() and 0xFF) shl 8) or ((b[26].toInt() and 0xFF) shl 16))
        val h = 1 + ((b[27].toInt() and 0xFF) or ((b[28].toInt() and 0xFF) shl 8) or ((b[29].toInt() and 0xFF) shl 16))
        if (w > 512 || h > 512) return "Ukuran stiker animasi maksimal 512 x 512 piksel."
        return null
    }
}

/** Isian stiker untuk fungsi kirim di server (chat, komentar, komentar chapter). Ukuran hanya disertakan untuk GIF. */
internal fun JsonObjectBuilder.putSticker(s: Sticker) {
    put("p_sticker", s.key)
    if (s.w > 0 && s.h > 0) { put("p_iw", s.w); put("p_ih", s.h) }
}

/** Penanda WebP animasi: kontainer VP8X dengan bendera animasi (bit 1 pada byte ke-20). */
internal fun isAnimatedWebp(h: ByteArray): Boolean =
    h.size >= 30 && String(h, 0, 4, Charsets.ISO_8859_1) == "RIFF" && String(h, 8, 4, Charsets.ISO_8859_1) == "WEBP" &&
        String(h, 12, 4, Charsets.ISO_8859_1) == "VP8X" && (h[20].toInt() and 0x02) != 0
