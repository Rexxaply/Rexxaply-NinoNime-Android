package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.RequestBody.Companion.toRequestBody

/** Anime yang ditag dengan "#judul" di chat (ketuk → halaman Info). [named] = dari NinoBot: baru namanya yang diketahui, letaknya dicari dengan [TitleFind]. */
data class AnimeTag(val id: Int, val title: String) { val named get() = id < 0 }

/** Satu pesan chat publik. [sticker] = kunci berkas stiker di R2 atau alamat GIF GIPHY (pesan stiker tidak punya teks). */
data class ChatMsg(
    val id: Long, val body: String, val at: Long?, val mine: Boolean,
    val name: String, val username: String, val avatar: String, val verified: Boolean, val exp: Long, val role: String,
    val sticker: String? = null, val tags: List<AnimeTag> = emptyList(), val photo: Photo? = null,
    val replyTo: Long? = null, val replyName: String? = null, val replyBody: String? = null, val replySticker: String? = null,
    val replyPhoto: String? = null,
    val sChat: Int = -1, val sLabel: Int = -1, val frame: String = "rank",   // gaya chat pilihan pengirim (-1 = ikut rank)
    /** id bingkai avatar kosmetik v2 yang dipasang pengirim (supabase/nn-chat-cosmetic-frame.sql); null = tidak ada → bingkai lama */
    val cf: String? = null,
    /** Lebar banding tinggi [sticker]; 1 untuk stiker biasa. */
    val stickerRatio: Float = 1f,
    /** Anime yang direkomendasikan lewat kartu; null = tidak ada. */
    val share: ChatShare? = null,
    /** Jawaban NinoBot. Membalasnya melanjutkan obrolan, asal yang membalas juga yang bertanya (diperiksa server). */
    val bot: Boolean = false,
) {
    val level: LevelInfo get() = Level.of(exp, role)
    /** Tulisan yang ditampilkan; kosong bila pesannya hanya berupa kartu. */
    val text: String get() = if (share?.bare(body) == true) "" else body
}

/** Saran saat mengetik "@…". */
data class UserHit(val username: String, val name: String, val avatar: String, val verified: Boolean, val exp: Long, val role: String)

/** Keadaan saat chat dibuka: pesan terakhir yang sudah dibaca, jumlah belum dibaca, jumlah online. */
data class ChatOpen(val lastRead: Long, val unread: Int, val online: Int)

/** Chat publik v2 (supabase/nn-chat2.sql). Semua lewat RPC. */
object Chat {
    /** Pesan belum dibaca (titik merah ikon chat di Beranda). Diisi [Social.refreshUnread] dan layar chat. */
    var unread by mutableIntStateOf(0)

    /** Jumlah pengguna yang membuka chat dalam 2 menit terakhir. */
    var online by mutableIntStateOf(0)
        private set
    @Volatile private var presenceLive = false

    /** Pengguna lain yang sedang mengetik di Chat Publik (dari presence realtime). */
    var typers by mutableStateOf<List<PresenceBook.Typer>>(emptyList())
        private set
    fun updateTypers(l: List<PresenceBook.Typer>) { if (typers != l) typers = l }

    /** Angka dari Realtime Presence ([ChatPresence]); null = presence tidak tersambung → kembali memakai angka RPC (ping tiap menit). */
    fun setOnlineLive(n: Int?) { if (n == null) { presenceLive = false } else { presenceLive = true; if (online != n) online = n } }

    /** Pesan tujuan dari notifikasi ("X menyebutmu…"): layar chat membuka & menyorot pesan ini. */
    var jumpTo: Long? = null

    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
    private fun rows(e: JsonElement?): List<JsonObject> = (e as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun avatarUrl(p: String?) = p?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty()

    private fun msgOf(o: JsonObject) = ChatMsg(
        id = o.lng("id") ?: 0L, body = o.str("body").orEmpty(), at = o.str("created_at")?.let(::isoMs), mine = o.bool("mine"),
        name = NameFallback.pick(o.str("name"), o.str("username")), username = o.str("username").orEmpty(), avatar = avatarUrl(o.str("avatar")),
        verified = o.bool("verified"), exp = o.lng("exp") ?: 0L, role = o.str("role") ?: "user",
        sticker = o.str("sticker_key")?.takeIf { it.isNotBlank() },
        tags = (o["tags"] as? JsonArray)?.mapNotNull { t ->
            val j = t as? JsonObject ?: return@mapNotNull null
            val id = j.int("id") ?: return@mapNotNull null
            j.str("t")?.takeIf { it.isNotBlank() }?.let { AnimeTag(id, it) }
        }.orEmpty(),
        replyTo = o.lng("reply_to"), replyName = o.str("reply_name"), replyBody = o.str("reply_body"),
        replySticker = o.str("reply_sticker")?.takeIf { it.isNotBlank() },
        photo = photoOf(o), replyPhoto = o.str("reply_image")?.takeIf { it.isNotBlank() },
        sChat = o.int("s_chat") ?: -1, sLabel = o.int("s_label") ?: -1, frame = o.str("frame")?.takeIf { it.isNotBlank() } ?: "rank",
        cf = o.str("cf")?.takeIf { it.isNotBlank() },
        stickerRatio = GiphyRules.ratio(o.int("image_w") ?: 0, o.int("image_h") ?: 0),
        share = ChatShare.parse(o["share"]),
    ).let { m ->
        // "Judul" di jawaban NinoBot menjadi #Judul yang bisa diketuk
        if (!o.bool("bot")) m else BotTitles.split(m.body).let { (text, l) -> m.copy(body = text, bot = true, tags = l.mapIndexed { i, t -> AnimeTag(-1 - i, t) }) }
    }

    private fun photoOf(o: JsonObject): Photo? =
        o.str("image_key")?.takeIf { it.isNotBlank() }?.let { Photo(it, o.int("image_w") ?: 0, o.int("image_h") ?: 0) }

    /** Pesan urut lama → baru. [after] = yang lebih baru dari id ini; [before] = pesan lama sebelum id ini. */
    suspend fun list(after: Long? = null, before: Long? = null, limit: Int = 50): List<ChatMsg> =
        rows(Supa.rpc("nn_chat_list", buildJsonObject {
            if (after != null) put("p_after", after)
            if (before != null) put("p_before", before)
            put("p_limit", limit)
        })).map(::msgOf)

    /**
     * Kirim teks (boleh berisi @username & #judul anime), stiker, foto (+ keterangan), atau kartu anime [share] (+ keterangan). Foto diunggah ke R2 dulu;
     * bila server menolak pesannya, berkas foto dihapus lagi. Mengembalikan pesan galat, atau null bila berhasil.
     */
    suspend fun send(body: String, replyTo: Long?, sticker: Sticker? = null, tags: List<AnimeTag> = emptyList(), photo: PendingPhoto? = null, share: ChatShare? = null, toBot: Boolean = false): String? {
        val up = photo?.let { Media.upload(it, "chat") }
        val res = try { post(body, replyTo, sticker, tags, up, share) } catch (e: Exception) { up?.let { Media.remove(it.key) }; throw e }
        val err = res?.str("error")
        if (err != null) up?.let { Media.remove(it.key) }
        // @NinoBot / /tanya / /rek, atau membalas jawaban NinoBot ([toBot]): minta bot menjawab. Semua keputusan (cooldown, cache, plafon) di server; di sini cukup menembak sekali.
        else if (sticker == null && up == null && (toBot || BotTrigger.matches(body))) res?.lng("id")?.let { askBot(it) }
        return err
    }

    private val botScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    /** Panggil Edge Function `nn-chat-bot` untuk pesan [msgId]. Hanya mengirim id pesan; token login dari sesi. Gagal = diam (bot tidak menjawab). */
    private fun askBot(msgId: Long) {
        botScope.launch {
            val st = runCatching {
                val token = Supa.accessToken() ?: return@runCatching null
                val req = okhttp3.Request.Builder().url(BuildConfig.SUPABASE_URL + "/functions/v1/nn-chat-bot")
                    .header("apikey", BuildConfig.SUPABASE_ANON_KEY).header("Authorization", "Bearer $token")
                    .post(buildJsonObject { put("msg_id", msgId) }.toString().toRequestBody("application/json".toMediaType())).build()
                Supa.http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) null else Supa.json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject
                }
            }.getOrNull() ?: return@launch
            val note = when (st.str("status")) {
                "cooldown" -> "NinoBot lagi istirahat, coba lagi ${(st.int("wait") ?: 45).coerceAtLeast(1)} detik lagi."
                "cap", "off" -> "NinoBot sedang istirahat, coba lagi nanti."
                else -> null
            }
            if (note != null) withContext(Dispatchers.Main) { com.ninonime.app.ui.common.NnToast.show(note) }
        }
    }

    private suspend fun post(body: String, replyTo: Long?, sticker: Sticker?, tags: List<AnimeTag>, photo: Photo?, share: ChatShare?): JsonObject? =
        Supa.rpc("nn_chat_add", buildJsonObject {
            put("p_body", body.trim())
            if (replyTo != null) put("p_reply", replyTo)
            if (sticker != null) putSticker(sticker)
            if (tags.isNotEmpty()) put("p_tags", buildJsonArray {
                tags.forEach { t -> add(buildJsonObject { put("id", t.id); put("t", t.title) }) }
            })
            if (photo != null) { put("p_image", photo.key); put("p_iw", photo.w); put("p_ih", photo.h) }
            if (share != null) put("p_share", share.json)
        }).obj()

    suspend fun delete(id: Long) { Supa.rpc("nn_chat_delete", buildJsonObject { put("p_id", id) }) }

    suspend fun open(): ChatOpen {
        val o = Supa.rpc("nn_chat_open").obj()
        val r = ChatOpen(o?.lng("last_read") ?: 0L, o?.int("unread") ?: 0, o?.int("online") ?: 0)
        if (!presenceLive) online = r.online
        return r
    }

    /** Tanda "masih di chat" (tiap ±1 menit). */
    suspend fun ping() { runCatching { Supa.rpc("nn_chat_ping").obj()?.int("online") }.getOrNull()?.let { if (!presenceLive) online = it } }

    /** Sudah dibaca sampai pesan [id]. */
    suspend fun mark(id: Long) { runCatching { Supa.rpc("nn_chat_mark", buildJsonObject { put("p_id", id) }) } }

    suspend fun suggest(q: String): List<UserHit> =
        rows(Supa.rpc("nn_user_suggest", buildJsonObject { put("p_q", q) })).map {
            UserHit(
                it.str("username").orEmpty(), NameFallback.pick(it.str("name"), it.str("username")), avatarUrl(it.str("avatar")), it.bool("verified"),
                it.lng("exp") ?: 0L, it.str("role") ?: "user",
            )
        }
}
