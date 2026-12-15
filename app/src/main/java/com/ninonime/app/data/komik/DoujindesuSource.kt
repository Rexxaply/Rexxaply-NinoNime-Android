package com.ninonime.app.data.komik

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.Supa
import com.ninonime.app.data.config.RemoteConfig
import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import okhttp3.Request
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.net.URLEncoder
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Sumber konten 18+ khusus Ninokuu (Manga / Doujinshi / Manhwa) dari `https://doujin.desu.xxx/`.
 *
 * - Base URL fleksibel: dapat ditimpa dari `RemoteConfig` (`doujindesu_base_url`) tanpa hardcoded mati.
 * - Anti-hotlink: seluruh permintaan API, gambar Coil, dan unduhan chapter menyertakan `User-Agent` valid & `Referer: <baseUrl>/`.
 * - Isolasi 18+: `isAdult = true` & `category = ContentCategory.MATURE`; seluruh operasi menolak bekerja tanpa permintaan jaringan
 *   selama `MatureMode.show == false`. Tidak pernah tercampur ke Beranda, Pencarian, Favorit, Riwayat, atau Unduhan Ninokuu reguler.
 */
object DoujindesuSource {
    const val SOURCE_ID = "doujindesu"
    const val DEFAULT_BASE_URL = "https://doujin.desu.xxx"
    private const val APP_SECRET = "dfdf72051dbfdc7d76889ebd31324e74"
    private const val DEVICE_ID = "dev_ninokuu_18_android"

    val isAdult: Boolean = true
    val category: ContentCategory = ContentCategory.MATURE

    val baseUrl: String
        get() = RemoteConfig.doujindesuBaseUrl()

    val referer: String get() = "$baseUrl/"

    private fun requireAllowed() {
        if (!MatureMode.show) throw KomikError("Konten 18+ sedang dimatikan.")
    }

    private fun enc(s: String): String = URLEncoder.encode(s, "UTF-8").replace("+", "%20")

    private suspend fun apiGet(pathAndQuery: String): Pair<String, Int?> = withContext(Dispatchers.IO) {
        requireAllowed()
        val url = "$baseUrl/api$pathAndQuery"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", SourceHttp.UA)
            .header("Referer", referer)
            .header("Accept", "application/json")
            .header("X-App-Secret", APP_SECRET)
            .header("x-app-secret", APP_SECRET)
            .header("x-device-id", DEVICE_ID)
            .build()
        SourceHttp.client.newCall(req).execute().use { r ->
            val raw = r.body?.string().orEmpty()
            if (!r.isSuccessful) throw KomikError("Server 18+ menolak permintaan (HTTP ${r.code}).")
            val totalCount = r.header("x-total-count")?.toIntOrNull()
            val plain = DoujindesuParser.decodePayload(raw)
            plain to totalCount
        }
    }

    /** Daftar Doujinshi & Manga terbaru (Beranda: limit=15; See More: limit=24 + paginasi numerik). */
    suspend fun listDoujinshiManga(page: Int = 1, limit: Int = 24): DoujinPage {
        val p = page.coerceAtLeast(1)
        val offset = (p - 1) * limit
        val (json, total) = apiGet("/manga?type=doujinshi,manga&sort=latest_chapter&limit=$limit&offset=$offset&with_pagination=true")
        return DoujindesuParser.parseMangaList(json, p, limit, total)
    }

    /** Daftar Manhwa terbaru (Beranda: limit=15; See More: limit=24 + paginasi numerik). */
    suspend fun listManhwa(page: Int = 1, limit: Int = 24): DoujinPage {
        val p = page.coerceAtLeast(1)
        val offset = (p - 1) * limit
        val (json, total) = apiGet("/manga?type=manhwa&sort=latest_chapter&limit=$limit&offset=$offset&with_pagination=true")
        return DoujindesuParser.parseMangaList(json, p, limit, total)
    }

    /** Pencarian judul dan/atau filter genre 18+ (grid 3×8 = 24 item per halaman + paginasi numerik). */
    suspend fun search(query: String = "", genreSlug: String = "", page: Int = 1, limit: Int = 24): DoujinPage {
        val p = page.coerceAtLeast(1)
        val offset = (p - 1) * limit
        val params = ArrayList<String>()
        params += "sort=latest_chapter"
        params += "limit=$limit"
        params += "offset=$offset"
        params += "with_pagination=true"
        if (query.isNotBlank()) params += "search=${enc(query.trim())}"
        if (genreSlug.isNotBlank()) params += "genre=${enc(genreSlug.trim())}"
        val (json, total) = apiGet("/manga?${params.joinToString("&")}")
        return DoujindesuParser.parseMangaList(json, p, limit, total)
    }

    @Volatile private var genresCache: List<DoujinTaxTerm> = emptyList()
    @Volatile private var genresAt = 0L

    /** Daftar seluruh Genre 18+ (di-cache 30 menit di memori). */
    suspend fun genres(force: Boolean = false): List<DoujinTaxTerm> {
        requireAllowed()
        if (!force && genresCache.isNotEmpty() && System.currentTimeMillis() - genresAt < 30 * 60_000L) return genresCache
        val (json, _) = apiGet("/genres")
        return DoujindesuParser.parseGenres(json).also {
            genresCache = it
            genresAt = System.currentTimeMillis()
        }
    }

    /** Daftar entri pada indeks taksonomi (`authors`, `groups`, `series`, `characters`) dengan pencarian lokal/server. */
    suspend fun taxonomyIndex(taxonomy: String, query: String = "", page: Int = 1, limit: Int = 60): DoujinTaxPage {
        val tax = normalizeTaxonomy(taxonomy)
        if (tax == "genres") {
            val all = genres()
            val filtered = if (query.isBlank()) all else all.filter { it.name.contains(query.trim(), ignoreCase = true) }
            val totalPages = ((filtered.size + limit - 1) / limit).coerceAtLeast(1)
            val p = page.coerceIn(1, totalPages)
            val from = (p - 1) * limit
            val slice = if (from < filtered.size) filtered.subList(from, minOf(filtered.size, from + limit)) else emptyList()
            return DoujinTaxPage(slice, p, totalPages, filtered.size)
        }
        val p = page.coerceAtLeast(1)
        val qParam = if (query.isNotBlank()) "&search=${enc(query.trim())}" else ""
        val (json, _) = apiGet("/taxonomy/$tax?page=$p&limit=$limit$qParam")
        return DoujindesuParser.parseTaxonomyTerms(json, tax)
    }

    /** Daftar komik hasil filter URL taksonomi (`/genres/<slug>`, `/authors/<slug>`, `/groups/<slug>`, `/series/<slug>`, `/characters/<slug>`). */
    suspend fun listByTaxonomy(taxonomy: String, slug: String, page: Int = 1, limit: Int = 24): DoujinPage {
        val tax = normalizeTaxonomy(taxonomy)
        if (tax == "genres") return search(genreSlug = slug, page = page, limit = limit)
        val p = page.coerceAtLeast(1)
        val (json, _) = apiGet("/taxonomy/$tax/${enc(slug)}?page=$p&sort=latest_chapter&limit=$limit")
        return DoujindesuParser.parseMangaList(json, p, limit)
    }

    private val detailCache = LinkedHashMap<String, Pair<Long, DoujinDetail>>()

    /** Detail komik 18+ lengkap (di-cache 5 menit di memori; dibersihkan bila sakelar 18+ dimatikan). */
    suspend fun detail(slug: String, force: Boolean = false): DoujinDetail {
        requireAllowed()
        if (!force) synchronized(detailCache) { detailCache[slug] }?.let { (at, d) ->
            if (System.currentTimeMillis() - at < 5 * 60_000L) return d
        }
        val (json, _) = apiGet("/manga/${enc(slug)}")
        val d = DoujindesuParser.parseDetail(json)
        synchronized(detailCache) {
            if (detailCache.size > 24) detailCache.remove(detailCache.keys.first())
            detailCache[slug] = System.currentTimeMillis() to d
        }
        return d
    }

    fun cachedDetail(slug: String): DoujinDetail? =
        if (!MatureMode.show) null else synchronized(detailCache) { detailCache[slug]?.second }

    /** Konversi [DoujinDetail] ke [KomikDetail] agar dapat langsung dibaca di `KomikReaderScreen`. */
    fun toKomikDetail(d: DoujinDetail): KomikDetail = KomikDetail(
        src = SOURCE_ID,
        id = d.slug,
        title = d.title,
        cover = d.cover,
        desc = d.description,
        status = d.status,
        tags = d.genres.map { it.name }.take(8),
        author = d.authors.joinToString(", ") { it.name },
        score = d.rating,
        views = if (d.views > 0) d.views.toString() else "",
        url = "$baseUrl/manga/${d.slug}",
        chapters = d.chapters.map { c ->
            KomikChapter(id = c.id, ch = c.number, title = c.title, at = c.createdAt, url = "$baseUrl/chapters/${c.id}")
        },
        moreOffset = null,
        type = d.type,
    )

    /** Daftar halaman chapter 18+: otomatis memakai arsip `.cbz` privat (`filesDir/ninokuu_18/`) bila sudah diunduh. */
    suspend fun chapterPages(ctx: Context, slug: String, chapterId: String): KomikPageSet {
        requireAllowed()
        DoujinDownloads.localArchiveFor(ctx, slug, chapterId)?.let { localFile ->
            val imgs = withContext(Dispatchers.IO) { CbzSupport.openPages(ctx, localFile.absolutePath) }
            if (imgs.isNotEmpty()) return KomikPageSet(ref = "", images = imgs)
        }
        val (json, _) = apiGet("/chapters/${enc(chapterId)}")
        val imgs = DoujindesuParser.parseChapterImages(json)
        if (imgs.isEmpty()) throw KomikError("Tidak menemukan gambar di chapter ini.")
        return KomikPageSet(ref = referer, images = imgs)
    }

    fun clearMemoryCache() {
        synchronized(detailCache) { detailCache.clear() }
        genresCache = emptyList()
        genresAt = 0L
    }

    private fun normalizeTaxonomy(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
        "genre", "genres" -> "genres"
        "author", "authors" -> "authors"
        "group", "groups" -> "groups"
        "series" -> "series"
        "character", "characters" -> "characters"
        else -> raw.trim().lowercase(Locale.ROOT)
    }
}

/** Satu komik 18+ tersimpan di Favorit 18+ (terisolasi di HP, lengkap dengan tracking chapter terakhir dibaca). */
data class DoujinFav(
    val slug: String,
    val title: String,
    val cover: String,
    val type: String,
    val addedAt: Long,
    val latestChapter: String = "",
)

/** Tracking chapter terakhir yang dibaca untuk satu seri 18+. */
data class DoujinReadTrack(
    val slug: String,
    val lastChapterId: String,
    val lastChapterLabel: String,
    val readChapters: Set<String>,
    val updatedAt: Long,
)

/** Satu entri Riwayat Bacaan khusus Folder 18+ Ninokuu (terisolasi di HP, terbaru di atas). */
data class DoujinHistoryItem(
    val slug: String,
    val title: String,
    val coverUrl: String,
    val lastChapterSlug: String,
    val lastChapterNum: String,
    val lastChapterTitle: String = "",
    val lastPage: Int = 1,
    val totalPages: Int = 0,
    val lastReadAt: Long = System.currentTimeMillis(),
)

/**
 * Favorit, Tracking Terakhir Dibaca, & Riwayat Bacaan khusus Folder 18+ Ninokuu.
 * Disimpan lokal privat per akun di SharedPreferences (`doujin_lib_<userId>`); TIDAK pernah masuk ke `KomikLibrary` / Supabase / backup / EXP.
 */
object DoujinLibrary {
    private val json = Json { ignoreUnknownKeys = true; isLenient = true }
    private fun prefKey() = "doujin_lib_${Supa.session?.userId ?: "anon"}"

    var favs by mutableStateOf<List<DoujinFav>>(emptyList())
        private set
    val tracks = mutableStateMapOf<String, DoujinReadTrack>()
    var history by mutableStateOf<List<DoujinHistoryItem>>(emptyList())
        private set
    private val _favsFlow = MutableStateFlow<List<DoujinFav>>(emptyList())
    val favsFlow: StateFlow<List<DoujinFav>> = _favsFlow.asStateFlow()
    private val _tracksFlow = MutableStateFlow<Map<String, DoujinReadTrack>>(emptyMap())
    val tracksFlow: StateFlow<Map<String, DoujinReadTrack>> = _tracksFlow.asStateFlow()
    private val _historyFlow = MutableStateFlow<List<DoujinHistoryItem>>(emptyList())
    val historyFlow: StateFlow<List<DoujinHistoryItem>> = _historyFlow.asStateFlow()
    private var loadedFor: String? = null

    private fun emitFlows() {
        _favsFlow.value = favs
        _tracksFlow.value = tracks.toMap()
        _historyFlow.value = history
    }

    fun ensure() {
        val k = prefKey()
        if (loadedFor == k) return
        loadedFor = k
        val o = runCatching { json.parseToJsonElement(Supa.prefs().getString(k, null).orEmpty()) as? JsonObject }.getOrNull()
        favs = (o?.get("f") as? JsonArray).orEmpty().mapNotNull { el ->
            val m = el as? JsonObject ?: return@mapNotNull null
            val slug = m["s"].s()
            if (slug.isEmpty()) return@mapNotNull null
            DoujinFav(slug, m["t"].s(), m["c"].s(), m["tp"].s(), m["at"].l() ?: 0L, m["lc"].s())
        }
        tracks.clear()
        (o?.get("r") as? JsonArray).orEmpty().forEach { el ->
            val m = el as? JsonObject ?: return@forEach
            val slug = m["s"].s()
            if (slug.isEmpty()) return@forEach
            val set = (m["cs"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.contentOrNull }.toSet()
            tracks[slug] = DoujinReadTrack(slug, m["cid"].s(), m["cl"].s(), set, m["at"].l() ?: 0L)
        }
        history = (o?.get("h") as? JsonArray).orEmpty().mapNotNull { el ->
            val m = el as? JsonObject ?: return@mapNotNull null
            val slug = m["s"].s()
            if (slug.isEmpty()) return@mapNotNull null
            DoujinHistoryItem(
                slug = slug,
                title = m["t"].s().ifEmpty { slug },
                coverUrl = m["c"].s(),
                lastChapterSlug = m["cs"].s(),
                lastChapterNum = m["cn"].s(),
                lastChapterTitle = m["ct"].s(),
                lastPage = (m["lp"].l()?.toInt() ?: 1).coerceAtLeast(1),
                totalPages = (m["tp"].l()?.toInt() ?: 0).coerceAtLeast(0),
                lastReadAt = m["at"].l() ?: 0L,
            )
        }.sortedByDescending { it.lastReadAt }
        emitFlows()
    }

    private fun save() {
        val o = buildJsonObject {
            put("f", buildJsonArray {
                favs.forEach { f ->
                    add(buildJsonObject {
                        put("s", f.slug); put("t", f.title); put("c", f.cover); put("tp", f.type); put("at", f.addedAt)
                        if (f.latestChapter.isNotBlank()) put("lc", f.latestChapter)
                    })
                }
            })
            put("r", buildJsonArray {
                tracks.values.forEach { tr ->
                    add(buildJsonObject {
                        put("s", tr.slug); put("cid", tr.lastChapterId); put("cl", tr.lastChapterLabel); put("at", tr.updatedAt)
                        put("cs", buildJsonArray { tr.readChapters.forEach { add(JsonPrimitive(it)) } })
                    })
                }
            })
            put("h", buildJsonArray {
                history.forEach { h ->
                    add(buildJsonObject {
                        put("s", h.slug); put("t", h.title); put("c", h.coverUrl)
                        put("cs", h.lastChapterSlug); put("cn", h.lastChapterNum); put("ct", h.lastChapterTitle)
                        put("lp", h.lastPage); put("tp", h.totalPages); put("at", h.lastReadAt)
                    })
                }
            })
        }
        Supa.prefs().edit().putString(prefKey(), o.toString()).apply()
    }

    fun isFav(slug: String): Boolean { ensure(); return favs.any { it.slug == slug } }

    fun toggleFav(slug: String, title: String, cover: String, type: String, latestChapter: String = ""): Boolean {
        ensure()
        val exists = favs.any { it.slug == slug }
        favs = if (exists) favs.filterNot { it.slug == slug } else listOf(DoujinFav(slug, title, cover, type, System.currentTimeMillis(), latestChapter)) + favs
        emitFlows()
        save()
        return !exists
    }

    fun trackOf(slug: String): DoujinReadTrack? { ensure(); return tracks[slug] }

    fun noteRead(slug: String, chapterId: String, chapterLabel: String) {
        if (slug.isBlank() || chapterId.isBlank()) return
        ensure()
        val prev = tracks[slug]
        val nextSet = (prev?.readChapters.orEmpty() + chapterId)
        tracks[slug] = DoujinReadTrack(slug, chapterId, chapterLabel.ifBlank { "?" }, nextSet, System.currentTimeMillis())
        emitFlows()
        save()
    }

    /** Catat / perbarui entri Riwayat Bacaan 18+ (otomatis di urutan teratas, tanpa duplikasi, terisolasi di HP). */
    fun recordHistory(
        slug: String,
        title: String,
        coverUrl: String,
        lastChapterSlug: String,
        lastChapterNum: String,
        lastChapterTitle: String = "",
        lastPage: Int = 1,
        totalPages: Int = 0,
    ) {
        if (slug.isBlank() || lastChapterSlug.isBlank()) return
        ensure()
        val now = System.currentTimeMillis()
        val old = history.firstOrNull { it.slug == slug }
        val resolvedTitle = title.ifBlank { old?.title.orEmpty() }.ifBlank { slug }
        val resolvedCover = coverUrl.ifBlank { old?.coverUrl.orEmpty() }
        val resolvedNum = lastChapterNum.ifBlank { old?.lastChapterNum.orEmpty() }.ifBlank { "?" }
        val resolvedChTitle = lastChapterTitle.ifBlank { if (old?.lastChapterSlug == lastChapterSlug) old.lastChapterTitle else "" }
        val item = DoujinHistoryItem(
            slug = slug,
            title = resolvedTitle,
            coverUrl = resolvedCover,
            lastChapterSlug = lastChapterSlug,
            lastChapterNum = resolvedNum,
            lastChapterTitle = resolvedChTitle,
            lastPage = lastPage.coerceAtLeast(1),
            totalPages = totalPages.coerceAtLeast(0),
            lastReadAt = now,
        )
        history = (listOf(item) + history.filterNot { it.slug == slug }).take(150)
        val prev = tracks[slug]
        tracks[slug] = DoujinReadTrack(
            slug = slug,
            lastChapterId = lastChapterSlug,
            lastChapterLabel = resolvedNum,
            readChapters = prev?.readChapters.orEmpty() + lastChapterSlug,
            updatedAt = now,
        )
        emitFlows()
        save()
    }

    fun lastPageFor(slug: String, chapterId: String): Int {
        ensure()
        val h = history.firstOrNull { it.slug == slug && it.lastChapterSlug == chapterId }
        return h?.lastPage ?: 1
    }

    fun removeHistoryItem(slug: String) {
        ensure()
        history = history.filterNot { it.slug == slug }
        emitFlows()
        save()
    }

    fun clearAllHistory() {
        ensure()
        history = emptyList()
        emitFlows()
        save()
    }

    private fun kotlinx.serialization.json.JsonElement?.s(): String = (this as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun kotlinx.serialization.json.JsonElement?.l(): Long? = (this as? JsonPrimitive)?.longOrNull
}

/**
 * Pengunduh chapter khusus 18+ Ninokuu yang terisolasi ketat di direktori internal privat:
 * `context.filesDir/ninokuu_18/` dengan file `.nomedia`.
 * DILARANG keras menulis ke folder publik `Documents/Ninokuu` atau `MediaStore`.
 */
object DoujinDownloads {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    val downloading = mutableStateMapOf<String, Float>()   // "$slug|$chapterId" -> progress 0f..1f
    val downloadedKeys = mutableStateListOf<String>()      // "$slug|$chapterId" yang tersimpan di filesDir/ninokuu_18/

    private fun rootDir(ctx: Context): File = File(ctx.applicationContext.filesDir, "ninokuu_18").apply {
        mkdirs()
        runCatching { File(this, ".nomedia").let { if (!it.exists()) it.createNewFile() } }
    }

    private fun chapterKey(slug: String, chapterId: String): String = "$slug|$chapterId"

    private fun archiveFile(ctx: Context, slug: String, chapterId: String): File {
        val dir = File(rootDir(ctx), KomikStorageLogic.safeFileName(slug, maxLen = 60)).apply { mkdirs() }
        val safeCh = KomikStorageLogic.safeFileName(chapterId, maxLen = 60)
        return File(dir, "$safeCh.cbz")
    }

    fun localArchiveFor(ctx: Context, slug: String, chapterId: String): File? =
        archiveFile(ctx, slug, chapterId).takeIf { it.exists() && it.length() > 0L }

    fun isDownloaded(ctx: Context, slug: String, chapterId: String): Boolean {
        val k = chapterKey(slug, chapterId)
        if (k in downloadedKeys) return true
        val ok = localArchiveFor(ctx, slug, chapterId) != null
        if (ok && k !in downloadedKeys) downloadedKeys.add(k)
        return ok
    }

    fun deleteChapter(ctx: Context, slug: String, chapterId: String) {
        val f = archiveFile(ctx, slug, chapterId)
        runCatching { f.delete() }
        downloadedKeys.remove(chapterKey(slug, chapterId))
    }

    /** Unduh satu chapter 18+ ke `context.filesDir/ninokuu_18/<slug>/<chapterId>.cbz` dengan header anti-hotlink. */
    fun downloadChapter(ctx: Context, slug: String, chapterId: String, onResult: (Result<File>) -> Unit) {
        if (!MatureMode.show) { onResult(Result.failure(KomikError("Konten 18+ sedang dimatikan."))); return }
        val key = chapterKey(slug, chapterId)
        if (downloading.containsKey(key)) return
        val app = ctx.applicationContext
        downloading[key] = 0.02f
        scope.launch {
            val res = runCatching {
                val pageSet = DoujindesuSource.chapterPages(app, slug, chapterId)
                val urls = pageSet.images
                if (urls.isEmpty()) throw IOException("Tidak ada gambar untuk diunduh.")
                val dest = archiveFile(app, slug, chapterId)
                val tmp = File(dest.parentFile, "${dest.name}.tmp")
                try {
                    ZipOutputStream(BufferedOutputStream(FileOutputStream(tmp))).use { zos ->
                        for ((i, u) in urls.withIndex()) {
                            val req = Request.Builder()
                                .url(u)
                                .header("User-Agent", SourceHttp.UA)
                                .header("Referer", DoujindesuSource.referer)
                                .build()
                            SourceHttp.imageClient.newCall(req).execute().use { r ->
                                if (!r.isSuccessful) throw IOException("HTTP ${r.code} pada halaman ${i + 1}")
                                val bytes = r.body?.bytes() ?: throw IOException("Halaman ${i + 1} kosong")
                                val ctype = r.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
                                val ext = when {
                                    "webp" in ctype || u.substringBefore('?').endsWith(".webp", true) -> "webp"
                                    "png" in ctype || u.substringBefore('?').endsWith(".png", true) -> "png"
                                    else -> "jpg"
                                }
                                zos.putNextEntry(ZipEntry("%03d.%s".format(Locale.US, i + 1, ext)))
                                zos.write(bytes)
                                zos.closeEntry()
                            }
                            val prog = (i + 1).toFloat() / urls.size.toFloat()
                            withContext(Dispatchers.Main) { downloading[key] = prog }
                        }
                    }
                    if (dest.exists()) dest.delete()
                    if (!tmp.renameTo(dest)) { tmp.copyTo(dest, overwrite = true); tmp.delete() }
                    dest
                } finally {
                    runCatching { if (tmp.exists()) tmp.delete() }
                }
            }
            withContext(Dispatchers.Main) {
                downloading.remove(key)
                if (res.isSuccess && key !in downloadedKeys) downloadedKeys.add(key)
                onResult(res)
            }
        }
    }
}
