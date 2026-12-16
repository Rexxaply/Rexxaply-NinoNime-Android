package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Data tambahan halaman Detail: pemetaan judul → mal_id, Karakter & Staff, dan Soundtrack (OP/ED).
 * - Sumber data: Jikan (lewat [AnimeApi.raw]: satu antrean ±3 permintaan/detik + cache disk) dan AnimeThemes untuk audio. TIDAK lewat Supabase.
 * - Hanya dipanggil saat tab-nya dibuka (lazy), tidak ada polling. Kegagalan AnimeThemes tidak pernah menggagalkan daftar lagu.
 * - Pemetaan judul sumber (Samehadaku/Kuronime) → mal_id dicari SEKALI lalu disimpan per ID anime di HP (cocok = permanen, tidak cocok = dicoba lagi sehari kemudian).
 * Logika murni (pencocokan & pembaca JSON) ada di [AnimeExtrasLogic].
 */
object AnimeExtras {
    private const val JIKAN_TTL_MIN = 2 * 24 * 60            // cache Jikan di HP dibuang setelah 2 hari (lihat AnimeApi.init)
    private const val MISS_MS = 24L * 60 * 60 * 1000
    private const val AT_TTL_MS = 6L * 60 * 60 * 1000

    private var sp: SharedPreferences? = null
    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build()
    private val atMem = HashMap<Int, Pair<Long, List<ThemeSong>>>()

    fun init(ctx: Context) { sp = ctx.getSharedPreferences("mal_map", Context.MODE_PRIVATE) }
    fun clear() { sp?.edit()?.clear()?.apply(); atMem.clear() }

    /**
     * mal_id anime ini. Katalog MAL: id-nya sendiri. Samehadaku/Kuronime: cari di Jikan memakai judul bersih (lalu judul alternatif), dipilih
     * hanya yang judulnya sama ([AnimeExtrasLogic.pickMal]). null = tidak ditemukan. Melempar [ApiError] bila jaringan/Jikan gagal.
     */
    suspend fun malOf(a: Anime, force: Boolean = false): MalMatch? {
        if (a.sourceId == SRC_JIKAN) return MalMatch(a.id, a.title)
        val key = "m${a.id}"
        val now = System.currentTimeMillis()
        if (!force) sp?.getString(key, null)?.split('|', limit = 3)?.let { p ->
            val mal = p.getOrNull(0)?.toIntOrNull() ?: 0
            val at = p.getOrNull(1)?.toLongOrNull() ?: 0L
            if (mal > 0) return MalMatch(mal, p.getOrNull(2).orEmpty())
            if (now - at < MISS_MS) return null
        }
        var found: MalMatch? = null
        var tried = 0
        search@ for (t in listOf(a.title, a.alt).filter { it.isNotBlank() }.distinct()) {
            for (q in AnimeExtrasLogic.queryVariants(t)) {
                if (tried++ >= 6) break@search                       // batasi permintaan pencarian per anime (hemat kuota Jikan)
                val res = AnimeApi.raw("/anime?q=${URLEncoder.encode(q, "UTF-8")}&limit=10&sfw=true", JIKAN_TTL_MIN, force)["data"] as? JsonArray ?: continue
                found = AnimeExtrasLogic.pickMal(t, res)
                if (found != null) break@search
            }
        }
        sp?.edit()?.putString(key, "${found?.malId ?: 0}|$now|${found?.title.orEmpty().replace('|', ' ')}")?.apply()
        return found
    }

    suspend fun characters(mal: Int, force: Boolean = false): List<CastCharacter> =
        AnimeExtrasLogic.parseCharacters(AnimeApi.raw("/anime/$mal/characters", JIKAN_TTL_MIN, force))

    suspend fun staff(mal: Int, force: Boolean = false): List<StaffMember> =
        AnimeExtrasLogic.parseStaff(AnimeApi.raw("/anime/$mal/staff", JIKAN_TTL_MIN, force))

    suspend fun relations(mal: Int, force: Boolean = false): List<RelatedAnime> =
        AnimeExtrasLogic.parseRelations(AnimeApi.raw("/anime/$mal/relations", JIKAN_TTL_MIN, force))

    suspend fun pictures(mal: Int, force: Boolean = false): List<String> =
        AnimeExtrasLogic.parsePictures(AnimeApi.raw("/anime/$mal/pictures", JIKAN_TTL_MIN, force))

    /** Daftar OP/ED dari Jikan + audio dari AnimeThemes (bila ada). Jikan gagal → galat; AnimeThemes gagal → daftar tanpa audio. */
    suspend fun themes(mal: Int, force: Boolean = false): List<ThemeSong> = coroutineScope {
        val at = async { runCatching { animeThemes(mal, force) }.getOrDefault(emptyList()) }
        val jikan = AnimeExtrasLogic.parseThemes(AnimeApi.raw("/anime/$mal/themes", JIKAN_TTL_MIN, force))
        AnimeExtrasLogic.mergeThemes(jikan, at.await())
    }

    private suspend fun animeThemes(mal: Int, force: Boolean): List<ThemeSong> {
        val now = System.currentTimeMillis()
        atMem[mal]?.let { (at, v) -> if (!force && now - at < AT_TTL_MS) return v }
        val url = "https://api.animethemes.moe/anime".toHttpUrl().newBuilder()
            .addQueryParameter("filter[has]", "resources").addQueryParameter("filter[site]", "MyAnimeList")
            .addQueryParameter("filter[external_id]", mal.toString())
            .addQueryParameter("include", "animethemes.song.artists,animethemes.animethemeentries.videos.audio").build()
        val body = withContext(Dispatchers.IO) {
            http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
                if (!r.isSuccessful) throw ApiError("AnimeThemes HTTP ${r.code}")
                r.body?.string().orEmpty()
            }
        }
        val list = AnimeExtrasLogic.parseAnimeThemes(Supa.json.parseToJsonElement(body) as JsonObject)
        atMem[mal] = now to list
        return list
    }
}
