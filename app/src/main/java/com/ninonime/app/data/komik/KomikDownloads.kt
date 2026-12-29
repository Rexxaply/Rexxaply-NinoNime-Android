package com.ninonime.app.data.komik

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import com.ninonime.app.data.Supa
import com.ninonime.app.data.download.CustomCovers
import com.ninonime.app.data.download.DownloadService
import com.ninonime.app.data.download.DownloadStorage
import com.ninonime.app.data.download.SpeedMeter
import com.ninonime.app.data.source.SourceHttp
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedOutputStream
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** Permintaan unduh satu chapter komik: [id] = kunci chapter untuk `KomikApi.pages`, [ch] = label nomor chapter ("357"). */
data class DlChapterReq(val id: String, val ch: String)

/** Satu berkas/folder chapter komik yang sudah tersimpan di HP. */
data class DlChapterFile(
    val ch: String,
    val pathOrUri: String,
    val bytes: Long,
    val format: String,
    val savedAt: Long = System.currentTimeMillis(),
    val lastOpenedAt: Long = System.currentTimeMillis(),
    val finishedReadAt: Long = 0L,
)

/** Satu seri yang sedang/akan diunduh ke subfolder `Documents/Ninokuu/Ninokuu Manga`. */
class DlJob(
    val src: String,
    val id: String,
    val title: String,
    val cover: String,
    val requests: List<DlChapterReq>,
    val format: String,
) {
    val chapters: List<String> = requests.map { it.ch.ifBlank { "?" } }
    /** Yang belum terunduh; hanya untuk disimpan di antrean. */
    internal var left: List<DlChapterReq> = requests
    /** Unduhan yang sama dengan sebagian chapternya saja; null = tidak ada yang tersisa. */
    internal fun only(keep: (DlChapterReq) -> Boolean): DlJob? = requests.filter(keep).takeIf { it.isNotEmpty() }?.let { DlJob(src, id, title, cover, it, format) }
    var index by mutableIntStateOf(0)
    var page by mutableIntStateOf(0)
    var pageTotal by mutableIntStateOf(1)
    var paused by mutableStateOf(false)
    /** Halaman yang sudah masuk, dan kecepatannya; hanya untuk ditampilkan. */
    var bytes by mutableLongStateOf(0L)
        private set
    var speed by mutableLongStateOf(0L)
        private set
    private val meter = SpeedMeter()
    val key = "k" + System.nanoTime().toString(36)
    fun got(size: Int) { bytes += size; speed = meter.add(size.toLong(), System.currentTimeMillis()) }
    fun rest() { meter.reset(); speed = 0 }
    val percent: Float get() = ((index + page.toFloat() / pageTotal.coerceAtLeast(1)) / chapters.size.coerceAtLeast(1)).coerceIn(0f, 1f)
    val range: String get() = chapters.firstOrNull().orEmpty().let { a -> val b = chapters.lastOrNull().orEmpty(); if (a == b) a else "$b-$a" }
}

/** Satu seri komik / berkas CBZ-ZIP yang tersimpan di HP (`Documents/Ninokuu/Ninokuu Manga` atau dibuka dari HP). */
class DlSaved(
    val key: String,
    val src: String,
    val id: String,
    val title: String,
    val cover: String,
    val files: List<DlChapterFile>,
    val isExternalPick: Boolean = false,
) {
    val count: Int = files.size
    val format: String = files.map { it.format }.distinct().joinToString("/").ifBlank { "CBZ" }
    val bytes: Long = files.sumOf { it.bytes }
    val mb: Float = bytes / (1024f * 1024f)
    val chapterSet: Set<String> = files.map { it.ch }.toSet()
    val range: String = run {
        val sorted = files.map { it.ch }.filter { it.isNotBlank() }
        when {
            sorted.isEmpty() -> "-"
            sorted.size == 1 -> sorted.first()
            else -> "${sorted.first()}-${sorted.last()}"
        }
    }
    val coverKey: String get() = CustomCovers.komikKey(key)
}

/**
 * Mesin unduhan komik nyata & pengelola pembaca arsip `.cbz`/`.zip` di subfolder `Documents/Ninokuu/Ninokuu Manga`.
 * - Mengunduh gambar halaman asli ke file `.cbz`, `.zip`, atau folder gambar (`DIR`).
 * - Memindai file `.cbz`/`.zip` yang ada di `Documents/Ninokuu/Ninokuu Manga`.
 * - Membuka file `.cbz`/`.zip` pilihan pengguna dari SAF (`OpenDocument`) langsung di `KomikReaderScreen`.
 * - Menjalankan penghapusan otomatis setelah dibaca (`autoDelete`) dan penghapusan > 30 hari (`purgeOld`).
 */
object KomikDownloads {
    const val LOCAL_SRC = "local"
    private const val PREF_AUTO_DEL = "nk_dl_autodel"
    private const val PREF_PURGE_OLD = "nk_dl_purge30"
    private const val DAY_MS = 24 * 3600_000L

    var active by mutableStateOf<DlJob?>(null)
        private set
    val pending = mutableStateListOf<DlJob>()
    /** Chapter yang gagal diunduh, satu entri per komik; menunggu [retryFailed] atau [dropFailed]. */
    val failed = mutableStateListOf<DlJob>()
    val saved = mutableStateListOf<DlSaved>()
    var doneNote by mutableStateOf<String?>(null)
        private set
    var scanning by mutableStateOf(false)
        private set

    private var _autoDelete by mutableStateOf("never")
    var autoDelete: String
        get() = _autoDelete
        set(v) {
            _autoDelete = v
            if (::app.isInitialized) {
                runCatching { Supa.prefs().edit().putString(PREF_AUTO_DEL, v).apply() }
                applyRetentionAsync()
            }
        }

    private var _purgeOld by mutableStateOf(false)
    var purgeOld: Boolean
        get() = _purgeOld
        set(v) {
            _purgeOld = v
            if (::app.isInitialized) {
                runCatching { Supa.prefs().edit().putBoolean(PREF_PURGE_OLD, v).apply() }
                if (v) applyRetentionAsync()
            }
        }

    private lateinit var app: Context
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var workerRunning = false
    @Volatile private var cancelReq = false
    private var doneCount = 0
    private var failCount = 0
    private var lastError = ""

    // Arsip lepas yang dibuka langsung lewat tombol "Baca dari file CBZ / ZIP di HP" (tidak selalu berada di Ninokuu Manga)
    private val transientLocals = LinkedHashMap<String, DlSaved>()

    val savedMb: Float get() = saved.sumOf { it.bytes } / (1024f * 1024f)
    val hasActivity: Boolean get() = active != null || doneNote != null

    private val indexFile: File get() = File(app.filesDir, "komik_downloads_v2.json")
    private val tmpDir: File get() = File(app.cacheDir, "komik_dl_tmp").apply { mkdirs() }

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        DownloadStorage.ensure(app)
        runCatching {
            val sp = Supa.prefs()
            _autoDelete = sp.getString(PREF_AUTO_DEL, "never") ?: "never"
            _purgeOld = sp.getBoolean(PREF_PURGE_OLD, false)
        }
        scope.launch {
            loadSavedFromDisk()
            try { restoreQueue() } finally { queueRead.complete(Unit) }
            rescanInternal()
        }
    }

    /** Pindai ulang folder `Ninokuu Manga` dan terapkan aturan retensi di latar belakang. */
    fun rescanLocalAsync() {
        if (!::app.isInitialized) return
        scope.launch { rescanInternal() }
    }

    private fun applyRetentionAsync() {
        if (!::app.isInitialized) return
        scope.launch {
            val changed = enforceRetention(onExitChapter = null)
            if (changed) persistSaved()
        }
    }

    /** Chapter yang sudah tersimpan / sedang diunduh / mengantre untuk seri ini. */
    fun savedChapters(src: String, id: String): Set<String> =
        saved.filter { it.src == src && it.id == id }.flatMap { it.chapterSet }.toSet()

    fun queuedChapters(src: String, id: String): Set<String> =
        (listOfNotNull(active) + pending).filter { it.src == src && it.id == id }
            .flatMap { it.chapters.drop(if (it === active) it.index else 0) }.toSet()

    /** Unduhan tetap jalan dan progresnya tampil di notifikasi walau aplikasinya ditinggalkan. */
    private fun keepAlive() { runCatching { ContextCompat.startForegroundService(app, Intent(app, DownloadService::class.java)) } }
    fun busy(): Boolean = active?.paused == false

    fun enqueue(job: DlJob) {
        if (job.requests.isEmpty()) return
        doneNote = null
        // yang diminta lagi tidak perlu tetap tercatat gagal
        val ids = job.requests.mapTo(HashSet()) { it.id }
        failed.toList().filter { it.src == job.src && it.id == job.id }.forEach { f -> failed.remove(f); f.only { it.id !in ids }?.let(failed::add) }
        if (active == null) {
            active = job
            startWorker()
        } else {
            pending += job
            startWorker()
        }
        saveQueue()
        if (::app.isInitialized) keepAlive()
    }

    /** Chapter yang gagal dimasukkan lagi ke antrean. */
    fun retryFailed(j: DlJob) {
        failed.remove(j)
        val have = savedChapters(j.src, j.id)
        j.only { it.ch !in have }?.let(::enqueue) ?: saveQueue()
    }
    fun dropFailed(j: DlJob) { failed.remove(j); saveQueue() }

    fun togglePause() { active?.let { it.paused = !it.paused; it.rest(); saveQueue(); if (!it.paused && ::app.isInitialized) keepAlive() } }

    fun cancelActive() {
        if (active != null) {
            cancelReq = true
            active?.paused = false
        }
        doneNote = null
    }

    fun deleteSaved(s: DlSaved) {
        if (!::app.isInitialized) { saved.remove(s); return }
        saved.remove(s)
        scope.launch {
            if (!s.isExternalPick) {
                s.files.forEach { f -> DownloadStorage.deleteTarget(app, f.pathOrUri) }
            }
            persistSaved()
        }
    }

    fun deleteAll() {
        if (!::app.isInitialized) { saved.clear(); return }
        val copy = saved.toList()
        saved.clear()
        scope.launch {
            copy.forEach { s ->
                if (!s.isExternalPick) s.files.forEach { f -> DownloadStorage.deleteTarget(app, f.pathOrUri) }
            }
            persistSaved()
        }
    }

    fun dismissDone() { doneNote = null }

    /** Cari entri tersimpan berdasarkan kunci seri atau path/URI salah satu chapternya (untuk staging judul & nomor chapter bersih). */
    fun findSaved(localKey: String, chapterPathOrUri: String = ""): DlSaved? =
        saved.firstOrNull { it.key == localKey }
            ?: synchronized(transientLocals) { transientLocals[localKey] }
            ?: chapterPathOrUri.takeIf { it.isNotEmpty() }?.let { ref -> saved.firstOrNull { s -> s.files.any { it.pathOrUri == ref } } }

    /**
     * Buka file `.cbz` / `.zip` yang dipilih pengguna lewat SAF (`OpenDocument`):
     * - Menyimpan izin baca bila didukung provider.
     * - Memvalidasi arsip berisi minimal 1 gambar (`jpg`/`jpeg`/`png`/`webp`).
     * - Mengembalikan `(localSeriesId, chapterPathOrUri)` untuk langsung dinavigasikan ke `KomikReaderScreen("local", ...)`.
     */
    suspend fun preparePickedArchive(ctx: Context, uri: Uri): Result<Pair<String, String>> = withContext(Dispatchers.IO) {
        init(ctx)
        runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }

        val displayName = queryDisplayName(app, uri).ifBlank { uri.lastPathSegment?.substringAfterLast('/') ?: "Komik.cbz" }
        val sizeBytes = querySize(app, uri)
        val docId = runCatching { if (DocumentsContract.isDocumentUri(app, uri)) DocumentsContract.getDocumentId(uri) else null }.getOrNull()
        val parentName = docId?.let { DownloadStorage.resolvePrimaryFileFromDocId(it)?.parentFile?.name }.orEmpty()
        val targetRef = uri.toString()

        val pages = CbzSupport.openPages(app, targetRef)
        if (pages.isEmpty()) {
            return@withContext Result.failure(IllegalArgumentException("File ini tidak berisi gambar komik (.jpg, .png, .webp) yang valid."))
        }

        // Cek apakah file ini sudah ada di daftar saved
        val existing = saved.firstOrNull { s -> s.files.any { it.pathOrUri == targetRef } }
        if (existing != null) {
            return@withContext Result.success(existing.key to targetRef)
        }

        val (title, chLabel) = KomikStorageLogic.guessTitleAndChapter(displayName, parentName)
        val fmt = if (displayName.endsWith(".zip", ignoreCase = true)) "ZIP" else "CBZ"
        val key = "pick|" + targetRef.hashCode().toUInt().toString(16)
        val chFile = DlChapterFile(
            ch = chLabel,
            pathOrUri = targetRef,
            bytes = sizeBytes,
            format = fmt,
        )
        val entry = DlSaved(
            key = key,
            src = LOCAL_SRC,
            id = key,
            title = title,
            cover = pages.first(),
            files = listOf(chFile),
            isExternalPick = true,
        )
        synchronized(transientLocals) { transientLocals[key] = entry }
        withContext(Dispatchers.Main) {
            val idx = saved.indexOfFirst { it.key == key }
            if (idx >= 0) saved[idx] = entry else saved.add(0, entry)
        }
        persistSaved()
        Result.success(key to targetRef)
    }

    /** Detail lokal untuk `KomikReaderScreen(src = "local", id = localKey, startCh = chapterRef)`. */
    suspend fun localDetail(ctx: Context, localKey: String, fallbackChRef: String): KomikDetail = withContext(Dispatchers.IO) {
        init(ctx)
        val item = saved.firstOrNull { it.key == localKey }
            ?: synchronized(transientLocals) { transientLocals[localKey] }
            ?: saved.firstOrNull { s -> s.files.any { it.pathOrUri == fallbackChRef } }

        if (item != null) {
            // KomikDetail mengharapkan urutan chapter terbaru di atas (descending), sama seperti sumber online
            val sortedAsc = item.files.sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.ch, b.ch) }
            val chaptersDesc = sortedAsc.asReversed().map { f ->
                KomikChapter(id = f.pathOrUri, ch = f.ch, title = f.format, at = "", url = "")
            }
            return@withContext KomikDetail(
                src = LOCAL_SRC,
                id = item.key,
                title = item.title,
                cover = CustomCovers.coverOf(item.coverKey, item.cover),
                desc = "Berkas komik offline di HP",
                status = "Offline",
                tags = emptyList(),
                author = "",
                score = "",
                views = "",
                url = "",
                chapters = chaptersDesc,
                moreOffset = null,
                type = "",
            )
        }

        // Fallback darurat bila dibuka hanya dari path/URI arsip
        val name = fallbackChRef.substringAfterLast('/')
        val (title, chLabel) = KomikStorageLogic.guessTitleAndChapter(name)
        val cover = CbzSupport.firstPageCoverUrl(app, fallbackChRef)
        KomikDetail(
            src = LOCAL_SRC,
            id = localKey,
            title = title,
            cover = cover,
            desc = "Berkas komik offline di HP",
            status = "Offline",
            tags = emptyList(),
            author = "",
            score = "",
            views = "",
            url = "",
            chapters = listOf(KomikChapter(id = fallbackChRef, ch = chLabel, title = "CBZ", at = "", url = "")),
            moreOffset = null,
            type = "",
        )
    }

    /** Buka halaman chapter lokal (`src == "local"`): dari `.cbz`, `.zip`, atau folder gambar `DIR`. [opened] false = hanya disiapkan, belum dibaca. */
    suspend fun localPages(ctx: Context, chapterPathOrUri: String, opened: Boolean = true): KomikPageSet = withContext(Dispatchers.IO) {
        init(ctx)
        val imgs = CbzSupport.openPages(app, chapterPathOrUri)
        if (imgs.isEmpty()) throw KomikError("File komik tidak ditemukan atau tidak berisi gambar yang didukung.")
        if (opened) noteOpened(chapterPathOrUri)
        KomikPageSet(ref = "", images = imgs)
    }

    /** Catat chapter offline sedang dibuka (memperbarui `lastOpenedAt` agar tidak terhapus oleh `purgeOld`). */
    fun noteOpened(chapterPathOrUri: String) {
        if (!::app.isInitialized) return
        val now = System.currentTimeMillis()
        scope.launch {
            updateChapterTimestamp(chapterPathOrUri, openedAt = now, finishedAt = null)
        }
    }

    /** Catat pengguna sudah mencapai halaman terakhir chapter offline (untuk fitur `Hapus otomatis setelah dibaca`). */
    fun noteFinished(chapterPathOrUri: String) {
        if (!::app.isInitialized) return
        val now = System.currentTimeMillis()
        scope.launch {
            updateChapterTimestamp(chapterPathOrUri, openedAt = now, finishedAt = now)
        }
    }

    /** Dipanggil saat keluar dari `KomikReaderScreen` pada chapter lokal: jalankan `autoDelete == "now"` bila sudah selesai dibaca. */
    fun onReaderExit(chapterPathOrUri: String) {
        if (!::app.isInitialized || _autoDelete == "never") return
        scope.launch {
            val changed = enforceRetention(onExitChapter = chapterPathOrUri)
            if (changed) persistSaved()
        }
    }

    private suspend fun updateChapterTimestamp(target: String, openedAt: Long, finishedAt: Long?) {
        var changed = false
        withContext(Dispatchers.Main) {
            for (i in saved.indices) {
                val s = saved[i]
                val idx = s.files.indexOfFirst { it.pathOrUri == target }
                if (idx >= 0) {
                    val cur = s.files[idx]
                    val upd = cur.copy(
                        lastOpenedAt = openedAt,
                        finishedReadAt = finishedAt ?: cur.finishedReadAt,
                    )
                    val newFiles = s.files.toMutableList().also { it[idx] = upd }
                    saved[i] = DlSaved(s.key, s.src, s.id, s.title, s.cover, newFiles, s.isExternalPick)
                    changed = true
                    break
                }
            }
        }
        if (changed) persistSaved()
    }

    // ----------------------------------------------------------------------------------------- worker unduhan nyata

    @Synchronized
    private fun startWorker() {
        if (workerRunning || !::app.isInitialized) return
        workerRunning = true
        scope.launch {
            try {
                while (true) {
                    val job = withContext(Dispatchers.Main) { active ?: pending.removeFirstOrNull()?.also { active = it } } ?: break
                    cancelReq = false
                    val r = try { runDownloadJob(job) } catch (_: CancellationException) { break }
                    withContext(Dispatchers.Main) {
                        if (!cancelReq) {
                            job.only { it in r.failed }?.let(::addFailed)
                            failCount += r.failed.size; if (r.failed.isNotEmpty()) lastError = r.error
                        }
                        val wasCancelled = cancelReq
                        cancelReq = false
                        active = pending.removeFirstOrNull()
                        if (active == null) {
                            // antrean terakhirnya dibatalkan: yang sudah tersimpan tidak perlu dikabarkan, yang gagal tetap perlu
                            if (!wasCancelled || failCount > 0) doneNote = ChapterBatch.summary(doneCount, failCount, lastError).ifEmpty { null }
                            doneCount = 0; failCount = 0; lastError = ""
                        }
                    }
                    saveQueue()
                }
            } finally {
                synchronized(this@KomikDownloads) { workerRunning = false }
                if (active != null || pending.isNotEmpty()) startWorker()
            }
        }
    }

    /** Unduh chapter satu per satu; yang gagal dilewati dan dilaporkan di hasilnya. */
    private suspend fun runDownloadJob(job: DlJob): ChapterBatch.Result<DlChapterReq> {
        val seriesSafe = KomikStorageLogic.safeFileName(job.title)
        return ChapterBatch.run(job.requests) { chIdx, req ->
            if (cancelReq) return@run false
            withContext(Dispatchers.Main) {
                job.index = chIdx
                job.page = 0
                job.pageTotal = 1
            }
            waitWhilePaused(job)
            if (cancelReq) return@run false

            val pageSet = patient { KomikApi.pages(job.src, req.id) }
            val urls = pageSet.images.ifEmpty { throw KomikError("Chapter ini tidak berisi gambar.") }
            withContext(Dispatchers.Main) {
                job.pageTotal = urls.size
                job.page = 0
            }

            val chClean = KomikStorageLogic.safeFileName(req.ch.ifBlank { (chIdx + 1).toString() }, maxLen = 32)
            val fmt = job.format.uppercase(Locale.ROOT)
            val savedChapter: DlChapterFile = if (fmt == "DIR") {
                downloadChapterAsDirectory(job, seriesSafe, chClean, req.ch, urls, pageSet.ref) ?: return@run false
            } else {
                val ext = if (fmt == "ZIP") "zip" else "cbz"
                val mime = if (fmt == "ZIP") "application/zip" else "application/vnd.comicbook+zip"
                downloadChapterAsArchive(job, seriesSafe, chClean, req.ch, ext, mime, fmt, urls, pageSet.ref) ?: return@run false
            }

            registerDownloadedChapter(job, savedChapter)
            withContext(Dispatchers.Main) { doneCount += 1; job.left = job.requests.drop(chIdx + 1) }
            saveQueue()
            true
        }
    }

    /** Coba lagi sebentar kemudian bila gangguannya sementara; berhenti menunggu begitu unduhannya dibatalkan. */
    private suspend fun <T> patient(block: suspend () -> T): T =
        ChapterBatch.retry({ !cancelReq && passing(it) }, { ms -> val end = System.currentTimeMillis() + ms; while (!cancelReq && System.currentTimeMillis() < end) delay(200) }, block)

    /** Gangguan sementara (jaringan putus, situs membatasi) layak dicoba lagi; chapter terkunci atau halaman hilang tidak. */
    private fun passing(e: Exception): Boolean = when (e) {
        is PageError -> ChapterBatch.passing(e.code)
        is KomikError -> e.blocked || e.cause is IOException
        is IOException -> true
        else -> false
    }

    private fun addFailed(j: DlJob) {
        val old = failed.firstOrNull { it.src == j.src && it.id == j.id }
        if (old == null) { failed.add(0, j); return }
        failed[failed.indexOf(old)] = DlJob(j.src, j.id, j.title, j.cover, (old.requests + j.requests).distinctBy { it.id }, j.format)
    }

    // ----------------------------------------------------------------------------------------- antrean tersimpan

    private val queueFile: File get() = File(app.filesDir, "komik_antrean.json")
    /** Antrean lama belum terbaca = jangan ditimpa dulu. */
    private val queueRead = CompletableDeferred<Unit>()
    private val queueLock = Mutex()

    private fun entry(j: DlJob, reqs: List<DlChapterReq>) = QueuedComic(j.src, j.id, j.title, j.cover, j.format, j.paused, reqs.map { it.id to it.ch })
    private fun job(q: QueuedComic, have: Set<String>): DlJob? =
        q.chapters.filter { it.second !in have }.map { DlChapterReq(it.first, it.second) }.takeIf { it.isNotEmpty() }?.let { DlJob(q.src, q.id, q.title, q.cover, it, q.format).apply { paused = q.paused } }

    private fun saveQueue() {
        if (!::app.isInitialized) return
        scope.launch {
            queueRead.await()
            queueLock.withLock {
                val text = withContext(Dispatchers.Main) { ComicQueue((listOfNotNull(active) + pending).map { entry(it, it.left) }, failed.map { entry(it, it.requests) }).encode() }
                runCatching {
                    val tmp = File(queueFile.path + ".tmp"); tmp.writeText(text)
                    if (!tmp.renameTo(queueFile)) { queueFile.delete(); tmp.renameTo(queueFile) }
                }
            }
        }
    }

    /** Aplikasi dibuka lagi: unduhan yang belum selesai diteruskan. Chapter yang ternyata sudah tersimpan dilewati. */
    private suspend fun restoreQueue() {
        val q = ComicQueue.decode(runCatching { queueFile.takeIf { it.isFile }?.readText() }.getOrNull() ?: return)
        withContext(Dispatchers.Main) {
            failed += q.failed.mapNotNull { job(it, savedChapters(it.src, it.id)) }
            val back = q.waiting.mapNotNull { job(it, savedChapters(it.src, it.id)) }
            if (back.isEmpty()) return@withContext
            pending += back
            if (active == null) active = pending.removeFirstOrNull()
            startWorker()
            if (busy()) keepAlive()
        }
    }

    private suspend fun waitWhilePaused(job: DlJob) {
        while (job.paused && !cancelReq) delay(220)
    }

    private suspend fun downloadChapterAsArchive(
        job: DlJob,
        seriesSafe: String,
        chClean: String,
        chLabel: String,
        ext: String,
        mime: String,
        fmt: String,
        urls: List<String>,
        fallbackRef: String,
    ): DlChapterFile? {
        val tmpZip = File(tmpDir, "dl_${System.nanoTime()}.$ext")
        try {
            ZipOutputStream(BufferedOutputStream(FileOutputStream(tmpZip))).use { zos ->
                for ((i, rawUrl) in urls.withIndex()) {
                    waitWhilePaused(job)
                    if (cancelReq) return null
                    val (bytes, imgExt) = patient { fetchPageBytes(rawUrl, fallbackRef) }
                    val entryName = "%03d.%s".format(Locale.US, i + 1, imgExt)
                    zos.putNextEntry(ZipEntry(entryName))
                    zos.write(bytes)
                    zos.closeEntry()
                    withContext(Dispatchers.Main) { job.page = i + 1; job.got(bytes.size) }
                }
            }
            val outName = "Chapter $chClean.$ext"
            val target = DownloadStorage.saveMangaFile(
                ctx = app,
                seriesDir = seriesSafe,
                fileName = outName,
                mimeType = mime,
                sourceFile = tmpZip,
            )
            return DlChapterFile(
                ch = chLabel.ifBlank { chClean },
                pathOrUri = target.pathOrUri,
                bytes = target.bytes,
                format = fmt,
            )
        } finally {
            runCatching { tmpZip.delete() }
        }
    }

    private suspend fun downloadChapterAsDirectory(
        job: DlJob,
        seriesSafe: String,
        chClean: String,
        chLabel: String,
        urls: List<String>,
        fallbackRef: String,
    ): DlChapterFile? {
        val subSeriesDir = "$seriesSafe - Chapter $chClean"
        var totalBytes = 0L
        var folderRef = ""
        val tmpImg = File(tmpDir, "img_${System.nanoTime()}.tmp")
        try {
            for ((i, rawUrl) in urls.withIndex()) {
                waitWhilePaused(job)
                if (cancelReq) return null
                val (bytes, imgExt) = patient { fetchPageBytes(rawUrl, fallbackRef) }
                tmpImg.writeBytes(bytes)
                val imgName = "%03d.%s".format(Locale.US, i + 1, imgExt)
                val target = DownloadStorage.saveMangaFile(
                    ctx = app,
                    seriesDir = subSeriesDir,
                    fileName = imgName,
                    mimeType = KomikStorageLogic.mimeOfImage(imgName),
                    sourceFile = tmpImg,
                )
                totalBytes += bytes.size
                if (folderRef.isEmpty()) {
                    folderRef = if (!target.pathOrUri.startsWith("content://")) {
                        File(target.pathOrUri).parentFile?.absolutePath ?: target.pathOrUri
                    } else {
                        // Untuk SAF/MediaStore bila DIR dipilih, simpan ke folder induknya bila dapat ditelusuri
                        target.pathOrUri
                    }
                }
                withContext(Dispatchers.Main) { job.page = i + 1; job.got(bytes.size) }
            }
            // Bila target di SAF/MediaStore bukan direktori File biasa, kemas salinan CBZ cepat atau pakai folder File
            if (folderRef.startsWith("content://")) {
                // MediaStore / SAF per-file tidak mengembalikan URI folder yang dapat dipindai ulang tanpa tree;
                // gunakan CBZ pendamping bila pengguna belum menautkan SAF tree.
                return downloadChapterAsArchive(job, seriesSafe, chClean, chLabel, "cbz", "application/vnd.comicbook+zip", "CBZ", urls, fallbackRef)
            }
            return DlChapterFile(
                ch = chLabel.ifBlank { chClean },
                pathOrUri = folderRef,
                bytes = totalBytes,
                format = "DIR",
            )
        } finally {
            runCatching { tmpImg.delete() }
        }
    }

    /** Urutan sama dengan pembaca: cara langsung yang terbukti → cara langsung satunya (tanpa/dengan Referer) → lewat server. */
    private fun fetchPageBytes(rawUrl: String, fallbackRef: String): Pair<ByteArray, String> {
        val (directUrl, proxyRef) = KomikImg.parts(rawUrl)
        val ref = proxyRef.ifEmpty { fallbackRef }
        val first = KomikImg.prefersNoRef(directUrl)
        var last: IOException? = null
        for (noRef in listOf(first, !first)) {
            try { return fetchOnce(directUrl, if (noRef) "" else ref, noRef, directUrl).also { KomikImg.learn(directUrl, noRef) } }
            catch (e: IOException) { last = e }
        }
        val px = KomikImg.proxyFor(directUrl) ?: throw (last ?: IOException("Gagal memuat halaman"))
        return fetchOnce(px, "", false, directUrl)
    }

    private class PageError(val code: Int) : IOException("Gagal memuat halaman (HTTP $code)")

    private fun fetchOnce(url: String, ref: String, noRef: Boolean, directUrl: String): Pair<ByteArray, String> {
        val req = Request.Builder().url(url).apply {
            header("User-Agent", SourceHttp.UA)
            if (noRef) header(KomikImg.NO_REF_HEADER, "1") else if (ref.isNotEmpty()) header("Referer", ref)
        }.build()
        SourceHttp.imageClient.newCall(req).execute().use { r ->
            if (!r.isSuccessful) throw PageError(r.code)
            val ctype = r.header("Content-Type").orEmpty().lowercase(Locale.ROOT)
            val bytes = r.body?.bytes() ?: throw IOException("Gambar kosong")
            if (bytes.isEmpty()) throw IOException("Gambar kosong")
            val ext = when {
                "webp" in ctype || directUrl.substringBefore('?').endsWith(".webp", true) -> "webp"
                "png" in ctype || directUrl.substringBefore('?').endsWith(".png", true) -> "png"
                else -> "jpg"
            }
            return bytes to ext
        }
    }

    private suspend fun registerDownloadedChapter(job: DlJob, chFile: DlChapterFile) {
        val key = "${job.src}|${job.id}"
        val fallbackCover = job.cover.ifBlank { CbzSupport.firstPageCoverUrl(app, chFile.pathOrUri) }
        withContext(Dispatchers.Main) {
            // pemindaian folder bisa menemukan file ini lebih dulu dan mencatatnya sebagai komik tersendiri
            for (o in saved.filter { it.key != key && it.src == LOCAL_SRC && it.files.any { f -> f.pathOrUri == chFile.pathOrUri } }) {
                val rest = o.files.filter { it.pathOrUri != chFile.pathOrUri }; val at = saved.indexOf(o)
                if (rest.isEmpty()) saved.removeAt(at) else saved[at] = DlSaved(o.key, o.src, o.id, o.title, o.cover, rest, o.isExternalPick)
            }
            val idx = saved.indexOfFirst { it.key == key }
            if (idx >= 0) {
                val cur = saved[idx]
                val merged = (cur.files.filterNot { it.ch == chFile.ch } + chFile)
                    .sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.ch, b.ch) }
                saved[idx] = DlSaved(key, job.src, job.id, job.title, cur.cover.ifBlank { fallbackCover }, merged, isExternalPick = false)
            } else {
                saved.add(0, DlSaved(key, job.src, job.id, job.title, fallbackCover, listOf(chFile), isExternalPick = false))
            }
        }
        persistSaved()
    }

    // ----------------------------------------------------------------------------------------- persistensi & pemindaian folder

    private suspend fun loadSavedFromDisk() {
        if (!indexFile.exists()) return
        val loaded = ArrayList<DlSaved>()
        runCatching {
            val arr = JSONArray(indexFile.readText())
            for (i in 0 until arr.length()) {
                val o = arr.getJSONObject(i)
                val filesArr = o.optJSONArray("files") ?: continue
                val files = ArrayList<DlChapterFile>()
                for (k in 0 until filesArr.length()) {
                    val fo = filesArr.optJSONObject(k) ?: continue
                    val p = fo.optString("p")
                    if (p.isNotEmpty() && DownloadStorage.exists(app, p)) {
                        val b = fo.optLong("b").let { if (it > 0L) it else DownloadStorage.lengthOf(app, p) }
                        files += DlChapterFile(
                            ch = fo.optString("ch", "1"),
                            pathOrUri = p,
                            bytes = b,
                            format = fo.optString("fmt", "CBZ"),
                            savedAt = fo.optLong("sa", System.currentTimeMillis()),
                            lastOpenedAt = fo.optLong("oa", System.currentTimeMillis()),
                            finishedReadAt = fo.optLong("fa", 0L),
                        )
                    }
                }
                if (files.isNotEmpty()) {
                    val key = o.optString("k").ifEmpty { "${o.optString("src", LOCAL_SRC)}|${o.optString("id")}" }
                    val extPick = o.optBoolean("ext", false)
                    var cover = o.optString("c")
                    if (cover.isBlank()) cover = CbzSupport.firstPageCoverUrl(app, files.first().pathOrUri)
                    val entry = DlSaved(
                        key = key,
                        src = o.optString("src", LOCAL_SRC),
                        id = o.optString("id", key),
                        title = o.optString("t", "Komik"),
                        cover = cover,
                        files = files.sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.ch, b.ch) },
                        isExternalPick = extPick,
                    )
                    if (extPick) synchronized(transientLocals) { transientLocals[key] = entry }
                    loaded += entry
                }
            }
        }
        withContext(Dispatchers.Main) {
            saved.clear()
            saved.addAll(loaded)
        }
    }

    private suspend fun rescanInternal() {
        withContext(Dispatchers.Main) { scanning = true }
        try {
            // 1. Cari entri yang filenya sudah hilang dari penyimpanan. Pemindaian bisa lama, jadi hasilnya dicatat dulu dan baru
            //    diterapkan ke daftar TERBARU di akhir: chapter yang selesai diunduh sementara itu tidak boleh ikut terbuang.
            val current = withContext(Dispatchers.Main) { saved.toList() }
            val gone = HashSet<String>()
            val sizes = HashMap<String, Long>()
            val covers = HashMap<String, String>()
            val knownPaths = HashSet<String>()
            for (s in current) {
                for (f in s.files) {
                    if (!DownloadStorage.exists(app, f.pathOrUri)) { gone += f.pathOrUri; continue }
                    knownPaths += f.pathOrUri.lowercase(Locale.ROOT)
                    if (f.bytes <= 0L) sizes[f.pathOrUri] = DownloadStorage.lengthOf(app, f.pathOrUri)
                }
                if (s.cover.isBlank()) s.files.firstOrNull { it.pathOrUri !in gone }?.let { covers[s.key] = CbzSupport.firstPageCoverUrl(app, it.pathOrUri) }
            }

            // 2. Pindai file .cbz / .zip baru di Documents/Ninokuu/Ninokuu Manga
            val scanned = DownloadStorage.scanMangaArchives(app)
            val newByTitle = LinkedHashMap<String, MutableList<Pair<DownloadStorage.ScannedArchive, String>>>()
            for (arc in scanned) {
                if (arc.pathOrUri.lowercase(Locale.ROOT) in knownPaths) continue
                // Pastikan arsip benar-benar punya minimal 1 gambar
                val firstCover = CbzSupport.firstPageCoverUrl(app, arc.pathOrUri)
                if (firstCover.isEmpty()) continue
                val (title, chLabel) = KomikStorageLogic.guessTitleAndChapter(arc.name, arc.parentName)
                newByTitle.getOrPut(title) { ArrayList() }.add(arc to chLabel)
            }

            val found = newByTitle.map { (title, list) ->
                val files = list.map { (arc, ch) ->
                    DlChapterFile(
                        ch = ch,
                        pathOrUri = arc.pathOrUri,
                        bytes = arc.bytes,
                        format = if (arc.name.endsWith(".zip", true)) "ZIP" else "CBZ",
                        savedAt = arc.modifiedAt,
                        lastOpenedAt = arc.modifiedAt,
                    )
                }.sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.ch, b.ch) }
                Triple(title, files, CbzSupport.firstPageCoverUrl(app, files.first().pathOrUri))
            }

            withContext(Dispatchers.Main) {
                val list = saved.mapNotNullTo(ArrayList()) { s ->
                    val files = s.files.filter { it.pathOrUri !in gone }.map { f -> sizes[f.pathOrUri]?.let { f.copy(bytes = it) } ?: f }
                    if (files.isEmpty()) null else DlSaved(s.key, s.src, s.id, s.title, s.cover.ifBlank { covers[s.key].orEmpty() }, files, s.isExternalPick)
                }
                val now = list.flatMapTo(HashSet()) { s -> s.files.map { it.pathOrUri.lowercase(Locale.ROOT) } }
                for ((title, files, cover) in found) {
                    val fresh = files.filter { it.pathOrUri.lowercase(Locale.ROOT) !in now }
                    if (fresh.isEmpty()) continue
                    val key = "scan|" + title.lowercase(Locale.ROOT)
                    val i = list.indexOfFirst { it.key == key }
                    if (i < 0) list += DlSaved(key, LOCAL_SRC, key, title, cover, fresh, isExternalPick = false)
                    else list[i] = list[i].let { cur ->
                        DlSaved(cur.key, cur.src, cur.id, cur.title, cur.cover, (cur.files + fresh).sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.ch, b.ch) }, cur.isExternalPick)
                    }
                }
                saved.clear()
                saved.addAll(list)
            }
            enforceRetention(onExitChapter = null)
            persistSaved()
        } finally {
            withContext(Dispatchers.Main) { scanning = false }
        }
    }

    /**
     * Terapkan aturan `autoDelete` ("never" | "now" | "1d" | "7d") dan `purgeOld` (> 30 hari tidak dibuka).
     * Mengembalikan `true` bila ada file yang dihapus.
     */
    private suspend fun enforceRetention(onExitChapter: String?): Boolean {
        val now = System.currentTimeMillis()
        val autoMode = _autoDelete
        val purge30 = _purgeOld
        if (autoMode == "never" && !purge30) return false

        val snapshot = withContext(Dispatchers.Main) { saved.toList() }
        val removed = HashSet<String>()

        for (s in snapshot) {
            if (s.isExternalPick) continue
            for (f in s.files) {
                val dropByRead = when (autoMode) {
                    "now" -> f.finishedReadAt > 0L && (onExitChapter == null || f.pathOrUri == onExitChapter)
                    "1d" -> f.finishedReadAt > 0L && (now - f.finishedReadAt) >= DAY_MS
                    "7d" -> f.finishedReadAt > 0L && (now - f.finishedReadAt) >= 7 * DAY_MS
                    else -> false
                }
                val dropByOld = purge30 && f.lastOpenedAt > 0L && (now - f.lastOpenedAt) >= 30 * DAY_MS
                if (dropByRead || dropByOld) {
                    DownloadStorage.deleteTarget(app, f.pathOrUri)
                    removed += f.pathOrUri
                }
            }
        }

        // hanya yang dihapus yang dilepas dari daftar: isinya bisa bertambah selagi file dihapus
        if (removed.isNotEmpty()) withContext(Dispatchers.Main) {
            val list = saved.mapNotNull { s -> if (s.files.none { it.pathOrUri in removed }) s else s.files.filter { it.pathOrUri !in removed }.takeIf { it.isNotEmpty() }?.let { DlSaved(s.key, s.src, s.id, s.title, s.cover, it, s.isExternalPick) } }
            saved.clear()
            saved.addAll(list)
        }
        return removed.isNotEmpty()
    }

    @Synchronized
    private fun persistSaved() {
        if (!::app.isInitialized) return
        runCatching {
            val arr = JSONArray()
            saved.toList().forEach { s ->
                val fa = JSONArray()
                s.files.forEach { f ->
                    fa.put(
                        JSONObject()
                            .put("ch", f.ch)
                            .put("p", f.pathOrUri)
                            .put("b", f.bytes)
                            .put("fmt", f.format)
                            .put("sa", f.savedAt)
                            .put("oa", f.lastOpenedAt)
                            .put("fa", f.finishedReadAt),
                    )
                }
                arr.put(
                    JSONObject()
                        .put("k", s.key)
                        .put("src", s.src)
                        .put("id", s.id)
                        .put("t", s.title)
                        .put("c", s.cover)
                        .put("ext", s.isExternalPick)
                        .put("files", fa),
                )
            }
            indexFile.writeText(arr.toString())
        }
    }

    private fun queryDisplayName(ctx: Context, uri: Uri): String = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getString(0).orEmpty() else ""
        }.orEmpty()
    }.getOrDefault("")

    private fun querySize(ctx: Context, uri: Uri): Long = runCatching {
        ctx.contentResolver.query(uri, arrayOf(OpenableColumns.SIZE), null, null, null)?.use { c ->
            if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
        } ?: 0L
    }.getOrDefault(0L)

    suspend fun autoHideDone() {
        while (true) {
            delay(1000)
            if (doneNote != null && active == null) {
                delay(4000)
                if (active == null) doneNote = null
            }
        }
    }
}
