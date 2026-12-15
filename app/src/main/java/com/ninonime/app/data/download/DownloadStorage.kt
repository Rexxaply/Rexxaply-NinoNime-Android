package com.ninonime.app.data.download

import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.DocumentsContract
import android.provider.MediaStore
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KomikStorageLogic
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.security.MessageDigest
import java.util.Locale

/**
 * Pengelola lokasi penyimpanan folder HP **khusus Manga Ninokuu** (`Documents/Ninokuu/Ninokuu Manga` atau folder SAF pilihan pengguna).
 *
 * PENTING: Unduhan video NinoNime (`Downloads.kt`) DILARANG memakai pengelola ini dan hanya disimpan secara privat
 * di `context.filesDir/downloads` di dalam sandbox aplikasi.
 */
object DownloadStorage {
    private const val PREF_TREE_URI = "nk_manga_tree_uri"
    private const val PREF_TREE_LABEL = "nk_manga_tree_label"

    data class SavedTarget(val pathOrUri: String, val bytes: Long)
    data class ScannedArchive(val pathOrUri: String, val name: String, val parentName: String, val bytes: Long, val modifiedAt: Long)

    var customTreeUri by mutableStateOf("")
        private set
    var customTreeLabel by mutableStateOf("")
        private set
    var revision by mutableStateOf(0)
        private set

    private var loaded = false

    fun ensure(ctx: Context) {
        if (loaded) return
        loaded = true
        runCatching {
            val sp = Supa.prefs()
            customTreeUri = sp.getString(PREF_TREE_URI, "").orEmpty()
            customTreeLabel = sp.getString(PREF_TREE_LABEL, "").orEmpty()
        }
        CustomCovers.ensure(ctx)
    }

    val isCustom: Boolean get() = customTreeUri.isNotEmpty()
    val rootLabel: String get() = customTreeLabel.ifBlank { KomikStorageLogic.DEFAULT_ROOT_LABEL }

    fun mangaFolderLabel(): String = KomikStorageLogic.displayMangaPath(rootLabel)

    /** Simpan folder root pilihan pengguna dari SAF (`OpenDocumentTree`) khusus Manga Ninokuu. */
    fun setCustomRoot(ctx: Context, treeUri: Uri): Boolean {
        ensure(ctx)
        val app = ctx.applicationContext
        val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        val ok = runCatching { app.contentResolver.takePersistableUriPermission(treeUri, flags) }.isSuccess
        val treeName = queryTreeName(app, treeUri)
        if (!ok || treeName == null) return false
        val old = customTreeUri
        if (old.isNotEmpty() && old != treeUri.toString()) {
            runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        val docId = runCatching { DocumentsContract.getTreeDocumentId(treeUri) }.getOrDefault("")
        val label = KomikStorageLogic.formatTreeRootLabel(docId, treeName)
        customTreeUri = treeUri.toString()
        customTreeLabel = label
        Supa.prefs().edit().putString(PREF_TREE_URI, customTreeUri).putString(PREF_TREE_LABEL, customTreeLabel).apply()
        revision++
        return true
    }

    /** Kembalikan lokasi penyimpanan komik ke bawaan (`Internal / Documents / Ninokuu`). */
    fun resetToDefault(ctx: Context) {
        ensure(ctx)
        val app = ctx.applicationContext
        val old = customTreeUri
        if (old.isNotEmpty()) {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(old), flags) }
        }
        customTreeUri = ""
        customTreeLabel = ""
        Supa.prefs().edit().remove(PREF_TREE_URI).remove(PREF_TREE_LABEL).apply()
        revision++
    }

    /** Folder publik bawaan `Documents/Ninokuu/Ninokuu Manga`. */
    fun defaultPublicMangaFolder(): File {
        val docs = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS)
        return File(File(docs, KomikStorageLogic.ROOT_DIR_NAME), KomikStorageLogic.MANGA_SUBFOLDER)
    }

    /** Folder fallback aplikasi bila perangkat memblokir akses tulis publik maupun MediaStore. */
    fun fallbackAppMangaFolder(ctx: Context): File {
        val base = ctx.applicationContext.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: ctx.applicationContext.filesDir
        return File(File(base, KomikStorageLogic.ROOT_DIR_NAME), KomikStorageLogic.MANGA_SUBFOLDER).apply {
            mkdirs()
            ensureNoMedia(this)
        }
    }

    private fun ensureNoMedia(dir: File) {
        runCatching {
            val f = File(dir, ".nomedia")
            if (!f.exists()) f.createNewFile()
        }
    }

    /** Cek apakah berkas komik lokal (`File` path atau `content://` URI) masih ada di HP. */
    fun exists(ctx: Context, pathOrUri: String): Boolean {
        if (pathOrUri.isBlank()) return false
        return if (pathOrUri.startsWith("content://")) {
            runCatching {
                val u = Uri.parse(pathOrUri)
                ctx.applicationContext.contentResolver.query(u, arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID), null, null, null)?.use { it.moveToFirst() } == true
            }.getOrDefault(false)
        } else {
            val f = if (pathOrUri.startsWith("file://")) File(Uri.parse(pathOrUri).path.orEmpty()) else File(pathOrUri)
            f.exists()
        }
    }

    /** Ukuran byte berkas komik (`File` path atau `content://` URI). */
    fun lengthOf(ctx: Context, pathOrUri: String): Long {
        if (pathOrUri.isBlank()) return 0L
        return if (pathOrUri.startsWith("content://")) {
            runCatching {
                val u = Uri.parse(pathOrUri)
                ctx.applicationContext.contentResolver.query(u, arrayOf(DocumentsContract.Document.COLUMN_SIZE), null, null, null)?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getLong(0) else 0L
                } ?: 0L
            }.getOrDefault(0L)
        } else {
            val f = if (pathOrUri.startsWith("file://")) File(Uri.parse(pathOrUri).path.orEmpty()) else File(pathOrUri)
            if (f.isDirectory) f.walkTopDown().filter { it.isFile }.sumOf { it.length() } else f.length()
        }
    }

    /** Hapus berkas atau folder komik (`File` path maupun `content://` URI). */
    fun deleteTarget(ctx: Context, pathOrUri: String) {
        if (pathOrUri.isBlank()) return
        val app = ctx.applicationContext
        if (pathOrUri.startsWith("content://")) {
            val u = Uri.parse(pathOrUri)
            val deleted = runCatching { DocumentsContract.deleteDocument(app.contentResolver, u) }.getOrDefault(false)
            if (!deleted) runCatching { app.contentResolver.delete(u, null, null) }
        } else {
            val f = if (pathOrUri.startsWith("file://")) File(Uri.parse(pathOrUri).path.orEmpty()) else File(pathOrUri)
            runCatching {
                val parent = f.parentFile
                if (f.isDirectory) f.deleteRecursively() else f.delete()
                if (parent != null && parent.name != KomikStorageLogic.MANGA_SUBFOLDER && parent.name != KomikStorageLogic.ROOT_DIR_NAME) {
                    val rem = parent.listFiles()?.filter { it.name != ".nomedia" }
                    if (rem != null && rem.isEmpty()) parent.deleteRecursively()
                }
            }
        }
    }

    /**
     * Simpan berkas komik [sourceFile] ke `<Root>/Ninokuu Manga/<seriesDir>/<fileName>`:
     * 1. Bila pengguna memilih folder kustom SAF -> tulis lewat `DocumentsContract`.
     * 2. Bila lokasi bawaan -> tulis ke `Documents/Ninokuu/Ninokuu Manga/<seriesDir>/<fileName>` (`File` langsung atau `MediaStore.Files` di Android 10+).
     * 3. Fallback aman ke penyimpanan dokumen aplikasi bila perangkat menolak keduanya.
     */
    fun saveMangaFile(
        ctx: Context,
        seriesDir: String,
        fileName: String,
        mimeType: String,
        sourceFile: File,
    ): SavedTarget {
        ensure(ctx)
        val app = ctx.applicationContext
        val safeSeries = seriesDir.trim().takeIf { it.isNotEmpty() }?.let { KomikStorageLogic.safeFileName(it) }.orEmpty()
        val bytes = sourceFile.length()

        // 1. Folder SAF kustom
        if (customTreeUri.isNotEmpty()) {
            val tree = runCatching { Uri.parse(customTreeUri) }.getOrNull()
            if (tree != null) {
                val safSaved = runCatching { saveViaSafTree(app, tree, safeSeries, fileName, mimeType, sourceFile) }.getOrNull()
                if (safSaved != null) return SavedTarget(safSaved, bytes)
            }
        }

        // 2. Jalur langsung File di Documents/Ninokuu/Ninokuu Manga
        val directSaved = runCatching {
            val subDir = defaultPublicMangaFolder()
            val targetDir = if (safeSeries.isEmpty()) subDir else File(subDir, safeSeries)
            if (targetDir.exists() || targetDir.mkdirs()) {
                ensureNoMedia(subDir)
                val dest = File(targetDir, fileName)
                if (dest.exists()) dest.delete()
                sourceFile.copyTo(dest, overwrite = true)
                if (dest.exists() && dest.length() > 0L) dest.absolutePath else null
            } else null
        }.getOrNull()
        if (directSaved != null) return SavedTarget(directSaved, bytes)

        // 3. MediaStore.Files (Android 10+ Scoped Storage untuk Documents/Ninokuu/Ninokuu Manga)
        if (Build.VERSION.SDK_INT >= 29) {
            val msSaved = runCatching { saveViaMediaStore(app, safeSeries, fileName, mimeType, sourceFile) }.getOrNull()
            if (msSaved != null) return SavedTarget(msSaved, bytes)
        }

        // 4. Fallback aman
        val fbSub = fallbackAppMangaFolder(app)
        val fbDir = (if (safeSeries.isEmpty()) fbSub else File(fbSub, safeSeries)).apply { mkdirs() }
        val fbDest = File(fbDir, fileName)
        if (fbDest.exists()) fbDest.delete()
        sourceFile.copyTo(fbDest, overwrite = true)
        return SavedTarget(fbDest.absolutePath, fbDest.length())
    }

    private fun saveViaSafTree(
        app: Context,
        tree: Uri,
        safeSeries: String,
        fileName: String,
        mimeType: String,
        sourceFile: File,
    ): String? {
        val rootName = queryTreeName(app, tree) ?: return null
        val segments = ArrayList<String>()
        segments += KomikStorageLogic.resolveTreeMangaPlan(rootName)
        if (safeSeries.isNotEmpty()) segments += safeSeries
        var curDocId = DocumentsContract.getTreeDocumentId(tree)
        for (seg in segments) {
            curDocId = findOrCreateChildDir(app, tree, curDocId, seg) ?: return null
        }
        findChild(app, tree, curDocId, fileName)?.let { existingId ->
            val oldUri = DocumentsContract.buildDocumentUriUsingTree(tree, existingId)
            runCatching { DocumentsContract.deleteDocument(app.contentResolver, oldUri) }
        }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(tree, curDocId)
        val created = DocumentsContract.createDocument(app.contentResolver, parentUri, mimeType, fileName) ?: return null
        app.contentResolver.openOutputStream(created, "w")?.use { out ->
            FileInputStream(sourceFile).use { ins -> ins.copyTo(out, 64 * 1024) }
        } ?: return null
        return created.toString()
    }

    @androidx.annotation.RequiresApi(29)
    private fun saveViaMediaStore(
        app: Context,
        safeSeries: String,
        fileName: String,
        mimeType: String,
        sourceFile: File,
    ): String? {
        val relPath = KomikStorageLogic.mediaStoreMangaRelativePath(safeSeries)
        val col = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        runCatching {
            app.contentResolver.delete(
                col,
                "${MediaStore.MediaColumns.RELATIVE_PATH}=? AND ${MediaStore.MediaColumns.DISPLAY_NAME}=?",
                arrayOf(relPath, fileName),
            )
        }
        val cv = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, fileName)
            put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
            put(MediaStore.MediaColumns.RELATIVE_PATH, relPath)
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri = app.contentResolver.insert(col, cv) ?: return null
        try {
            app.contentResolver.openOutputStream(uri, "w")?.use { out ->
                FileInputStream(sourceFile).use { ins -> ins.copyTo(out, 64 * 1024) }
            } ?: run {
                app.contentResolver.delete(uri, null, null)
                return null
            }
            val done = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            app.contentResolver.update(uri, done, null, null)
            val dataPath = runCatching {
                app.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.DATA), null, null, null)?.use { c ->
                    if (c.moveToFirst() && !c.isNull(0)) c.getString(0) else null
                }
            }.getOrNull()
            if (!dataPath.isNullOrBlank() && File(dataPath).canRead()) return dataPath
            return uri.toString()
        } catch (e: Exception) {
            runCatching { app.contentResolver.delete(uri, null, null) }
            return null
        }
    }

    /**
     * Pindai seluruh file `.cbz` / `.zip` yang ada di `Documents/Ninokuu` & `Documents/Ninokuu/Ninokuu Manga`
     * (mencakup folder SAF kustom, direktori publik, MediaStore, dan fallback folder app).
     */
    fun scanMangaArchives(ctx: Context): List<ScannedArchive> {
        ensure(ctx)
        val app = ctx.applicationContext
        val out = LinkedHashMap<String, ScannedArchive>()

        // 1. Pindai pohon SAF kustom bila diatur
        if (customTreeUri.isNotEmpty()) {
            runCatching {
                val tree = Uri.parse(customTreeUri)
                val rootName = queryTreeName(app, tree)
                if (rootName != null) {
                    val plan = KomikStorageLogic.resolveTreeMangaPlan(rootName)
                    var docId: String? = DocumentsContract.getTreeDocumentId(tree)
                    for (seg in plan) {
                        docId = if (docId != null) findChildDir(app, tree, docId, seg) else null
                    }
                    if (docId != null) {
                        walkSafArchives(app, tree, docId, "", 0, out)
                    } else if (rootName.equals(KomikStorageLogic.ROOT_DIR_NAME, ignoreCase = true)) {
                        // Bila pengguna menaruh CBZ langsung di root Ninokuu tanpa subfolder Ninokuu Manga, tetap ikut terpindai
                        walkSafArchives(app, tree, DocumentsContract.getTreeDocumentId(tree), "", 0, out)
                    }
                }
            }
        }

        // 2. Pindai direktori publik Documents/Ninokuu/Ninokuu Manga (dan file CBZ langsung di Documents/Ninokuu)
        runCatching {
            val pubRoot = File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOCUMENTS), KomikStorageLogic.ROOT_DIR_NAME)
            val pubManga = File(pubRoot, KomikStorageLogic.MANGA_SUBFOLDER)
            if (pubManga.exists() && pubManga.isDirectory) walkFileArchives(pubManga, "", 0, out)
            if (pubRoot.exists() && pubRoot.isDirectory) {
                pubRoot.listFiles()?.filter { it.isFile && KomikStorageLogic.isArchiveName(it.name) && it.length() > 0L }?.forEach { f ->
                    val key = f.absolutePath.lowercase(Locale.ROOT)
                    if (!out.containsKey(key)) out[key] = ScannedArchive(f.absolutePath, f.name, "", f.length(), f.lastModified())
                }
            }
        }

        // 3. Pindai MediaStore (Android 10+) untuk file di Documents/Ninokuu/Ninokuu Manga
        if (Build.VERSION.SDK_INT >= 29) {
            runCatching { scanMediaStoreArchives(app, out) }
        }

        // 4. Pindai direktori fallback aplikasi
        runCatching {
            val fbDir = File(File(app.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS) ?: app.filesDir, KomikStorageLogic.ROOT_DIR_NAME), KomikStorageLogic.MANGA_SUBFOLDER)
            if (fbDir.exists() && fbDir.isDirectory) walkFileArchives(fbDir, "", 0, out)
        }

        return out.values.toList()
    }

    private fun walkFileArchives(dir: File, parentLabel: String, depth: Int, out: LinkedHashMap<String, ScannedArchive>) {
        if (depth > 4) return
        val list = dir.listFiles() ?: return
        for (f in list) {
            if (f.name.startsWith(".")) continue
            if (f.isDirectory) {
                walkFileArchives(f, f.name, depth + 1, out)
            } else if (f.isFile && KomikStorageLogic.isArchiveName(f.name) && f.length() > 0L) {
                val key = f.absolutePath.lowercase(Locale.ROOT)
                if (!out.containsKey(key)) {
                    out[key] = ScannedArchive(f.absolutePath, f.name, parentLabel, f.length(), f.lastModified())
                }
            }
        }
    }

    private fun walkSafArchives(
        app: Context,
        tree: Uri,
        docId: String,
        parentLabel: String,
        depth: Int,
        out: LinkedHashMap<String, ScannedArchive>,
    ) {
        if (depth > 4) return
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
            DocumentsContract.Document.COLUMN_SIZE,
            DocumentsContract.Document.COLUMN_LAST_MODIFIED,
        )
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
        val subDirs = ArrayList<Pair<String, String>>()
        app.contentResolver.query(kids, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (name.startsWith(".")) continue
                val mime = c.getString(2).orEmpty()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    subDirs += name to id
                } else if (KomikStorageLogic.isArchiveName(name)) {
                    val sz = if (c.isNull(3)) 0L else c.getLong(3)
                    val mod = if (c.isNull(4)) System.currentTimeMillis() else c.getLong(4)
                    val docUri = DocumentsContract.buildDocumentUriUsingTree(tree, id)
                    val realFile = resolvePrimaryFileFromDocId(id)?.takeIf { it.exists() && it.canRead() }
                    val pathOrUri = realFile?.absolutePath ?: docUri.toString()
                    val dedupKey = (realFile?.absolutePath ?: docUri.toString()).lowercase(Locale.ROOT)
                    if (!out.containsKey(dedupKey)) {
                        out[dedupKey] = ScannedArchive(pathOrUri, name, parentLabel, if (sz > 0L) sz else (realFile?.length() ?: 0L), mod)
                    }
                }
            }
        }
        for ((subName, subId) in subDirs) {
            walkSafArchives(app, tree, subId, subName, depth + 1, out)
        }
    }

    @androidx.annotation.RequiresApi(29)
    private fun scanMediaStoreArchives(app: Context, out: LinkedHashMap<String, ScannedArchive>) {
        val col = MediaStore.Files.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val prefix = KomikStorageLogic.mediaStoreMangaRelativePath()
        val proj = arrayOf(
            MediaStore.MediaColumns._ID,
            MediaStore.MediaColumns.DISPLAY_NAME,
            MediaStore.MediaColumns.RELATIVE_PATH,
            MediaStore.MediaColumns.SIZE,
            MediaStore.MediaColumns.DATE_MODIFIED,
            MediaStore.MediaColumns.DATA,
        )
        app.contentResolver.query(
            col,
            proj,
            "${MediaStore.MediaColumns.RELATIVE_PATH} LIKE ?",
            arrayOf("$prefix%"),
            null,
        )?.use { c ->
            while (c.moveToNext()) {
                val id = c.getLong(0)
                val name = c.getString(1) ?: continue
                if (!KomikStorageLogic.isArchiveName(name)) continue
                val rel = c.getString(2).orEmpty().removePrefix(prefix).trim('/')
                val parent = rel.substringAfterLast('/', rel)
                val sz = if (c.isNull(3)) 0L else c.getLong(3)
                val modSec = if (c.isNull(4)) 0L else c.getLong(4)
                val dataPath = if (c.isNull(5)) null else c.getString(5)
                val realFile = dataPath?.let(::File)?.takeIf { it.exists() && it.canRead() }
                val contentUri = Uri.withAppendedPath(col, id.toString()).toString()
                val pathOrUri = realFile?.absolutePath ?: contentUri
                val key = (realFile?.absolutePath ?: contentUri).lowercase(Locale.ROOT)
                if (!out.containsKey(key)) {
                    out[key] = ScannedArchive(pathOrUri, name, parent, sz, if (modSec > 0) modSec * 1000L else System.currentTimeMillis())
                }
            }
        }
    }

    fun resolvePrimaryFileFromDocId(docId: String): File? {
        if (!docId.startsWith("primary:", ignoreCase = true)) return null
        val rel = docId.substringAfter(':').trimStart('/')
        if (rel.isEmpty()) return null
        return File(Environment.getExternalStorageDirectory(), rel)
    }

    private fun queryTreeName(app: Context, tree: Uri): String? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, DocumentsContract.getTreeDocumentId(tree))
        app.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0).orEmpty() else null
        }
    }.getOrNull()

    private fun findChild(app: Context, tree: Uri, parentDocId: String, targetName: String): String? = runCatching {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val cols = arrayOf(DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME)
        app.contentResolver.query(kids, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                if (name.equals(targetName, ignoreCase = true)) return@use id
            }
            null
        }
    }.getOrNull()

    private fun findChildDir(app: Context, tree: Uri, parentDocId: String, dirName: String): String? = runCatching {
        val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, parentDocId)
        val cols = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE,
        )
        app.contentResolver.query(kids, cols, null, null, null)?.use { c ->
            while (c.moveToNext()) {
                val id = c.getString(0) ?: continue
                val name = c.getString(1) ?: continue
                val mime = c.getString(2).orEmpty()
                if (mime == DocumentsContract.Document.MIME_TYPE_DIR && name.equals(dirName, ignoreCase = true)) return@use id
            }
            null
        }
    }.getOrNull()

    private fun findOrCreateChildDir(app: Context, tree: Uri, parentDocId: String, dirName: String): String? {
        findChildDir(app, tree, parentDocId, dirName)?.let { return it }
        val parentUri = DocumentsContract.buildDocumentUriUsingTree(tree, parentDocId)
        val created = runCatching {
            DocumentsContract.createDocument(app.contentResolver, parentUri, DocumentsContract.Document.MIME_TYPE_DIR, dirName)
        }.getOrNull() ?: return null
        return runCatching { DocumentsContract.getDocumentId(created) }.getOrNull()
    }
}

/**
 * Penyimpanan sampul kustom lokal di `context.filesDir/custom_covers/` (internal privat aplikasi)
 * untuk item di Unduhan Ninokuu (Manga / CBZ / ZIP) dan Unduhan NinoNime (Video).
 */
object CustomCovers {
    private const val PREF_KEY = "dl_custom_covers_v1"
    val map = mutableStateMapOf<String, String>()
    private var loaded = false

    fun videoKey(animeId: Int): String = "video:$animeId"
    fun komikKey(itemKey: String): String = "komik:$itemKey"

    fun ensure(ctx: Context) {
        if (loaded) return
        loaded = true
        val app = ctx.applicationContext
        runCatching {
            val raw = Supa.prefs().getString(PREF_KEY, "{}").orEmpty()
            val obj = JSONObject(raw)
            val keys = obj.keys()
            while (keys.hasNext()) {
                val k = keys.next()
                val path = obj.optString(k)
                if (path.isNotEmpty() && File(path).exists()) {
                    map[k] = Uri.fromFile(File(path)).toString()
                }
            }
        }
        runCatching {
            val dir = coverDir(app)
            val activePaths = map.values.mapNotNull { Uri.parse(it).path }.toSet()
            dir.listFiles()?.forEach { f -> if (f.absolutePath !in activePaths) f.delete() }
        }
    }

    private fun coverDir(ctx: Context): File = File(ctx.applicationContext.filesDir, "custom_covers").apply { mkdirs() }

    private fun savePrefs() {
        runCatching {
            val obj = JSONObject()
            map.forEach { (k, u) ->
                val p = Uri.parse(u).path
                if (!p.isNullOrEmpty()) obj.put(k, p)
            }
            Supa.prefs().edit().putString(PREF_KEY, obj.toString()).apply()
        }
    }

    fun coverOf(key: String, defaultCover: String): String = map[key]?.takeIf { it.isNotEmpty() } ?: defaultCover

    fun hasCustom(key: String): Boolean = map.containsKey(key)

    /** Simpan gambar pilihan galeri sebagai sampul kustom privat di `filesDir/custom_covers/` untuk [key]. */
    suspend fun setFromUri(ctx: Context, key: String, sourceUri: Uri): Boolean = withContext(Dispatchers.IO) {
        ensure(ctx)
        val app = ctx.applicationContext
        runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            app.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, bounds) }
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return@runCatching false

            var sample = 1
            while (bounds.outWidth / sample > 1400 || bounds.outHeight / sample > 2000) sample *= 2
            val decodeOpts = BitmapFactory.Options().apply { inSampleSize = sample }
            val raw = app.contentResolver.openInputStream(sourceUri)?.use { BitmapFactory.decodeStream(it, null, decodeOpts) }
                ?: return@runCatching false

            val maxW = 640
            val bmp = if (raw.width > maxW) {
                val h = (raw.height.toFloat() * maxW / raw.width).toInt().coerceAtLeast(1)
                Bitmap.createScaledBitmap(raw, maxW, h, true).also { if (it !== raw) raw.recycle() }
            } else raw

            val hash = sha1(key).take(16)
            val outFile = File(coverDir(app), "${hash}_${System.currentTimeMillis()}.jpg")
            FileOutputStream(outFile).use { out -> bmp.compress(Bitmap.CompressFormat.JPEG, 86, out) }
            bmp.recycle()
            if (!outFile.exists() || outFile.length() <= 0L) return@runCatching false

            val oldPath = map[key]?.let { Uri.parse(it).path }
            withContext(Dispatchers.Main) {
                map[key] = Uri.fromFile(outFile).toString()
                savePrefs()
            }
            if (!oldPath.isNullOrEmpty() && oldPath != outFile.absolutePath) runCatching { File(oldPath).delete() }
            true
        }.getOrDefault(false)
    }

    /** Reset kembali ke sampul bawaan. */
    fun reset(ctx: Context, key: String) {
        ensure(ctx)
        val old = map.remove(key)
        savePrefs()
        val oldPath = old?.let { Uri.parse(it).path }
        if (!oldPath.isNullOrEmpty()) runCatching { File(oldPath).delete() }
    }

    private fun sha1(s: String): String =
        MessageDigest.getInstance("SHA-1").digest(s.toByteArray(Charsets.UTF_8)).joinToString("") { "%02x".format(it) }
}
