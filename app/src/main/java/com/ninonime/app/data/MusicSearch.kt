package com.ninonime.app.data

import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONObject

/** Lagu profil milik pengguna (kolom nn_profiles.profile_music_*). [startMs] = titik mulai putar; diputar maks 30 detik. */
data class ProfileSong(val url: String, val title: String, val artist: String, val artwork: String, val startMs: Int = 0)

/** Hasil pencarian iTunes (preview 30 detik). */
data class ItunesTrack(val title: String, val artist: String, val artwork: String, val previewUrl: String)

/** Mencari lagu untuk Musik Profil di iTunes. Dipakai HP dan PC. */
object MusicSearch {
    private var trendCache: List<ItunesTrack> = emptyList()
    private var trendAt = 0L

    /** Lagu terpopuler di iTunes Indonesia (tangga lagu terbaru; diperbarui Apple tiap hari). Disimpan 6 jam di memori. */
    suspend fun trending(): List<ItunesTrack> = withContext(Dispatchers.IO) {
        if (trendCache.isNotEmpty() && System.currentTimeMillis() - trendAt < 6 * 3600_000L) return@withContext trendCache
        val url = "https://itunes.apple.com/id/rss/topsongs/limit=25/json"
        val body = Supa.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiError("Lagu trending gagal dimuat (HTTP ${r.code}).")
            r.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONObject("feed")?.optJSONArray("entry") ?: return@withContext emptyList()
        val out = buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val links = o.optJSONArray("link") ?: continue
                var preview = ""
                for (j in 0 until links.length()) {
                    val a = links.optJSONObject(j)?.optJSONObject("attributes") ?: continue
                    if (a.optString("rel") == "enclosure") { preview = a.optString("href"); break }
                }
                if (preview.isBlank()) continue
                val img = o.optJSONArray("im:image")?.optJSONObject(2)?.optString("label").orEmpty().replace("170x170bb", "100x100bb")
                add(ItunesTrack(o.optJSONObject("im:name")?.optString("label").orEmpty(), o.optJSONObject("im:artist")?.optString("label").orEmpty(), img, preview))
            }
        }
        if (out.isNotEmpty()) { trendCache = out; trendAt = System.currentTimeMillis() }
        out
    }

    /** Cari lagu di iTunes; hanya yang punya preview. */
    suspend fun search(query: String): List<ItunesTrack> = withContext(Dispatchers.IO) {
        val q = query.trim()
        if (q.isEmpty()) return@withContext emptyList()
        val url = "https://itunes.apple.com/search?term=" + URLEncoder.encode(q, "UTF-8") + "&media=music&limit=15"
        val body = Supa.http.newCall(Request.Builder().url(url).build()).execute().use { r ->
            if (!r.isSuccessful) throw ApiError("Pencarian lagu gagal (HTTP ${r.code}).")
            r.body?.string().orEmpty()
        }
        val arr = JSONObject(body).optJSONArray("results") ?: return@withContext emptyList()
        buildList {
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val p = o.optString("previewUrl")
                if (p.isBlank()) continue
                add(ItunesTrack(o.optString("trackName"), o.optString("artistName"), o.optString("artworkUrl100"), p))
            }
        }
    }
}
