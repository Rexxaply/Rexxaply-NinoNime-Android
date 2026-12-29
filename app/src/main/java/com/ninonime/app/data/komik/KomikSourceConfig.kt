package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Supa
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.put
import java.net.URI

/**
 * Domain sumber Ninokuu (baris `sources` di app_config, sama dengan Panel developer Ninokuu PWA → Domain sumber):
 * domain situs, alamat API, domain sampul, dan cara ambil data (Otomatis / Langsung dari HP / Lewat server) per sumber.
 * Disimpan di HP; diperbarui paling sering tiap 6 jam, atau 2 menit sekali bila pengambilan gagal (domain mungkin baru pindah, lihat [retry]).
 * Kosong / tidak valid → nilai bawaan di kode. Hanya https dengan nama domain biasa (bukan IP / localhost); yang dipakai hanya origin-nya.
 */
object KomikSourceConfig {
    data class Entry(val site: String = "", val api: String = "", val cover: String = "", val mode: String = "auto")

    /** Bawaan per sumber (placeholder di panel). [api] Komiku hanya dipakai server; aplikasi membaca API di domain utamanya. [direct] = punya jalur "langsung dari HP" di aplikasi ini. */
    data class Def(val id: String, val name: String, val site: String, val api: String = "", val cover: String = "", val direct: Boolean = false, val multi: Boolean = false)

    val DEFS = listOf(
        Def("komiku", "Komiku", KomikuParser.SITE, "https://api.komiku.org", "https://thumbnail.komiku.to", direct = true),
        Def("kiryuu", "Kiryuu", KiryuuParser.SITE, direct = true),
        Def("shinigami", "Shinigami", "https://s2.shinigami.mx", "https://api.shinigami.io", direct = true),
        Def("westmanga", "WestManga", "https://v1.westmanga.my,https://v1.westmanga.top", direct = true, multi = true),
        Def("bacakomik", "BacaKomik", "https://bacakomik.my"),
    )
    val MODES = listOf("auto" to "Otomatis", "app" to "Langsung dari HP", "server" to "Lewat server")

    private const val K = "nk_srccfg"
    private const val K_AT = "nk_srccfg_at"
    private const val FRESH_MS = 6 * 3600_000L
    private const val RETRY_MS = 2 * 60_000L

    /** Isi terkini (state, supaya panel ikut berubah). */
    var all by mutableStateOf<Map<String, Entry>>(emptyMap()); private set
    var updatedAt by mutableStateOf(0L); private set
    @Volatile private var loaded = false
    @Volatile private var busy = false

    private fun ensure() {
        if (loaded) return
        runCatching {
            val sp = Supa.prefs()          // belum siap (Supa.init belum jalan) → coba lagi di panggilan berikutnya
            loaded = true
            all = parse(Supa.json.parseToJsonElement(sp.getString(K, null) ?: "{}").jsonObject)
            updatedAt = sp.getLong(K_AT, 0L)
            images()
        }
    }

    /** Alamat gambar yang ikut berganti bersama domainnya ([KomikImg] murni, jadi diisi dari sini). */
    private fun images() { KomikImg.coverHost = coverHost("komiku"); KomikImg.kiryuuSite = KiryuuParser.site(site("kiryuu", KiryuuParser.SITE)) }

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun parse(o: JsonObject): Map<String, Entry> = o.mapNotNull { (k, v) ->
        (v as? JsonObject)?.let { e -> k to Entry(e.s("site"), e.s("api"), e.s("cover"), e.s("mode").takeIf { it == "app" || it == "server" } ?: "auto") }
    }.toMap()

    private fun store(o: JsonObject) {
        all = parse(o); images(); updatedAt = System.currentTimeMillis()
        Supa.prefs().edit().putString(K, o.toString()).putLong(K_AT, updatedAt).apply()
    }

    /** origin https yang aman ("" bila tidak valid). */
    fun origin(u: String): String = runCatching {
        val x = URI(u.trim())
        val h = x.host?.lowercase().orEmpty()
        if (x.scheme != "https" || !h.contains('.') || h.matches(Regex("[\\d.]+")) || Regex("(^|\\.)(localhost|local|internal|arpa)$").containsMatchIn(h) ||
            x.userInfo != null || (x.port != -1 && x.port != 443)) "" else "https://$h"
    }.getOrDefault("")

    fun entry(src: String): Entry { ensure(); return all[src] ?: Entry() }
    fun site(src: String, def: String): String = origin(entry(src).site.split(',').first()).ifEmpty { def }
    fun api(src: String, def: String): String = origin(entry(src).api).ifEmpty { def }
    /** Host sampul pengganti ("" = pakai aturan bawaan). */
    fun coverHost(src: String): String = origin(entry(src).cover).removePrefix("https://")
    fun mode(src: String): String = entry(src).mode

    /** Ambil dari server bila salinan di HP lebih tua dari [maxAgeMs]. Diam saat gagal. */
    suspend fun refresh(maxAgeMs: Long = FRESH_MS) {
        ensure()
        if (busy || System.currentTimeMillis() - updatedAt < maxAgeMs) return
        busy = true
        try {
            val a = Supa.rest("app_config?select=value&key=eq.sources") as? JsonArray ?: return
            store(((a.firstOrNull() as? JsonObject)?.get("value") as? JsonObject) ?: JsonObject(emptyMap()))
        } catch (_: Exception) {
        } finally { busy = false }
    }

    /** Dipanggil saat pengambilan lewat HP gagal: muat ulang Domain sumber paling sering tiap 2 menit. */
    suspend fun onDirectFail() = refresh(RETRY_MS)

    /**
     * Jalankan [work] untuk sumber [src]. Bila gagal (termasuk situs lama yang menjawab 404/410), domainnya dimuat ulang dari server, dan bila
     * ternyata sudah diganti di Panel developer, [work] dicoba sekali lagi. Dipakai semua sumber komik lewat [KomikApi].
     */
    suspend fun <T> retry(src: String, work: suspend () -> T): T {
        val before = entry(src)
        return try { work() } catch (e: KomikError) { onDirectFail(); if (entry(src) == before) throw e; work() }
    }

    /** Simpan dari Panel developer (RPC nn_source_config_set, supabase/nn-dev-ninokuu.sql). Semua kosong + Otomatis = kembali ke bawaan. */
    suspend fun save(src: String, e: Entry) {
        val r = Supa.rpc("nn_source_config_set", buildJsonObject {
            put("p_source", src); put("p_site", e.site.trim().lowercase()); put("p_api", e.api.trim().lowercase())
            put("p_cover", e.cover.trim().lowercase()); put("p_mode", e.mode)
        }) as? JsonObject ?: throw ApiError("Server tidak menjawab. Sudah menjalankan supabase/nn-dev-ninokuu.sql?")
        store(r)
    }
}
