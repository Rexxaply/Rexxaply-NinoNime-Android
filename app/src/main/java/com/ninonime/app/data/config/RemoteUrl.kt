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

    /**
     * `https://host[/jalur]` tanpa garis miring penutup; selain itu null. Ditolak: skema lain, spasi, userinfo/query/fragmen,
     * host bukan nama domain (termasuk IP literal IPv4/IPv6, mis. `127.0.0.1`, `[::1]`), dan port selain 443 (`:443` dibuang).
     */
    fun normalize(raw: String): String? {
        val u = raw.trim().trimEnd('/')
        if (!u.startsWith("https://", true) || u.any { it.isWhitespace() }) return null
        val rest = u.substring(8)
        if (rest.contains('@') || rest.contains('?') || rest.contains('#') || rest.contains('\\') || rest.contains('[')) return null
        val authority = rest.substringBefore('/')
        val path = rest.substring(authority.length)
        val host = authority.substringBefore(':').lowercase(Locale.ROOT)
        if (authority.contains(':') && authority.substringAfter(':') != "443") return null
        if (!HOST_RE.matches(host) || isIpLike(host)) return null
        return "https://$host$path"
    }

    /** Label terakhir (TLD) berupa angka = alamat IP / bentuk numerik, bukan nama domain. */
    private fun isIpLike(host: String): Boolean = host.substringAfterLast('.').all { it.isDigit() }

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

    /** Baris `[{key, value}]` mentah (nilai dipangkas, termasuk sakelar seperti `alqanime_enabled` yang bukan URL). */
    fun parseRaw(el: JsonElement): Map<String, String> {
        val rows = el as? JsonArray ?: return emptyMap()
        val out = LinkedHashMap<String, String>()
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val k = (o["key"] as? JsonPrimitive)?.contentOrNull?.trim().orEmpty()
            if (k.isEmpty()) continue
            val v = (o["value"] as? JsonPrimitive)?.contentOrNull.orEmpty().trim()
            out[k] = v
        }
        return out
    }

    /** Sakelar teks (`true/1/on/yes/aktif/enabled` vs `false/0/off/no/nonaktif/disabled`); nilai lain = null. */
    fun toggle(raw: String?): Boolean? = when (raw?.trim()?.lowercase(Locale.ROOT).orEmpty()) {
        "true", "1", "on", "yes", "ya", "aktif", "enabled", "enable" -> true
        "false", "0", "off", "no", "tidak", "nonaktif", "disabled", "disable", "mati" -> false
        else -> null
    }

    /** Sakelar teks; nilai tak dikenal memakai [fallback]. */
    fun isOn(raw: String?, fallback: Boolean): Boolean = toggle(raw) ?: fallback
}
