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
 * Dua langkah: `youtubei/v1/search` (WEB) → beberapa calon video ([AnimeExtrasLogic.rankYouTubeSearch]) + `visitorData`,
 * lalu `youtubei/v1/player` (klien VISIONOS; `visitorData` diteruskan) → audio langsung, cadangan `hlsManifestUrl`.
 *
 * YouTube kadang memberi tautan TERPOTONG: ±1 MB pertama terbuka, selebihnya HTTP 403. Ini acak per sesi (`visitorData`) dan menetap selama
 * sesi itu; terukur ±1 dari 4 sesi di VISIONOS 1.02, 0 dari 60 di VISIONOS 0.1, dan SELALU di klien IOS/ANDROID/ANDROID_VR (karena itu tidak
 * dipakai). Maka yang diperiksa adalah AKHIR berkasnya: memeriksa awalnya saja meloloskan tautan yang pasti gagal diputar.
 *
 * - Klien OkHttp bersih: hanya `Content-Type`/`Accept`/`User-Agent` YouTube; tanpa header situs streaming, tanpa dependency baru.
 * - Hasil [Stream] membawa User-Agent klien yang menerbitkan URL, supaya ExoPlayer memakai UA yang sama ke `googlevideo.com`.
 * - Cache memori daftar video dan [Stream] per lagu selama 45 menit (URL googlevideo punya `expire`); yang gagal diputar dibuang lewat [failed].
 * - Tidak pernah melempar galat: hasilnya [Found] atau [Missing] beserta sebabnya; pembatalan coroutine diteruskan.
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
    private val JSON = "application/json; charset=utf-8".toMediaType()

    private val http = OkHttpClient.Builder()
        .connectTimeout(10, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .build()

    /** URL audio (langsung atau HLS) dari video [id] + User-Agent klien InnerTube yang menerbitkannya (dipakai juga oleh ExoPlayer). */
    data class Stream(val url: String, val userAgent: String, val isHls: Boolean = false, val id: String = "")

    enum class Why { NOT_FOUND, REFUSED, OFFLINE }
    sealed interface Result
    class Found(val stream: Stream) : Result
    class Missing(val why: Why) : Result

    /** Versi klien VISIONOS. "0.1" didahulukan: tidak pernah terpotong selama diukur. */
    private class Client(val version: String, val osVersion: String) { val label get() = "VISIONOS $version" }
    private val V01 = Client("0.1", "1.3.21O771")
    private val V102 = Client("1.02", "1.3.1.22N800")
    private const val MAX_VIDEOS = 3
    /** Skor yang sudah meyakinkan: tidak perlu kueri berikutnya. */
    private const val SURE = 4.5

    private class Hit<T>(val value: T, val at: Long)
    private val videoMem = ConcurrentHashMap<String, Hit<List<String>>>()
    private val urlMem = ConcurrentHashMap<String, Hit<Stream>>()
    /** Video yang sudah gagal DIPUTAR (bukan sekadar gagal dicek): 2 kali → dilewati 10 menit. */
    private val fails = ConcurrentHashMap<String, Hit<Int>>()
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
                put("clientName", "VISIONOS"); put("clientVersion", c.version)
                put("deviceMake", "Apple"); put("deviceModel", "RealityDevice14,1")
                put("osName", "visionOS"); put("osVersion", c.osVersion)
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

    /** Dua bita TERAKHIR berkasnya bisa diambil? (lihat catatan tautan terpotong di atas); ukuran tak diketahui / HLS → awalnya saja. */
    private suspend fun probe(m: YouTubeMedia, ua: String): Boolean = withContext(Dispatchers.IO) {
        val range = if (!m.isHls && m.size > 2) "bytes=${m.size - 2}-${m.size - 1}" else "bytes=0-1"
        try {
            http.newCall(Request.Builder().url(m.url).header("User-Agent", ua).header("Range", range).get().build()).execute().use { r ->
                if (!r.isSuccessful) Log.d(TAG, "cek $range: HTTP ${r.code}")
                r.isSuccessful
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.d(TAG, "cek $range gagal: ${e.javaClass.simpleName}: ${e.message}")
            false
        }
    }

    /** Cari di YouTube; sekaligus memperbarui sesi ([visitorData]). */
    private suspend fun search(q: String): JsonObject? = post(SEARCH_URL, searchBody(q), WEB_UA)?.also { root ->
        AnimeExtrasLogic.youTubeVisitorData(root)?.takeIf { it.isNotEmpty() }?.let { visitorData = it }
    }

    /** Audio video [id] dari satu klien: (langsung, HLS); hanya yang lolos [probe]. */
    private suspend fun ask(id: String, c: Client): Pair<Stream?, Stream?> {
        if (visitorData.isNullOrEmpty()) search("music")          // tanpa sesi selalu dijawab LOGIN_REQUIRED
        val v = visitorData
        val headers = HashMap(mapOf("X-YouTube-Client-Name" to "101", "X-YouTube-Client-Version" to c.version))
        if (!v.isNullOrEmpty()) headers["X-Goog-Visitor-Id"] = v
        val root = post(PLAYER_URL, playerBody(id, c, v), VISIONOS_UA, headers) ?: return null to null
        val status = AnimeExtrasLogic.youTubeStatus(root)
        if (status != "OK") { Log.d(TAG, "$id ${c.label}: status=${status ?: "(kosong)"}"); return null to null }
        val options = AnimeExtrasLogic.parseYouTubeAudios(root)
        for (m in options.filter { !it.isHls }) if (probe(m, VISIONOS_UA)) return Stream(m.url, VISIONOS_UA, false, id) to null
        Log.d(TAG, "$id ${c.label}: tautan langsung terpotong atau ditolak")
        return null to options.firstOrNull { it.isHls }?.takeIf { probe(it, VISIONOS_UA) }?.let { Stream(it.url, VISIONOS_UA, true, id) }
    }

    /** Dua versi klien, lalu sekali lagi dengan sesi baru. HLS tidak bisa dipastikan utuh, jadi hanya bila semua tautan langsung gagal. */
    private suspend fun stream(id: String): Stream? {
        var hls: Stream? = null
        for ((i, c) in listOf(V01, V102, V01).withIndex()) {
            if (i == 2) search("music")
            val (direct, h) = ask(id, c)
            if (direct != null) { Log.d(TAG, "$id: berhasil lewat ${c.label}"); return direct }
            if (hls == null) hls = h
        }
        return hls?.also { Log.d(TAG, "$id: memakai HLS") }
    }

    /** Calon video untuk lagu ini, paling yakin di depan; null = pencariannya sendiri ditolak. */
    private suspend fun videos(t: String, artist: String): List<String>? {
        val best = LinkedHashMap<String, Double>()
        var answered = false
        for (q in AnimeExtrasLogic.youTubeQueries(t, artist)) {
            val root = search(q) ?: continue
            answered = true
            for (p in AnimeExtrasLogic.rankYouTubeSearch(root, t, artist)) best[p.id] = maxOf(best[p.id] ?: 0.0, p.score)
            Log.d(TAG, "cari '$q': ${best.size} calon, terbaik ${best.maxByOrNull { it.value }}")
            if ((best.values.maxOrNull() ?: 0.0) >= SURE) break
        }
        return if (!answered) null else best.entries.sortedByDescending { it.value }.take(MAX_VIDEOS).map { it.key }
    }

    /** Audio untuk lagu [title] oleh [artist]. Video yang tidak bisa diputar (dihapus, dibatasi negara, ditolak) diganti calon berikutnya. */
    suspend fun resolve(title: String, artist: String): Result {
        val t = title.trim()
        if (t.isEmpty()) return Missing(Why.NOT_FOUND)
        return try {
            val now = System.currentTimeMillis()
            val key = AnimeExtrasLogic.songQuery(t).lowercase() + "|" + artist.trim().lowercase()
            val ids = videoMem[key]?.takeIf { now - it.at < TTL_MS }?.value
                ?: (videos(t, artist) ?: return Missing(Why.REFUSED)).also { if (it.isNotEmpty()) videoMem[key] = Hit(it, now) }
            if (ids.isEmpty()) return Missing(Why.NOT_FOUND)
            for (id in ids) {
                if (fails[id]?.let { it.value >= 2 && now - it.at < 10 * 60_000L } == true) continue
                urlMem[id]?.takeIf { now - it.at < TTL_MS }?.let { return Found(it.value) }
                val s = stream(id) ?: continue
                urlMem[id] = Hit(s, now)
                return Found(s)
            }
            Log.w(TAG, "'$t' - $artist: ${ids.size} video ditolak semua")
            Missing(Why.REFUSED)
        } catch (e: CancellationException) {
            throw e
        } catch (e: java.io.IOException) {
            Log.w(TAG, "'$t' - $artist: ${e.javaClass.simpleName}: ${e.message}")
            Missing(Why.OFFLINE)
        } catch (e: Exception) {
            Log.w(TAG, "'$t' - $artist: ${e.javaClass.simpleName}: ${e.message}")
            Missing(Why.REFUSED)
        }
    }

    /** Pemutar gagal memutar tautan ini: jangan dipakai lagi dari simpanan, dan mulai dengan sesi lain. */
    fun failed(s: Stream) {
        urlMem.remove(s.id); visitorData = null
        val old = fails[s.id]?.takeIf { System.currentTimeMillis() - it.at < 10 * 60_000L }?.value ?: 0
        fails[s.id] = Hit(old + 1, System.currentTimeMillis())
    }

    fun clear() { videoMem.clear(); urlMem.clear(); fails.clear(); visitorData = null }
}
