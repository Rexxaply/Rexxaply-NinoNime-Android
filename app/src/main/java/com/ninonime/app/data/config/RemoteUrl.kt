package com.ninonime.app.data.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import java.util.Locale

/**
 * Logika murni Remote Config (tanpa Android) supaya bisa diuji di JVM: validasi alamat `https://`, penguraian baris
 * `app_remote_config` (`key`, `value` bertipe teks) dan pemilihan nilai dengan cadangan.
 */
object RemoteUrl {
    private val HOST_RE = Regex("""^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$""")

    /** `https://host[:port][/jalur]` tanpa garis miring penutup; selain itu (http, tanpa host, spasi, host aneh) null. */
    fun normalize(raw: String): String? {
        val u = raw.trim().trimEnd('/')
        if (!u.startsWith("https://", true) || u.any { it.isWhitespace() }) return null
        val rest = u.substring(8)
        if (rest.contains('@') || rest.contains('?') || rest.contains('#')) return null
        val host = rest.substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
        return if (HOST_RE.matches(host)) "https://$rest" else null
    }

    /** Hanya nama domain (tanpa skema/jalur), huruf kecil; null bila bukan nama domain yang wajar. */
    fun host(raw: String): String? {
        val h = raw.trim().lowercase(Locale.ROOT).removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore(':').trim('.')
        return h.takeIf { HOST_RE.matches(it) }
    }

    /** Baris `[{key, value}]` dari `app_remote_config` → peta kunci→alamat; baris dengan alamat tidak valid dibuang. */
    fun parseKv(el: JsonElement): Map<String, String> {
        val rows = el as? JsonArray ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val k = (o["key"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            val v = normalize((o["value"] as? JsonPrimitive)?.contentOrNull.orEmpty()) ?: continue
            if (k.isNotEmpty()) out[k] = v
        }
        return out
    }

    /** Nilai [key] dari [map] bila valid, selain itu [fallback] yang dinormalkan (atau [fallback] apa adanya bila ia sendiri tak valid). */
    fun pick(map: Map<String, String>, key: String, fallback: String): String =
        map[key]?.let(::normalize) ?: normalize(fallback) ?: fallback.trim().trimEnd('/')
}
