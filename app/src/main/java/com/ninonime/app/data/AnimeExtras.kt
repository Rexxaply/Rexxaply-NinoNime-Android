package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * Data tambahan halaman Detail: pemetaan judul → AniList, Karakter & Staff, Season (relasi), Cover, dan Soundtrack (OP/ED).
 * - Sumber data: AniList GraphQL (`graphql.anilist.co`) dan AnimeThemes (`api.animethemes.moe`) — Jikan TIDAK dipakai di sini karena sering
 *   tak terjangkau dari ISP Indonesia. Tidak lewat Supabase. Klien OkHttp bersih: hanya `Content-Type`/`Accept`, tanpa header situs streaming.
 * - Hanya dipanggil saat tabnya dibuka (lazy), tidak ada polling. Antrean ≥700 ms antarpermintaan (batas AniList 90/menit) + cache memori 30 menit.
 * - Pemetaan judul sumber (Samehadaku/Kuronime) → AniList dicari SEKALI lalu disimpan per ID anime di HP (cocok = permanen, tidak cocok = dicoba lagi sehari kemudian).
 * - Galat selalu spesifik ("HTTP 429 (Rate limit)", "Network: …", "Parse error: …", "AniList: …") supaya penyebabnya kelihatan.
 * Logika murni (pencocokan & pembaca JSON) ada di [AnimeExtrasLogic].
 */
object AnimeExtras {
    private const val ANILIST = "https://graphql.anilist.co"
    private const val MISS_MS = 24L * 60 * 60 * 1000
    private const val DATA_TTL_MS = 30L * 60 * 1000
    private const val AT_TTL_MS = 6L * 60 * 60 * 1000
    private val JSON = "application/json".toMediaType()

    private var sp: SharedPreferences? = null
    private val http = OkHttpClient.Builder().connectTimeout(12, TimeUnit.SECONDS).readTimeout(25, TimeUnit.SECONDS).build()
    private val gate = Mutex()
    private var lastAt = 0L
    private val mem = HashMap<String, Pair<Long, JsonObject>>()
    private val atMem = HashMap<String, Pair<Long, List<ThemeSong>>>()

    fun init(ctx: Context) { sp = ctx.getSharedPreferences("mal_map", Context.MODE_PRIVATE) }
    fun clear() { sp?.edit()?.clear()?.apply(); mem.clear(); atMem.clear() }

    // ------------------------------------------------------------------------------------------------------ AniList GraphQL
    private fun describe(e: IOException) = "Network: ${e.javaClass.simpleName}${e.message?.takeIf { it.isNotBlank() }?.let { ": $it" }.orEmpty()}"

    /**
     * Satu permintaan GraphQL. Respons 404 "Not Found." (Media tak ada) dikembalikan apa adanya (Media = null); galat lain dilempar sebagai [ApiError]
     * dengan sebab spesifik. Gangguan jaringan diulang (percobaan berikutnya lewat DNS-over-HTTPS), 429 menunggu Retry-After.
     */
    private suspend fun gql(query: String, vars: JsonObject, force: Boolean = false): JsonObject {
        val key = query + vars.toString()
        mem[key]?.let { (at, v) -> if (!force && System.currentTimeMillis() - at < DATA_TTL_MS) return v }
        val body = buildJsonObject { put("query", query); put("variables", vars) }.toString()
        return gate.withLock {
            var io: IOException? = null
            var lastCode = 0
            for (i in 0 until 4) {
                val wait = lastAt + 700 - System.currentTimeMillis(); if (wait > 0) delay(wait)
                lastAt = System.currentTimeMillis()
                val client = if (io == null) http else SourceHttp.client            // setelah gagal sambung: DNS-over-HTTPS Cloudflare
                var retryAfter = 0L
                val res = try {
                    withContext(Dispatchers.IO) {
                        val req = Request.Builder().url(ANILIST).header("Accept", "application/json").post(body.toRequestBody(JSON)).build()
                        client.newCall(req).execute().use { r ->
                            retryAfter = (r.header("Retry-After")?.trim()?.toLongOrNull() ?: 0L).coerceIn(0L, 10L) * 1000
                            r.code to r.body?.string().orEmpty()
                        }
                    }
                } catch (e: IOException) { io = e; delay(600L * (i + 1)); continue }
                val (code, text) = res
                lastCode = code
                if (code == 429 || code >= 500) { delay(maxOf(1000L * (i + 1), retryAfter)); continue }
                val root = try { Supa.json.parseToJsonElement(text) as? JsonObject } catch (e: Exception) { null }
                if (root == null) throw ApiError(if (code in 200..299) "Parse error: respons AniList bukan JSON" else "HTTP $code", code)
                val err = AnimeExtrasLogic.graphqlError(root)
                if (err != null && code != 404) throw ApiError("AniList: $err (HTTP $code)", code)
                if (code !in 200..299 && code != 404) throw ApiError("HTTP $code", code)
                mem[key] = System.currentTimeMillis() to root
                return@withLock root
            }
            io?.let { throw ApiError(describe(it)) }
            throw ApiError("HTTP $lastCode " + if (lastCode == 429) "(Rate limit)" else "(Server AniList bermasalah)", lastCode)
        }
    }

    private fun vars(id: Int) = buildJsonObject { put("id", id) }

    private const val Q_BY_MAL =
        "query(\$id:Int){Media(idMal:\$id,type:ANIME){id idMal title{romaji english native} seasonYear format}}"
    private const val Q_SEARCH =
        "query(\$s:String){Page(perPage:5){media(search:\$s,type:ANIME){id idMal title{romaji english native} synonyms seasonYear format}}}"
    private const val Q_CAST =
        "query(\$id:Int){Media(id:\$id,type:ANIME){" +
            "characters(sort:[ROLE,RELEVANCE,ID],perPage:25){edges{role node{id name{full native} image{large}} voiceActors{id name{full} languageV2 image{large}}}} " +
            "staff(sort:[RELEVANCE,ID],perPage:25){edges{role node{id name{full native} image{large}}}}}}"
    private const val Q_RELATIONS =
        "query(\$id:Int){Media(id:\$id,type:ANIME){relations{edges{relationType(version:2) node{id type title{romaji english native}}}}}}"
    private const val Q_COVERS =
        "query(\$id:Int){Media(id:\$id,type:ANIME){coverImage{extraLarge large} bannerImage}}"

    // ------------------------------------------------------------------------------------------------------ pencocokan
    /**
     * Entri AniList anime ini. Katalog MAL: cari langsung lewat `idMal`. Samehadaku/Kuronime: cari memakai judul bersih (beberapa varian, termasuk
     * "Cour N" → "Part N"/"Nth Season"), dipilih hanya yang judulnya sama ([AnimeExtrasLogic.pickAniList]). null = tidak ditemukan.
     * Melempar [ApiError] bila jaringan/AniList gagal.
     */
    suspend fun matchOf(a: Anime, force: Boolean = false): AniMatch? {
        val key = "a${a.id}"
        val now = System.currentTimeMillis()
        if (!force) sp?.getString(key, null)?.split('|', limit = 4)?.let { p ->
            val ani = p.getOrNull(0)?.toIntOrNull() ?: 0
            val at = p.getOrNull(2)?.toLongOrNull() ?: 0L
            if (ani > 0) return AniMatch(ani, p.getOrNull(1)?.toIntOrNull() ?: 0, p.getOrNull(3).orEmpty())
            if (now - at < MISS_MS) return null
        }
        var found: AniMatch? = null
        if (a.sourceId == SRC_JIKAN) {
            found = AnimeExtrasLogic.parseMatch(AnimeExtrasLogic.media(gql(Q_BY_MAL, vars(a.id), force)))
        }
        if (found == null) {
            var tried = 0
            search@ for (t in listOf(a.title, a.alt).filter { it.isNotBlank() }.distinct()) {
                for (q in AnimeExtrasLogic.queryVariants(t)) {
                    if (tried++ >= 6) break@search                       // batasi pencarian per anime
                    val res = gql(Q_SEARCH, buildJsonObject { put("s", q) }, force).let { r ->
                        ((r["data"] as? JsonObject)?.get("Page") as? JsonObject)?.get("media") as? JsonArray
                    } ?: continue
                    found = AnimeExtrasLogic.pickAniList(t, res)
                    if (found != null) break@search
                }
            }
        }
        sp?.edit()?.putString(key, "${found?.anilistId ?: 0}|${found?.malId ?: 0}|$now|${found?.title.orEmpty().replace('|', ' ')}")?.apply()
        return found
    }

    // ------------------------------------------------------------------------------------------------------ data tab
    /** Karakter (dengan seiyuu semua bahasa) dan staff dari satu permintaan. */
    suspend fun cast(anilistId: Int, force: Boolean = false): Pair<List<CastCharacter>, List<StaffMember>> {
        val r = gql(Q_CAST, vars(anilistId), force)
        return AnimeExtrasLogic.parseCharacters(r) to AnimeExtrasLogic.parseStaff(r)
    }

    suspend fun relations(anilistId: Int, force: Boolean = false): List<RelatedAnime> =
        AnimeExtrasLogic.parseRelations(gql(Q_RELATIONS, vars(anilistId), force))

    /** Sampul + banner AniList, ditambah poster lokal [local] bila beda. */
    suspend fun covers(anilistId: Int, local: String, force: Boolean = false): List<CoverImage> =
        AnimeExtrasLogic.parseCovers(gql(Q_COVERS, vars(anilistId), force), local)

    // ------------------------------------------------------------------------------------------------------ AnimeThemes
    /** Daftar OP/ED + audio dari AnimeThemes lewat id AniList; bila kosong, coba lagi lewat id MyAnimeList. Gagal semua → galat spesifik. */
    suspend fun themes(m: AniMatch, force: Boolean = false): List<ThemeSong> {
        var first: Exception? = null
        for ((site, id) in listOf("AniList" to m.anilistId, "MyAnimeList" to m.malId)) {
            if (id <= 0) continue
            try {
                val l = animeThemes(site, id, force)
                if (l.isNotEmpty()) return l
            } catch (e: Exception) {
                if (e is kotlin.coroutines.cancellation.CancellationException) throw e
                if (first == null) first = e
            }
        }
        first?.let { throw it }
        return emptyList()
    }

    private suspend fun animeThemes(site: String, id: Int, force: Boolean): List<ThemeSong> {
        val key = "$site:$id"
        val now = System.currentTimeMillis()
        atMem[key]?.let { (at, v) -> if (!force && now - at < AT_TTL_MS) return v }
        val url = "https://api.animethemes.moe/anime".toHttpUrl().newBuilder()
            .addQueryParameter("filter[has]", "resources").addQueryParameter("filter[site]", site)
            .addQueryParameter("filter[external_id]", id.toString())
            .addQueryParameter("include", "animethemes.song.artists,animethemes.animethemeentries.videos.audio").build()
        val text = withContext(Dispatchers.IO) {
            try {
                http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
                    if (!r.isSuccessful) throw ApiError("AnimeThemes: HTTP ${r.code}" + if (r.code == 429) " (Rate limit)" else if (r.code >= 500) " (layanan tidak tersedia)" else "", r.code)
                    r.body?.string().orEmpty()
                }
            } catch (e: IOException) { throw ApiError("AnimeThemes: " + describe(e)) }
        }
        val root = try { Supa.json.parseToJsonElement(text) as? JsonObject } catch (e: Exception) { null }
            ?: throw ApiError("Parse error: respons AnimeThemes bukan JSON")
        val list = AnimeExtrasLogic.parseAnimeThemes(root)
        atMem[key] = now to list
        return list
    }
}
