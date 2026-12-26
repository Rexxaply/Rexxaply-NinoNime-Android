package com.ninonime.app.data.download

import android.content.Intent
import android.os.StatFs
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.alqanime.AlqanimeHosters
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.alqanime.AlqanimeSource
import com.ninonime.app.data.source.kusonime.KusonimeSource
import java.net.URLDecoder
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.Call
import okhttp3.Request
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.concurrent.TimeUnit

/**
 * Unduh Batch Offline khusus NinoNime 5 (Alqanime) dan Kusonime: satu tautan arsip `.zip`/`.rar`/`.7z` berisi banyak
 * episode (atau paket `.ass`/`.srt`/`.vtt` softsub Kusonime).
 * Alur: selesaikan tautan (ouo.io/MediaFire/… untuk Alqanime; Google Drive → PixelDrain → AceFile untuk Kusonime) →
 * cek ruang penyimpanan → unduh di latar belakang (DownloadService) dengan progres → ekstrak ZIP/RAR4/RAR5/7Z di dalam
 * aplikasi (tanpa password lalu `alqanime.net`/`kusonime.com`; aplikasi arsip eksternal hanya cadangan) → daftarkan
 * `.mp4`/`.mkv` ke daftar Tonton Offline (subtitle dipasangkan per episode) → hapus arsip mentah.
 */
object BatchDownload {
    const val BATCH_ALQANIME = "alqanime"
    const val BATCH_KUSONIME = "kusonime"

    enum class St { QUEUED, RUNNING, PAUSED, DONE, ERROR }

    class Job(
        val id: String, val animeId: Int, val title: String, val cover: String, val category: String,
        val sourceId: String, val sourceKey: String, val quality: String,
        val batchSource: String = BATCH_ALQANIME, val alt: String = "", val type: String = "",
    ) {
        var state by mutableStateOf(St.QUEUED)
        var done by mutableStateOf(0L)
        var total by mutableStateOf(0L)
        var speed by mutableStateOf(0L)
        var err by mutableStateOf("")
        var note by mutableStateOf("")
        var statusText by mutableStateOf("")
        var filesAdded by mutableIntStateOf(0)
        val fraction: Float get() = if (total > 0) (done.toFloat() / total).coerceIn(0f, 1f) else 0f
    }

    val jobs = mutableStateListOf<Job>()

    private const val MIN_FREE_START = 100L * 1024 * 1024
    private const val MIN_MARGIN = 32L * 1024 * 1024

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var running = false
    @Volatile private var activeCall: Call? = null
    @Volatile private var stopReq: Pair<String, String>? = null
    private class Stop : Exception()

    private val http by lazy {
        SourceHttp.client.newBuilder().readTimeout(40, TimeUnit.SECONDS).callTimeout(0, TimeUnit.SECONDS).build()
    }

    fun busy(): Boolean = jobs.any { it.state == St.QUEUED || it.state == St.RUNNING } || running

    fun freeBytes(): Long = runCatching {
        StatFs(Downloads.storageDir().absolutePath).availableBytes
    }.getOrDefault(0L)

    fun jobFor(animeId: Int, quality: String = ""): Job? =
        jobs.firstOrNull { it.animeId == animeId && (quality.isEmpty() || it.quality == quality) && it.state != St.DONE }

    /** Pekerjaan batch resolusi ini yang sedang antre/berjalan/dijeda (mencegah unduhan ganda). */
    fun activeJob(animeId: Int, quality: String): Job? {
        val q = quality.trim().ifEmpty { "Batch" }
        return jobs.firstOrNull {
            it.animeId == animeId && it.quality == q &&
                (it.state == St.QUEUED || it.state == St.RUNNING || it.state == St.PAUSED)
        }
    }

    /** True bila batch [quality] sudah tersimpan offline dan berkasnya masih ada; chip terkunci sampai unduhan dihapus. */
    fun isDownloaded(a: Anime, quality: String): Boolean {
        if (a.category == ContentCategory.MATURE) return false
        val saved = Downloads.items.filter { it.animeId == a.id }
            .map { BatchOfflineState.Saved(it.resolution, it.server, it.path) }
        val subs = if (ArchiveExtract.looksLikeSubtitleQuality(quality)) {
            runCatching {
                val dir = File(Downloads.animeDir(a.title), "Subtitle (Softsub)")
                if (dir.exists()) ArchiveExtract.subtitleFilesUnder(dir).map { it.absolutePath } else emptyList()
            }.getOrDefault(emptyList())
        } else emptyList()
        return BatchOfflineState.isDownloaded(quality, saved, subs)
    }

    /** Mulai unduhan batch satu resolusi dari sumber [batchSource] (Alqanime/Kusonime); pakai antrean yang ada bila sama. */
    fun start(a: Anime, quality: String, batchSource: String = BATCH_ALQANIME): Job? {
        if (a.category == ContentCategory.MATURE) return null
        val q = quality.trim().ifEmpty { "Batch" }
        val src = batchSource.ifBlank { BATCH_ALQANIME }
        activeJob(a.id, q)?.let { return it }
        if (isDownloaded(a, q)) return null
        val j = Job(
            id = System.currentTimeMillis().toString(36) + (0..999).random(),
            animeId = a.id, title = a.title, cover = a.cover, category = a.category.name,
            sourceId = a.sourceId, sourceKey = a.sourceKey, quality = q,
            batchSource = src, alt = a.alt, type = a.type,
        )
        if (freeBytes() < MIN_FREE_START) {
            j.state = St.ERROR
            j.err = "Ruang penyimpanan tidak cukup (sisa ${fmtBytes(freeBytes())})."
        }
        jobs.add(j)
        if (j.state == St.QUEUED) kick()
        return j
    }

    fun pause(j: Job) {
        when (j.state) {
            St.RUNNING -> { stopReq = j.id to "pause"; activeCall?.cancel() }
            St.QUEUED -> { j.state = St.PAUSED; j.statusText = "Dijeda" }
            else -> Unit
        }
    }

    fun resume(j: Job) {
        if (j.state != St.PAUSED && j.state != St.ERROR) return
        j.err = ""; j.note = ""; j.statusText = ""; j.state = St.QUEUED
        kick()
    }

    fun cancel(j: Job) {
        if (j.state == St.RUNNING || j.state == St.QUEUED) {
            if (j.state == St.RUNNING) { stopReq = j.id to "cancel"; activeCall?.cancel() }
            else { cleanupParts(j); jobs.remove(j) }
        } else {
            cleanupParts(j); jobs.remove(j)
        }
    }

    fun removeFinished() {
        jobs.toList().filter { it.state == St.DONE || it.state == St.ERROR }.forEach { cleanupParts(it); jobs.remove(it) }
    }

    private fun cleanupParts(j: Job) {
        val tmp = File(Downloads.storageDir(), ".tmp")
        tmp.listFiles()?.forEach { f -> if (f.name.startsWith(j.id)) runCatching { f.delete() } }
    }

    private fun partFile(j: Job, idx: Int): File =
        File(Downloads.storageDir(), ".tmp/${j.id}-$idx.part").also { it.parentFile?.mkdirs() }

    private fun safe(s: String): String {
        val r = s.replace(Regex("""[\\/:*?"<>|\u0000-\u001f]+"""), " ").replace(Regex("\\s+"), " ").trim().take(80)
        return if (r.isBlank() || r.all { it == '.' }) "Batch" else r
    }

    private fun fmtBytes(b: Long): String {
        if (b <= 0) return "0 MB"
        val m = b / 1048576.0
        return if (m >= 1000) String.format(Locale.US, "%.1f GB", m / 1024) else if (m < 10) String.format(Locale.US, "%.1f MB", m) else "${m.toInt()} MB"
    }

    @Synchronized
    private fun kick() {
        if (running) return
        val ctx = runCatching { Downloads.appContext() }.getOrNull() ?: return
        running = true
        runCatching { ContextCompat.startForegroundService(ctx, Intent(ctx, DownloadService::class.java)) }
        scope.launch {
            try {
                while (true) {
                    val j = jobs.firstOrNull { it.state == St.QUEUED } ?: break
                    try {
                        process(j)
                    } catch (e: Stop) {
                        // jeda / batal: status sudah diatur
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        j.state = St.ERROR; j.speed = 0; j.statusText = ""
                        j.err = (e.message ?: "Gagal mengunduh batch").take(180)
                    }
                }
            } finally {
                synchronized(this@BatchDownload) { running = false }
                if (jobs.any { it.state == St.QUEUED }) kick()
            }
        }
    }

    private suspend fun process(j: Job) {
        j.state = St.RUNNING; j.err = ""; j.note = ""; j.filesAdded = 0; j.speed = 0
        j.done = 0; j.total = 0
        j.statusText = "Mengambil tautan batch…"
        val kusonime = j.batchSource == BATCH_KUSONIME
        val subtitleOnly = kusonime && ArchiveExtract.looksLikeSubtitleQuality(j.quality)
        val files = if (kusonime) {
            KusonimeSource.batchFiles(
                Anime(
                    id = j.animeId, title = j.title, alt = j.alt, cover = j.cover, type = j.type,
                    category = runCatching { ContentCategory.valueOf(j.category) }.getOrDefault(ContentCategory.ANIME),
                    sourceId = j.sourceId, sourceKey = j.sourceKey,
                ),
                j.quality,
            )
        } else {
            AlqanimeSource.batchFiles(j.sourceKey, j.quality)
        }
        if (files.isEmpty()) throw IOException("Tautan batch ${j.quality} tidak ditemukan.")
        val destDir = File(Downloads.animeDir(j.title), if (subtitleOnly) "Subtitle (Softsub)" else "Batch ${safe(j.quality)}")
        var lastErr = ""
        var externalOk = 0
        var partIdx = 0
        val rank: (String) -> Int = { name ->
            val hoster = runCatching { AlqanimeHosters.Hoster.valueOf(name) }.getOrNull()
            when {
                hoster == null -> 99
                kusonime -> when (hoster) {
                    AlqanimeHosters.Hoster.GDRIVE -> 0
                    AlqanimeHosters.Hoster.PIXELDRAIN -> 1
                    AlqanimeHosters.Hoster.ACEFILE -> 2
                    else -> 9
                }
                else -> AlqanimeHosters.batchPriority(hoster)
            }
        }
        // Tiap blok: coba hoster sesuai prioritas; setelah satu hoster berhasil, hoster cadangan di blok itu tidak diunduh.
        BatchArchiveLogic.firstSuccessPerBlock(
            candidates = files,
            blockOf = { it.block },
            hosterOf = { it.hoster.name },
            rankOf = rank,
            attempt = { group ->
                var ok = false
                for (f in group) {
                    handleStopIfRequested(j)
                    val need = if (f.size > 0) f.size * 2 + MIN_MARGIN else MIN_FREE_START
                    if (freeBytes() < need) {
                        throw IOException("Ruang penyimpanan tidak cukup. Butuh sekitar ${fmtBytes(need)}, sisa ${fmtBytes(freeBytes())}.")
                    }
                    j.statusText = "Mengunduh arsip dari ${f.hoster.label}…"
                    val part = partFile(j, partIdx++)
                    try {
                        val servedName = downloadFile(j, f, part)
                        val effectiveName = servedName.ifBlank { f.name }
                        val kind = ArchiveExtract.kindOf(part, effectiveName)
                        when (kind) {
                            ArchiveExtract.Kind.ZIP, ArchiveExtract.Kind.RAR, ArchiveExtract.Kind.SEVEN_Z -> {
                                val archiveLabel = when (kind) {
                                    ArchiveExtract.Kind.ZIP -> "ZIP"
                                    ArchiveExtract.Kind.RAR -> "RAR"
                                    else -> "7Z"
                                }
                                val uncompressed = if (kind == ArchiveExtract.Kind.ZIP) {
                                    val entries = ArchiveExtract.listZipEntries(part)
                                    entries.filter { !it.isDirectory }.sumOf { it.uncompressedSize.coerceAtLeast(it.compressedSize) }
                                } else {
                                    ArchiveExtract.uncompressedSize(part, kind, effectiveName)
                                }
                                val free = freeBytes()
                                if (uncompressed > 0 && free < uncompressed + MIN_MARGIN) {
                                    throw IOException("Ruang penyimpanan tidak cukup untuk ekstrak. Butuh ${fmtBytes(uncompressed)}, sisa ${fmtBytes(free)}.")
                                }
                                j.statusText = "Mengekstrak arsip…"; j.speed = 0
                                j.done = 0; j.total = uncompressed.coerceAtLeast(1)
                                destDir.parentFile?.mkdirs()
                                var lastUpdate = 0L
                                val onProgress: (Long, Long) -> Unit = { done, total ->
                                    val now = System.nanoTime()
                                    if (now - lastUpdate > 150_000_000L || done >= total) {
                                        j.done = done; j.total = total; lastUpdate = now
                                    }
                                }
                                val extracted = try {
                                    when (kind) {
                                        ArchiveExtract.Kind.ZIP -> ArchiveExtract.extractZip(part, destDir, onProgress = onProgress)
                                        else -> ArchiveExtract.extractArchive(part, kind, destDir, effectiveName, onProgress = onProgress)
                                    }
                                    true
                                } catch (e: Stop) {
                                    throw e
                                } catch (e: Exception) {
                                    if (kind == ArchiveExtract.Kind.ZIP) throw e
                                    false
                                }
                                if (!extracted) {
                                    // Cadangan terakhir: RAR/7Z yang gagal diekstrak internal dibuka di aplikasi arsip eksternal.
                                    val ext = effectiveName.substringAfterLast('.', "").lowercase(Locale.ROOT)
                                    val openName = if (ext == "rar" || ext == "7z") effectiveName
                                    else "batch.${if (kind == ArchiveExtract.Kind.RAR) "rar" else "7z"}"
                                    if (!openExternal(part, openName)) {
                                        lastErr = "Gagal mengekstrak $archiveLabel ($effectiveName)."
                                        runCatching { part.delete() }
                                        continue
                                    }
                                    runCatching { part.delete() }
                                    externalOk++
                                    j.note = "$archiveLabel dibuka di aplikasi eksternal (mis. ZArchiver)."
                                    ok = true
                                    continue
                                }
                                runCatching { part.delete() }
                                val videos = if (destDir.exists()) ArchiveExtract.videoFilesUnder(destDir) else emptyList()
                                val subs = if (destDir.exists()) ArchiveExtract.subtitleFilesUnder(destDir) else emptyList()
                                if (subtitleOnly) {
                                    if (subs.isEmpty()) {
                                        lastErr = "Arsip subtitle dari ${f.hoster.label} tidak berisi .ass/.srt/.vtt."
                                        continue
                                    }
                                    ok = true
                                    continue
                                }
                                if (videos.isEmpty()) {
                                    lastErr = "Arsip dari ${f.hoster.label} tidak berisi .mp4/.mkv."
                                    continue
                                }
                                ok = true
                            }
                            ArchiveExtract.Kind.VIDEO -> {
                                if (subtitleOnly) {
                                    lastErr = "Paket subtitle dari ${f.hoster.label} tidak berisi .ass/.srt/.vtt."
                                    runCatching { part.delete() }
                                    continue
                                }
                                destDir.mkdirs()
                                val out = File(destDir, safe(effectiveName))
                                if (out.exists()) out.delete()
                                if (!part.renameTo(out)) { part.copyTo(out, overwrite = true); part.delete() }
                                ok = true
                            }
                            ArchiveExtract.Kind.UNKNOWN -> {
                                if (subtitleOnly && ArchiveExtract.isSubtitleFile(effectiveName)) {
                                    destDir.mkdirs()
                                    val out = File(destDir, safe(effectiveName))
                                    if (out.exists()) out.delete()
                                    if (!part.renameTo(out)) { part.copyTo(out, overwrite = true); part.delete() }
                                    ok = true
                                    continue
                                }
                                lastErr = "Jenis arsip dari ${f.hoster.label} tidak dikenal ($effectiveName)."
                                runCatching { part.delete() }
                            }
                        }
                    } catch (e: Stop) {
                        throw e
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: IOException) {
                        runCatching { part.delete() }
                        lastErr = e.message ?: "Gagal mengunduh dari ${f.hoster.label}"
                    }
                }
                if (ok) Unit else null
            },
        )
        if (kusonime) {
            if (subtitleOnly) {
                val subs = if (destDir.exists()) ArchiveExtract.subtitleFilesUnder(destDir) else emptyList()
                if (subs.isNotEmpty()) {
                    j.statusText = "Memasang subtitle ke episode offline…"
                    val attached = withContext(Dispatchers.Main) { Downloads.attachBatchSubtitles(j.animeId, j.title) }
                    j.state = St.DONE; j.done = j.total; j.speed = 0; j.statusText = ""
                    j.note = if (attached > 0) "$attached subtitle dipasang ke episode offline"
                    else "${subs.size} subtitle disimpan (belum ada video offline yang cocok)"
                    return
                }
            } else {
                val videos = if (destDir.exists()) ArchiveExtract.videoFilesUnder(destDir) else emptyList()
                if (videos.isNotEmpty()) {
                    j.statusText = "Mendaftarkan video…"
                    val added = registerVideos(j, videos)
                    j.filesAdded = added
                    j.state = St.DONE; j.done = j.total; j.speed = 0; j.statusText = ""
                    j.note = "$added video siap ditonton offline"
                    return
                }
            }
            if (externalOk > 0) {
                j.state = St.DONE; j.speed = 0; j.statusText = ""
                if (j.note.isBlank()) j.note = "RAR/7Z dibuka di aplikasi eksternal (mis. ZArchiver)."
                return
            }
        } else {
            val videos = if (destDir.exists()) ArchiveExtract.videoFilesUnder(destDir) else emptyList()
            if (videos.isNotEmpty()) {
                j.statusText = "Mendaftarkan video…"
                val added = registerVideos(j, videos)
                j.filesAdded = added
                j.state = St.DONE; j.done = j.total; j.speed = 0; j.statusText = ""
                j.note = "$added video siap ditonton offline"
                return
            }
            if (externalOk > 0) {
                j.state = St.DONE; j.speed = 0; j.statusText = ""
                if (j.note.isBlank()) j.note = "RAR/7Z dibuka di aplikasi eksternal (mis. ZArchiver)."
                return
            }
        }
        throw IOException(lastErr.ifBlank { "Semua tautan batch gagal diunduh." })
    }

    private fun fileNameFromDisposition(raw: String): String {
        if (raw.isBlank()) return ""
        val star = Regex("""filename\*\s*=\s*UTF-8''([^;]+)""", RegexOption.IGNORE_CASE).find(raw)?.groupValues?.getOrNull(1)?.trim()?.trim('"')
        if (!star.isNullOrBlank()) return URLDecoder.decode(star, "UTF-8").substringAfterLast('/').substringAfterLast('\\')
        val plain = Regex("""filename\s*=\s*"([^"]*)"|filename\s*=\s*([^;]+)""", RegexOption.IGNORE_CASE).find(raw)
        val name = plain?.groupValues?.getOrNull(1)?.takeIf { it.isNotEmpty() } ?: plain?.groupValues?.getOrNull(2)?.trim()?.trim('"').orEmpty()
        return name.substringAfterLast('/').substringAfterLast('\\')
    }

    private suspend fun downloadFile(j: Job, f: AlqanimeSource.BatchFile, part: File): String {
        part.parentFile?.mkdirs()
        var attempts = 0
        var servedName = ""
        while (true) {
            handleStopIfRequested(j)
            val have = if (part.exists()) part.length() else 0L
            val rb = Request.Builder().url(f.url)
            f.headers.forEach { (k, v) -> rb.header(k, v) }
            if (f.headers.keys.none { it.equals("User-Agent", true) }) rb.header("User-Agent", SourceHttp.UA)
            if (have > 0) rb.header("Range", "bytes=$have-")
            val call = http.newCall(rb.build()); activeCall = call
            try {
                var complete = false
                call.execute().use { r ->
                    if (r.code == 416) { complete = have > 0; return@use }
                    if (!r.isSuccessful) throw IOException("HTTP ${r.code} dari ${f.hoster.label}")
                    if (r.header("Content-Type").orEmpty().contains("text/html", true)) {
                        throw IOException("${f.hoster.label} mengirim halaman web, bukan arsip")
                    }
                    r.header("Content-Disposition")?.let { cd -> fileNameFromDisposition(cd).takeIf { it.isNotBlank() }?.let { servedName = it } }
                    val body = r.body ?: throw IOException("Respons kosong dari ${f.hoster.label}")
                    val resumed = r.code == 206 && have > 0
                    val len = body.contentLength()
                    val range = r.header("Content-Range")?.substringAfter('/', "")?.toLongOrNull()
                    j.total = range ?: if (len > 0) len + (if (resumed) have else 0L) else 0L
                    j.done = if (resumed) have else 0L
                    if (j.total > 0 && freeBytes() < j.total + MIN_MARGIN) {
                        throw IOException("Ruang penyimpanan tidak cukup. Butuh ${fmtBytes(j.total)}, sisa ${fmtBytes(freeBytes())}.")
                    }
                    var last = System.nanoTime(); var lastDone = j.done
                    FileOutputStream(part, resumed).use { out ->
                        val buf = ByteArray(64 * 1024)
                        body.byteStream().use { ins ->
                            while (true) {
                                if (stopReq?.first == j.id) break
                                val n = ins.read(buf); if (n < 0) break
                                out.write(buf, 0, n); j.done += n
                                val now = System.nanoTime()
                                if (now - last >= 600_000_000L) {
                                    j.speed = ((j.done - lastDone) * 1_000_000_000L) / (now - last)
                                    last = now; lastDone = j.done
                                }
                            }
                        }
                    }
                    handleStopIfRequested(j)
                    complete = j.total <= 0 || j.done >= j.total
                    if (!complete) throw IOException("Unduhan terputus")
                }
                if (complete) return servedName
                throw IOException("Unduhan tidak lengkap")
            } catch (e: IOException) {
                val req = stopReq
                if (req != null && req.first == j.id) handleStop(j, req.second)
                if (++attempts < 4) { delay(1500L * attempts); continue }
                throw e
            } finally {
                activeCall = null
            }
        }
    }

    private fun handleStopIfRequested(j: Job) {
        val req = stopReq ?: return
        if (req.first == j.id) handleStop(j, req.second)
    }

    private fun handleStop(j: Job, action: String) {
        stopReq = null; j.speed = 0; activeCall = null
        if (action == "pause") {
            j.state = St.PAUSED; j.statusText = "Dijeda"
        } else {
            cleanupParts(j); jobs.remove(j)
        }
        throw Stop()
    }

    private suspend fun registerVideos(j: Job, videos: List<File>): Int {
        val used = HashSet<Int>()
        val out = ArrayList<Downloads.Item>()
        videos.forEachIndexed { idx, f ->
            val parsed = AlqanimeParser.extractEpisode(f.name)?.takeIf { it > 0 }
            var ep = parsed ?: (idx + 1).coerceAtLeast(1)
            while (!used.add(ep)) ep++
            out += Downloads.Item(
                animeId = j.animeId, title = j.title, cover = j.cover, category = j.category,
                sourceId = j.sourceId, sourceKey = j.sourceKey,
                episode = ep, resolution = j.quality.ifBlank { "Batch" }, server = "Batch",
                path = f.absolutePath, bytes = f.length(), at = System.currentTimeMillis(),
            )
        }
        withContext(Dispatchers.Main) { Downloads.registerBatchItems(out) }
        return out.size
    }

    /** Buka arsip RAR/7Z di aplikasi eksternal lewat FileProvider (folder cache `share/`). */
    private fun openExternal(part: File, nameHint: String): Boolean {
        val ctx = Downloads.appContext()
        val shareDir = File(ctx.cacheDir, "share/batch").apply { mkdirs() }
        val out = File(shareDir, safe(nameHint.ifBlank { part.name }))
        runCatching {
            if (out.exists()) out.delete()
            part.copyTo(out, overwrite = true)
        }.onFailure { return false }
        return runCatching {
            val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.files", out)
            val ext = out.name.substringAfterLast('.', "").lowercase(Locale.ROOT)
            val mime = when (ext) {
                "rar" -> "application/vnd.rar"
                "7z" -> "application/x-7z-compressed"
                else -> "application/octet-stream"
            }
            val intent = Intent(Intent.ACTION_VIEW)
            intent.setDataAndType(uri, mime)
            intent.clipData = android.content.ClipData.newRawUri("", uri)
            intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_GRANT_READ_URI_PERMISSION)
            val chooser = Intent.createChooser(intent, "Buka arsip dengan")
            chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
            ctx.startActivity(chooser)
            true
        }.getOrDefault(false)
    }
}
