package com.ninonime.app.data.config

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put

/**
 * Aturan murni Remote Config (tanpa API Android) supaya bisa diuji di JVM: daftar kunci panel `app_config.domains`
 * dan validasi simpan/muatnya. Daftar kunci ini HARUS sama dengan whitelist `nn_config_set` di Supabase
 * (`supabase/nn-remote-config-alqanime.sql`). Sumber 18+ tetap tidak boleh ada di sini.
 */
object RemoteConfigRules {
    val SOURCE_KEYS: List<String> = listOf("samehadaku", "kuronime", "anichin", "animasu", "nino3", "nino4", "alqanime", "kusonime")
    val DRAMA_KEYS: List<String> = listOf("idlix", "moviebox", "kisskh", "vip", "vip_series", "tap2play")
    val PANEL_KEYS: List<String> = SOURCE_KEYS + DRAMA_KEYS
    /** Sakelar sumber (nilai boolean di `app_config`) yang boleh ditulis panel. */
    val TOGGLE_KEYS: List<String> = listOf("alqanime_enabled", "kusonime_enabled")

    /**
     * Nilai `domains` yang dikirim ke RPC `nn_config_set`: hanya kunci di [PANEL_KEYS], alamat dinormalkan.
     * Mengembalikan (payload, null) bila valid, atau (null, pesan galat) bila ada alamat yang tidak diawali https://.
     */
    fun domainsPayload(domainMap: Map<String, String>): Pair<JsonObject?, String?> {
        for ((k, v) in domainMap) {
            if (k in PANEL_KEYS && v.isNotBlank() && RemoteUrl.normalize(v) == null) {
                return null to "Domain $k harus diawali https:// dan berupa alamat yang benar."
            }
        }
        val obj = buildJsonObject {
            for (k in PANEL_KEYS) domainMap[k]?.let { v -> RemoteUrl.normalize(v)?.let { put(k, it) } }
        }
        return obj to null
    }

    /** Baca baris `app_config` (`[{key, value}]`) → domain yang dikenal panel; kunci asing / alamat tidak valid dibuang. */
    fun parseDomains(el: JsonElement): Map<String, String> {
        val rows = el as? JsonArray ?: return emptyMap()
        var out: Map<String, String> = emptyMap()
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val key = (o["key"] as? JsonPrimitive)?.contentOrNull
            if (key != "domains") continue
            val obj = o["value"] as? JsonObject ?: continue
            out = obj.entries.mapNotNull { (k, x) ->
                if (k !in PANEL_KEYS) null else RemoteUrl.normalize((x as? JsonPrimitive)?.contentOrNull.orEmpty())?.let { k to it }
            }.toMap()
        }
        return out
    }

    /** Baca baris `app_config` (`[{key, value}]`) → sakelar boolean yang dikenal panel; kunci/nilai asing dibuang. */
    fun parseToggles(el: JsonElement): Map<String, Boolean> {
        val rows = el as? JsonArray ?: return emptyMap()
        val out = LinkedHashMap<String, Boolean>()
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val key = (o["key"] as? JsonPrimitive)?.contentOrNull
            if (key == null || key !in TOGGLE_KEYS) continue
            val v = (o["value"] as? JsonPrimitive)?.contentOrNull
            RemoteUrl.toggle(v)?.let { out[key] = it }
        }
        return out
    }
}
