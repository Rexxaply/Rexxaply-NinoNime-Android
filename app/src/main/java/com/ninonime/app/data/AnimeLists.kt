package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Satu koleksi buatan pengguna. [covers] = sampul terbaru, paling banyak empat; [ids] = nomor semua judul di dalamnya. */
data class AnimeList(val id: Long, val name: String, val tint: Int, val covers: List<String>, val ids: Set<Int>)

/** Koleksi anime buatan sendiri, tersimpan di akun (supabase/nn-anime-lists.sql) jadi sama di HP dan PC. */
object AnimeLists {
    const val MAX_NAME = 40
    /** null = belum pernah dimuat. */
    var lists by mutableStateOf<List<AnimeList>?>(null); private set
    var failed by mutableStateOf(false); private set
    private val rows = mutableStateMapOf<Long, List<SavedItem>>()

    fun find(id: Long) = lists?.firstOrNull { it.id == id }
    /** Isi koleksi [id]; null = belum dimuat. */
    fun items(id: Long): List<SavedItem>? = rows[id]
    /** 18+ dan judul yang belum punya sumber tidak bisa dimasukkan. */
    fun fits(a: Anime) = a.category != ContentCategory.MATURE && a.id > 0 && a.title.isNotBlank()

    private fun JsonObject.text(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun array(e: JsonElement?) = (e as? JsonArray).orEmpty()

    suspend fun load() {
        try {
            lists = array(Supa.rpc("nn_lists")).mapNotNull { it as? JsonObject }.mapNotNull { o ->
                AnimeList((o["id"] as? JsonPrimitive)?.longOrNull ?: return@mapNotNull null, o.text("name"), (o["tint"] as? JsonPrimitive)?.intOrNull ?: 0,
                    array(o["covers"]).mapNotNull { (it as? JsonPrimitive)?.contentOrNull }, array(o["ids"]).mapNotNullTo(LinkedHashSet()) { (it as? JsonPrimitive)?.intOrNull })
            }
            failed = false
        } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }

    suspend fun open(id: Long) {
        rows[id] = array(Supa.rpc("nn_list_items", buildJsonObject { put("p_id", id) })).mapNotNull { it as? JsonObject }.mapNotNull { o ->
            SavedItem((o["anime_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null, o.text("title"), o.text("cover"), false, isoMs(o.text("added_at")) ?: 0L,
                runCatching { ContentCategory.valueOf(o.text("category")) }.getOrDefault(ContentCategory.ANIME), o.text("source_id"), sourceKey = o.text("source_key"))
        }
    }

    private suspend fun ask(fn: String, args: JsonObject): JsonObject {
        val o = Supa.rpc(fn, args) as? JsonObject ?: throw ApiError("Koleksinya belum tersimpan. Coba lagi.")
        o.text("error").takeIf { it.isNotEmpty() }?.let { throw ApiError(it) }
        return o
    }

    /** [id] null = koleksi baru. Kembaliannya nomor koleksinya; penolakan server dilempar sebagai [ApiError]. */
    suspend fun save(id: Long?, name: String, tint: Int): Long {
        val o = ask("nn_list_save", buildJsonObject { if (id == null) put("p_id", JsonNull) else put("p_id", id); put("p_name", name.trim()); put("p_tint", tint) })
        val got = (o["id"] as? JsonPrimitive)?.longOrNull ?: throw ApiError("Koleksinya belum tersimpan. Coba lagi.")
        lists = if (id == null) listOf(AnimeList(got, name.trim(), tint, emptyList(), emptySet())) + lists.orEmpty() else lists?.map { if (it.id == id) it.copy(name = name.trim(), tint = tint) else it }
        if (id == null) rows[got] = emptyList()
        return got
    }

    suspend fun drop(id: Long) { ask("nn_list_drop", buildJsonObject { put("p_id", id) }); lists = lists?.filter { it.id != id }; rows.remove(id) }

    suspend fun put(id: Long, a: Anime, on: Boolean) {
        ask("nn_list_put", buildJsonObject {
            put("p_id", id); put("p_on", on)
            put("p_item", buildJsonObject { put("anime_id", a.id); put("title", a.title); put("cover", a.cover); put("category", a.category.name); put("source_id", a.sourceId); put("source_key", SourceRegistry.keyOf(a)) })
        })
        lists = lists?.map { l ->
            if (l.id != id) l else if (on) l.copy(ids = l.ids + a.id, covers = (listOf(a.cover) + l.covers).filter { it.isNotEmpty() }.distinct().take(4)) else l.copy(ids = l.ids - a.id, covers = l.covers - a.cover)
        }?.sortedByDescending { it.id == id }
        rows[id]?.let { old -> rows[id] = if (on) listOf(SavedItem(a.id, a.title, a.cover, false, System.currentTimeMillis(), a.category, a.sourceId, sourceKey = SourceRegistry.keyOf(a))) + old.filter { it.id != a.id } else old.filter { it.id != a.id } }
    }

    /** Isi contoh untuk uji tampilan. */
    internal fun sample(l: List<AnimeList>, items: Map<Long, List<SavedItem>>) { lists = l; rows.putAll(items) }

    fun forget() { lists = null; failed = false; rows.clear() }
}
