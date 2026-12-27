package com.ninonime.app.data.config

import android.content.Context
import android.content.SharedPreferences
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.anichin.AnichinSource
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.kusonime.KusonimeSource
import com.ninonime.app.data.source.animeindo.AnimeIndoSource
import com.ninonime.app.data.source.animasu.AnimasuSource
import com.ninonime.app.data.source.kuronime.KuronimeSource
import com.ninonime.app.data.source.mynimeku.MyNimekuSource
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
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope

/**
 * Konfigurasi jarak jauh (tabel `app_config`, supabase/nn-remote-config.sql): domain tiap sumber (kunci `domains`) dan host iklan
 * tambahan untuk pemblokir WebView (kunci `ad_hosts`). Alur: hasil terakhir dibaca dari HP saat startup (langsung tersedia),
 * lalu diperbarui di latar belakang dengan batas waktu pendek, jadi tidak pernah menahan Beranda. Gagal / kosong → bawaan di kode.
 *
 * Lapis kedua: tabel `app_remote_config` (supabase/remote_config.sql; kunci datar `<sumber>_base_url`, nilai teks https) dibaca lewat
 * [getUrl]. Domain dari panel (`domains`) menang atas kunci datar; kunci datar menang atas bawaan kode.
 *
 * Isolasi 18+: hanya sumber di [PANEL] (tanpa Nekopoi) yang bisa diubah domainnya; `ad_hosts` hanya menambah blokir.
 */
object RemoteConfig {
    /** Sumber katalog yang boleh diatur domainnya. Sumber 18+ sengaja tidak ada di sini. */
    val SOURCES = RemoteConfigRules.SOURCE_KEYS
    /** Sumber Drama & Film yang juga bisa diatur dari panel (kunci datar `idlix_base_url`, `moviebox_base_url`). Sumber 18+ tidak ada di sini. */
    val DRAMA = RemoteConfigRules.DRAMA_KEYS
    /** Semua sumber yang tampil di panel developer (tab Domain) dan boleh disimpan ke `app_config.domains`. */
    val PANEL = RemoteConfigRules.PANEL_KEYS
    /** Kunci resmi `app_remote_config` untuk sumber 18+ Ninokuu (terpisah dari [PANEL] reguler). */
    const val KEY_DOUJINDESU_BASE_URL = "doujindesu_base_url"
    const val DEFAULT_DOUJINDESU_BASE_URL = "https://doujin.desu.xxx"

    /** Domain bawaan di kode (dipakai bila config kosong). */
    val DEFAULTS: Map<String, String> = mapOf(
        "samehadaku" to SamehadakuSource.BASE_URL,
        "kuronime" to "https://kuronime.sbs",
        "anichin" to "https://anichin.moe",
        "animasu" to AnimasuSource.BASE_URL,
        "nino3" to AnimeIndoSource.BASE_URL,
        "nino4" to MyNimekuSource.BASE_URL,
        "alqanime" to AlqanimeSource.DEFAULT_BASE_URL,
        "kusonime" to KusonimeSource.DEFAULT_BASE_URL,
        "idlix" to com.ninonime.app.data.source.drama.DramaConfig.DEFAULT_BASE_URL,
        "moviebox" to com.ninonime.app.data.source.drama.MovieBoxFetch.DEFAULT_WEB,
        "kisskh" to com.ninonime.app.data.source.drama.KissKhSource.DEFAULT_BASE_URL,
        "vip" to com.ninonime.app.data.source.drama.VipDramaSource.DEFAULT_MOVIE_BASE,
        "vip_series" to com.ninonime.app.data.source.drama.VipDramaSource.DEFAULT_SERIES_BASE,
        "tap2play" to com.ninonime.app.data.source.tap2play.Tap2PlaySource.DEFAULT_BASE_URL,
    )

    private const val PREF = "remote_config"
    private const val K_RAW = "raw"
    private const val K_AT = "at"
    private const val K_KV = "kv"
    private const val FETCH_TIMEOUT_MS = 5_000L
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    @Volatile private var prefs: SharedPreferences? = null
    @Volatile private var domains: Map<String, String> = emptyMap()
    @Volatile private var ads: List<String> = emptyList()
    @Volatile private var kv: Map<String, String> = emptyMap()
    @Volatile private var rawKv: Map<String, String> = emptyMap()
    @Volatile private var toggles: Map<String, Boolean> = emptyMap()
    @Volatile var updatedAt: Long = 0L
        private set

    /** Panggil sekali saat startup: memuat cache lokal & langsung menerapkannya. */
    fun init(context: Context) {
        val p = context.applicationContext.getSharedPreferences(PREF, Context.MODE_PRIVATE)
        prefs = p
        updatedAt = p.getLong(K_AT, 0L)
        p.getString(K_RAW, null)?.let { runCatching { parse(json.parseToJsonElement(it)) } }
        p.getString(K_KV, null)?.let { runCatching {
            val el = json.parseToJsonElement(it)
            kv = RemoteUrl.parseKv(el)
            rawKv = RemoteUrl.parseRaw(el)
        } }
        applyToSources()
    }

    /**
     * Alamat `https://` untuk [key] (mis. `idlix_base_url`) dari `app_remote_config` (cache HP / hasil refresh terakhir), tanpa
     * garis miring akhir. Nilai kosong / bukan https / host tidak wajar diabaikan → [fallback] (bawaan di kode). Tidak pernah melempar.
     */
    fun getUrl(key: String, fallback: String): String {
        // IDLIX & MovieBox: nilai dari panel developer (`app_config.domains`) menang atas kunci datar
        val id = key.removeSuffix("_base_url")
        val panel = if (id != key && (id in DRAMA || id in PANEL)) domains[id] else null
        return panel ?: RemoteUrl.pick(kv, key, fallback)
    }

    /**
     * true bila [key] (mis. `idlix_base_url`) diisi eksplisit dengan alamat valid, di panel (`app_config.domains`, khusus Drama)
     * atau di `app_remote_config`. Dipakai sumber untuk mematikan deteksi pindah domain otomatis (domain "dipaku" config).
     */
    fun hasUrl(key: String): Boolean {
        val id = key.removeSuffix("_base_url")
        if (id != key && (id in DRAMA || id in PANEL) && domains[id] != null) return true
        return kv[key] != null
    }

    /** Sakelar teks (mis. `alqanime_enabled`): panel `app_config` menang, lalu `app_remote_config`, lalu [fallback]. */
    fun isEnabled(key: String, fallback: Boolean = true): Boolean = toggles[key] ?: RemoteUrl.isOn(rawKv[key], fallback)

    /** Nilai sakelar saat ini untuk panel developer. */
    fun currentToggles(): Map<String, Boolean> = RemoteConfigRules.TOGGLE_KEYS.associateWith { isEnabled(it, true) }

    /** Alamat base URL dinamis Doujindesu (`doujindesu_base_url` di `app_remote_config`) tanpa garis miring akhir. */
    fun doujindesuBaseUrl(): String =
        getUrl(KEY_DOUJINDESU_BASE_URL, DEFAULT_DOUJINDESU_BASE_URL).trim().trimEnd('/')

    /** Domain sumber [sourceId] dari config, atau [defaultUrl] bila tidak diatur / tidak valid. */
    fun domainFor(sourceId: String, defaultUrl: String): String = domains[sourceId] ?: defaultUrl

    /** Host iklan tambahan (huruf kecil, tanpa skema) untuk pemblokir WebView. */
    fun extraAdHosts(): List<String> = ads

    /** Nilai config saat ini untuk panel developer. */
    fun currentDomains(): Map<String, String> = PANEL.associateWith { domains[it] ?: kv["${it}_base_url"] ?: DEFAULTS.getValue(it) }

    /**
     * Ambil `app_config` dari server (batas waktu [FETCH_TIMEOUT_MS]), simpan ke HP, lalu terapkan.
     * Mengembalikan null bila berhasil, atau pesan singkat bila gagal (cache lama tetap dipakai).
     */
    suspend fun refresh(): String? = withContext(Dispatchers.IO) {
        // dua tabel diambil bersamaan; gagal salah satu tidak membatalkan yang lain
        val (res, flat) = coroutineScope {
            val a = async { runCatching { withTimeoutOrNull(FETCH_TIMEOUT_MS) { Supa.rest("app_config?select=key,value") } } }
            val b = async { runCatching { withTimeoutOrNull(FETCH_TIMEOUT_MS) { Supa.rest("app_remote_config?select=key,value") } } }
            a.await() to b.await()
        }
        (flat.getOrNull() as? JsonArray)?.let { arr ->
            kv = RemoteUrl.parseKv(arr)
            rawKv = RemoteUrl.parseRaw(arr)
            prefs?.edit()?.putString(K_KV, arr.toString())?.apply()
        }
        val arr = res.getOrNull() as? JsonArray
        if (arr == null) {
            applyToSources()
            return@withContext res.exceptionOrNull()?.message ?: "Server tidak menjawab tepat waktu."
        }
        runCatching { parse(arr) }.onFailure { return@withContext "Isi config tidak valid." }
        updatedAt = System.currentTimeMillis()
        prefs?.edit()?.putString(K_RAW, arr.toString())?.putLong(K_AT, updatedAt)?.apply()
        applyToSources()
        null
    }

    /** Simpan satu kunci lewat RPC khusus admin (nn_config_set), lalu muat ulang & terapkan. Mengembalikan null bila berhasil. */
    suspend fun save(domainMap: Map<String, String>, adHosts: List<String>, toggles: Map<String, Boolean> = emptyMap()): String? {
        val (payload, err) = RemoteConfigRules.domainsPayload(domainMap)
        if (err != null) return err
        val d = payload ?: return "Domain tidak valid."
        val a = buildJsonArray { adHosts.mapNotNull(::normalizeHost).distinct().take(200).forEach { add(JsonPrimitive(it)) } }
        return try {
            Supa.rpc("nn_config_set", buildJsonObject { put("p_key", "domains"); put("p_value", d) })
            Supa.rpc("nn_config_set", buildJsonObject { put("p_key", "ad_hosts"); put("p_value", a) })
            for (k in RemoteConfigRules.TOGGLE_KEYS) toggles[k]?.let { v ->
                Supa.rpc("nn_config_set", buildJsonObject { put("p_key", k); put("p_value", JsonPrimitive(v)) })
            }
            refresh()
        } catch (e: Exception) { e.message ?: "Gagal menyimpan." }
    }

    /** Terapkan domain ke tiap sumber; domain yang dihapus dari config kembali ke bawaan. */
    private fun applyToSources() {
        val d = domains
        fun pick(id: String) = d[id] ?: kv["${id}_base_url"].orEmpty()
        SamehadakuSource.useBaseUrl(pick("samehadaku"))
        KuronimeSource.useBaseUrl(pick("kuronime"))
        AnichinSource.useBaseUrl(pick("anichin"))
        AnimasuSource.useBaseUrl(pick("animasu"))
        AnimeIndoSource.useBaseUrl(pick("nino3"))
        MyNimekuSource.useBaseUrl(pick("nino4"))
        AlqanimeSource.useBaseUrl(pick("alqanime"))
        AlqanimeSource.useEnabled(isEnabled("alqanime_enabled", true))
        KusonimeSource.useBaseUrl(pick("kusonime"))
        KusonimeSource.useEnabled(isEnabled("kusonime_enabled", true))
        com.ninonime.app.data.source.tap2play.Tap2PlaySource.useBaseUrl(pick("tap2play"))
    }

    private fun parse(el: kotlinx.serialization.json.JsonElement) {
        val rows = el as? JsonArray ?: return
        var newAds: List<String> = emptyList()
        val newDomains = RemoteConfigRules.parseDomains(el)
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val key = (o["key"] as? JsonPrimitive)?.contentOrNull
            val v = o["value"]
            when (key) {
                "ad_hosts" -> (v as? JsonArray)?.let { arr -> newAds = arr.mapNotNull { normalizeHost((it as? JsonPrimitive)?.contentOrNull.orEmpty()) }.distinct().take(200) }
            }
        }
        domains = newDomains; ads = newAds; toggles = RemoteConfigRules.parseToggles(el)
    }

    /** `https://host[/jalur]` tanpa garis miring penutup; selain itu null. */
    fun normalizeUrl(raw: String): String? = RemoteUrl.normalize(raw)

    /** Host iklan: buang skema/jalur, huruf kecil; harus berbentuk nama domain. */
    fun normalizeHost(raw: String): String? = RemoteUrl.host(raw)
}
