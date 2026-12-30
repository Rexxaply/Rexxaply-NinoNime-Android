package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Status simpan satu anime: [saved] = ♡ Simpan, [notify] = lonceng episode baru. */
data class SavedState(val saved: Boolean = false, val notify: Boolean = false)

/** Satu anime di tab Favorit. [air] = nama [AirState] saat disimpan ("" = belum diketahui). */
data class SavedItem(
    val id: Int, val title: String, val cover: String, val notify: Boolean, val addedAt: Long,
    val category: ContentCategory = ContentCategory.ANIME, val sourceId: String = "", val air: String = "",
    /** Kunci judul di sumbernya (supabase/nn-source-key.sql); kosong = memakai [id]. */
    val sourceKey: String = "",
) {
    /** Dibuka ke Info anime lewat [AnimeCache] bila ada (data lengkap), kalau tidak dari kolom yang tersimpan. */
    val anime get() = withStoredSource(AnimeCache.get(id), Anime(id = id, title = title, cover = cover, category = category, sourceId = sourceId, sourceKey = sourceKey))
}

/** Komentar anime/episode. [replyTo] = id pesan yang dibalas (+ nama & isi singkatnya). */
data class Comment(
    val id: Long, val body: String, val name: String, val at: Long?, val mine: Boolean,
    val replyTo: Long? = null, val replyName: String = "", val replyBody: String? = null,
    /** Foto profil Ninokuu (alamat lengkap) atau kosong; [verified] = centang profil. */
    val avatar: String = "", val verified: Boolean = false,
    /** Komentar utama: jumlah balasannya. Balasan: [rootId] = komentar utama utasnya. */
    val replies: Int = 0, val rootId: Long? = null,
    /** Foto yang dilampirkan (R2), atau null. */
    val photo: Photo? = null,
    /** Exp & peran penulis, untuk cincin rank di samping foto. */
    val exp: Long = 0, val role: String = "user",
    /** Kunci stiker atau alamat GIF GIPHY (komentar stiker tidak punya teks), dan lebar banding tingginya. */
    val sticker: String? = null, val stickerRatio: Float = 1f,
)

/** Komentar terbaru untuk Beranda: [episode] 0 = komentar anime, [total] = jumlah komentar di ruang itu. */
data class RecentComment(
    val id: Long, val body: String, val name: String, val at: Long?, val animeId: Int, val episode: Int,
    val title: String, val cover: String, val total: Int, val hasPhoto: Boolean = false, val sticker: String? = null,
)

/**
 * Satu diskusi = komentar utama beserta ruangnya ([episode] 0 = komentar anime). [threaded] false = data cadangan dari
 * nn_comment_recent (SQL nn-discuss.sql belum dijalankan): ketukan membuka Info anime, bukan halaman utas.
 */
data class Discussion(val c: Comment, val animeId: Int, val episode: Int, val title: String, val cover: String, val threaded: Boolean = true) {
    val anime get() = Anime(id = animeId, title = title, cover = cover)
    val room get() = if (episode > 0) EpCode.eps(AnimeCache.get(animeId)?.category?.name.orEmpty(), episode) else "Anime"
}

/** Lompatan dari daftar komentar Beranda ke ruang komentar di Info anime (dibaca sekali oleh DetailScreen). */
object CommentJump {
    private var anime: Int? = null
    private var ep = 0
    fun set(animeId: Int, episode: Int) { anime = animeId; ep = episode }
    fun take(animeId: Int): Int? = if (anime == animeId) ep.also { anime = null } else null
}

/**
 * Simpan (♡) + lonceng, kotak notifikasi, dan komentar. Semua lewat fungsi RPC di supabase/nn-social.sql
 * (tabel tertutup untuk akses langsung). Bila SQL belum dijalankan di server, panggilan melempar [ApiError] dan layar menampilkan pesannya.
 */
object Social {
    /** Jumlah notifikasi belum dibaca (titik merah di lonceng dekat logo). */
    var unread by mutableIntStateOf(0)
        private set

    /** Foto profil sendiri (profil Ninokuu) untuk kolom komentar; "" = belum ada/ belum dimuat. */
    var myAvatar by mutableStateOf("")
        private set

    suspend fun refreshMyAvatar() {
        val id = Supa.session?.userId ?: return
        runCatching { Supa.rest("profiles?id=eq.$id&select=avatar_path").firstObj()?.str("avatar_path") }.getOrNull()
            ?.takeIf { it.isNotBlank() }?.let { myAvatar = Supa.publicUrl("avatars", it) }
    }

    /** Diskusi terbaru terakhir yang dimuat (Beranda & daftar Diskusi langsung tampil saat dibuka lagi). */
    var discussCache: List<Discussion>? = null

    /** Diskusi yang baru diketuk: halaman utas langsung tampil sambil data terbaru dimuat. */
    private val discussById = HashMap<Long, Discussion>()
    fun keep(d: Discussion) { discussById[d.c.id] = d }
    fun cached(id: Long): Discussion? = discussById[id]

    private fun JsonObject.lng(k: String): Long? = (this[k] as? JsonPrimitive)?.longOrNull
    private fun JsonObject.int(k: String): Int? = (this[k] as? JsonPrimitive)?.intOrNull
    private fun rows(e: kotlinx.serialization.json.JsonElement?): List<JsonObject> = (e as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun stateOf(o: JsonObject?) = SavedState(o?.bool("saved") == true, o?.bool("notify") == true)

    // ---------- Simpan & lonceng ----------
    /** Id anime yang kusimpan (tab "Tersimpan" di Jadwal). Perlu nn_saved_list() dari supabase/nn-social.sql. */
    suspend fun savedIds(): Set<Int> = rows(Supa.rpc("nn_saved_list")).mapNotNull { it.int("anime_id") }.toSet()
    suspend fun savedState(animeId: Int): SavedState = stateOf(Supa.rpc("nn_saved_state", buildJsonObject { put("p_anime", animeId) }).obj())

    /** Daftar simpanan (tab Favorit), terbaru dulu. Kolom kategori/sumber/keadaan tayang baru ada setelah supabase/nn-favorit.sql dijalankan. */
    suspend fun savedList(): List<SavedItem> = rows(Supa.rpc("nn_saved_list")).mapNotNull {
        val id = it.int("anime_id") ?: return@mapNotNull null
        SavedItem(
            id, it.str("title").orEmpty(), it.str("cover").orEmpty(), it.bool("notify"), it.str("added_at")?.let(::isoMs) ?: 0L,
            runCatching { ContentCategory.valueOf(it.str("category").orEmpty().uppercase()) }.getOrDefault(ContentCategory.ANIME),
            it.str("source_id").orEmpty(), it.str("air").orEmpty(), it.str("source_key").orEmpty(),
        )
    }

    /**
     * Simpan / ubah lonceng. Kategori, sumber, kunci sumber, dan keadaan tayang ikut dikirim (bot notifikasi memakai sumber + kuncinya
     * untuk mengecek daftar episode asli). Server yang belum menjalankan nn-source-key.sql / nn-favorit.sql diulang dengan argumen
     * yang lebih sedikit, supaya Simpan tetap bekerja.
     */
    suspend fun save(a: Anime, notify: Boolean? = null): SavedState {
        // lonceng hanya untuk Anime/Donghua; Drama (dan 18+) selalu menyimpan tanpa notifikasi
        val sendNotify: Boolean? = if (notifyAllowed(a.category)) notify else false
        fun args(extra: Boolean, key: Boolean = false) = buildJsonObject {
            put("p_anime", a.id); put("p_title", a.title); put("p_cover", a.cover)
            if (sendNotify != null) put("p_notify", sendNotify)
            if (extra) {
                put("p_category", a.category.name); put("p_source", a.sourceId)
                Library.libraryAir(a)?.let { put("p_air", it.name) }
                if (key) put("p_source_key", com.ninonime.app.data.source.SourceRegistry.keyOf(a))
            }
        }
        fun old(e: ApiError) = e.status == 404 || e.status == 400
        val r = try { Supa.rpc("nn_save_anime", args(true, key = true)) } catch (e: ApiError) {
            if (!old(e)) throw e
            try { Supa.rpc("nn_save_anime", args(true)) } catch (e2: ApiError) { if (old(e2)) Supa.rpc("nn_save_anime", args(false)) else throw e2 }
        }
        return stateOf(r.obj())
    }

    suspend fun unsave(animeId: Int): SavedState = stateOf(Supa.rpc("nn_unsave_anime", buildJsonObject { put("p_anime", animeId) }).obj())

    // ---------- Notifikasi ----------
    suspend fun notifs(): List<Notif> {
        val o = Supa.rpc("nn_notifs").obj()
        unread = o?.int("unread") ?: 0
        return rows(o?.get("items")).mapNotNull { runCatching { NotifLogic.parse(it) }.getOrNull() }
    }

    /**
     * Titik merah Beranda: notifikasi & chat belum dibaca dalam satu panggilan (nn_badges, supabase/nn-chat2.sql).
     * Bila SQL v2 belum dijalankan, jatuh ke nn_notifs (hanya lonceng). Diam-diam gagal bila server belum siap.
     */
    suspend fun refreshUnread() {
        runCatching {
            val o = Supa.rpc("nn_badges").obj()
            unread = o?.int("notif") ?: 0
            Chat.unread = o?.int("chat") ?: 0
        }.onFailure { runCatching { unread = Supa.rpc("nn_notifs").obj()?.int("unread") ?: 0 } }
    }

    suspend fun markAllRead() { Supa.rpc("nn_notifs_read"); unread = 0 }
    suspend fun deleteNotif(id: Long?) { Supa.rpc("nn_notif_delete", buildJsonObject { if (id != null) put("p_id", id) }) }

    // ---------- Komentar ----------
    /** [episode] 0 = komentar anime; ≥1 = komentar episode itu. [before] = id terkecil yang sudah dimuat. */
    suspend fun comments(animeId: Int, episode: Int, before: Long? = null): List<Comment> =
        rows(Supa.rpc("nn_comment_list", buildJsonObject {
            put("p_anime", animeId); put("p_episode", episode); if (before != null) put("p_before", before)
        })).map(::commentOf)

    /** Baris komentar dari server; dipakai juga oleh komentar chapter komik ([com.ninonime.app.data.komik.ChapterSocial]), kolomnya sama. */
    internal fun commentOf(it: JsonObject) = Comment(
        it.lng("id") ?: 0L, it.str("body").orEmpty(), NameFallback.pick(it.str("name"), it.str("username")), it.str("created_at")?.let(::isoMs), it.bool("mine"),
        it.lng("reply_to"), it.str("reply_name").orEmpty(), it.str("reply_body"),
        it.str("avatar")?.takeIf { p -> p.isNotBlank() }?.let { p -> Supa.publicUrl("avatars", p) }.orEmpty(), it.bool("verified"),
        it.int("replies") ?: 0, it.lng("root_id"),
        it.str("image_key")?.takeIf { k -> k.isNotBlank() }?.let { k -> Photo(k, it.int("image_w") ?: 0, it.int("image_h") ?: 0) },
        it.lng("exp") ?: 0L, it.str("role") ?: "user",
        it.str("sticker_key")?.takeIf { k -> k.isNotBlank() }, GiphyRules.ratio(it.int("image_w") ?: 0, it.int("image_h") ?: 0),
    )

    /** Semua balasan satu komentar utama, lama → baru (utas ala Instagram). */
    suspend fun commentReplies(rootId: Long): List<Comment> =
        rows(Supa.rpc("nn_comment_replies", buildJsonObject { put("p_root", rootId) })).map(::commentOf)

    /** Komentar terbaru dari semua anime & episode (bagian "Komentar" di paling bawah Beranda). */
    suspend fun recentComments(limit: Int = 10): List<RecentComment> =
        rows(Supa.rpc("nn_comment_recent", buildJsonObject { put("p_limit", limit) })).map {
            RecentComment(
                it.lng("id") ?: 0L, it.str("body").orEmpty(), NameFallback.pick(it.str("name"), it.str("username")), it.str("created_at")?.let(::isoMs),
                it.int("anime_id") ?: 0, it.int("episode") ?: 0, it.str("title").orEmpty(), it.str("cover").orEmpty(), it.int("total") ?: 1,
                !it.str("image_key").isNullOrBlank(), it.str("sticker_key")?.takeIf { k -> k.isNotBlank() },
            )
        }

    // ---------- Diskusi (supabase/nn-discuss.sql) ----------
    private fun discussOf(o: JsonObject) = Discussion(
        commentOf(o), o.int("anime_id") ?: 0, o.int("episode") ?: 0, o.str("title").orEmpty(), o.str("cover").orEmpty(),
    ).also(::keep)

    /**
     * Daftar diskusi, terbaru dulu. [before] = id terkecil yang sudah dimuat. Bila fungsi SQL belum ada di server,
     * jatuh ke komentar terbaru (nn_comment_recent) supaya Beranda tetap terisi.
     */
    suspend fun discussions(before: Long? = null, limit: Int = 20): List<Discussion> {
        val list = try {
            rows(Supa.rpc("nn_discuss_list", buildJsonObject { if (before != null) put("p_before", before); put("p_limit", limit) })).map(::discussOf)
        } catch (e: Exception) {
            if (before != null) throw e
            recentComments(limit.coerceAtMost(30)).map { r ->
                Discussion(Comment(r.id, r.body, r.name, r.at, false, replies = (r.total - 1).coerceAtLeast(0), sticker = r.sticker), r.animeId, r.episode, r.title, r.cover, threaded = false)
            }
        }
        enrichSources(list.map { it.animeId to it.title })
        return list
    }

    /** Satu diskusi terbaru dari server, atau null bila sudah dihapus. */
    suspend fun discussion(id: Long): Discussion? =
        Supa.rpc("nn_discuss_get", buildJsonObject { put("p_id", id) }).obj()?.let(::discussOf)?.also { enrichSources(listOf(it.animeId to it.title)) }

    // ---------- Sumber judul non-MAL (supabase/nn-title-source.sql) ----------
    /**
     * Komentar hanya menyimpan id + judul + sampul, jadi judul sumber nyata (Drama/Film, Donghua, Anime sumber lokal) tidak membawa kunci sumbernya.
     * Satu panggilan per halaman melengkapi kategori/sumber/kunci ke [AnimeCache] supaya "Buka info anime" langsung memuat. Baris yang tak cocok
     * dengan rentang id atau dengan rumus id ([SourceRegistry.keyMatches]) dibuang. Gagal / SQL belum dipasang = diam: Info mencari lewat judul.
     */
    suspend fun learnSource(id: Int, title: String) = enrichSources(listOf(id to title))
    private suspend fun enrichSources(items: List<Pair<Int, String>>) {
        val ids = items.map { it.first }.filter { SourceRanges.of(it) != null && AnimeCache.get(it)?.sourceKey.isNullOrEmpty() }.distinct().take(50)
        if (ids.isEmpty()) return
        val got = runCatching { rows(Supa.rpc("nn_title_src_get", buildJsonObject { put("p_ids", buildJsonArray { ids.forEach { add(it) } }) })) }.getOrNull() ?: return
        for (o in got) {
            val id = o.int("anime_id") ?: continue
            val cat = runCatching { ContentCategory.valueOf(o.str("category").orEmpty()) }.getOrNull() ?: continue
            val src = o.str("source_id").orEmpty(); val key = o.str("source_key").orEmpty()
            if (id !in ids || !SourceRanges.consistent(id, cat, src) || !SourceRegistry.keyMatches(id, key)) continue
            val old = AnimeCache.get(id)
            AnimeCache.put(old?.copy(category = cat, sourceId = src, sourceKey = key)
                ?: Anime(id = id, title = items.firstOrNull { it.first == id }?.second.orEmpty(), category = cat, sourceId = src, sourceKey = key))
        }
    }

    /** Catat kunci sumber judul non-MAL di server (tulis-sekali) agar komentar/diskusi tentangnya bisa dibuka orang lain. Gagal = diam. */
    suspend fun registerSource(a: Anime) {
        if (a.sourceKey.isEmpty() || !SourceRanges.consistent(a.id, a.category, a.sourceId) || !SourceRegistry.keyMatches(a.id, a.sourceKey)) return
        runCatching {
            Supa.rpc("nn_title_src_put", buildJsonObject { put("p_anime", a.id); put("p_category", a.category.name); put("p_source", a.sourceId); put("p_key", a.sourceKey) })
        }
    }

    /** Jumlah komentar per ruang: kunci 0 = anime, 1.. = episode. */
    suspend fun commentCounts(animeId: Int): Map<Int, Int> {
        val o = Supa.rpc("nn_comment_counts", buildJsonObject { put("p_anime", animeId) }).obj() ?: return emptyMap()
        return o.entries.mapNotNull { (k, v) -> k.toIntOrNull()?.let { n -> ((v as? JsonPrimitive)?.intOrNull)?.let { c -> n to c } } }.toMap()
    }

    /**
     * Kirim komentar (teks dan/atau foto, atau satu [sticker] saja). Foto diunggah ke R2 dulu; bila server menolak, berkasnya dihapus lagi.
     * Mengembalikan pesan galat dari server (mis. jeda 5 detik), atau null bila berhasil.
     */
    suspend fun addComment(a: Anime, episode: Int, body: String, replyTo: Long? = null, photo: PendingPhoto? = null, sticker: Sticker? = null): String? {
        val up = photo?.let { Media.upload(it, "comment") }
        val err = try { postComment(a, episode, body, replyTo, up, sticker) } catch (e: Exception) { up?.let { Media.remove(it.key) }; throw e }
        if (err != null) up?.let { Media.remove(it.key) } else registerSource(a)
        return err
    }

    private suspend fun postComment(a: Anime, episode: Int, body: String, replyTo: Long?, photo: Photo?, sticker: Sticker?): String? =
        Supa.rpc("nn_comment_add", buildJsonObject {
            put("p_anime", a.id); put("p_episode", episode); put("p_body", body.trim())
            if (a.title.isNotEmpty()) put("p_title", a.title)
            if (a.cover.isNotEmpty()) put("p_cover", a.cover)
            if (replyTo != null) put("p_reply", replyTo)
            if (photo != null) { put("p_image", photo.key); put("p_iw", photo.w); put("p_ih", photo.h) }
            if (sticker != null) putSticker(sticker)
        }).obj()?.str("error")

    suspend fun deleteComment(id: Long) { Supa.rpc("nn_comment_delete", buildJsonObject { put("p_id", id) }) }
}
