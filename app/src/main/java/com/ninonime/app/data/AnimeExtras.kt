package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRegistry
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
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
    fun clear() { sp?.edit()?.clear()?.apply(); mem.clear(); atMem.clear(); clipMem.clear(); YouTubeAudio.clear() }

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

    /** Kueri dari luar berkas ini (Segera Tayang), lewat antrean dan pengulangan yang sama. */
    internal suspend fun ask(query: String, vars: JsonObject): JsonObject = gql(query, vars, force = true)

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
        "query(\$id:Int){Media(id:\$id,type:ANIME){title{romaji english native} season seasonYear source duration format studios(isMain:true){nodes{name}} " +
            "relations{edges{relationType(version:2) node{id idMal type format isAdult seasonYear episodes bannerImage coverImage{extraLarge large} title{romaji english native} synonyms}}}}}"
    private const val Q_NAMES = "status isAdult countryOfOrigin startDate{year month day} title{romaji english native} synonyms"
    private const val Q_COMIC =
        "query(\$s:String){m:Page(perPage:8){media(search:\$s,type:MANGA){id format isAdult countryOfOrigin title{romaji english native} synonyms " +
            "relations{edges{relationType(version:2) node{id type format $Q_NAMES}}}}} a:Page(perPage:8){media(search:\$s,type:ANIME){id format source(version:3) $Q_NAMES}}}"
    private const val Q_COVERS =
        "query(\$id:Int){Media(id:\$id,type:ANIME){coverImage{extraLarge large} bannerImage}}"

    private val quick by lazy { http.newBuilder().callTimeout(5, TimeUnit.SECONDS).build() }
    @Volatile private var quickRest = 0L

    /**
     * Manga dan anime berjudul mirip [q] untuk tombol "Tonton Animenya". Sekali coba, paling lama 5 detik, supaya tidak menahan antrean halaman
     * lain; setelah gagal atau dibatasi, tidak dicoba lagi selama 5 menit. null = tidak terjawab.
     */
    suspend fun comicSearch(q: String): JsonObject? {
        if (System.currentTimeMillis() < quickRest) return null
        val body = buildJsonObject { put("query", Q_COMIC); put("variables", buildJsonObject { put("s", q) }) }.toString()
        val wait = gate.withLock { (lastAt + 700 - System.currentTimeMillis()).coerceAtLeast(0).also { lastAt = System.currentTimeMillis() + it } }
        delay(wait)
        return withContext(Dispatchers.IO) {
            runCatching {
                quick.newCall(Request.Builder().url(ANILIST).header("Accept", "application/json").post(body.toRequestBody(JSON)).build()).execute().use { r ->
                    if (r.isSuccessful) (Supa.json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject)?.takeIf { AnimeExtrasLogic.graphqlError(it) == null } else null
                }
            }.getOrNull()
        }.also { if (it == null) quickRest = System.currentTimeMillis() + 300_000 }
    }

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
        if (a.sourceId == SRC_JIKAN || a.sourceId == SRC_SOON) {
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

    /** Manga di balik anime ini (kueri yang sama dengan [relations], jadi tanpa permintaan tambahan). */
    suspend fun manga(anilistId: Int): MangaRel? = MangaNextLogic.parseManga(gql(Q_RELATIONS, vars(anilistId)))

    /** Studio, musim tayang, bahan asal, dan judul lain (kueri yang sama dengan [relations]). */
    suspend fun about(anilistId: Int): AnimeAbout? = AnimeExtrasLogic.parseAbout(gql(Q_RELATIONS, vars(anilistId)))

    /** Sampul + banner AniList, ditambah poster lokal [local] bila beda. */
    suspend fun covers(anilistId: Int, local: String, force: Boolean = false): List<CoverImage> =
        AnimeExtrasLogic.parseCovers(gql(Q_COVERS, vars(anilistId), force), local)

    /**
     * Anime di dalam aplikasi untuk satu kartu SEASON, supaya bisa langsung dibuka ke Info (tanpa lewat pencarian):
     * - judul dari sumber lain (Samehadaku/Kuronime/Donghua): cari di sumber YANG SAMA dengan judul sekarang lalu pilih yang judulnya benar-benar sama
     *   ([AnimeExtrasLogic.bestTitleMatch]) → episodenya ikut bisa ditonton;
     * - bila item sekarang dari katalog MyAnimeList dan AniList punya `idMal` → item katalog MAL;
     * - selain itu null (kartu memberi tahu "belum tersedia").
     */
    suspend fun resolveRelated(cur: Anime, r: RelatedAnime): Anime? {
        if (cur.sourceId != SRC_JIKAN) {
            val wants = listOf(r.title, r.alt).filter { it.isNotBlank() }
            val queries = (AnimeExtrasLogic.queryVariants(r.title) + AnimeExtrasLogic.queryVariants(r.alt)).distinct().take(4)
            for (q in queries) {
                val page = try { SourceRegistry.searchIn(cur.category, q, "", 1) }
                catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e } catch (e: Exception) { null } ?: continue
                val i = AnimeExtrasLogic.bestTitleMatch(wants, page.items.map { listOf(it.title, it.alt) })
                if (i != null) return page.items[i]
            }
        }
        if (cur.sourceId == SRC_JIKAN && r.malId > 0) return Anime(
            id = r.malId, title = r.title, alt = r.alt, cover = r.cover, eps = r.eps, year = r.year, type = r.format,
            category = ContentCategory.ANIME, sourceId = SRC_JIKAN,
        )
        return null
    }

    // ------------------------------------------------------------------------------------------------------ AnimeThemes + MyAnimeList
    /**
     * Daftar OP/ED: halaman publik MyAnimeList (judul Jepang dan penyanyi tiap episode lengkap) + audio versi TV dari AnimeThemes. Salah satunya
     * tidak terjangkau → yang ada saja. AnimeThemes ditanya lewat GraphQL dulu; API lamanya (REST) sering 503 dan tinggal cadangan.
     */
    suspend fun themes(m: AniMatch, force: Boolean = false): List<ThemeSong> = kotlinx.coroutines.coroutineScope {
        var first: Exception? = null
        suspend fun <T> soft(block: suspend () -> List<T>): List<T> = try { block() } catch (e: Exception) {
            if (e is kotlin.coroutines.cancellation.CancellationException) throw e
            if (first == null) first = e
            emptyList()
        }
        val clipsJob = async { soft { themeClips(m, force) } }
        val mal = if (m.malId > 0) soft { malThemes(m.malId, force) } else emptyList()
        val clips = clipsJob.await()
        if (mal.isNotEmpty()) return@coroutineScope AnimeExtrasLogic.attachClips(mal, clips)
        if (clips.isNotEmpty()) return@coroutineScope AnimeExtrasLogic.songsOf(clips)
        for ((site, id) in listOf("AniList" to m.anilistId, "MyAnimeList" to m.malId)) {
            if (id > 0) soft { animeThemes(site, id, force) }.takeIf { it.isNotEmpty() }?.let { return@coroutineScope it }
        }
        first?.let { throw it }
        emptyList()
    }

    private const val Q_CLIPS = "query(\$s:ResourceSite!,\$id:[Int!]){findAnimeByExternalSite(site:\$s,id:\$id){animethemes{type sequence " +
        "song{title{romaji native} performances{alias artist{name{main}}}} animethemeentries{episodes videos{nodes{audio{link}}}}}}}"
    private val clipMem = HashMap<String, Pair<Long, List<AnimeExtrasLogic.ThemeClip>>>()

    private suspend fun themeClips(m: AniMatch, force: Boolean): List<AnimeExtrasLogic.ThemeClip> {
        for ((site, id) in listOf("ANILIST" to m.anilistId, "MAL" to m.malId)) {
            if (id <= 0) continue
            val key = "$site:$id"
            clipMem[key]?.let { (at, v) -> if (!force && System.currentTimeMillis() - at < AT_TTL_MS) return v }
            val body = buildJsonObject { put("query", Q_CLIPS); put("variables", buildJsonObject { put("s", site); put("id", kotlinx.serialization.json.JsonArray(listOf(kotlinx.serialization.json.JsonPrimitive(id)))) }) }.toString()
            val root = Supa.json.parseToJsonElement(SourceHttp.postJson("https://graphql.animethemes.moe/", body)) as? JsonObject ?: continue
            val l = AnimeExtrasLogic.parseThemeClips(root)
            if (l.isNotEmpty()) { clipMem[key] = System.currentTimeMillis() to l; return l }
        }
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
        var err: ApiError? = null
        for (i in 0 until 2) {                                                  // retry ringan: 5xx / gangguan jaringan diulang sekali
            if (i > 0) delay(900)
            try {
                val text = withContext(Dispatchers.IO) {
                    http.newCall(Request.Builder().url(url).header("Accept", "application/json").header("User-Agent", APP_UA).build()).execute().use { r ->
                        if (!r.isSuccessful) throw ApiError("AnimeThemes: HTTP ${r.code}" + if (r.code == 429) " (Rate limit)" else if (r.code >= 500) " (layanan tidak tersedia)" else "", r.code)
                        r.body?.string().orEmpty()
                    }
                }
                val root = try { Supa.json.parseToJsonElement(text) as? JsonObject } catch (e: Exception) { null }
                    ?: throw ApiError("Parse error: respons AnimeThemes bukan JSON")
                val list = AnimeExtrasLogic.parseAnimeThemes(root)
                atMem[key] = now to list
                return list
            } catch (e: ApiError) { err = e; if (e.status in 400..499 && e.status != 429) break }
            catch (e: IOException) { err = ApiError("AnimeThemes: " + describe(e)) }
        }
        throw err ?: ApiError("AnimeThemes: galat tak dikenal")
    }

    /** Halaman publik `myanimelist.net/anime/{id}` → teks daftar OP/ED (tanpa audio). Satu permintaan, cache 6 jam. */
    private suspend fun malThemes(malId: Int, force: Boolean): List<ThemeSong> {
        val key = "mal:$malId"
        val now = System.currentTimeMillis()
        atMem[key]?.let { (at, v) -> if (!force && now - at < AT_TTL_MS) return v }
        val html = withContext(Dispatchers.IO) {
            val req = Request.Builder().url("https://myanimelist.net/anime/$malId").header("User-Agent", SourceHttp.UA).header("Accept", "text/html").build()
            try {
                http.newCall(req).execute().use { r ->
                    if (!r.isSuccessful) throw ApiError("MyAnimeList: HTTP ${r.code}" + if (r.code == 429) " (Rate limit)" else "", r.code)
                    r.body?.string().orEmpty()
                }
            } catch (e: IOException) { throw ApiError("MyAnimeList: " + describe(e)) }
        }
        val list = AnimeExtrasLogic.parseMalThemes(html)
        atMem[key] = now to list
        return list
    }

    // ------------------------------------------------------------------------------------------------------ iTunes Search (cover album + cuplikan)
    private const val APP_UA = "NinoNime/1.0 (Android)"
    private val metaMem = HashMap<String, ThemeMeta?>()
    private val metaGate = Mutex()
    private var metaLastAt = 0L

    /**
     * Cover album kotak 300x300 dan cuplikan 30 dtk resmi dari iTunes Search API (publik, tanpa kunci) untuk satu lagu. null = tidak cocok / tidak
     * terjangkau (tidak melempar). Hasil cocok & tidak-cocok di-cache di memori; kegagalan jaringan tidak di-cache. Antrean ≥450 ms (batas ±20/menit).
     */
    suspend fun themeMeta(title: String, artist: String): ThemeMeta? {
        val key = AnimeExtrasLogic.songQuery(title).lowercase() + "|" + artist.lowercase()
        if (metaMem.containsKey(key)) return metaMem[key]
        return metaGate.withLock {
            if (metaMem.containsKey(key)) return@withLock metaMem[key]
            val tries = listOfNotNull(
                AnimeExtrasLogic.songQuery(title) to "",
                AnimeExtrasLogic.songNative(title)?.let { it to "JP" },                // judul asli Jepang → toko Jepang
            ).filter { it.first.isNotEmpty() }
            var found: ThemeMeta? = null
            var networkOk = false
            for ((q, country) in tries) {
                val wait = metaLastAt + 450 - System.currentTimeMillis(); if (wait > 0) delay(wait)
                metaLastAt = System.currentTimeMillis()
                val url = "https://itunes.apple.com/search".toHttpUrl().newBuilder()
                    .addQueryParameter("term", "$q ${AnimeExtrasLogic.performer(artist)}".trim()).addQueryParameter("media", "music").addQueryParameter("entity", "song")
                    .addQueryParameter("limit", "8").apply { if (country.isNotEmpty()) addQueryParameter("country", country) }.build()
                val root = try {
                    withContext(Dispatchers.IO) {
                        http.newCall(Request.Builder().url(url).header("Accept", "application/json").build()).execute().use { r ->
                            if (!r.isSuccessful) null else Supa.json.parseToJsonElement(r.body?.string().orEmpty()) as? JsonObject
                        }
                    }
                } catch (e: Exception) { if (e is kotlin.coroutines.cancellation.CancellationException) throw e; null }
                if (root != null) networkOk = true
                found = root?.let { AnimeExtrasLogic.parseItunes(it, title, artist) }
                if (found != null) break
            }
            if (found != null || networkOk) metaMem[key] = found
            found
        }
    }
}
