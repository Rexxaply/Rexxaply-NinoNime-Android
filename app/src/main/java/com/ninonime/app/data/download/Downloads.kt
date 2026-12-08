package com.ninonime.app.data.download

import android.content.Context
import android.content.Intent
import android.os.Environment
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.VideoStream
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
 * Unduh episode untuk ditonton offline. Alur meniru Ninokuu (`dl.js`): antrean berurutan satu per satu, tiap pekerjaan bisa
 * dijeda / dilanjutkan / dibatalkan, status antrean disimpan supaya lanjut setelah aplikasi dibuka lagi, file jadi catatan
 * (Item) yang dikelompokkan per anime di halaman Unduhan, dan siaran progres memicu animasi tombol.
 *
 * Hanya stream Direct (file video) yang bisa diunduh; WEB (embed) dan HLS diabaikan. Header (`User-Agent`, `Referer`)
 * diambil dari [VideoStream]; lanjut unduhan memakai `Range`. Konten 18+ TIDAK pernah diunduh (isolasi 18+ hanya di RAM).
 */
object Downloads {
    enum class St { QUEUED, RUNNING, PAUSED, ERROR }

    /** Satu pekerjaan di antrean. Field berstatus Compose supaya tombol & daftar ter-update sendiri. */
    class Job(
        val id: String, val animeId: Int, val title: String, val cover: String, val category: String, val sourceId: String, val sourceKey: String,
        val episode: Int, val epKey: String, var server: String, var resolution: String, var url: String, var headers: Map<String, String>,
        /** Unduh batch: [url] kosong = belum di-resolve. Stream dipilih (lazy) tepat saat giliran episode ini, sesuai kualitas & server pilihan. */
        val preferredQuality: String = "", val preferredServer: String = "", val batchId: String = "", val batchTotal: Int = 0,
    ) {
        var state by mutableStateOf(St.QUEUED)
        var done by mutableStateOf(0L)
        var total by mutableStateOf(0L)
        var speed by mutableStateOf(0L)
        var err by mutableStateOf("")
        val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    /** Satu episode yang sudah tersimpan di HP. */
    data class Item(
        val animeId: Int, val title: String, val cover: String, val category: String, val sourceId: String, val sourceKey: String,
        val episode: Int, val resolution: String, val server: String, val path: String, val bytes: Long, val at: Long,
    ) {
        fun toAnime() = Anime(
            id = animeId, title = title, cover = cover, sourceId = sourceId, sourceKey = sourceKey,
            category = runCatching { ContentCategory.valueOf(category) }.getOrDefault(ContentCategory.ANIME),
        )
    }

    val jobs = mutableStateListOf<Job>()
    val items = mutableStateListOf<Item>()

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running = false
    @Volatile private var activeCall: Call? = null
    @Volatile private var stopReq: Pair<String, String>? = null      // (id pekerjaan, "pause" | "cancel")
    private class Stop : Exception()
    private class Expired : IOException("Tautan unduhan kedaluwarsa")

    private val http by lazy { SourceHttp.client.newBuilder().readTimeout(40, TimeUnit.SECONDS).callTimeout(0, TimeUnit.SECONDS).build() }

    // ------------------------------------------------------------------------------------------------ penyimpanan

    /**
     * Folder unduhan aplikasi. Selalu memastikan `.nomedia` ada (dibuat bila hilang) supaya pemindai media Android tidak pernah
     * mengindeks video unduhan → tidak muncul di Galeri / aplikasi pemutar lain. Berlaku juga untuk subfolder (.nomedia menurun).
     */
    private fun baseDir(): File = File(app.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: app.filesDir, "NinoNime").apply {
        mkdirs()
        runCatching { File(this, ".nomedia").let { if (!it.exists()) it.createNewFile() } }
    }
    private val indexFile get() = File(app.filesDir, "downloads_index.json")
    private val queueFile get() = File(app.filesDir, "downloads_queue.json")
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
                .put("e", it.episode).put("r", it.resolution).put("s", it.server).put("p", it.path).put("b", it.bytes).put("at", it.at))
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
                .put("pq", it.preferredQuality).put("ps", it.preferredServer).put("bid", it.batchId).put("bt", it.batchTotal))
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
                        o.getInt("e"), o.optString("r"), o.optString("s"), o.getString("p"), o.optLong("b"), o.optLong("at"))
                    if (File(it.path).exists()) items.add(it)      // file dihapus dari luar aplikasi → catatan dilupakan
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
                    j.state = if (o.optBoolean("paused")) St.PAUSED else St.QUEUED
                    val part = partFile(j); j.done = if (part.exists()) part.length() else 0L
                    jobs.add(j)
                }
            }
        }
        // bersihkan sisa file sementara yang tak punya pekerjaan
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
    fun busy(): Boolean = jobs.any { it.state == St.QUEUED || it.state == St.RUNNING }

    private val RES_NUM = Regex("""(\d{3,4})p""", RegexOption.IGNORE_CASE)
    private fun resNum(q: String) = RES_NUM.find(q)?.groupValues?.get(1)?.toIntOrNull() ?: 0

    /** Stream Direct yang bisa diunduh sebagai file: bukan WEB, bukan HLS/DASH, bukan Mega; resolusi tertinggi dulu, satu per server+resolusi. */
    suspend fun candidates(a: Anime, ep: Int, info: EpInfo?): List<VideoStream> {
        val all = SourceRegistry.streams(a, ep, info, extras = false)   // HLS NinoNime VIP tak bisa diunduh sebagai berkas
        return all.filter { !it.isEmbed && it.url.startsWith("http", true) && !it.url.contains(".m3u8", true) && !it.url.contains(".mpd", true) && !it.serverName.contains("mega", true) }
            .distinctBy { it.serverName.replace(Regex("""\s+#\d+$"""), "") + "|" + it.quality }
            .sortedByDescending { resNum(it.quality) }
    }

    // ------------------------------------------------------------------------------------------------ aksi

    /** Masukkan ke antrean. false = ditolak (18+, sudah tersimpan, atau sudah di antrean). */
    fun enqueue(a: Anime, ep: Int, epKey: String, s: VideoStream): Boolean {
        if (!::app.isInitialized || a.category == ContentCategory.MATURE) return false
        if (item(a.id, ep) != null || job(a.id, ep) != null) return false
        val j = Job(System.currentTimeMillis().toString(36) + (0..999).random(), a.id, a.title, a.cover, a.category.name, a.sourceId, a.sourceKey, ep, epKey,
            s.serverName.replace(Regex("""\s+#\d+$"""), ""), s.quality.ifBlank { "Direct" }, s.url, s.headers)
        jobs.add(j); saveJobs(); kick()
        return true
    }

    /**
     * Unduh batch: semua episode masuk antrean tanpa resolve URL (anti rate-limit & anti link kedaluwarsa); stream dipilih saat giliran
     * tiap episode. [quality] = "1080p" / "720p" / "480p" / "360p" / "max"; [server] = "auto" atau "priority" (Filedon → PixelDrain → Blogger).
     * [eps] = pasangan nomor episode dan kunci episode di sumber. Mengembalikan jumlah episode yang masuk antrean.
     */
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
        runCatching { File(it.path).delete(); File(it.path).parentFile?.takeIf { d -> d.list().isNullOrEmpty() }?.delete() }
        items.remove(it); saveItems()
    }

    fun deleteAnime(animeId: Int) { items.filter { it.animeId == animeId }.forEach { delete(it) } }

    fun totalBytes(): Long = items.sumOf { it.bytes }

    // ------------------------------------------------------------------------------------------------ mesin

    @Synchronized
    private fun kick() {
        if (running || !::app.isInitialized) return
        running = true
        runCatching { ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java)) }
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
        val list = runCatching { SourceRegistry.streams(a, j.episode, EpInfo(j.episode, "", "", false, j.epKey), extras = false) }.getOrNull().orEmpty()
        val s = list.firstOrNull { !it.isEmbed && it.quality == j.resolution && it.serverName.startsWith(j.server) }
            ?: list.firstOrNull { !it.isEmbed && it.serverName.startsWith(j.server) } ?: return false
        j.url = s.url; j.headers = s.headers; saveJobs()
        return true
    }

    private val SRV_PRIORITY = listOf("filedon", "pixeldrain", "blogger")

    /** Pilih stream Direct: resolusi terbesar yang tidak melebihi target (bila tak ada, yang tertinggi); lalu server menurut prioritas. */
    private fun pick(list: List<VideoStream>, pq: String, ps: String): VideoStream? {
        if (list.isEmpty()) return null
        val target = if (pq == "max") Int.MAX_VALUE else resNum(pq).takeIf { it > 0 } ?: Int.MAX_VALUE
        val res = list.map { resNum(it.quality) }.distinct()
        val chosen = res.filter { it <= target }.maxOrNull() ?: (res.maxOrNull() ?: 0)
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
        j.url = s.url; j.headers = s.headers
        j.server = s.serverName.replace(Regex("""\s+#\d+$"""), ""); j.resolution = s.quality.ifBlank { "Direct" }
        saveJobs()
    }

    private suspend fun download(j: Job) {
        j.state = St.RUNNING; j.err = ""; j.speed = 0
        if (j.url.isEmpty()) {
            // satu episode gagal resolve → exception: ditandai gagal oleh pekerja, batch lanjut ke episode berikutnya
            resolveLazy(j)
            val req = stopReq
            if (req != null && req.first == j.id) {      // jeda / batal ditekan selagi resolve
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
                if (e is IOException && ++attempts < 4) { delay(1500L * attempts); continue }   // jaringan putus: lanjut dari byte terakhir
                throw e
            } finally { activeCall = null }
        }
    }

    private fun finish(j: Job, part: File) {
        val dir = File(baseDir(), safe(j.title)).apply { mkdirs() }
        val name = "Episode %02d - %s - %s.mp4".format(Locale.US, j.episode, safe(j.resolution), safe(j.server))
        val dest = File(dir, name)
        if (dest.exists()) dest.delete()
        if (!part.renameTo(dest)) { part.copyTo(dest, overwrite = true); part.delete() }
        item(j.animeId, j.episode)?.let { items.remove(it) }
        items.add(Item(j.animeId, j.title, j.cover, j.category, j.sourceId, j.sourceKey, j.episode, j.resolution, j.server, dest.absolutePath, dest.length(), System.currentTimeMillis()))
        jobs.remove(j); j.speed = 0
        saveItems(); saveJobs()
    }
}
