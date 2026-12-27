package com.ninonime.app.data.source.drama

import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimePage
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SRC_DRAMA
import com.ninonime.app.data.source.ContentDetail
import com.ninonime.app.data.source.GenreLogic
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceHttp.textCapped
import com.ninonime.app.data.source.VideoAudio
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.app.data.source.stableId
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody

/**
 * Klien MovieBox (`officialmoviebox.com`) — sumber stream PRIORITAS untuk Drama, dengan IDLIX sebagai cadangan.
 * Tidak menyentuh katalog: Beranda/Hub/genre tetap dari IDLIX; MovieBox hanya dipakai saat memutar episode dan untuk hasil
 * pencarian tambahan (kartu ber-`sourceKey` [KEY_PREFIX]…).
 *
 * Alur tiap episode: cari judul → cocokkan (judul + tahun, [MovieBoxMatch]) → detail → play → saring MP4/HLS.
 * Play memakai `/subject/play/v2` (wajib sejak Desember 2026): sesi ECDH + header `X-Play-*` bertanda tangan HMAC dan
 * `data` balasan terenkripsi AES-GCM, lihat [MovieBoxPlay]. Header lain: `Referer` halaman tonton + `User-Agent`;
 * MP4 membawa `?sign=` dari server, HLS (bila ada) membawa `X-MB-Token` (isi `signCookie`).
 * Tidak ada verifikasi Cloudflare/Turnstile.
 *
 * Semua panggilan katalog memakai token tamu dari header `x-user` (di-cache ±45 menit, diminta ulang saat sesi ditolak).
 * Hasil play di-cache 10 menit (URL bertanda tangan), detail 12 jam, hasil kosong 5 menit.
 */
internal object MovieBoxFetch {
    /** Awalan `Anime.sourceKey` untuk judul yang HANYA ada di MovieBox. */
    const val KEY_PREFIX = "mb:"

    /** Nama server yang tampil di pemutar; semua varian resolusi digabung jadi satu baris ini. */
    const val SERVER_NAME = "NinoNime 1"

    // Domain dari Remote Config (`moviebox_api_url`, `moviebox_base_url`); bawaan di kode bila kosong / tidak valid.
    private const val DEFAULT_API = "https://h5-api.aoneroom.com/wefeed-h5api-bff"
    const val DEFAULT_WEB = "https://officialmoviebox.com"
    private val API: String get() = com.ninonime.app.data.config.RemoteConfig.getUrl("moviebox_api_url", DEFAULT_API)
    private val WEB: String get() = com.ninonime.app.data.config.RemoteConfig.getUrl("moviebox_base_url", DEFAULT_WEB)
    private val HOST: String get() = WEB.removePrefix("https://").substringBefore('/')
    private val HOME: String get() = "$API/home?host=$HOST"

    private val json = Json { ignoreUnknownKeys = true; isLenient = true }

    // ------------------------------------------------------------------------------------------------ header & token
    private fun baseHeaders(referer: String = "$WEB/"): MutableMap<String, String> = mutableMapOf(
        "Accept" to "application/json, text/plain, */*",
        "User-Agent" to SourceHttp.UA,
        "X-Client-Info" to """{"timezone":"Asia/Jakarta"}""",
        "X-Request-Lang" to "en",
        "Referer" to referer,
    )

    private val tokenLock = Mutex()
    @Volatile private var token: String? = null
    @Volatile private var tokenAt = 0L
    private const val TOKEN_TTL_MS = 45 * 60 * 1000L

    /** Token tamu dari header `x-user`; [force] memaksa permintaan baru (sesi lama ditolak). */
    private suspend fun token(force: Boolean = false): String? = tokenLock.withLock {
        val now = System.currentTimeMillis()
        if (!force && token != null && now - tokenAt < TOKEN_TTL_MS) return token
        val fresh = withTimeoutOrNull(8_000) {
            runCatching {
                val req = Request.Builder().url(HOME).apply { baseHeaders().forEach { (k, v) -> header(k, v) } }.build()
                SourceHttp.await(SourceHttp.client.newCall(req)) { r ->
                    if (!r.isSuccessful) return@await null
                    val raw = r.header("x-user") ?: return@await null
                    (json.parseToJsonElement(raw) as? JsonObject)?.str("token")
                }
            }.getOrNull()
        }
        if (!fresh.isNullOrBlank()) {
            token = fresh
            tokenAt = System.currentTimeMillis()
        }
        return token
    }

    /** Satu permintaan; balasan non-2xx TIDAK dibuang (isi JSON-nya memuat `reason`). Pasangan (kode HTTP, JSON?) atau null bila jaringan gagal. */
    private suspend fun callRaw(
        path: String, auth: Boolean, post: String? = null, referer: String = "$WEB/",
        extra: Map<String, String> = emptyMap(),
    ): Pair<Int, JsonObject?>? {
        val t = if (auth) token() else null
        val headers = baseHeaders(referer)
        if (!t.isNullOrBlank()) headers["Authorization"] = "Bearer $t"
        headers.putAll(extra)
        val req = Request.Builder().url(if (path.startsWith("http", true)) path else API + path).apply {
            headers.forEach { (k, v) -> header(k, v) }
            if (post != null) post(post.toRequestBody("application/json; charset=utf-8".toMediaType()))
        }.build()
        val (http, raw) = runCatching {
            SourceHttp.await(SourceHttp.client.newCall(req)) { r -> r.code to runCatching { r.textCapped() }.getOrDefault("") }
        }.getOrNull() ?: return null
        return http to runCatching { json.parseToJsonElement(raw) as? JsonObject }.getOrNull()
    }

    private suspend fun call(
        path: String, auth: Boolean, post: String? = null, referer: String = "$WEB/",
        extra: Map<String, String> = emptyMap(),
    ): JsonObject? = callRaw(path, auth, post, referer, extra)?.takeIf { it.first in 200..299 }?.second

    /** Panggilan katalog ber-token; sesi ditolak (`code != 0`/kosong) → token baru, coba sekali lagi. */
    private suspend fun api(path: String, post: String? = null): JsonObject? {
        val first = call(path, auth = true, post = post)?.takeIf { it.int("code") == 0 }
        if (first != null) return first
        token(force = true)
        return call(path, auth = true, post = post)?.takeIf { it.int("code") == 0 }
    }

    // ------------------------------------------------------------------------------------------------ kunci play v2
    private val playLock = Mutex()
    @Volatile private var playKeys: MovieBoxPlay.Keys? = null
    /** Alasan langkah play/negosiasi terakhir yang gagal (null = tidak ada galat; hasil kosong murni "tak ada resource"). */
    @Volatile private var issue: String? = null
    @Volatile private var negotiateIssue: String? = null

    /** Kunci sesi play v2 (negoisasi ECDH sekali tiap ±30 menit); null bila server tidak bisa dihubungi. */
    private suspend fun keys(force: Boolean = false): MovieBoxPlay.Keys? = playLock.withLock {
        val cur = playKeys
        if (!force && cur != null && cur.valid()) return@withLock cur
        val fresh = negotiate()
        playKeys = fresh
        fresh
    }

    /** Minta sesi kripto: kirim kunci publik ECDH, terima kunci server + turunkan kunci AES/HMAC. */
    private suspend fun negotiate(): MovieBoxPlay.Keys? {
        negotiateIssue = null
        val out = withTimeoutOrNull(8_000) {
            runCatching {
                val (pair, publicKey) = MovieBoxPlay.clientKey()
                val body = buildJsonObject {
                    put("v", MovieBoxPlay.VERSION); put("client_public_key", publicKey)
                }.toString()
                val raw = callRaw("/play/crypto/session", auth = false, post = body)
                if (raw == null) { negotiateIssue = "Sesi kripto: tidak ada respons dari server"; return@runCatching null }
                val root = raw.second
                if (raw.first !in 200..299 || root == null || root.int("code") != 0) {
                    negotiateIssue = MovieBoxPlay.failText("Sesi kripto ditolak", raw.first, root?.str("reason") ?: root?.str("message"))
                    return@runCatching null
                }
                val site = HOST
                // server boleh meminta mode tanpa tanda tangan (mis. saat kripto dianggap tidak tersedia)
                if (root.str("mode") == "plaintext") {
                    return@runCatching MovieBoxPlay.Keys("", site, ByteArray(0), ByteArray(0), Long.MAX_VALUE, 0L, plaintext = true)
                }
                val crypto = root.obj("crypto")
                val kid = crypto?.str("kid")
                val expires = crypto?.str("expires_at")?.toLongOrNull()
                val serverTime = crypto?.str("server_time")?.toLongOrNull()
                if (crypto == null || kid == null || expires == null || serverTime == null) {
                    negotiateIssue = "Sesi kripto: format balasan server berubah"; return@runCatching null
                }
                val salt = MovieBoxPlay.unb64u(crypto.str("salt").orEmpty())
                val serverKey = MovieBoxPlay.unb64u(crypto.str("server_public_key").orEmpty())
                MovieBoxPlay.derive(pair, serverKey, kid, salt, crypto.str("site") ?: site, expires, serverTime)
                    ?: run { negotiateIssue = "Sesi kripto: kunci server tidak dikenali"; null }
            }.getOrElse { negotiateIssue = "Sesi kripto: balasan server tak terbaca"; null }
        }
        if (out == null && negotiateIssue == null) negotiateIssue = "Sesi kripto: waktu habis"
        return out
    }

    /**
     * `data` play untuk satu (season, episode). MovieBox memindahkan play ke `/subject/play/v2` yang mewajibkan header
     * `X-Play-*` bertanda tangan dan membalas `data` terenkripsi AES-GCM; endpoint lama `/subject/play` kini selalu
     * `403 PLAY_V2_REQUIRED` (karena itu server sempat tampak mati dan semua judul jatuh ke IDLIX).
     *
     * Kunci sesi basi/ditolak → negosiasi ulang dan coba sekali lagi. null = tak bisa diputar.
     */
    private suspend fun playData(o: Owned, se: Int, ep: Int, watch: String): JsonObject? {
        val query = "subjectId=${enc(o.sid)}&se=$se&ep=$ep&detailPath=${enc(o.path)}&streamSignType=1"
        // host API dulu (sama dengan crypto/session & katalog), lalu host web sebagai cadangan; tanda tangan hanya memakai query
        val targets = listOf(
            "api" to MovieBoxPlay.playUrl(API, query),
            "web" to MovieBoxPlay.playUrl("$WEB/wefeed-h5api-bff", query),
        )
        val notes = ArrayList<String>()
        for ((label, url) in targets) {
            val (data, abort) = playVia(label, url, watch, notes)
            if (data != null) return data
            if (abort) return null
        }
        issue = MovieBoxPlay.joinIssues(notes)
        return null
    }

    /**
     * Satu host play. @return (data, batalkan). batalkan = true bila galatnya bukan soal host (mis. sesi kripto tak terbentuk),
     * sehingga host lain tak perlu dicoba; [notes] ditambah alasan penolakan host ini.
     */
    private suspend fun playVia(label: String, url: String, watch: String, notes: MutableList<String>): Pair<JsonObject?, Boolean> {
        // host web menerima permintaan lintas-host dari browser: sertakan Origin & Accept-Language seperti klien web asli
        val extraBase = HashMap<String, String>()
        extraBase["Accept"] = MovieBoxPlay.PLAY_ACCEPT
        MovieBoxPlay.tokenCookie(token())?.let { extraBase["Cookie"] = it }
        extraBase["X-Play-Fingerprint"] = MovieBoxPlay.fingerprint(watch)      // url di dalamnya = Referer (halaman tonton)
        if (label == "web") { extraBase["Origin"] = WEB; extraBase["Accept-Language"] = "en-US,en;q=0.9,id;q=0.8" }
        repeat(2) { attempt ->
            val session = keys(force = attempt > 0)
            if (session == null) { issue = negotiateIssue ?: "Sesi kripto gagal"; return null to true }
            val signed = runCatching { MovieBoxPlay.sign(session, url) }.getOrElse { issue = "Tanda tangan play gagal dibuat"; return null to true }
            val raw = callRaw(url, auth = false, referer = watch, extra = extraBase + signed?.first.orEmpty())
            if (raw == null) { notes += "$label: tidak ada respons"; return null to false }
            val (http, root) = raw
            // balasan galat membawa JSON dengan `reason` walau HTTP-nya 4xx: baca dulu, jangan dianggap "kosong"
            if (root == null || http !in 200..299 || root.int("code") != 0) {
                val reason = root?.str("reason") ?: root?.str("message")
                if (attempt == 0 && MovieBoxPlay.isStaleKey(reason)) return@repeat
                notes += label + ": " + MovieBoxPlay.detail(http, reason).ifEmpty { "ditolak" }
                return null to false
            }
            val data = root.obj("data")
            if (data == null) { notes += "$label: balasan tanpa data"; return null to false }
            if (session.plaintext) return data to false
            MovieBoxPlay.decrypt(session, data, signed?.second.orEmpty())?.let { return it to false }
            playKeys = null
            notes += "$label: gagal didekripsi (protokol kripto berubah?)"
        }
        return null to false
    }

    // ------------------------------------------------------------------------------------------------ katalog: cari & detail
    private val details = GenreLogic.TtlLru<String, CachedDetail>(32, 12 * 60 * 60 * 1000L)
    private val streamsCache = GenreLogic.TtlLru<String, List<VideoStream>>(32, 10 * 60 * 1000L)
    private val negative = GenreLogic.TtlLru<String, Unit>(64, 5 * 60 * 1000L)

    private data class MbDub(
        val label: String, val language: String, val detailPath: String, val subjectId: String,
        val original: Boolean, val subtitle: Boolean = false,
    )
    private data class CachedDetail(val detail: ContentDetail, val seasons: List<MbSeason>, val dubs: List<MbDub>, val sid: String)

    /**
     * Cari judul di MovieBox. [subjectType] 0 = semua.
     * @return halaman kartu ber-`sourceKey` `mb:<detailPath>`; `next` = masih ada halaman berikutnya.
     */
    suspend fun searchPage(query: String, page: Int): AnimePage {
        val q = query.trim()
        if (q.isEmpty()) return AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val body = buildJsonObject {
            put("keyword", q); put("page", p); put("perPage", 24); put("subjectType", 0)
        }.toString()
        val items = (api("/subject/search", body)?.obj("data")?.arr("items") ?: emptyList())
            .mapNotNull { it as? JsonObject }
            .mapNotNull { card(it) }
        return AnimePage(items, items.size >= 24)
    }

    suspend fun detail(detailPath: String): ContentDetail = cached(detailPath).detail

    private val curatedCache = GenreLogic.TtlLru<String, List<Anime>>(8, 30 * 60 * 1000L)

    /**
     * Katalog MovieBox per negara asal, fallback saat filter negara sumber utama kosong. MovieBox tidak punya halaman negara
     * yang bersih: `/subject/filter` mencampur film unggahan, musik, dan olahraga, sedangkan bagian kurasi "Trending <negara>"
     * ada di `/tab-operating`. Halaman 1 = kurasi negara itu lebih dulu, lalu daftar berperingkat; halaman berikutnya urut
     * peringkat (stabil) supaya paginasi tidak melompat-lompat.
     *
     * @param code kode ISO-2 (mis. "ID"); kode tanpa nama MovieBox → halaman kosong.
     * @param page nomor halaman mulai 1.
     */
    suspend fun countryPage(code: String, page: Int): AnimePage = withContext(Dispatchers.IO) {
        val name = DramaCountries.movieBoxName(code) ?: return@withContext AnimePage(emptyList(), false)
        val p = page.coerceAtLeast(1)
        val out = ArrayList<Anime>()
        val seen = HashSet<String>()
        fun add(list: List<Anime>) {
            list.forEach { a ->
                val k = MovieBoxMatch.norm(a.title)
                if (k.isEmpty() || seen.add(k)) out += a
            }
        }
        if (p == 1) add(curatedFor(name))
        val body = buildJsonObject {
            put("page", p); put("perPage", 50); put("classify", "All"); put("country", name)
            put("genre", "All"); put("sort", "Rating"); put("year", "All"); put("tabId", 2)
        }.toString()
        // JSON /tab-operating cukup besar; parsing & parsing filter di IO supaya tidak membebani utas utama
        val data = api("/subject/filter", body)?.obj("data") ?: return@withContext AnimePage(out, false)
        // hanya film (subjectType 1) & seri (2) dengan negara yang benar-benar cocok; musik/olahraga/dub/18+ dibuang
        val cards = (data.arr("items") ?: emptyList()).mapNotNull { it as? JsonObject }
            .filter { it.str("countryName").equals(name, true) && (it.int("subjectType") ?: 0) in 1..2 && it.bool("isPornographic") != true }
            .mapNotNull { card(it) }
            .let { list -> MovieBoxMatch.cleanIndices(list.map { it.title }).map { list[it] } }
        add(cards)
        AnimePage(out, data.obj("pager")?.bool("hasMore") == true)
    }

    /** Kartu kurasi MovieBox untuk satu negara ("Trending <negara>", "Indonesian Horror", dll.), di-cache 30 menit. */
    private suspend fun curatedFor(name: String): List<Anime> {
        curatedCache.get(name)?.let { return it }
        val data = api("/tab-operating?tabId=2&host=$HOST")?.obj("data") ?: return emptyList()
        val cards = (data.arr("operatingList") ?: emptyList()).mapNotNull { it as? JsonObject }
            .flatMap { s -> (s.arr("subjects") ?: emptyList()).mapNotNull { e -> e as? JsonObject } }
            .filter { it.str("countryName").equals(name, true) && (it.int("subjectType") ?: 0) in 1..2 && it.bool("isPornographic") != true }
            .mapNotNull { card(it) }
            .let { list -> MovieBoxMatch.cleanIndices(list.map { it.title }).map { list[it] } }
        if (cards.isNotEmpty()) curatedCache.put(name, cards)
        return cards
    }

    private suspend fun cached(detailPath: String): CachedDetail {
        details.get(detailPath)?.let { return it }
        val data = api("/detail?detailPath=${enc(detailPath)}")?.obj("data") ?: throw ApiError("Detail MovieBox tidak bisa dibaca.")
        val subject = data.obj("subject") ?: throw ApiError("Judul MovieBox tidak ditemukan.")
        val sid = subject.str("subjectId") ?: throw ApiError("Judul MovieBox tidak lengkap.")
        val anime = card(subject)?.copy(sourceKey = KEY_PREFIX + detailPath) ?: throw ApiError("Judul MovieBox tidak lengkap.")
        val movie = anime.type == "Movie"
        val seasons = (data.obj("resource")?.arr("seasons") ?: emptyList())
            .mapNotNull { it as? JsonObject }
            .mapNotNull { o -> o.int("se")?.let { se -> MbSeason(se, o.int("maxEp") ?: 0) } }
            .filter { it.maxEp > 0 }
        val episodes = if (movie) {
            listOf(EpInfo(1, anime.title, "", false, "mbmovie|$detailPath|$sid", season = 0, no = 1))
        } else {
            seasons.flatMap { s ->
                (1..minOf(s.maxEp, 500)).map { n ->
                    DramaParse.episode(s.se, n, "Episode $n", "", "mbep|$detailPath|$sid|${s.se}|$n")
                }
            }
        }
        val cached = CachedDetail(ContentDetail(anime, episodes), seasons, dubs(subject), sid)
        details.put(detailPath, cached)
        return cached
    }

    private fun dubs(subject: JsonObject): List<MbDub> = (subject["dubs"] as? JsonArray).orEmpty().mapNotNull { el ->
        val o = el as? JsonObject ?: return@mapNotNull null
        val sid = o.str("subjectId") ?: return@mapNotNull null
        val dp = o.str("detailPath") ?: return@mapNotNull null
        MbDub(
            o.str("lanName") ?: o.str("lanCode") ?: "Audio", o.str("lanCode").orEmpty(), dp, sid,
            o.bool("original") == true, o.int("type") == 1,
        )
    }

    private fun card(o: JsonObject): Anime? {
        val dp = o.str("detailPath") ?: return null
        val rawTitle = o.str("title") ?: return null
        val title = rawTitle.trim()
        if (title.isEmpty()) return null
        val movie = o.int("subjectType") == 1
        val cover = (o["cover"] as? JsonObject)?.str("url").orEmpty()
        val genres = o.str("genre")?.split(',')?.map { it.trim() }?.filter { it.isNotEmpty() }.orEmpty()
        return Anime(
            id = stableId(DramaConfig.ID_OFFSET, KEY_PREFIX + dp), title = title, alt = altTitle(title), cover = cover,
            score = o.str("imdbRatingValue")?.toDoubleOrNull(), eps = if (movie) 1 else null,
            status = "Finished Airing", type = if (movie) "Movie" else "Series", year = o.str("releaseDate")?.take(4)?.toIntOrNull(),
            genres = genres, synopsis = o.str("description").orEmpty(),
            category = ContentCategory.DRAMA, sourceId = SRC_DRAMA, sourceKey = KEY_PREFIX + dp,
        )
    }

    private val TAG_RE = Regex("""\s*[\[(][^\])]*[\])]\s*""")
    private fun altTitle(title: String): String =
        TAG_RE.replace(title, " ").replace(Regex("\\s+"), " ").trim().ifBlank { title }

    // ------------------------------------------------------------------------------------------------ stream
    private data class Owned(
        val parentPath: String, val parentSid: String, val path: String, val sid: String,
        val season: Int, val no: Int, val movie: Boolean, val viaAudio: Boolean = false,
    )

    private fun ownedOf(key: String): Owned? {
        val p = key.split('|')
        return when (p.getOrNull(0)) {
            "mbmovie" -> {
                val dp = p.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
                val sid = p.getOrNull(2)?.takeIf { it.isNotBlank() } ?: return null
                Owned(dp, sid, dp, sid, 0, 0, true)
            }
            "mbep" -> {
                val dp = p.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
                val sid = p.getOrNull(2)?.takeIf { it.isNotBlank() } ?: return null
                val se = p.getOrNull(3)?.toIntOrNull() ?: return null
                val no = p.getOrNull(4)?.toIntOrNull() ?: return null
                Owned(dp, sid, dp, sid, se, no, false)
            }
            "mbaudio" -> {
                val parentPath = p.getOrNull(1)?.takeIf { it.isNotBlank() } ?: return null
                val parentSid = p.getOrNull(2)?.takeIf { it.isNotBlank() } ?: return null
                val dp = p.getOrNull(3)?.takeIf { it.isNotBlank() } ?: return null
                val sid = p.getOrNull(4)?.takeIf { it.isNotBlank() } ?: return null
                val se = p.getOrNull(5)?.toIntOrNull() ?: return null
                val no = p.getOrNull(6)?.toIntOrNull() ?: return null
                Owned(parentPath, parentSid, dp, sid, se, no, p.getOrNull(7) == "1", viaAudio = true)
            }
            else -> null
        }
    }

    /** Judul/tahun/jenis sebuah kunci MovieBox untuk pencarian cadangan IDLIX. */
    suspend fun metaOf(key: String): DramaTitles.Meta? {
        val o = ownedOf(key) ?: return null
        val d = runCatching { cached(o.parentPath) }.getOrNull()?.detail ?: return null
        return DramaTitles.Meta(d.anime.title, d.anime.year, o.movie)
    }

    /**
     * Stream satu kunci MovieBox. Kosong = tak ada resource/VIP/episode di luar jangkauan; pemanggil lalu memakai IDLIX.
     * Urutan: MP4 resolusi tinggi → rendah (h264 diutamakan), lalu HLS sebagai cadangan.
     */
    suspend fun streamsFor(key: String): List<VideoStream> {
        val o = ownedOf(key) ?: return emptyList()
        streamsCache.get(key)?.let { return it }
        if (negative.get(key) != null) return emptyList()
        val info = runCatching { cached(o.parentPath) }.getOrNull() ?: return emptyList()
        val pair = pairOf(o, info)
        if (pair == null) {
            negative.put(key, Unit)
            return emptyList()
        }
        issue = null
        val out = play(o.copy(season = pair.first, no = pair.second), info)
        // galat jaringan/kripto/penolakan server BUKAN "tak ada resource": jangan di-cache negatif, dan sampaikan alasannya
        if (out.isEmpty()) {
            val why = issue
            if (why == null) negative.put(key, Unit) else throw ApiError("MovieBox: $why")
        } else streamsCache.put(key, out)
        return out
    }

    /**
     * Coba MovieBox untuk episode ber-kunci IDLIX memakai judul yang diketahui ([meta] dari [DramaTitles]).
     * @return daftar stream, atau kosong bila tak ada judul yang cocok/episode tak tersedia.
     */
    suspend fun streamsForIdlix(episodeKey: String, meta: DramaTitles.Meta?): List<VideoStream> {
        if (meta == null) return emptyList()
        val parts = episodeKey.split('|')
        val movie = parts.getOrNull(0) == "movie"
        return streamsByTitle("idlix:$episodeKey", meta, movie, parts.getOrNull(2)?.toIntOrNull() ?: 0, parts.getOrNull(3)?.toIntOrNull() ?: 1, strict = false)
    }

    /**
     * MovieBox untuk judul yang dibuka dari sumber lain (Tap2Play, KissKH, VIP, BlurayUFR). Pencocokannya ketat ([MovieBoxMatch.strict])
     * karena hasilnya menjadi server pertama; ragu = kosong, dan server sumber asalnya yang dipakai.
     */
    suspend fun streamsForRef(ref: DramaBackupRef): List<VideoStream> {
        val r = ref.seasoned()
        val ck = "ref:${MovieBoxMatch.norm(r.title)}|${r.year ?: 0}|${r.movie}|${r.season}|${r.no}"
        return streamsByTitle(ck, DramaTitles.Meta(r.title, r.year, r.movie), r.movie, r.season, r.no, strict = true)
    }

    private suspend fun streamsByTitle(ck: String, meta: DramaTitles.Meta, movie: Boolean, season: Int, no: Int, strict: Boolean): List<VideoStream> {
        streamsCache.get(ck)?.let { return it }
        if (negative.get(ck) != null) return emptyList()

        val body = buildJsonObject {
            put("keyword", meta.title); put("page", 1); put("perPage", 20); put("subjectType", if (movie) 1 else 0)
        }.toString()
        val candidates = (api("/subject/search", body)?.obj("data")?.arr("items") ?: emptyList())
            .mapNotNull { it as? JsonObject }
            .mapNotNull { o ->
                val dp = o.str("detailPath") ?: return@mapNotNull null
                val title = o.str("title") ?: return@mapNotNull null
                MbCandidate(title, dp, o.str("releaseDate")?.take(4)?.toIntOrNull(), o.int("subjectType") == 1, o.bool("hasResource") == true)
            }
        issue = null
        val ranked = candidates.filter { !strict || MovieBoxMatch.strict(it, meta.title, meta.year, movie) }
            .mapNotNull { c -> MovieBoxMatch.score(c, meta.title, "", meta.year, movie).takeIf { it > 0 }?.let { it to c } }
            .sortedByDescending { it.first }
        // entri cari bisa "hasResource" tapi play kosong (belum diunggah): coba beberapa kandidat teratas, bukan menyerah
        for ((_, hit) in ranked.take(4)) {
            val info = runCatching { cached(hit.detailPath) }.getOrNull() ?: continue
            // MovieBox kadang menyimpan film/unggahan satu berkas tanpa grid episode (seasons kosong) walau IDLIX menyebutnya seri
            if (strict && !movie && info.seasons.isEmpty()) continue      // satu berkas tanpa daftar episode: tidak pasti episode yang diminta
            val movieLike = movie || info.seasons.isEmpty()
            val pair = MovieBoxMatch.episodeOf(info.seasons, season, no, movieLike) ?: continue
            val owned = Owned(hit.detailPath, info.sid, hit.detailPath, info.sid, pair.first, pair.second, movieLike)
            val out = withTimeoutOrNull(6_000) { runCatching { play(owned, info) }.getOrNull() }.orEmpty()
            if (out.isNotEmpty()) {
                streamsCache.put(ck, out)
                return out
            }
        }
        if (issue == null) negative.put(ck, Unit)      // galat sementara (jaringan/kripto) tidak boleh mengunci episode 5 menit
        return emptyList()
    }

    private suspend fun play(o: Owned, info: CachedDetail): List<VideoStream> {
        // entri katalog bisa berupa versi dub (mis. "[Indonesian]"): stream bawaan diambil dari audio original di dubs[];
        // bila subject original ternyata kosong, ulangi dengan subject/path yang benar-benar diklik pengguna.
        val src = originalEntry(o, info) ?: o
        playOnce(src, info)?.let { return it }
        if (src != o) playOnce(o, info)?.let { return it }
        return emptyList()
    }

    /**
     * Satu subject MovieBox: coba pasangan (season, episode) berurutan sampai ada stream. MovieBox tidak konsisten menaruh
     * film di `se=0&ep=0` atau `se=1&ep=1` (pasangan yang salah → `hasResource=false` walau di web bisa diputar).
     */
    private suspend fun playOnce(o: Owned, info: CachedDetail): List<VideoStream>? {
        for ((se, ep) in playPairs(o, info)) {
            val at = o.copy(season = se, no = ep)
            val watch = watchUrl(at)
            val data = playData(at, se, ep, watch) ?: continue
            if (data.bool("hasResource") != true || data.bool("vipLocked") == true || data.bool("limited") == true) continue

            // satu server untuk semua resolusi: MP4 per resolusi jadi varian, HLS hanya menambah yang lebih tinggi dari MP4 tertinggi,
            // DASH hanya dipakai bila keduanya tidak ada
            val mp4 = media(data.arr("streams"), watch, isHls = false)
            val hls = media(data.arr("hls"), watch, isHls = true)
            val variants = MovieBoxMatch.withHigher(mp4, hls) { it.height }.ifEmpty { media(data.arr("dash"), watch, isHls = false) }
            val top = variants.firstOrNull() ?: continue

            val captions = caption(
                data.arr("streams")?.firstOrNull { (it as? JsonObject)?.str("id") != null }
                    ?: data.arr("hls")?.firstOrNull() ?: data.arr("dash")?.firstOrNull(),
                at, watch,
            )
            return listOf(
                VideoStream(
                    serverName = SERVER_NAME, quality = top.quality, url = top.url, headers = top.headers,
                    isEmbed = false, isHls = top.isHls, subtitles = captions, audios = audioOptions(at, info), variants = variants,
                ),
            )
        }
        return null
    }

    /**
     * Pasangan (season, episode) yang dicoba: yang diminta lebih dulu, lalu `0/0` dan `1/1` untuk konten film atau unggahan
     * satu berkas (tanpa grid episode). Seri memakai pasangan yang diminta saja supaya tidak memutar episode lain.
     */
    private fun playPairs(o: Owned, info: CachedDetail): List<Pair<Int, Int>> =
        if (o.movie || info.seasons.isEmpty()) listOf(o.season to o.no, 0 to 0, 1 to 1).distinct()
        else listOf(o.season to o.no)

    /** Pasangan valid untuk entri ini; konten tanpa grid episode (film/unggahan satu berkas) selalu `0/0`. */
    private fun pairOf(o: Owned, info: CachedDetail): Pair<Int, Int>? =
        MovieBoxMatch.episodeOf(info.seasons, o.season, o.no, o.movie || info.seasons.isEmpty())

    /**
     * Bila entri yang dibuka bukan audio original (mis. judul "[Indonesian]"), pakai subject/path entri `original == true`
     * di `dubs[]` sebagai stream bawaan. Hanya untuk entri langsung ([Owned.viaAudio] = false); pilihan dari lembar Audio
     * (kunci `mbaudio`) tidak boleh dipaksa kembali ke original.
     */
    private fun originalEntry(o: Owned, info: CachedDetail): Owned? {
        if (o.viaAudio) return null
        val orig = info.dubs.firstOrNull { it.original && !it.subtitle } ?: return null
        if (orig.subjectId == o.sid) return null
        return o.copy(path = orig.detailPath, sid = orig.subjectId)
    }

    /**
     * Varian resolusi dari `streams[]`/`hls[]`/`dash[]`: satu entri per resolusi (h264 diutamakan), maksimal 4, tertinggi
     * dulu. `resolutions` pada DASH berupa daftar ("1080,720,480") → dipakai angka terbesar. Entri pertama = bawaan.
     */
    private fun media(arr: List<kotlinx.serialization.json.JsonElement>?, watch: String, isHls: Boolean): List<VideoVariant> {
        val rows = (arr ?: return emptyList()).mapNotNull { it as? JsonObject }
            .filter { it.bool("vipLocked") != true }
            .mapNotNull { o ->
                val url = o.str("url")?.let(::streamUrl) ?: return@mapNotNull null
                val res = MovieBoxMatch.topRes(o.str("resolutions"))
                Triple(o, url, res)
            }
            .groupBy { it.third }
            .mapNotNull { (res, same) -> (same.firstOrNull { it.first.str("codecName") != "hevc" } ?: same.first()) to res }
            .sortedByDescending { it.second }
            .take(4)
        return rows.map { (row, res) ->
            val headers = buildMap {
                putAll(baseHeaders(watch))
                put("Accept", "*/*")
                put("Accept-Language", "en-US,en;q=0.9,id;q=0.8")
                put("Origin", WEB)
                val tokenValue = row.first.str("signCookie")
                if (!tokenValue.isNullOrBlank()) put(row.first.str("signHeaderKey") ?: "X-MB-Token", tokenValue)
            }
            VideoVariant(
                quality = if (res > 0) "${res}p" else "Auto", height = res,
                url = row.second, isHls = isHls, headers = headers,
            )
        }
    }

    /** URL stream dari API: `https://…`, atau protokol relatif `//host/…` (dipakai unggahan user) → https. */
    private fun streamUrl(raw: String): String? {
        val u = raw.trim()
        return when {
            u.startsWith("https://", true) -> u
            u.startsWith("//") -> "https:$u"
            u.startsWith("http://", true) -> u
            else -> null
        }
    }

    private fun watchUrl(o: Owned): String =
        "$WEB/movies/${o.path}?id=${o.sid}&type=/movie/detail&detailSe=${o.season}&detailEp=${o.no}&lang=en"

    /**
     * Semua berkas subtitle dari `/subject/caption` (14 bahasa pada umumnya). Label bahasa memakai [formatLangLabel]
     * ("ukr" → "Ukraina"), kode bahasa dinormalkan ke 2 huruf untuk ExoPlayer; Indonesia (lalu Inggris) ditandai bawaan
     * dan diletakkan di atas.
     */
    private suspend fun caption(entry: kotlinx.serialization.json.JsonElement?, o: Owned, watch: String): List<VideoSubtitle> {
        val stream = entry as? JsonObject ?: return emptyList()
        val id = stream.str("id") ?: return emptyList()
        val format = stream.str("format") ?: "MP4"
        val raw = withTimeoutOrNull(6_000) {
            call("$API/subject/caption?format=${enc(format)}&id=${enc(id)}&subjectId=${enc(o.sid)}&detailPath=${enc(o.path)}", auth = true, referer = watch)
        } ?: return emptyList()
        val list = raw.obj("data")?.arr("captions") ?: return emptyList()
        val subs = list.mapNotNull { it as? JsonObject }.mapNotNull { c ->
            val url = c.str("url") ?: return@mapNotNull null
            val lang = lang2(c.str("lan").orEmpty())
            VideoSubtitle(formatLangLabel(c.str("lanName") ?: c.str("lan").orEmpty()), url, lang)
        }.distinctBy { it.url }
        if (subs.isEmpty()) return emptyList()
        val preferred = subs.firstOrNull { it.language == "id" } ?: subs.firstOrNull { it.language == "en" }
        val ordered = subs.sortedBy { s ->
            when (s.language) {
                "id" -> 0
                "en" -> 1
                else -> 2
            }
        }
        return ordered.map { if (it === preferred) it.copy(default = true) else it }
    }

    /** Kode bahasa 2 huruf dari kode MovieBox ("in_id" → "id", "eng" → "en"); kode lain dibiarkan apa adanya. */
    private fun lang2(raw: String): String {
        val t = raw.trim().lowercase().replace('_', '-').substringBefore('-')
        return when (t) {
            "in", "ind" -> "id"
            "eng" -> "en"
            "jpn", "jap" -> "ja"
            "kor" -> "ko"
            "zho", "chi", "chs", "cht" -> "zh"
            "spa" -> "es"
            "por" -> "pt"
            "fre", "fra" -> "fr"
            "ger", "deu" -> "de"
            "rus" -> "ru"
            "ara" -> "ar"
            "hin" -> "hi"
            "ben" -> "bn"
            "tha" -> "th"
            "vie" -> "vi"
            "may", "msa" -> "ms"
            "tur" -> "tr"
            "ita" -> "it"
            else -> t
        }
    }

    /**
     * Opsi audio dari `dubs[]`: entri Original selalu di urutan pertama, lalu dub bahasa lain (Indonesia, Inggris, Jepang, …).
     * Entri subtitle (`type = 1` atau label memuat "sub"/"subtitle") dibuang; label dub dirapikan lewat [formatLangLabel]
     * ("Hindi dub" → "India", kode mentah seperti "ukr" tidak pernah tampil).
     */
    private fun audioOptions(o: Owned, info: CachedDetail): List<VideoAudio> =
        info.dubs.asSequence()
            .filterNot { it.subtitle || isSubtitleLabel(it.label) }
            .sortedWith(compareByDescending<MbDub> { it.original }.thenBy { langRank(it.language) })
            .map { d -> VideoAudio(formatLangLabel(d.label, d.original), d.language, "mbaudio|${o.parentPath}|${o.parentSid}|${d.detailPath}|${d.subjectId}|${o.season}|${o.no}|${if (o.movie) 1 else 0}") }
            .toList()

    /** Entri dubs berlabel "… sub" adalah berkas subtitle, bukan sulih suara. */
    private fun isSubtitleLabel(label: String): Boolean {
        val l = label.lowercase()
        return "sub" in l || "subtitle" in l
    }

    /** Urutan audio selain Original: Indonesia → Inggris → Jepang → lainnya (urutan sumber dipertahankan). */
    private fun langRank(code: String): Int = when (code.trim().lowercase()) {
        "id", "in", "in_id" -> 0
        "en", "eng" -> 1
        "ja", "jpn" -> 2
        else -> 3
    }

    private fun enc(v: String): String = URLEncoder.encode(v, "UTF-8")

    // ------------------------------------------------------------------------------------------------ JSON helper
    private fun JsonObject.obj(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.arr(k: String): List<kotlinx.serialization.json.JsonElement>? = (this[k] as? JsonArray)?.toList()
    private fun JsonObject.int(k: String): Int? {
        val p = this[k] as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        return p.intOrNull ?: p.contentOrNull?.toIntOrNull()
    }
    private fun JsonObject.str(k: String): String? =
        (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.takeIf { it.isNotBlank() }
    private fun JsonObject.bool(k: String): Boolean? =
        (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull?.toBooleanStrictOrNull()
}
