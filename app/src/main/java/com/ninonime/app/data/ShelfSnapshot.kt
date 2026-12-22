package com.ninonime.app.data

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject

/**
 * Salinan lokal rak Beranda (Anime, Donghua, Tamat, Movie, Drama) di HP: dibaca saat aplikasi dibuka supaya rak langsung tampil
 * (stale-while-revalidate), lalu disegarkan di belakang layar ([ShelfLoader]). Hanya kolom yang dipakai kartu; 10 judul per rak, kecil.
 * Rusak/kosong/versi lain = diabaikan (rak dimuat seperti biasa).
 */
object ShelfSnapshot {
    private const val PREFS = "ninonime_shelf_snap"
    private const val VER = "v1"
    private const val MAX_AGE_MS = 7L * 24 * 3600 * 1000      // lebih tua dari seminggu tak dipakai

    private fun key(kind: String) = "$VER:$kind"

    fun save(ctx: Context?, kind: String, items: List<Anime>) {
        val c = ctx ?: return
        if (items.isEmpty()) return
        runCatching {
            val arr = JSONArray()
            items.take(12).forEach { arr.put(toJson(it)) }
            val o = JSONObject().put("at", System.currentTimeMillis()).put("items", arr)
            c.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(key(kind), o.toString()).apply()
        }
    }

    fun load(ctx: Context, kind: String): List<Anime>? = runCatching {
        val raw = ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(key(kind), null) ?: return null
        val o = JSONObject(raw)
        if (System.currentTimeMillis() - o.optLong("at") > MAX_AGE_MS) return null
        val arr = o.getJSONArray("items")
        (0 until arr.length()).mapNotNull { fromJson(arr.getJSONObject(it)) }.takeIf { it.isNotEmpty() }
    }.getOrNull()

    private fun toJson(a: Anime) = JSONObject().apply {
        put("id", a.id); put("title", a.title); put("alt", a.alt); put("cover", a.cover)
        a.score?.let { put("score", it) }; a.eps?.let { put("eps", it) }
        put("status", a.status); put("airing", a.airing); put("type", a.type); a.year?.let { put("year", it) }
        put("season", a.season); put("duration", a.duration); put("genres", JSONArray(a.genres))
        put("synopsis", a.synopsis.take(300)); put("category", a.category.name); put("sourceId", a.sourceId)
        put("sourceKey", a.sourceKey); put("backdrop", a.backdrop)
    }

    private fun fromJson(o: JSONObject): Anime? {
        val title = o.optString("title").takeIf { it.isNotBlank() } ?: return null
        val g = o.optJSONArray("genres")
        return Anime(
            id = o.optInt("id"), title = title, alt = o.optString("alt"), cover = o.optString("cover"),
            score = if (o.has("score")) o.optDouble("score") else null, eps = if (o.has("eps")) o.optInt("eps") else null,
            status = o.optString("status"), airing = o.optBoolean("airing"), type = o.optString("type"),
            year = if (o.has("year")) o.optInt("year") else null, season = o.optString("season"), duration = o.optString("duration"),
            genres = (0 until (g?.length() ?: 0)).map { g!!.getString(it) }, synopsis = o.optString("synopsis"),
            category = runCatching { ContentCategory.valueOf(o.optString("category")) }.getOrDefault(ContentCategory.ANIME),
            sourceId = o.optString("sourceId"), sourceKey = o.optString("sourceKey"), backdrop = o.optString("backdrop"),
        )
    }
}
