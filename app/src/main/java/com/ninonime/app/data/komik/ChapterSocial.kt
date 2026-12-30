package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Comment
import com.ninonime.app.data.Media
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Social
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Supa
import com.ninonime.app.data.putSticker
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Komentar chapter: isinya sama dengan komentar anime ([c]), ditambah spoiler dan suka. */
data class ChapterComment(val c: Comment, val spoiler: Boolean = false, val likes: Int = 0, val liked: Boolean = false, val canDelete: Boolean = false)

/**
 * Reaksi dan komentar satu chapter. [chapter] = nomor chapter (sama dengan kunci like chapter), jadi tetap satu ruang walau alamat chapter di situsnya
 * berubah. Dibuat lewat [ChapterSocial.room]. Semua perubahan terjadi di thread utama.
 */
class ChapterRoom internal constructor(val src: String, val id: String, val chapter: String) {
    var react by mutableStateOf(ReactState()); private set
    var comments by mutableIntStateOf(0); private set
    private var saved = ReactState()          // keadaan terakhir yang dipastikan server
    private var wanted: ChapterReact? = null
    private var sending = false
    private var taps = 0
    private var loadedAt = 0L

    /** Ambil jumlahnya. Diam bila gagal: kartu tetap tampil, hanya angkanya yang kosong. */
    suspend fun load(force: Boolean = false) {
        if (sending || (!force && System.currentTimeMillis() - loadedAt < 60_000L)) return
        val seen = taps
        val got = try { ChapterSocial.info(this) } catch (e: CancellationException) { throw e } catch (_: Exception) { null } ?: return
        comments = got.comments
        if (seen != taps) return              // sempat diketuk selagi memuat: angka dari pengiriman yang dipakai
        saved = got.react; react = got.react; loadedAt = System.currentTimeMillis()
    }

    /** Ketuk [r]: layar berubah seketika, lalu dikirim. Ketukan beruntun hanya mengirim pilihan yang terakhir. Gagal = kembali seperti semula. */
    fun tap(r: ChapterReact, onError: (String) -> Unit) {
        react = react.tap(r); wanted = react.mine; taps++
        if (sending) return
        sending = true
        ChapterSocial.scope.launch {
            try {
                while (true) {
                    val w = wanted
                    val got = ChapterSocial.react(this@ChapterRoom, w)
                    saved = got.react; comments = got.comments; loadedAt = System.currentTimeMillis()
                    if (wanted == w) { react = saved; break }
                }
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                react = saved; onError(e.message ?: "Reaksi belum tersimpan. Coba lagi.")
            } finally { sending = false }
        }
    }
}

/** Reaksi dan komentar per chapter komik lewat fungsi di supabase/nn-chapter-sosial.sql. Tidak untuk berkas di HP dan komik 18+. */
object ChapterSocial {
    internal val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val rooms = object : LinkedHashMap<String, ChapterRoom>(16, .75f, true) {
        override fun removeEldestEntry(e: MutableMap.MutableEntry<String, ChapterRoom>?) = size > 60
    }
    private var owner: String? = null

    fun room(src: String, id: String, chapter: String): ChapterRoom {
        val me = Supa.session?.userId
        if (me != owner) { rooms.clear(); owner = me }                 // ganti akun: pilihan akun lama tidak ikut
        val ch = chapter.trim().take(40)
        return rooms.getOrPut("$src|$id|$ch") { ChapterRoom(src, id, ch) }
    }

    private fun key(r: ChapterRoom, more: kotlinx.serialization.json.JsonObjectBuilder.() -> Unit = {}) = buildJsonObject {
        put("p_source", r.src); put("p_comic", r.id); put("p_chapter", r.chapter); more()
    }
    private fun read(o: Any?): ChapterSocialInfo = ChapterSocialInfo.parse(o as? JsonObject) ?: throw KomikError("Reaksi belum bisa dimuat.")

    internal suspend fun info(r: ChapterRoom): ChapterSocialInfo = read(Supa.rpc("nn_chapter_social", key(r)))
    /** [to] null = batalkan reaksi. */
    internal suspend fun react(r: ChapterRoom, to: ChapterReact?): ChapterSocialInfo = read(Supa.rpc("nn_chapter_react", key(r) { if (to != null) put("p_type", to.key) }))

    private fun rows(e: Any?): List<ChapterComment> = (e as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty().map(::rowOf)
    private fun rowOf(o: JsonObject): ChapterComment {
        fun flag(k: String) = (o[k] as? JsonPrimitive)?.booleanOrNull == true
        return ChapterComment(Social.commentOf(o), flag("spoiler"), (o["likes"] as? JsonPrimitive)?.intOrNull ?: 0, flag("liked"), flag("can_delete"))
    }

    /** Komentar utama, terbaru dulu, 30 sekali ambil. [before] = id terkecil yang sudah dimuat. */
    suspend fun list(r: ChapterRoom, before: Long? = null): List<ChapterComment> = rows(Supa.rpc("nn_chapter_comment_list", key(r) { if (before != null) put("p_before", before) }))
    /** Balasan satu komentar utama, lama ke baru. */
    suspend fun replies(root: Long): List<ChapterComment> = rows(Supa.rpc("nn_chapter_comment_replies", buildJsonObject { put("p_root", root) }))

    /** Kirim komentar. Mengembalikan pesan galat dari server (mis. jeda 5 detik), atau null bila terkirim. */
    suspend fun add(r: ChapterRoom, title: String, cover: String, body: String, spoiler: Boolean, replyTo: Long?, photo: PendingPhoto?, sticker: Sticker? = null): String? {
        val up = photo?.let { Media.upload(it, "comment") }
        val err = try {
            val o = Supa.rpc("nn_chapter_comment_add", key(r) {
                put("p_body", body.trim()); put("p_spoiler", spoiler)
                if (title.isNotEmpty()) put("p_title", title.take(300))
                if (cover.startsWith("https://")) put("p_cover", cover.take(1000))
                if (replyTo != null) put("p_reply", replyTo)
                if (up != null) { put("p_image", up.key); put("p_iw", up.w); put("p_ih", up.h) }
                if (sticker != null) putSticker(sticker)
            }) as? JsonObject
            (o?.get("error") as? JsonPrimitive)?.takeIf { it.isString }?.content
        } catch (e: Exception) { up?.let { Media.remove(it.key) }; throw e }
        if (err != null) up?.let { Media.remove(it.key) }
        return err
    }

    suspend fun delete(id: Long) { Supa.rpc("nn_chapter_comment_delete", buildJsonObject { put("p_id", id) }) }
    /** Jumlah suka terbaru sesudahnya, atau null bila jawabannya tidak terbaca. */
    suspend fun like(id: Long, on: Boolean): Int? =
        ((Supa.rpc("nn_chapter_comment_like", buildJsonObject { put("p_id", id); put("p_on", on) }) as? JsonObject)?.get("likes") as? JsonPrimitive)?.intOrNull
}
