package com.ninonime.app.data.komik

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import coil.ImageLoader
import coil.decode.DataSource
import coil.decode.ImageSource
import coil.fetch.FetchResult
import coil.fetch.Fetcher
import coil.fetch.SourceResult
import coil.request.Options
import com.ninonime.app.data.download.DownloadStorage
import okio.Buffer
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.ZipFile

/**
 * Pembaca halaman gambar dari arsip `.cbz` / `.zip` dan folder gambar lokal:
 * - Setiap halaman di dalam arsip direpresentasikan sebagai URI `cbz://page?arc=<b64url>&ent=<b64url>`.
 * - [CbzCoilFetcher] mengambil byte halaman tunggal langsung dari Central Directory [ZipFile] secara hemat RAM,
 *   sehingga mode Gulir/Slide, sliding-window prefetch, zoom 8x, sampul halaman pertama, dan Share berjalan mulus.
 */
object CbzSupport {
    private const val SCHEME = "cbz"
    private const val HOST = "page"
    private const val MAX_ENTRY_BYTES = 45 * 1024 * 1024
    private const val MAX_CACHE_ARCHIVES = 4

    private fun enc(s: String): String = Base64.getUrlEncoder().withoutPadding().encodeToString(s.toByteArray(Charsets.UTF_8))
    private fun dec(s: String): String? = runCatching { String(Base64.getUrlDecoder().decode(s), Charsets.UTF_8) }.getOrNull()

    fun pageUrl(archivePathOrUri: String, entryName: String): String =
        "$SCHEME://$HOST?arc=${enc(archivePathOrUri)}&ent=${enc(entryName)}"

    fun parsePageUrl(uri: Uri): Pair<String, String>? {
        if (uri.scheme != SCHEME || uri.host != HOST) return null
        val arc = uri.getQueryParameter("arc")?.let(::dec)?.takeIf { it.isNotEmpty() } ?: return null
        val ent = uri.getQueryParameter("ent")?.let(::dec)?.takeIf { it.isNotEmpty() } ?: return null
        return arc to ent
    }

    /**
     * Resolusi berkas `.cbz`/`.zip` ke [File] lokal supaya [ZipFile] bisa melakukan random-access `O(1)` per halaman:
     * - Path file lokal / `file://` -> dipakai langsung tanpa salin.
     * - `content://` di penyimpanan utama (`primary:...`) yang dapat dibaca langsung -> dipakai langsung tanpa salin.
     * - `content://` dari penyedia SAF terisolasi -> di-cache di `cacheDir/cbz_open/` (LRU maks 4 berkas).
     */
    fun resolveZipFile(ctx: Context, pathOrUri: String): File? {
        if (pathOrUri.isBlank()) return null
        if (!pathOrUri.startsWith("content://")) {
            val f = if (pathOrUri.startsWith("file://")) File(Uri.parse(pathOrUri).path.orEmpty()) else File(pathOrUri)
            return f.takeIf { it.exists() && it.isFile && it.length() > 0L }
        }
        val app = ctx.applicationContext
        val u = runCatching { Uri.parse(pathOrUri) }.getOrNull() ?: return null

        // Coba resolusi langsung ke File penyimpanan utama bila diizinkan OS (nol salin)
        runCatching {
            val docId = if (DocumentsContract.isDocumentUri(app, u)) DocumentsContract.getDocumentId(u) else null
            val direct = docId?.let { DownloadStorage.resolvePrimaryFileFromDocId(it) }
            if (direct != null && direct.exists() && direct.isFile && direct.canRead()) return direct
        }

        // Salin satu kali ke cache LRU agar ZipFile bisa seek acak tanpa mendekompres seluruh arsip di RAM
        return synchronized(this) {
            val dir = File(app.cacheDir, "cbz_open").apply { mkdirs() }
            val expectedLen = DownloadStorage.lengthOf(app, pathOrUri)
            val hash = sha1(pathOrUri).take(20)
            val cached = File(dir, "$hash.cbz")
            if (cached.exists() && cached.length() > 0L && (expectedLen <= 0L || cached.length() == expectedLen)) {
                cached.setLastModified(System.currentTimeMillis())
                return@synchronized cached
            }
            val tmp = File(dir, "$hash.tmp")
            val copied = runCatching {
                app.contentResolver.openInputStream(u)?.use { ins ->
                    FileOutputStream(tmp).use { out -> ins.copyTo(out, 64 * 1024) }
                } ?: return@runCatching false
                tmp.exists() && tmp.length() > 0L
            }.getOrDefault(false)
            if (!copied) {
                runCatching { tmp.delete() }
                return@synchronized null
            }
            if (cached.exists()) cached.delete()
            if (!tmp.renameTo(cached)) {
                tmp.copyTo(cached, overwrite = true)
                tmp.delete()
            }
            cached.setLastModified(System.currentTimeMillis())
            trimCache(dir, keep = cached)
            cached
        }
    }

    private fun trimCache(dir: File, keep: File) {
        val files = dir.listFiles()?.filter { it.isFile && it.name.endsWith(".cbz") }?.sortedByDescending { it.lastModified() } ?: return
        if (files.size <= MAX_CACHE_ARCHIVES) return
        files.drop(MAX_CACHE_ARCHIVES).forEach { f -> if (f != keep) runCatching { f.delete() } }
    }

    /**
     * Daftar URL halaman gambar terurut **natural sort** (`1, 2, ..., 10`) dari:
     * - File `.cbz` / `.zip` (`path` atau `content://`)
     * - Folder gambar hasil unduhan format `DIR` (`path` direktori atau `content://` folder dokumen)
     */
    fun openPages(ctx: Context, targetPathOrUri: String): List<String> {
        if (targetPathOrUri.isBlank()) return emptyList()
        val app = ctx.applicationContext

        // 1. Folder gambar lokal biasa
        if (!targetPathOrUri.startsWith("content://")) {
            val f = if (targetPathOrUri.startsWith("file://")) File(Uri.parse(targetPathOrUri).path.orEmpty()) else File(targetPathOrUri)
            if (f.exists() && f.isDirectory) {
                return f.listFiles()
                    ?.filter { it.isFile && KomikStorageLogic.isImageName(it.name) }
                    ?.sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.name, b.name) }
                    ?.map { Uri.fromFile(it).toString() }
                    .orEmpty()
            }
        } else {
            // Cek apakah content:// adalah direktori SAF (format DIR di folder SAF)
            val u = runCatching { Uri.parse(targetPathOrUri) }.getOrNull()
            if (u != null && isSafDirectory(app, u)) {
                return listSafDirectoryImages(app, u)
            }
        }

        // 2. Arsip .cbz / .zip
        val zipFile = resolveZipFile(app, targetPathOrUri) ?: return emptyList()
        val entries = runCatching { KomikStorageLogic.listZipImages(zipFile) }.getOrDefault(emptyList())
        return entries.map { entry -> pageUrl(targetPathOrUri, entry) }
    }

    /** URL halaman gambar pertama sebagai sampul bawaan CBZ/ZIP/Folder bila belum diberi sampul kustom. */
    fun firstPageCoverUrl(ctx: Context, targetPathOrUri: String): String =
        openPages(ctx, targetPathOrUri).firstOrNull().orEmpty()

    /** Baca byte satu entry gambar dari arsip `.cbz`/`.zip`. */
    fun readEntryBytes(ctx: Context, archivePathOrUri: String, entryName: String): ByteArray? {
        val zipFile = resolveZipFile(ctx, archivePathOrUri) ?: return null
        return runCatching {
            ZipFile(zipFile).use { zf ->
                val e = zf.getEntry(entryName) ?: return@use null
                if (e.size > MAX_ENTRY_BYTES) return@use null
                zf.getInputStream(e).use { ins ->
                    val out = java.io.ByteArrayOutputStream(if (e.size > 0) e.size.toInt().coerceAtMost(8 * 1024 * 1024) else 64 * 1024)
                    val buf = ByteArray(32 * 1024)
                    var total = 0
                    while (true) {
                        val n = ins.read(buf)
                        if (n < 0) break
                        total += n
                        if (total > MAX_ENTRY_BYTES) return@use null
                        out.write(buf, 0, n)
                    }
                    out.toByteArray().takeIf { it.isNotEmpty() }
                }
            }
        }.getOrNull()
    }

    private fun isSafDirectory(app: Context, uri: Uri): Boolean = runCatching {
        app.contentResolver.query(uri, arrayOf(DocumentsContract.Document.COLUMN_MIME_TYPE), null, null, null)?.use { c ->
            c.moveToFirst() && c.getString(0) == DocumentsContract.Document.MIME_TYPE_DIR
        } == true
    }.getOrDefault(false)

    private fun listSafDirectoryImages(app: Context, dirDocUri: Uri): List<String> = runCatching {
        val docId = DocumentsContract.getDocumentId(dirDocUri)
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(dirDocUri, docId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        val pairs = ArrayList<Pair<String, String>>()
        app.contentResolver.query(kids, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (!name.startsWith(".") && KomikStorageLogic.isImageName(name)) {
                    pairs += name to DocumentsContract.buildDocumentUriUsingTree(dirDocUri, id).toString()
                }
            }
        }
        pairs.sortedWith { a, b -> KomikStorageLogic.naturalCompare(a.first, b.first) }.map { it.second }
    }.getOrDefault(emptyList())

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}

/** Coil Fetcher untuk memuat halaman gambar tunggal dari URI `cbz://page?arc=...&ent=...`. */
class CbzCoilFetcher(
    private val archivePathOrUri: String,
    private val entryName: String,
    private val options: Options,
) : Fetcher {
    override suspend fun fetch(): FetchResult? {
        val bytes = CbzSupport.readEntryBytes(options.context, archivePathOrUri, entryName) ?: return null
        val buffer = Buffer().apply { write(bytes) }
        val mime = KomikStorageLogic.mimeOfImage(entryName)
        return SourceResult(
            source = ImageSource(buffer, options.context),
            mimeType = mime,
            dataSource = DataSource.DISK,
        )
    }

    class Factory : Fetcher.Factory<Uri> {
        override fun create(data: Uri, options: Options, imageLoader: ImageLoader): Fetcher? {
            val (arc, ent) = CbzSupport.parsePageUrl(data) ?: return null
            return CbzCoilFetcher(arc, ent, options)
        }
    }
}
