package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Salinan Koleksi di HP (per akun): daftar simpanan + data lengkap tiap anime (skor, status, jadwal tayang). Tab Favorit → Koleksi
 * langsung menampilkan skor, "Eps N", penanda NEW & urutan dari salinan ini, lalu diperbarui diam-diam di latar.
 */
object LibraryDisk {
    private fun key() = "libdisk_${Supa.session?.userId ?: "anon"}"
    private var restoredFor: String? = null
    /** Id yang sudah disegarkan di sesi ini (data yang dipulihkan dari HP bisa usang untuk anime yang sedang tayang). */
    val fresh = HashSet<Int>()

    /** Pulihkan sekali per akun; tidak menimpa data yang sudah lebih baru di memori. */
    fun restore() {
        val k = key()
        if (restoredFor == k) return
        restoredFor = k
        val root = runCatching { Json.parseToJsonElement(Supa.prefs().getString(k, null).orEmpty()) as? JsonObject }.getOrNull() ?: return
        (root["m"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::animeOf) }.forEach { if (AnimeCache.get(it.id)?.status.isNullOrEmpty()) AnimeCache.put(it) }
        if (Library.items == null) {
            val l = (root["i"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::itemOf) }
            if (l.isNotEmpty()) Library.seed(l)
        }
    }

    /** Dipanggil saat keluar akun: lepaskan penanda supaya akun berikutnya dipulihkan sendiri. */
    fun forget() { restoredFor = null }

    /** Simpan daftar & data lengkap anime yang ada di Koleksi. */
    fun save() {
        val items = Library.items ?: return
        val root = buildJsonObject {
            put("i", buildJsonArray { items.forEach { add(toJson(it)) } })
            put("m", buildJsonArray { items.forEach { s -> AnimeCache.get(s.id)?.takeIf { it.status.isNotEmpty() }?.let { add(toJson(it)) } } })
        }
        Supa.prefs().edit().putString(key(), root.toString()).apply()
    }

    private fun s(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
    private fun l(o: JsonObject, k: String) = (o[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun list(o: JsonObject, k: String) = (o[k] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.takeIf { p -> p.isString }?.content }
    private fun cat(v: String) = runCatching { ContentCategory.valueOf(v) }.getOrDefault(ContentCategory.ANIME)

    private fun toJson(i: SavedItem) = buildJsonObject {
        put("id", i.id); put("t", i.title); put("c", i.cover); put("n", i.notify); put("at", i.addedAt)
        put("k", i.category.name); put("s", i.sourceId); put("air", i.air); put("sk", i.sourceKey)
    }

    private fun itemOf(o: JsonObject): SavedItem? {
        val id = l(o, "id").toInt().takeIf { it != 0 } ?: return null
        return SavedItem(id, s(o, "t"), s(o, "c"), (o["n"] as? JsonPrimitive)?.booleanOrNull == true, l(o, "at"), cat(s(o, "k")), s(o, "s"), s(o, "air"), s(o, "sk"))
    }

    private fun toJson(a: Anime) = buildJsonObject {
        put("id", a.id); put("t", a.title); put("alt", a.alt); put("c", a.cover)
        a.score?.let { put("sc", it) }; a.eps?.let { put("e", it) }
        put("st", a.status); put("ai", a.airing); put("ty", a.type); a.year?.let { put("y", it) }; put("se", a.season)
        put("m", a.members); put("r", a.rating); put("d", a.duration)
        put("sd", buildJsonArray { a.studios.forEach { add(JsonPrimitive(it)) } }); put("g", buildJsonArray { a.genres.forEach { add(JsonPrimitive(it)) } })
        put("sy", a.synopsis.take(600)); a.bc?.let { put("bd", it.day); put("bt", it.time) }
        put("tr", a.trailer); put("f", a.from); put("k", a.category.name); put("s", a.sourceId); put("sk", a.sourceKey)
    }

    private fun animeOf(o: JsonObject): Anime? {
        val id = l(o, "id").toInt().takeIf { it != 0 } ?: return null
        return Anime(
            id, s(o, "t"), s(o, "alt"), s(o, "c"), (o["sc"] as? JsonPrimitive)?.doubleOrNull, (o["e"] as? JsonPrimitive)?.longOrNull?.toInt(),
            s(o, "st"), (o["ai"] as? JsonPrimitive)?.booleanOrNull == true, s(o, "ty"), (o["y"] as? JsonPrimitive)?.longOrNull?.toInt(), s(o, "se"),
            l(o, "m"), s(o, "r"), s(o, "d"), list(o, "sd"), list(o, "g"), s(o, "sy"),
            s(o, "bd").takeIf { it.isNotEmpty() }?.let { Broadcast(it, s(o, "bt")) }, s(o, "tr"), s(o, "f"), cat(s(o, "k")), s(o, "s"), s(o, "sk"),
        )
    }
}
