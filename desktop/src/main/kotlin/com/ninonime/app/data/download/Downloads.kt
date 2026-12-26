package com.ninonime.app.data.download

import android.content.Context
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Unduh episode untuk ditonton offline (versi PC, disalin dari `Downloads.kt` HP dengan penyesuaian kecil).
 * Alur sama: antrean berurutan, tiap pekerjaan bisa dijeda / dilanjutkan / dibatalkan, status antrean disimpan
 * (`downloads_queue.json`), file jadi catatan (Item) di `downloads_index.json`, dan file disimpan di `Dirs.data/downloads`.
 */
object Downloads {
    enum class St { QUEUED, RUNNING, PAUSED, ERROR }

    /** Satu pekerjaan di antrean. Field berstatus Compose supaya tombol & daftar ter-update sendiri. */
    class Job(
        val id: String, val animeId: Int, val title: String, val cover: String, val category: String, val sourceId: String, val sourceKey: String,
        val episode: Int, val epKey: String, var server: String, var resolution: String, var url: String, var headers: Map<String, String>,
        val preferredQuality: String = "", val preferredServer: String = "", val batchId: String = "", val batchTotal: Int = 0,
    ) {
        var state by mutableStateOf(St.QUEUED)
        var done by mutableStateOf(0L)
        var total by mutableStateOf(0L)
        var speed by mutableStateOf(0L)
        var err by mutableStateOf("")
        var subs: List<VideoSubtitle> = emptyList()
        val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    /** Satu episode yang sudah tersimpan di PC. */
    data class Item(
        val animeId: Int, val title: String, val cover: String, val category: String, val sourceId: String, val sourceKey: String,
        val episode: Int, val resolution: String, val server: String, val path: String, val bytes: Long, val at: Long,
        val subs: List<SubFile> = emptyList(),
        val epKey: String = "",
        val subNone: Boolean = false,
    ) {
        fun toAnime() = Anime(
            id = animeId, title = title, cover = cover, sourceId = sourceId, sourceKey = sourceKey,
            category = runCatching { ContentCategory.valueOf(category) }.getOrDefault(ContentCategory.ANIME),
        )
    }

    data class SubFile(val path: String, val label: String, val language: String, val mime: String, val default: Boolean = false)

    val jobs = mutableStateListOf<Job>()
    val items = mutableStateListOf<Item>()

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running = false
    @Volatile private var activeCall: Call? = null
    @Volatile private var stopReq: Pair<String, String>? = null
    private class Stop : Exception()
    private class Expired : IOException("Tautan unduhan kedaluwarsa")

    private val http by lazy { SourceHttp.client.newBuilder().readTimeout(40, TimeUnit.SECONDS).callTimeout(0, TimeUnit.SECONDS).build() }

    // ------------------------------------------------------------------------------------------------ penyimpanan

    private fun baseDir(): File = File(app.filesDir, "downloads").apply { mkdirs() }
    private val indexFile get() = File(app.filesDir, "downloads_index.json")
    private val queueFile get() = File(app.filesDir, "downloads_queue.json")
    internal fun storageDir(): File = baseDir()
    internal fun animeDir(title: String): File = File(baseDir(), safe(title))
    internal fun appContext(): Context = app
    private fun safe(s: String): String {
        val r = s.replace(Regex("""[\\/:*?"<>|\u0000-\u001f]+"""), " ").replace(Regex("\\s+"), " ").trim().take(80)
        return if (r.isBlank() || r.all { it == '.' }) "Tanpa judul" else r
    }
    private fun partFile(j: Job) = File(baseDir(), ".tmp/${j.id}.part").also { it.parentFile?.mkdirs() }

    @Synchronized
    private fun saveItems() = runCatching {
        val arr = JSONArray()
        items.forEach {
            arr.put(JSONObject().put("a", it.animeId).put("t", it.title).put("c", it.cover).put("cat", it.category).put("sid", it.sourceId).put("sk", it.sourceKey)
                .put("e", it.episode).put("r", it.resolution).put("s", it.server).put("p", it.path).put("b", it.bytes).put("at", it.at)
                .put("ek", it.epKey).put("sn", it.subNone)
                .put("ss", JSONArray().also { sa -> it.subs.forEach { f -> sa.put(JSONObject().put("p", f.path).put("l", f.label).put("g", f.language).put("m", f.mime).put("d", f.default)) } }))
        }
        indexFile.writeText(arr.toString())
    }

    @Synchronized
    private fun saveJobs() = runCatching {
        val arr = JSONArray()
        jobs.forEach {
            arr.put(JSONObject().put("id", it.id).put("a", it.animeId).put("t", it.title).put("c", it.cover).put("cat", it.category).put("sid", it.sourceId).put("sk", it.sourceKey)
                .put("e", it.episode).put("k", it.epKey).put("s", it.server).put("r", it.resolution).put("u", it.url)
                .put("h", JSONObject(it.headers)).put("paused", it.state == St.PAUSED || it.state == St.ERROR)
                .put("pq", it.preferredQuality).put("ps", it.preferredServer).put("bid", it.batchId).put("bt", it.batchTotal)
                .put("sub", JSONArray().also { sa -> it.subs.forEach { v -> sa.put(JSONObject().put("l", v.label).put("u", v.url).put("g", v.language).put("d", v.default)) } }))
        }
        queueFile.writeText(arr.toString())
    }

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        runCatching {
            if (indexFile.exists()) {
                val arr = JSONArray(indexFile.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val it = Item(o.getInt("a"), o.getString("t"), o.optString("c"), o.optString("cat", "ANIME"), o.optString("sid"), o.optString("sk"),
                        o.getInt("e"), o.optString("r"), o.optString("s"), o.getString("p"), o.optLong("b"), o.optLong("at"),
                        o.optJSONArray("ss")?.let { sa -> (0 until sa.length()).mapNotNull { k -> sa.optJSONObject(k)?.let { x ->
                            SubFile(x.optString("p"), x.optString("l"), x.optString("g"), x.optString("m"), x.optBoolean("d")) }?.takeIf { f -> f.path.isNotEmpty() } } }.orEmpty(),
                        o.optString("ek"), o.optBoolean("sn"))
                    if (File(it.path).exists()) items.add(it)
                }
            }
            if (queueFile.exists()) {
                val arr = JSONArray(queueFile.readText())
                for (i in 0 until arr.length()) {
                    val o = arr.getJSONObject(i)
                    val h = HashMap<String, String>(); o.optJSONObject("h")?.let { hj -> hj.keys().forEach { k -> h[k] = hj.optString(k) } }
                    val j = Job(o.getString("id"), o.getInt("a"), o.getString("t"), o.optString("c"), o.optString("cat", "ANIME"), o.optString("sid"), o.optString("sk"),
                        o.getInt("e"), o.optString("k"), o.optString("s"), o.optString("r"), o.optString("u"), h,
                        o.optString("pq"), o.optString("ps"), o.optString("bid"), o.optInt("bt"))
                    j.subs = o.optJSONArray("sub")?.let { sa -> (0 until sa.length()).mapNotNull { k -> sa.optJSONObject(k)?.let { x ->
                        VideoSubtitle(x.optString("l"), x.optString("u"), x.optString("g"), x.optBoolean("d")) }?.takeIf { v -> v.url.isNotEmpty() } } }.orEmpty()
                    j.state = if (o.optBoolean("paused")) St.PAUSED else St.QUEUED
                    val part = partFile(j); j.done = if (part.exists()) part.length() else 0L
                    jobs.add(j)
                }
            }
        }
        runCatching { File(baseDir(), ".tmp").listFiles()?.forEach { f -> if (jobs.none { f.name == it.id + ".part" }) f.delete() } }
        if (jobs.any { it.state == St.QUEUED }) kick()
    }

    // ------------------------------------------------------------------------------------------------ kueri

    fun job(animeId: Int, ep: Int): Job? = jobs.firstOrNull { it.animeId == animeId && it.episode == ep }
    fun item(animeId: Int, ep: Int): Item? = items.firstOrNull { it.animeId == animeId && it.episode == ep }
    /** File video lokal untuk episode ini, atau null bila belum / sudah hilang. */
    fun fileFor(animeId: Int, ep: Int): Pair<File, Item>? {
        val it = item(animeId, ep) ?: return null
        val f = File(it.path)
        if (f.exists() && f.length() > 0) return f to it
        items.remove(it); saveItems(); return null
    }
    fun busy(): Boolean = jobs.any { it.state == St.QUEUED || it.state == St.RUNNING } || BatchDownload.busy()

    private fun subFileOf(path: String, default: Boolean = false): SubFile? {
        val f = File(path)
        if (!f.exists() || !f.isFile) return null
        return SubFile(f.absolutePath, OfflineSubtitleMatch.labelOf(f.name), OfflineSubtitleMatch.languageOf(f.name), ArchiveExtract.subtitleMime(f.name), default)
    }

    /** Subtitle softsub di folder offline judul ini yang cocok dengan [episodes], dikelompokkan per nomor episode. */
    private fun autoSubsByEpisode(title: String, episodes: Collection<Int>): Map<Int, List<SubFile>> {
        val root = animeDir(title)
        if (!root.exists() || episodes.isEmpty()) return emptyMap()
        val files = ArchiveExtract.subtitleFilesUnder(root)
        if (files.isEmpty()) return emptyMap()
        val rels = files.map { it.relativeTo(root).path.replace('\\', '/') }
        return OfflineSubtitleMatch.match(rels, episodes).mapValues { (_, names) ->
            names.mapIndexedNotNull { idx, rel -> subFileOf(File(root, rel).absolutePath, default = idx == 0) }
        }
    }

    @Synchronized
    internal fun registerBatchItems(newItems: List<Item>) {
        if (newItems.isEmpty()) return
        val autoCache = HashMap<String, Map<Int, List<SubFile>>>()
        for (item in newItems) {
            val old = items.filter { it.animeId == item.animeId && it.episode == item.episode }
            val auto = autoCache.getOrPut(item.title) {
                autoSubsByEpisode(item.title, newItems.filter { it.title == item.title }.map { it.episode }.toSet())
            }
            val oldSubs = old.flatMap { it.subs }.filter { File(it.path).exists() }
            val subs = (auto[item.episode].orEmpty() + oldSubs + item.subs).distinctBy { it.path }
            val keep = subs.map { it.path }.toSet()
            for (o in old) {
                o.subs.filter { it.path !in keep }.forEach { f -> runCatching { File(f.path).delete() } }
                if (o.path != item.path) runCatching { File(o.path).delete() }
                items.remove(o)
            }
            items.add(if (subs == item.subs) item else item.copy(subs = subs))
        }
        saveItems()
    }

    @Synchronized
    internal fun attachBatchSubtitles(animeId: Int, title: String): Int {
        val targets = items.withIndex().filter { it.value.animeId == animeId }
        if (targets.isEmpty()) return 0
        val auto = autoSubsByEpisode(title, targets.map { it.value.episode }.toSet())
        if (auto.isEmpty()) return 0
        var attached = 0
        var changed = false
        for ((i, item) in targets) {
            val fresh = auto[item.episode].orEmpty()
            if (fresh.isEmpty()) continue
            val oldOk = item.subs.filter { s -> File(s.path).exists() }
            val merged = (fresh + oldOk).distinctBy { it.path }
            if (merged != item.subs) {
                items[i] = item.copy(subs = merged, subNone = false)
                changed = true
            }
            attached += fresh.size
        }
        if (changed) saveItems()
        return attached
    }

    private val RES_NUM = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
    private fun resNum(q: String) = RES_NUM.find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    private fun expandVariants(list: List<VideoStream>): List<VideoStream> = list.flatMap { s ->
        val direct = s.variants.filter { v -> !v.isHls && v.url.startsWith("http", true) && !v.url.contains(".m3u8", true) && !v.url.contains(".mpd", true) }
        if (s.isEmbed || direct.isEmpty()) listOf(s)
        else direct.map { v -> s.copy(quality = v.quality.ifBlank { s.quality }, url = v.url, headers = v.headers.ifEmpty { s.headers }, isHls = false, variants = emptyList()) }
    }

    /** Dari daftar stream mana pun: hanya yang bisa diunduh sebagai file (bukan WEB, HLS/DASH, Mega); resolusi tertinggi dulu, satu per server+resolusi. */
    fun candidatesOf(all: List<VideoStream>): List<VideoStream> =
        expandVariants(all).filter { !it.isEmbed && !it.isHls && it.url.startsWith("http", true) && !it.url.contains(".m3u8", true) && !it.url.contains(".mpd", true) && !it.serverName.contains("mega", true) }
            .distinctBy { it.url }
            .distinctBy { it.serverName.replace(Regex("""\s+#\d+$"""), "") + "|" + it.quality }
            .sortedByDescending { resNum(it.quality) }

    /** Stream Direct yang bisa diunduh sebagai file untuk episode [ep] (mengambil daftar stream dari sumber). */
    suspend fun candidates(a: Anime, ep: Int, info: EpInfo?): List<VideoStream> =
        candidatesOf(SourceRegistry.streams(a, ep, info, extras = false))

    /** Pilihan awal di sheet resolusi: favorit pengguna [pref] bila ada; kalau tidak ada, yang terdekat di bawah / sama dengan; tak pernah melompat ke atas bila ada yang lebih rendah. */
    fun suggest(list: List<VideoStream>, pref: String): VideoStream? = pick(list, pref.ifBlank { "720p" }, "")

    // ------------------------------------------------------------------------------------------------ aksi

    /** Masukkan ke antrean. false = ditolak (18+, sudah tersimpan, atau sudah di antrean). */
    fun enqueue(a: Anime, ep: Int, epKey: String, s: VideoStream): Boolean {
        if (!::app.isInitialized || a.category == ContentCategory.MATURE) return false
        if (item(a.id, ep) != null || job(a.id, ep) != null) return false
        val j = Job(System.currentTimeMillis().toString(36) + (0..999).random(), a.id, a.title, a.cover, a.category.name, a.sourceId, a.sourceKey, ep, epKey,
            s.serverName.replace(Regex("""\s+#\d+$"""), ""), s.quality.ifBlank { "Direct" }, s.url, s.headers)
        j.subs = s.subtitles
        jobs.add(j); saveJobs(); kick()
        return true
    }

    fun enqueueBatch(a: Anime, eps: List<Pair<Int, String>>, quality: String, server: String): Int {
        if (!::app.isInitialized || a.category == ContentCategory.MATURE) return 0
        val todo = eps.sortedBy { it.first }.filter { (n, _) -> item(a.id, n) == null && job(a.id, n) == null }
        if (todo.isEmpty()) return 0
        val bid = System.currentTimeMillis().toString(36)
        todo.forEach { (n, key) ->
            jobs.add(Job(bid + n, a.id, a.title, a.cover, a.category.name, a.sourceId, a.sourceKey, n, key, "", quality.let { if (it == "max") "Tertinggi" else it }, "", emptyMap(),
                quality, server, bid, todo.size))
        }
        saveJobs(); kick()
        return todo.size
    }

    /** Posisi episode di batch-nya: (urutan sekarang, jumlah total), untuk teks notifikasi "Eps 3 (3/12)". */
    fun batchPos(j: Job): Pair<Int, Int>? {
        if (j.batchId.isEmpty() || j.batchTotal <= 0) return null
        val left = jobs.count { it.batchId == j.batchId && (it.state == St.QUEUED || it.state == St.RUNNING) }
        return (j.batchTotal - left + 1).coerceIn(1, j.batchTotal) to j.batchTotal
    }

    fun pauseAll() { jobs.toList().forEach { pause(it) } }
    fun resumeAll() { jobs.toList().forEach { resume(it) } }
    fun cancelAll() { jobs.toList().forEach { cancel(it) } }

    fun pause(j: Job) {
        when (j.state) {
            St.RUNNING -> { stopReq = j.id to "pause"; activeCall?.cancel() }
            St.QUEUED -> { j.state = St.PAUSED; saveJobs() }
            else -> Unit
        }
    }

    fun resume(j: Job) {
        if (j.state != St.PAUSED && j.state != St.ERROR) return
        j.err = ""; j.state = St.QUEUED; saveJobs(); kick()
    }

    fun cancel(j: Job) {
        if (j.state == St.RUNNING) { stopReq = j.id to "cancel"; activeCall?.cancel() }
        else { jobs.remove(j); runCatching { partFile(j).delete() }; saveJobs() }
    }

    fun delete(it: Item) {
        it.subs.forEach { f -> runCatching { File(f.path).delete() } }
        runCatching { File(it.path).delete(); File(it.path).parentFile?.takeIf { d -> d != baseDir() && d.list().isNullOrEmpty() }?.delete() }
        items.remove(it); saveItems()
    }

    fun deleteAnime(animeId: Int) { items.filter { it.animeId == animeId }.forEach { delete(it) } }

    fun totalBytes(): Long = items.sumOf { it.bytes }

    // ------------------------------------------------------------------------------------------------ mesin

    @Synchronized
    private fun kick() {
        if (running || !::app.isInitialized) return
        running = true
        scope.launch {
            try {
                while (true) {
                    val j = jobs.firstOrNull { it.state == St.QUEUED } ?: break
                    try { download(j) }
                    catch (e: Stop) { /* jeda / batal: status sudah diatur */ }
                    catch (e: Exception) { j.state = St.ERROR; j.speed = 0; j.err = (e.message ?: "Gagal mengunduh").take(120); saveJobs() }
                }
            } finally {
                synchronized(this@Downloads) { running = false }
                if (jobs.any { it.state == St.QUEUED }) kick()
            }
        }
    }

    /** Alamat presigned (Filedon) kedaluwarsa dalam 1 jam: ambil ulang stream server + resolusi yang sama. */
    private suspend fun refreshUrl(j: Job): Boolean {
        val a = Anime(id = j.animeId, title = j.title, cover = j.cover, sourceId = j.sourceId, sourceKey = j.sourceKey,
            category = runCatching { ContentCategory.valueOf(j.category) }.getOrDefault(ContentCategory.ANIME))
        val list = candidatesOf(runCatching { SourceRegistry.streams(a, j.episode, EpInfo(j.episode, "", "", false, j.epKey), extras = false) }.getOrNull().orEmpty())
        val s = list.firstOrNull { it.quality.ifBlank { "Direct" } == j.resolution && it.serverName.startsWith(j.server) } ?: return false
        j.url = s.url; j.headers = s.headers; j.subs = s.subtitles.ifEmpty { j.subs }; saveJobs()
        return true
    }

    private val SRV_PRIORITY = listOf("filedon", "pixeldrain", "blogger")

    /** Pilih stream Direct: resolusi terbesar yang tidak melebihi target (bila tak ada, yang tertinggi); lalu server menurut prioritas. */
    private fun pick(list: List<VideoStream>, pq: String, ps: String): VideoStream? {
        if (list.isEmpty()) return null
        val target = if (pq == "max") Int.MAX_VALUE else resNum(pq).takeIf { it > 0 } ?: Int.MAX_VALUE
        val res = list.map { resNum(it.quality) }.distinct()
        val chosen = res.filter { it <= target }.maxOrNull() ?: (res.filter { it > 0 }.minOrNull() ?: 0)
        val same = list.filter { resNum(it.quality) == chosen }
        if (ps != "priority") return same.first()
        return same.minByOrNull { s -> SRV_PRIORITY.indexOfFirst { s.serverName.contains(it, true) }.let { i -> if (i < 0) 99 else i } }
    }

    /** Lazy resolve: getStreams() baru dipanggil saat episode ini mulai diunduh. Jeda singkat antar episode batch supaya aman dari Cloudflare 403. */
    private suspend fun resolveLazy(j: Job) {
        if (j.batchId.isNotEmpty()) delay(900)
        val a = Anime(id = j.animeId, title = j.title, cover = j.cover, sourceId = j.sourceId, sourceKey = j.sourceKey,
            category = runCatching { ContentCategory.valueOf(j.category) }.getOrDefault(ContentCategory.ANIME))
        val list = runCatching { candidates(a, j.episode, EpInfo(j.episode, "", "", false, j.epKey)) }.getOrElse { throw IOException("Gagal memuat server") }
        val s = pick(list, j.preferredQuality, j.preferredServer) ?: throw IOException("Tidak ada server Direct")
        j.url = s.url; j.headers = s.headers; j.subs = s.subtitles
        j.server = s.serverName.replace(Regex("""\s+#\d+$"""), ""); j.resolution = s.quality.ifBlank { "Direct" }
        saveJobs()
    }

    private suspend fun download(j: Job) {
        j.state = St.RUNNING; j.err = ""; j.speed = 0
        if (j.url.isEmpty()) {
            resolveLazy(j)
            val req = stopReq
            if (req != null && req.first == j.id) {
                stopReq = null
                if (req.second == "pause") { j.state = St.PAUSED; saveJobs() } else { jobs.remove(j); saveJobs() }
                throw Stop()
            }
        }
        val part = partFile(j)
        var attempts = 0
        var refreshed = false
        while (true) {
            val have = if (part.exists()) part.length() else 0L
            val rb = Request.Builder().url(j.url)
            j.headers.forEach { (k, v) -> rb.header(k, v) }
            if (j.headers.keys.none { it.equals("User-Agent", true) }) rb.header("User-Agent", SourceHttp.UA)
            if (have > 0) rb.header("Range", "bytes=$have-")
            val call = http.newCall(rb.build()); activeCall = call
            try {
                var complete = false
                call.execute().use { r ->
                    if (r.code == 416) { complete = have > 0; return@use }
                    if (r.code == 401 || r.code == 403 || r.code == 410) throw Expired()
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code}")
                    if (r.header("Content-Type").orEmpty().contains("text/html", true)) throw IOException("Server mengirim halaman web, bukan video")
                    val body = r.body ?: throw IOException("Respons kosong")
                    val resumed = r.code == 206 && have > 0
                    val len = body.contentLength()
                    val range = r.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                    j.total = range ?: if (len > 0) len + (if (resumed) have else 0L) else 0L
                    j.done = if (resumed) have else 0L
                    var last = System.nanoTime(); var lastDone = j.done
                    FileOutputStream(part, resumed).use { out ->
                        val buf = ByteArray(64 * 1024)
                        body.byteStream().use { ins ->
                            while (true) {
                                val n = ins.read(buf); if (n < 0) break
                                out.write(buf, 0, n); j.done += n
                                val now = System.nanoTime()
                                if (now - last >= 600_000_000L) { j.speed = ((j.done - lastDone) * 1_000_000_000L) / (now - last); last = now; lastDone = j.done }
                            }
                        }
                    }
                    complete = j.total <= 0 || j.done >= j.total
                    if (!complete) throw IOException("Unduhan terputus")
                }
                if (complete) { finish(j, part); return }
                throw IOException("Unduhan tidak lengkap")
            } catch (e: Exception) {
                val req = stopReq
                if (req != null && req.first == j.id) {
                    stopReq = null; j.speed = 0
                    if (req.second == "pause") { j.state = St.PAUSED; saveJobs() }
                    else { runCatching { part.delete() }; jobs.remove(j); saveJobs() }
                    throw Stop()
                }
                if (e is Expired && !refreshed) { refreshed = true; if (refreshUrl(j)) { part.delete(); continue } }
                if (e is Expired) throw IOException("Tautan unduhan kedaluwarsa, coba lagi")
                if (e is IOException && ++attempts < 4) { delay(1500L * attempts); continue }
                throw e
            } finally { activeCall = null }
        }
    }

    private suspend fun finish(j: Job, part: File) {
        val dir = File(baseDir(), safe(j.title)).apply { mkdirs() }
        val name = (if (j.category == EpCode.DRAMA && EpCode.season(j.episode) > 0) "S%dE%02d".format(Locale.US, EpCode.season(j.episode), EpCode.no(j.episode))
            else "Episode %02d".format(Locale.US, if (j.category == EpCode.DRAMA) EpCode.no(j.episode) else j.episode)) + " - %s - %s.mp4".format(Locale.US, safe(j.resolution), safe(j.server))
        val dest = File(dir, name)
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) { part.copyTo(dest, overwrite = true); part.delete() }
        item(j.animeId, j.episode)?.let { old -> old.subs.forEach { f -> runCatching { File(f.path).delete() } }; items.remove(old) }
        val subs = runCatching { downloadSubs(j.subs, j.headers, dest) }.getOrDefault(emptyList())
        items.add(Item(j.animeId, j.title, j.cover, j.category, j.sourceId, j.sourceKey, j.episode, j.resolution, j.server, dest.absolutePath, dest.length(), System.currentTimeMillis(), subs, j.epKey))
        jobs.remove(j); j.speed = 0
        saveItems(); saveJobs()
    }

    // ------------------------------------------------------------------------------------------------ subtitle

    private const val SUB_MAX = 2L * 1024 * 1024
    private val subHttp by lazy { http.newBuilder().callTimeout(20, TimeUnit.SECONDS).readTimeout(15, TimeUnit.SECONDS).build() }

    private fun subExtOfUrl(url: String): String? =
        when (url.substringBefore('?').substringBefore('#').substringAfterLast('.', "").lowercase(Locale.US)) {
            "vtt" -> "vtt"; "srt" -> "srt"; "ass" -> "ass"; "ssa" -> "ssa"; else -> null
        }

    private fun subExtSniff(contentType: String, text: String): String {
        val ct = contentType.lowercase(Locale.US)
        when {
            "vtt" in ct -> return "vtt"
            "subrip" in ct || "srt" in ct -> return "srt"
            "ssa" in ct || "ass" in ct -> return "ass"
        }
        val head = text.trimStart('\uFEFF', ' ', '\n', '\r', '\t').take(400)
        return when {
            head.startsWith("WEBVTT") -> "vtt"
            head.contains("[Script Info]", true) -> "ass"
            else -> "srt"
        }
    }

    private fun subMime(ext: String) = when (ext) {
        "vtt" -> "text/vtt"
        "ass", "ssa" -> "text/x-ssa"
        else -> "application/x-subrip"
    }

    private fun downloadSubs(subs: List<VideoSubtitle>, headers: Map<String, String>, video: File): List<SubFile> {
        if (subs.isEmpty()) return emptyList()
        val base = video.name.removeSuffix(".mp4")
        val used = HashMap<String, Int>()
        val out = ArrayList<SubFile>()
        for (sub in subs) {
            val tmp = File(video.parentFile, "$base.sub.tmp")
            try {
                val rb = Request.Builder().url(sub.url)
                headers.forEach { (k, v) -> rb.header(k, v) }
                if (headers.keys.none { it.equals("User-Agent", true) }) rb.header("User-Agent", SourceHttp.UA)
                var ctype = ""
                var bytes: ByteArray? = null
                subHttp.newCall(rb.build()).execute().use { r ->
                    if (!r.isSuccessful) return@use
                    ctype = r.header("Content-Type").orEmpty()
                    if (ctype.contains("text/html", true)) return@use
                    val body = r.body ?: return@use
                    if (body.contentLength() > SUB_MAX) return@use
                    val buf = java.io.ByteArrayOutputStream()
                    val chunk = ByteArray(16 * 1024)
                    var tooBig = false
                    body.byteStream().use { ins ->
                        while (true) {
                            val n = ins.read(chunk); if (n < 0) break
                            buf.write(chunk, 0, n)
                            if (buf.size() > SUB_MAX) { tooBig = true; break }
                        }
                    }
                    if (!tooBig) bytes = buf.toByteArray()
                }
                val data = bytes?.takeIf { it.isNotEmpty() } ?: continue
                val text = String(data, 0, minOf(data.size, 600), Charsets.UTF_8)
                if (text.trimStart('\uFEFF', ' ', '\n', '\r', '\t').startsWith("<")) continue
                val ext = subExtOfUrl(sub.url) ?: subExtSniff(ctype, text)
                val lang = sub.language.lowercase(Locale.US).replace(Regex("[^a-z0-9]+"), "").take(8).ifEmpty { "und" }
                val n = (used[lang] ?: 0) + 1; used[lang] = n
                val f = File(video.parentFile, "$base.${if (n == 1) lang else "$lang-$n"}.$ext")
                tmp.writeBytes(data)
                if (f.exists()) f.delete()
                if (!tmp.renameTo(f)) { tmp.copyTo(f, overwrite = true) }
                out.add(SubFile(f.absolutePath, sub.label, sub.language, subMime(ext), sub.default))
            } catch (e: Exception) {
                // lewati subtitle ini saja
            } finally { runCatching { tmp.delete() } }
        }
        return out
    }

    // ------------------------------------------------------------------------------------------------ unduh subtitle susulan

    sealed class SubResult {
        data class Ok(val n: Int) : SubResult()
        object NoSub : SubResult()
        data class Fail(val msg: String) : SubResult()
    }

    val subBusy = mutableStateListOf<String>()
    fun subKey(it: Item) = "${it.animeId}|${it.episode}"

    fun needsSubs(it: Item) = it.category == ContentCategory.DRAMA.name && !it.subNone && it.subs.none { f -> File(f.path).exists() }

    suspend fun fetchSubtitles(item: Item): SubResult {
        val key = subKey(item)
        if (key in subBusy) return SubResult.Fail("")
        subBusy.add(key)
        try { return withContext(Dispatchers.IO) { doFetchSubs(item) } } finally { subBusy.remove(key) }
    }

    private suspend fun doFetchSubs(item: Item): SubResult {
        val video = File(item.path)
        if (!video.exists()) return SubResult.Fail("File video tidak ditemukan")
        val netErr = SubResult.Fail("Gagal mengambil subtitle, periksa koneksi")
        val a = item.toAnime()
        var ek = item.epKey
        val streams = try {
            if (ek.isEmpty()) ek = SourceRegistry.episodes(a).firstOrNull { it.n == item.episode }?.key.orEmpty()
            SourceRegistry.streams(a, item.episode, EpInfo(item.episode, "", "", false, ek), extras = false)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { return netErr }
        if (streams.isEmpty()) return netErr
        val withSubs = streams.filter { !it.isEmbed && it.subtitles.isNotEmpty() }
        if (withSubs.isEmpty()) { update(item) { it.copy(subNone = true, epKey = ek) }; return SubResult.NoSub }
        val s = withSubs.firstOrNull { it.serverName.startsWith(item.server) && it.quality == item.resolution }
            ?: withSubs.firstOrNull { it.serverName.startsWith(item.server) } ?: withSubs.first()
        item.subs.forEach { f -> runCatching { File(f.path).delete() } }
        val files = downloadSubs(s.subtitles, s.headers, video)
        if (files.isEmpty()) return netErr
        update(item) { it.copy(subs = files, epKey = ek, subNone = false) }
        return SubResult.Ok(files.size)
    }

    private fun update(old: Item, f: (Item) -> Item) {
        val i = items.indexOfFirst { it.animeId == old.animeId && it.episode == old.episode }
        if (i >= 0) { items[i] = f(items[i]); saveItems() }
    }
}
