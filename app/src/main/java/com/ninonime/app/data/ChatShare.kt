package com.ninonime.app.data

import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/**
 * Anime yang direkomendasikan di Chat Publik: kartu di dalam pesan (kolom `nn_chat.share`, supabase/nn-chat-share.sql). [episode] = kode episode
 * ([EpCode]), 0 = judulnya saja. Isinya datang dari orang lain, jadi [parse] menolak 18+, sumber tak dikenal, dan nomor yang bukan milik kuncinya.
 */
data class ChatShare(val id: Int, val category: ContentCategory, val source: String, val key: String, val title: String, val cover: String, val episode: Int = 0) {
    /** Untuk dibuka ke halaman Info atau pemutar; yang sudah lengkap di memori didahulukan. */
    val anime get() = AnimeCache.get(id)?.takeIf { it.sourceKey.isNotEmpty() } ?: Anime(id = id, title = title, cover = cover, category = category, sourceId = source, sourceKey = key)
    val label get() = if (episode > 0) EpCode.label(category.name, episode) else when (category) { ContentCategory.DONGHUA -> "Donghua"; ContentCategory.DRAMA -> "Drama & Film"; else -> "Anime" }
    val json: JsonObject get() = buildJsonObject { put("k", TitleKey.kindOf(category).orEmpty()); put("s", source); put("i", id); put("y", key); put("t", title); put("c", cover); put("e", episode) }
    /** Isi pesan yang hanya berupa kartu ini; ditulis server supaya aplikasi lama tetap menampilkan judulnya. */
    fun bare(body: String) = body == "#$title".take(300).trim()

    companion object {
        const val MAX_EPISODE = 99_999
        fun of(a: Anime, key: String, episode: Int = 0): ChatShare? {
            val k = if (a.sourceId == TitleKey.SOON) "" else key; val t = a.title.filterNot(Char::isISOControl).trim().take(150)
            return ChatShare(a.id, a.category, a.sourceId, k, t, a.cover.takeIf { it.startsWith("https://") && it.length <= 1000 }.orEmpty(), episode.coerceIn(0, MAX_EPISODE)).takeIf { t.isNotEmpty() && TitleKey.ok(a.id, a.category, a.sourceId, k) }
        }
        fun parse(e: JsonElement?): ChatShare? {
            val o = e as? JsonObject ?: return null
            fun s(k: String) = (o[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
            fun n(k: String) = (o[k] as? JsonPrimitive)?.intOrNull ?: 0
            val cat = TitleKey.KINDS[s("k")] ?: return null
            return of(Anime(id = n("i"), title = s("t"), cover = s("c"), category = cat, sourceId = s("s")), s("y"), n("e"))
        }
    }
}
