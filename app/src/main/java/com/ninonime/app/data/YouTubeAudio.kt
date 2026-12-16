package com.ninonime.app.data

import android.util.Log
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Lagu penuh (3–5 menit) dari YouTube / YouTube Music untuk tab SOUNDTRACK, lewat endpoint InnerTube resmi.
 * Dua langkah: `youtubei/v1/search` (WEB) → `videoId` terbaik ([AnimeExtrasLogic.parseYouTubeSearch]), lalu
 * `youtubei/v1/player` (klien ANDROID_VR lebih dulu, cadangan IOS; keduanya memberi `url` audio langsung tanpa
 * `signatureCipher`) → URL audio `audio/mp4`/`audio/webm` terbaik ([AnimeExtrasLogic.parseYouTubeAudio]).
 *
 * - Klien OkHttp bersih: hanya `Content-Type`/`Accept`/`User-Agent` YouTube; tanpa header situs streaming, tanpa dependency baru.
 * - Hasil [Stream] membawa User-Agent klien yang menerbitkan URL, supaya ExoPlayer memakai UA yang sama ke `googlevideo.com`
 *   (mencegah HTTP 403).
 * - Cache memori `videoId` dan [Stream] per lagu selama 45 menit (URL googlevideo punya `expire`).
 * - Semua galat (jaringan/parse/status) ditelan menjadi null; pembatalan coroutine diteruskan.
 */
object YouTubeAudio {
    private const val TAG = "YouTubeAudio"
    private const val API_KEY = "AIzaSyAO_FJ2SlqU8Q4STEHLGCilw_Y9_11qcW8"
    private const val SEARCH_URL = "https://www.youtube.com/youtubei/v1/search?key=$API_KEY&prettyPrint=false"
    private const val PLAYER_URL = "https://www.youtube.com/youtubei/v1/player?key=$API_KEY&prettyPrint=false"
    private const val TTL_MS = 45L * 60 * 1000
    private const val WEB_UA =
        "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/131.0.0.0 Safari/537.36"
    private const val IOS_UA = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    private const val ANDROID_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip"
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** URL audio langsung + User-Agent klien InnerTube yang menerbitkannya (dipakai juga oleh ExoPlayer). */
    data class Stream(val url: String, val userAgent: String)

    private class Hit<T>(val value: T, val at: Long)
    private val videoMem = ConcurrentHashMap<String, Hit<String>>()
    private val urlMem = ConcurrentHashMap<String, Hit<Stream>>()

    private fun searchBody(query: String) = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB"); put("clientVersion", "2.20241202.01.00"); put("hl", "en"); put("gl", "US")
            }
        }
        put("query", query)
        put("type", "video")
    }.toString()

    private fun playerBody(videoId: String, vr: Boolean) = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                if (vr) {
                    put("clientName", "ANDROID_VR"); put("clientVersion", "1.60.19"); put("androidSdkVersion", 32)
                    put("osName", "Android"); put("osVersion", "12"); put("deviceMake", "Oculus"); put("deviceModel", "Quest 3")
                } else {
                    put("clientName", "IOS"); put("clientVersion", "20.10.4"); put("deviceMake", "Apple")
                    put("deviceModel", "iPhone16,2"); put("osName", "iPhone"); put("osVersion", "18.3.2.22D82")
                }
                put("hl", "en"); put("gl", "US")
            }
        }
        put("videoId", videoId); put("contentCheckOk", true); put("racyCheckOk", true)
    }.toString()

    private suspend fun post(url: String, body: String, ua: String): JsonObject? = withContext(Dispatchers.IO) {
        val req = Request.Builder().url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", ua)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
            .post(body.toRequestBody(JSON)).build()
        http.newCall(req).execute().use { r ->
            if (!r.isSuccessful) {
                Log.d(TAG, "HTTP ${r.code} dari ${if (url == SEARCH_URL) "search" else "player"}")
                return@withContext null
            }
            val text = r.body?.string().orEmpty()
            try {
                Supa.json.parseToJsonElement(text) as? JsonObject
            } catch (e: Exception) {
                Log.d(TAG, "JSON respons tidak valid: ${e.javaClass.simpleName}")
                null
            }
        }
    }

    /** Coba satu klien `/player`: hanya diterima bila `playabilityStatus.status == "OK"` dan ada URL audio langsung. */
    private suspend fun tryClient(id: String, vr: Boolean, ua: String, label: String): Stream? {
        val root = post(PLAYER_URL, playerBody(id, vr), ua)
        if (root == null) { Log.d(TAG, "$label: tidak ada respons"); return null }
        val status = AnimeExtrasLogic.youTubeStatus(root)
        if (status != "OK") { Log.d(TAG, "$label: player status=${status ?: "(kosong)"}"); return null }
        val url = AnimeExtrasLogic.parseYouTubeAudio(root)
        if (url == null) { Log.d(TAG, "$label: status OK tapi tanpa URL audio langsung"); return null }
        Log.d(TAG, "$label: dapat URL audio (len=${url.length})")
        return Stream(url, ua)
    }

    /**
     * URL audio langsung + User-Agent untuk lagu [title] oleh [artist]; null bila tidak ditemukan / YouTube menolak / jaringan gagal.
     * Klien player dicoba berurutan ANDROID_VR lalu IOS. Hasil sukses di-cache (videoId & [Stream]) 45 menit; kegagalan tidak
     * di-cache supaya bisa dicoba lagi nanti.
     */
    suspend fun resolve(title: String, artist: String): Stream? {
        val t = title.trim()
        if (t.isEmpty()) return null
        return try {
            val now = System.currentTimeMillis()
            val key = AnimeExtrasLogic.songQuery(t).lowercase() + "|" + artist.trim().lowercase()
            var id = videoMem[key]?.takeIf { now - it.at < TTL_MS }?.value
            if (id == null) {
                val q = AnimeExtrasLogic.youTubeQuery(t, artist)
                Log.d(TAG, "search: '$q'")
                val root = post(SEARCH_URL, searchBody(q), WEB_UA)
                if (root == null) { Log.d(TAG, "search: respons kosong/gagal"); return null }
                id = AnimeExtrasLogic.parseYouTubeSearch(root, t, artist)
                if (id == null) { Log.d(TAG, "search: tidak ada videoId yang cocok"); return null }
                Log.d(TAG, "search: pilih videoId=$id")
                videoMem[key] = Hit(id, now)
            } else {
                Log.d(TAG, "search: cache videoId=$id")
            }
            urlMem[id]?.takeIf { now - it.at < TTL_MS }?.value?.let { Log.d(TAG, "player: cache URL"); return it }
            val stream = tryClient(id, vr = true, ANDROID_VR_UA, "ANDROID_VR")
                ?: tryClient(id, vr = false, IOS_UA, "IOS")
            if (stream == null) { Log.d(TAG, "player: semua klien gagal untuk $id"); return null }
            urlMem[id] = Hit(stream, now)
            stream
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "resolve gagal: ${e.javaClass.simpleName}: ${e.message}")
            null
        }
    }

    fun clear() { videoMem.clear(); urlMem.clear() }
}
