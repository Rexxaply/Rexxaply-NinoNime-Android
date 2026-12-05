package com.ninonime.app.data.download

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.setValue
import android.database.Cursor
import android.provider.DocumentsContract
import com.ninonime.app.data.Supa
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/** Satu folder yang ditautkan pengguna (tree URI dari SAF) beserta nama tampilannya. */
data class LocalFolder(val uri: String, val name: String)
/** Satu file video di folder lokal. [uri] = content URI dokumen; tidak ada izin penyimpanan luas yang dipakai. */
data class LocalVideo(val uri: String, val name: String, val size: Long) { val title: String get() = LocalVideoLogic.title(name) }
/** Video dalam satu direktori ([rel] = jalur relatif dari folder tertaut, kosong = folder induknya sendiri), sudah terurut alami. */
data class LocalDir(val rel: String, val videos: List<LocalVideo>)
/** Hasil pindai satu folder; [ok] false = izin hilang / folder sudah tidak ada. */
data class LocalScan(val dirs: List<LocalDir>, val ok: Boolean) { val count get() = dirs.sumOf { it.videos.size } }

/**
 * Folder Lokal (Storage Access Framework): pengguna memilih folder di Penyimpanan Internal maupun SD Card lewat OpenDocumentTree,
 * izin baca disimpan permanen (takePersistableUriPermission) dan daftar URI-nya di SharedPreferences. Tanpa MANAGE_EXTERNAL_STORAGE.
 * Melepas folder hanya menghapus tautan + izin; file aslinya tidak pernah disentuh (aplikasi ini tidak punya izin tulis ke sana).
 */
object LocalFolders {
    private const val KEY = "local_folders"
    private const val MAX_DEPTH = 8
    private const val MAX_VIDEOS = 5000
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private lateinit var app: Context
    private var loaded = false

    val folders = mutableStateListOf<LocalFolder>()
    /** Hasil pindai per folder (kunci = URI folder). Tidak ada = belum / sedang dipindai. */
    val scans = mutableStateMapOf<String, LocalScan>()
    val collapsed = mutableStateListOf<String>()

    fun ensure(ctx: Context) {
        if (loaded) return
        loaded = true
        app = ctx.applicationContext
        runCatching {
            val arr = JSONArray(Supa.prefs().getString(KEY, "[]") ?: "[]")
            for (i in 0 until arr.length()) arr.getJSONObject(i).let { folders.add(LocalFolder(it.getString("u"), it.optString("n", "Folder"))) }
        }
    }

    private fun save() {
        val arr = JSONArray()
        folders.forEach { arr.put(JSONObject().put("u", it.uri).put("n", it.name)) }
        Supa.prefs().edit().putString(KEY, arr.toString()).apply()
    }

    /** Tautkan folder hasil OpenDocumentTree. Mengembalikan false bila izin tak bisa disimpan / folder tak terbaca; true juga bila sudah tertaut. */
    fun add(uri: Uri): Boolean {
        val key = uri.toString()
        if (folders.any { it.uri == key }) return true
        val ok = runCatching { app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }.isSuccess
        val rootName = rootInfo(uri)?.first
        if (!ok || rootName == null) return false
        folders.add(LocalFolder(key, rootName.takeIf { it.isNotBlank() } ?: "Folder"))
        save()
        load(key)
        return true
    }

    /** Lepas tautan folder: izin dilepas & daftar diperbarui. File asli di HP TIDAK dihapus. */
    fun remove(uri: String) {
        folders.removeAll { it.uri == uri }; scans.remove(uri); collapsed.remove(uri)
        runCatching { app.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        save()
    }

    /** Pindai ulang semua folder (tombol muat ulang). */
    fun reloadAll() { scans.clear(); folders.toList().forEach { load(it.uri) } }

    /** Pindai [uri] di latar belakang (sekali; panggilan berulang saat sudah ada hasil diabaikan). */
    fun load(uri: String) {
        if (scans.containsKey(uri) || !pending.add(uri)) return
        scope.launch {
            val r = kotlinx.coroutines.withContext(Dispatchers.IO) { runCatching { scan(Uri.parse(uri)) }.getOrDefault(LocalScan(emptyList(), false)) }
            scans[uri] = r
            pending.remove(uri)
        }
    }
    private val pending = HashSet<String>()

    private val COLS = arrayOf(
        DocumentsContract.Document.COLUMN_DOCUMENT_ID, DocumentsContract.Document.COLUMN_DISPLAY_NAME,
        DocumentsContract.Document.COLUMN_MIME_TYPE, DocumentsContract.Document.COLUMN_SIZE,
    )

    private fun rootDocId(tree: Uri): String = DocumentsContract.getTreeDocumentId(tree)

    /** (nama, bisa dibaca) akar pohon; null bila folder tak bisa dibuka (izin hilang / dihapus). */
    private fun rootInfo(tree: Uri): Pair<String, Boolean>? = runCatching {
        val doc = DocumentsContract.buildDocumentUriUsingTree(tree, rootDocId(tree))
        app.contentResolver.query(doc, arrayOf(DocumentsContract.Document.COLUMN_DISPLAY_NAME), null, null, null)?.use { c: Cursor ->
            if (c.moveToFirst()) c.getString(0).orEmpty() to true else null
        }
    }.getOrNull()

    /** Baca seluruh isi folder (termasuk subfolder, abaikan folder tersembunyi berawalan titik); hanya video, terurut alami. */
    private fun scan(tree: Uri): LocalScan {
        if (rootInfo(tree) == null) return LocalScan(emptyList(), false)
        val out = ArrayList<LocalDir>()
        var budget = MAX_VIDEOS
        fun walk(docId: String, rel: String, depth: Int) {
            val vids = ArrayList<LocalVideo>()
            val subs = ArrayList<Pair<String, String>>()      // (nama, id dokumen)
            runCatching {
                val kids = DocumentsContract.buildChildDocumentsUriUsingTree(tree, docId)
                app.contentResolver.query(kids, COLS, null, null, null)?.use { c ->
                    while (c.moveToNext()) {
                        val id = c.getString(0) ?: continue
                        val n = c.getString(1) ?: continue
                        if (c.getString(2) == DocumentsContract.Document.MIME_TYPE_DIR) { if (!n.startsWith(".") && depth < MAX_DEPTH) subs += n to id }
                        else if (budget > 0 && LocalVideoLogic.isVideo(n)) {
                            budget--
                            vids += LocalVideo(DocumentsContract.buildDocumentUriUsingTree(tree, id).toString(), n, if (c.isNull(3)) 0L else c.getLong(3))
                        }
                    }
                }
            }
            if (vids.isNotEmpty()) out += LocalDir(rel, vids.sortedWith { a, b -> LocalVideoLogic.naturalCompare(a.name, b.name) })
            subs.sortedWith { a, b -> LocalVideoLogic.naturalCompare(a.first, b.first) }
                .forEach { (n, id) -> walk(id, if (rel.isEmpty()) n else "$rel/$n", depth + 1) }
        }
        walk(rootDocId(tree), "", 0)
        return LocalScan(out, true)
    }

    // ---------------------------------------------------------------- posisi lanjut (lokal saja, per URI file)
    private fun resPrefs() = app.getSharedPreferences("local_resume", Context.MODE_PRIVATE)
    fun resumePos(ctx: Context, uri: String): Long = ctx.applicationContext.getSharedPreferences("local_resume", Context.MODE_PRIVATE).getLong(uri, 0L)
    fun saveResume(uri: String, pos: Long, dur: Long) {
        val e = resPrefs().edit()
        if (LocalVideoLogic.resumable(pos, dur)) e.putLong(uri, pos) else e.remove(uri)
        e.apply()
    }
}
