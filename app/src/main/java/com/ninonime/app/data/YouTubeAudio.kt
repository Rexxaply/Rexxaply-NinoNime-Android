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
 * Dua langkah: `youtubei/v1/search` (WEB) → `videoId` terbaik ([AnimeExtrasLogic.parseYouTubeSearch]) + `visitorData`,
 * lalu `youtubei/v1/player` (klien VISIONOS dulu, cadangan IOS lalu ANDROID_VR; `visitorData` diteruskan) → opsi audio
 * langsung atau `hlsManifestUrl` ([AnimeExtrasLogic.parseYouTubeAudios]).
 *
 * - Klien OkHttp bersih: hanya `Content-Type`/`Accept`/`User-Agent` YouTube; tanpa header situs streaming, tanpa dependency baru.
 * - Hasil [Stream] membawa User-Agent klien yang menerbitkan URL, supaya ExoPlayer memakai UA yang sama ke `googlevideo.com`.
 * - Sebelum dikembalikan, setiap URL dicek ringan (`GET Range: bytes=0-1` dengan UA yang sama); bila 403/ditolak, lanjut
 *   ke opsi/klien berikutnya supaya tidak langsung jatuh ke iTunes.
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
    private const val VISIONOS_UA =
        "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) AppleWebKit/605.1.15 (KHTML, like Gecko) Version/18.0 Safari/605.1.15"
    private const val IOS_UA = "com.google.ios.youtube/20.10.4 (iPhone16,2; U; CPU iOS 18_3_2 like Mac OS X;)"
    private const val ANDROID_VR_UA =
        "com.google.android.apps.youtube.vr.oculus/1.60.19 (Linux; U; Android 12; en_US; Quest 3; Build/SQ3A.220605.009.A1) gzip"
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** URL audio (langsung atau HLS) + User-Agent klien InnerTube yang menerbitkannya (dipakai juga oleh ExoPlayer). */
    data class Stream(val url: String, val userAgent: String, val isHls: Boolean = false)

    private class Client(
        val label: String,
        val clientName: String,
        val clientVersion: String,
        val ua: String,
        val headers: Map<String, String> = emptyMap(),
        val preferHls: Boolean = false,
    )

    /** Urutan klien `/player`: VISIONOS (paling jarang PO Token), IOS (utamakan HLS), ANDROID_VR. */
    private val CLIENTS = listOf(
        Client("VISIONOS", "VISIONOS", "1.02", VISIONOS_UA,
            mapOf("X-YouTube-Client-Name" to "101", "X-YouTube-Client-Version" to "1.02"), preferHls = false),
        Client("IOS", "IOS", "20.10.4", IOS_UA, preferHls = true),
        Client("ANDROID_VR", "ANDROID_VR", "1.60.19", ANDROID_VR_UA),
    )

    private class Hit<T>(val value: T, val at: Long)
    private val videoMem = ConcurrentHashMap<String, Hit<String>>()
    private val urlMem = ConcurrentHashMap<String, Hit<Stream>>()
    @Volatile private var visitorData: String? = null

    private fun searchBody(query: String) = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", "WEB"); put("clientVersion", "2.20241202.01.00"); put("hl", "en"); put("gl", "US")
            }
        }
        put("query", query)
        put("type", "video")
    }.toString()

    private fun playerBody(videoId: String, c: Client, visitor: String?): String = buildJsonObject {
        putJsonObject("context") {
            putJsonObject("client") {
                put("clientName", c.clientName)
                put("clientVersion", c.clientVersion)
                when (c.clientName) {
                    "VISIONOS" -> {
                        put("deviceMake", "Apple"); put("deviceModel", "RealityDevice14,1")
                        put("osName", "visionOS"); put("osVersion", "1.3.1.22N800")
                    }
                    "IOS" -> {
                        put("deviceMake", "Apple"); put("deviceModel", "iPhone16,2")
                        put("osName", "iPhone"); put("osVersion", "18.3.2.22D82")
                    }
                    "ANDROID_VR" -> {
                        put("androidSdkVersion", 32); put("osName", "Android"); put("osVersion", "12")
                        put("deviceMake", "Oculus"); put("deviceModel", "Quest 3")
                    }
                }
                put("hl", "en"); put("gl", "US")
                if (!visitor.isNullOrEmpty()) put("visitorData", visitor)
            }
        }
        put("videoId", videoId); put("contentCheckOk", true); put("racyCheckOk", true)
    }.toString()

    private suspend fun post(
        url: String, body: String, ua: String, headers: Map<String, String> = emptyMap(),
    ): JsonObject? = withContext(Dispatchers.IO) {
        val b = Request.Builder().url(url)
            .header("Content-Type", "application/json")
            .header("Accept", "application/json")
            .header("User-Agent", ua)
            .header("Origin", "https://www.youtube.com")
            .header("Referer", "https://www.youtube.com/")
        for ((k, v) in headers) b.header(k, v)
        http.newCall(b.post(body.toRequestBody(JSON)).build()).execute().use { r ->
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

    /** Cek ringan URL audio dengan UA yang sama (`GET Range: bytes=0-1`); false bila 403/ditolak/jaringan gagal. */
    private suspend fun probe(url: String, ua: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val req = Request.Builder().url(url)
                .header("User-Agent", ua)
                .header("Range", "bytes=0-1")
                .get().build()
            http.newCall(req).execute().use { r ->
                r.body?.close()
                Log.d(TAG, "probe HTTP ${r.code}")
                r.isSuccessful
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "probe gagal: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    /** Coba satu klien `/player`: wajib `playabilityStatus.status == "OK"`, lalu tiap opsi audio dicek sebelum dipakai. */
    private suspend fun tryClient(id: String, c: Client): Stream? {
        val v = visitorData
        val headers = HashMap(c.headers)
        if (!v.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = v
        val root = post(PLAYER_URL, playerBody(id, c, v), c.ua, headers)
        if (root == null) { Log.d(TAG, "${c.label}: tidak ada respons"); return null }
        val status = AnimeExtrasLogic.youTubeStatus(root)
        if (status != "OK") { Log.d(TAG, "${c.label}: player status=${status ?: "(kosong)"}"); return null }
        val options = AnimeExtrasLogic.parseYouTubeAudios(root, preferHls = c.preferHls)
        if (options.isEmpty()) { Log.d(TAG, "${c.label}: status OK tapi tanpa opsi audio"); return null }
        Log.d(TAG, "${c.label}: ${options.size} opsi audio (${options.joinToString { if (it.isHls) "HLS" else "direct" }})")
        for (m in options) {
            val kind = if (m.isHls) "HLS" else "direct"
            if (probe(m.url, c.ua)) {
                Log.d(TAG, "${c.label}: berhasil $kind")
                return Stream(m.url, c.ua, m.isHls)
            }
            Log.d(TAG, "${c.label}: $kind gagal dicek (HTTP 403/ditolak), coba opsi berikutnya")
        }
        return null
    }

    /**
     * URL audio + User-Agent untuk lagu [title] oleh [artist]; null bila tidak ditemukan / YouTube menolak / jaringan gagal.
     * Klien player dicoba berurutan VISIONOS → IOS → ANDROID_VR. Hasil sukses di-cache (videoId & [Stream]) 45 menit;
     * kegagalan tidak di-cache supaya bisa dicoba lagi nanti.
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
                val vd = AnimeExtrasLogic.youTubeVisitorData(root)
                if (!vd.isNullOrEmpty()) { visitorData = vd; Log.d(TAG, "search: visitorData tersimpan") }
                else Log.d(TAG, "search: tanpa visitorData")
                id = AnimeExtrasLogic.parseYouTubeSearch(root, t, artist)
                if (id == null) { Log.d(TAG, "search: tidak ada videoId yang cocok"); return null }
                Log.d(TAG, "search: pilih videoId=$id")
                videoMem[key] = Hit(id, now)
            } else {
                Log.d(TAG, "search: cache videoId=$id")
            }
            urlMem[id]?.takeIf { now - it.at < TTL_MS }?.value?.let {
                Log.d(TAG, "player: cache URL (${if (it.isHls) "HLS" else "direct"})")
                return it
            }
            var stream: Stream? = null
            for (c in CLIENTS) {
                stream = tryClient(id, c)
                if (stream != null) {
                    Log.d(TAG, "player: klien berhasil ${c.label} (${if (stream!!.isHls) "HLS" else "direct"})")
                    break
                }
            }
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

    fun clear() { videoMem.clear(); urlMem.clear(); visitorData = null }
}
