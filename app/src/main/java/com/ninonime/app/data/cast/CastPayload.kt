package com.ninonime.app.data.cast

import com.ninonime.app.data.EpCode
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonArray
import kotlinx.serialization.json.putJsonObject

/** Subtitle terpisah yang ikut dikirim ke PC. */
data class CastSubtitle(val url: String, val label: String, val lang: String, val default: Boolean)

/**
 * Isi perintah putar dari HP ke NinoNime PC (murni, diuji jvm-tests; protokol: pc/PROTOKOL.md).
 * PC memutar langsung dari server video, jadi header yang dipakai pemutar HP WAJIB ikut — tanpa Referer/Origin/User-Agent/Cookie
 * yang sama, banyak server Direct membalas 403.
 */
object CastPayload {
    private const val MAX_EPISODES = 3_000
    private val NAMES = listOf("User-Agent", "Referer", "Origin", "Cookie")
    /** Diatur sendiri oleh pemutar per permintaan. */
    private val SKIP = setOf(
        "host", "connection", "content-length", "transfer-encoding", "te", "trailer", "upgrade", "keep-alive", "range",
        "accept-encoding", "proxy-authorization", "proxy-connection",
    )

    /**
     * Header yang benar-benar dipakai HP untuk stream ini: header varian/stream apa adanya, ditambah [defaultUa] bila sumber tidak
     * menyebut User-Agent (sama dengan MediaHttp). Nama header dirapikan, nilai kosong dan karakter kontrol dibuang.
     */
    fun headers(raw: Map<String, String>, defaultUa: String): Map<String, String> {
        val out = LinkedHashMap<String, String>()
        raw.forEach { (k, v) ->
            val name = NAMES.firstOrNull { it.equals(k.trim(), true) } ?: k.trim()
            val value = v.filter { it >= ' ' && it != '\u007f' }.trim()
            if (name.isNotEmpty() && value.isNotEmpty() && name.lowercase() !in SKIP) out[name] = value
        }
        if ("User-Agent" !in out) out["User-Agent"] = defaultUa
        return out
    }

    /** Daftar episode untuk menu di PC: kode milik HP + label pendeknya. */
    fun episodes(castId: Long, now: Int, codes: List<Int>, category: String): JsonObject = buildJsonObject {
        put("cast_id", castId); put("now", now)
        putJsonArray("items") {
            codes.takeLast(MAX_EPISODES).forEach { c ->
                addJsonObject {
                    put("code", c); put("label", EpCode.short(category, c))
                    // hanya Drama yang kodenya memuat season (anime panjang bisa bernomor 1000 ke atas)
                    if (category == EpCode.DRAMA && EpCode.season(c) > 0) { put("season", EpCode.season(c)); put("no", EpCode.no(c)) }
                }
            }
        }
    }

    fun build(
        title: String, url: String, headers: Map<String, String>, defaultUa: String,
        startMs: Long = 0, speed: Float = 1f, subtitles: List<CastSubtitle> = emptyList(), subOff: Boolean = false, hls: Boolean = false,
        watch: CastWatch? = null,
    ): JsonObject = buildJsonObject {
        put("v", 1); put("title", title); put("url", url)
        putJsonObject("headers") { headers(headers, defaultUa).forEach { (k, v) -> put(k, v) } }
        put("start_ms", startMs.coerceAtLeast(0)); put("speed", speed)
        putJsonArray("subtitles") {
            subtitles.forEach { s -> addJsonObject { put("url", s.url); put("label", s.label); put("lang", s.lang); put("default", s.default) } }
        }
        put("sub_off", subOff)
        watch?.let { put("watch", it.json()) }      // NinoNime Desktop membuka judulnya sendiri; penerima Cast mengabaikannya
        put("hls", hls)      // alamat HLS tidak selalu berakhiran .m3u8; tanpa penanda ini PC bisa salah membacanya
    }
}
