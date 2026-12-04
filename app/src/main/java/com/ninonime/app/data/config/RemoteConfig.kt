package com.ninonime.app.data.config

import android.content.Context
import android.content.SharedPreferences
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.anichin.AnichinSource
import com.ninonime.app.data.source.animasu.AnimasuSource
import com.ninonime.app.data.source.kuronime.KuronimeSource
import com.ninonime.app.data.source.samehadaku.SamehadakuSource
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.put
import java.util.Locale

/**
 * Konfigurasi jarak jauh (tabel `app_config`, supabase/nn-remote-config.sql): domain tiap sumber (kunci `domains`) dan host iklan
 * tambahan untuk pemblokir WebView (kunci `ad_hosts`). Alur: hasil terakhir dibaca dari HP saat startup (langsung tersedia),
 * lalu diperbarui di latar belakang dengan batas waktu pendek, jadi tidak pernah menahan Beranda. Gagal / kosong → bawaan di kode.
 *
 * Isolasi 18+: hanya sumber di [SOURCES] (tanpa Nekopoi) yang bisa diubah domainnya; `ad_hosts` hanya menambah blokir.
 */
object RemoteConfig {
    /** Sumber katalog yang boleh diatur domainnya. Sumber 18+ sengaja tidak ada di sini. */
    val SOURCES = listOf("samehadaku", "kuronime", "anichin", "animasu")
    /** Domain bawaan di kode (dipakai bila config kosong). */
    val DEFAULTS: Map<String, String> = mapOf(
        "samehadaku" to SamehadakuSource.BASE_URL,
        "kuronime" to "https://kuronime.sbs",
        "anichin" to "https://anichin.moe",
        "animasu" to AnimasuSource.BASE_URL,
    )

    private const val PREF = "remote_config"
    private const val K_RAW = "raw"
    private const val K_AT = "at"
    private const val FETCH_TIMEOUT_MS = 4_000L
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private val HOST_RE = Regex("""^[a-z0-9]([a-z0-9-]*[a-z0-9])?(\.[a-z0-9]([a-z0-9-]*[a-z0-9])?)+$""")

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var domains: Map<String, String> = emptyMap()
    @Volatile private var ads: List<String> = emptyList()
    @Volatile var updatedAt: Long = 0L
        private set

    /** Panggil sekali saat startup: memuat cache lokal & langsung menerapkannya. */
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs = p
        updatedAt = p.getLong(K_AT, 0L)
        p.getString(K_RAW, null)?.let { runCatching { parse(json.parseToJsonElement(it)) } }
        applyToSources()
    }

    /** Domain sumber [sourceId] dari config, atau [defaultUrl] bila tidak diatur / tidak valid. */
    fun domainFor(sourceId: String, defaultUrl: String): String = domains[sourceId] ?: defaultUrl

    /** Host iklan tambahan (huruf kecil, tanpa skema) untuk pemblokir WebView. */
    fun extraAdHosts(): List<String> = ads

    /** Nilai config saat ini untuk panel developer. */
    fun currentDomains(): Map<String, String> = SOURCES.associateWith { domainFor(it, DEFAULTS.getValue(it)) }

    /**
     * Ambil `app_config` dari server (batas waktu [FETCH_TIMEOUT_MS]), simpan ke HP, lalu terapkan.
     * Mengembalikan null bila berhasil, atau pesan singkat bila gagal (cache lama tetap dipakai).
     */
    suspend fun refresh(): String? = withContext(Dispatchers.IO) {
        val res = try {
            withTimeoutOrNull(FETCH_TIMEOUT_MS) { Supa.rest("app_config?select=key,value") }
        } catch (e: Exception) { return@withContext e.message ?: "Gagal memuat config." }
        val arr = res as? JsonArray ?: return@withContext "Server tidak menjawab tepat waktu."
        runCatching { parse(arr) }.onFailure { return@withContext "Isi config tidak valid." }
        updatedAt = System.currentTimeMillis()
        prefs?.edit()?.putString(K_RAW, arr.toString())?.putLong(K_AT, updatedAt)?.apply()
        applyToSources()
        null
    }

    /** Simpan satu kunci lewat RPC khusus admin (nn_config_set), lalu muat ulang & terapkan. Mengembalikan null bila berhasil. */
    suspend fun save(domainMap: Map<String, String>, adHosts: List<String>): String? {
        for ((k, v) in domainMap) if (k in SOURCES && v.isNotBlank() && normalizeUrl(v) == null) return "Domain $k harus diawali https:// dan berupa alamat yang benar."
        val d = buildJsonObject { for (k in SOURCES) domainMap[k]?.let { v -> normalizeUrl(v)?.let { put(k, it) } } }
        val a = buildJsonArray { adHosts.mapNotNull(::normalizeHost).distinct().take(200).forEach { add(JsonPrimitive(it)) } }
        return try {
            Supa.rpc("nn_config_set", buildJsonObject { put("p_key", "domains"); put("p_value", d) })
            Supa.rpc("nn_config_set", buildJsonObject { put("p_key", "ad_hosts"); put("p_value", a) })
            refresh()
        } catch (e: Exception) { e.message ?: "Gagal menyimpan." }
    }

    /** Terapkan domain ke tiap sumber; domain yang dihapus dari config kembali ke bawaan. */
    private fun applyToSources() {
        val d = domains
        SamehadakuSource.useBaseUrl(d["samehadaku"].orEmpty())
        KuronimeSource.useBaseUrl(d["kuronime"].orEmpty())
        AnichinSource.useBaseUrl(d["anichin"].orEmpty())
        AnimasuSource.useBaseUrl(d["animasu"].orEmpty())
    }

    private fun parse(el: kotlinx.serialization.json.JsonElement) {
        val rows = el as? JsonArray ?: return
        var newDomains: Map<String, String> = emptyMap()
        var newAds: List<String> = emptyList()
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val key = (o["key"] as? JsonPrimitive)?.contentOrNull
            val v = o["value"]
            when (key) {
                "domains" -> (v as? JsonObject)?.let { obj ->
                    newDomains = obj.entries.mapNotNull { (k, x) ->
                        if (k !in SOURCES) null else normalizeUrl((x as? JsonPrimitive)?.contentOrNull.orEmpty())?.let { k to it }
                    }.toMap()
                }
                "ad_hosts" -> (v as? JsonArray)?.let { arr -> newAds = arr.mapNotNull { normalizeHost((it as? JsonPrimitive)?.contentOrNull.orEmpty()) }.distinct().take(200) }
            }
        }
        domains = newDomains; ads = newAds
    }

    /** `https://host[/jalur]` tanpa garis miring penutup; selain itu null. */
    fun normalizeUrl(raw: String): String? {
        val u = raw.trim().trimEnd('/')
        if (!u.startsWith("https://", true) || u.any { it.isWhitespace() }) return null
        val host = u.substring(8).substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
        return if (HOST_RE.matches(host)) "https://" + u.substring(8) else null
    }

    /** Host iklan: buang skema/jalur, huruf kecil; harus berbentuk nama domain. */
    fun normalizeHost(raw: String): String? {
        val h = raw.trim().lowercase(Locale.ROOT).removePrefix("https://").removePrefix("http://").substringBefore('/').substringBefore(':').trim('.')
        return h.takeIf { HOST_RE.matches(it) }
    }
}
