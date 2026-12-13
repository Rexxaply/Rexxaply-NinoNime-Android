package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Satu komik di Koleksi akun (tabel `library` Ninokuu). [shelf] = nama rak (kosong = tanpa rak). */
data class KomikLibItem(val src: String, val id: String, val title: String, val cover: String, val notify: Boolean, val shelf: String, val addedAt: String)

/** Satu baris Riwayat baca akun (tabel `history` Ninokuu): posisi terakhir per komik. */
data class KomikHistItem(val src: String, val id: String, val title: String, val cover: String, val chapter: String, val page: Int, val readAt: String)

/** Chapter terbaru + jenis komik yang diketahui dari sumber (disimpan di HP; server tidak menyimpannya per akun). */
data class KomikLatest(val ch: String, val at: String, val type: String)

/**
 * Koleksi & Riwayat dari akun (sama dengan web Ninokuu). Hanya BACA dari server; skema database tidak diubah.
 * Label "Terbaru", "NEW UPDATE", lencana "+N" dan jenis komik berasal dari chapter terbaru tiap komik. Seperti di web,
 * itu dicek diam-diam: maks. 12 komik per putaran, 2 sekaligus, tiap komik paling sering 45 menit sekali.
 */
object KomikLibrary {
    private const val STALE_MS = 3 * 60_000L
    private const val CHECK_MS = 45 * 60_000L
    val lib = mutableStateListOf<KomikLibItem>()
    val hist = mutableStateListOf<KomikHistItem>()
    val latest = mutableStateMapOf<String, KomikLatest>()
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(false); private set
    private var at = 0L
    private var latestRun = false
    private var latestLoaded = false

    fun key(src: String, id: String) = "$src|$id"
    fun stale() = !loaded || System.currentTimeMillis() - at > STALE_MS

    // ---------- tampilan & urutan (diingat) ----------
    var grid by mutableStateOf(true)
    var sort by mutableStateOf("update")
    private var prefsRead = false
    fun readPrefs() {
        if (prefsRead) return
        prefsRead = true
        val p = Supa.prefs()
        grid = p.getString("nk_fav_view", "grid") != "list"
        sort = p.getString("nk_fav_sort", "update") ?: "update"
    }
    fun chooseGrid(v: Boolean) { grid = v; Supa.prefs().edit().putString("nk_fav_view", if (v) "grid" else "list").apply() }
    fun chooseSort(v: String) { sort = v; Supa.prefs().edit().putString("nk_fav_sort", v).apply() }

    // ---------- chapter terbaru (cache di HP) ----------
    private fun loadLatest() {
        if (latestLoaded) return
        latestLoaded = true
        val raw = Supa.prefs().getString("nk_fav_latest", null) ?: return
        raw.split('\n').forEach { ln ->
            val p = ln.split('\t')
            if (p.size >= 4) latest[p[0]] = KomikLatest(p[1], p[2], p[3])
        }
    }
    private fun saveLatest() {
        val s = latest.entries.toList().takeLast(800).joinToString("\n") { (k, v) -> "$k\t${v.ch}\t${v.at}\t${v.type}" }
        Supa.prefs().edit().putString("nk_fav_latest", s).apply()
    }
    private fun checkedKey(k: String) = "nk_fav_chk:$k"

    /** Dipanggil saat detail komik dimuat: chapter terbaru & jenis ikut diperbarui tanpa permintaan tambahan. */
    fun noteDetail(d: KomikDetail) {
        loadLatest()
        val top = d.chapters.maxByOrNull { it.ch.toDoubleOrNull() ?: -1.0 } ?: return
        latest[key(d.src, d.id)] = KomikLatest(top.ch, top.at, d.type.ifEmpty { latest[key(d.src, d.id)]?.type.orEmpty() })
        saveLatest()
    }

    /** Cek chapter terbaru komik yang sudah lama tidak dicek (diam-diam, pelan). */
    suspend fun refreshLatest() {
        loadLatest()
        if (latestRun || lib.isEmpty()) return
        val now = System.currentTimeMillis(); val p = Supa.prefs()
        val due = lib.toList().filter { now - p.getLong(checkedKey(key(it.src, it.id)), 0L) > CHECK_MS }
            .sortedBy { if (latest[key(it.src, it.id)] == null) 0 else 1 }.take(12)
        if (due.isEmpty()) return
        latestRun = true
        try {
            for (batch in due.chunked(2)) {
                coroutineScope {
                    batch.map { m -> async { checkOne(m) } }.forEach { it.await() }
                }
            }
            saveLatest()
        } finally { latestRun = false }
    }

    private suspend fun checkOne(m: KomikLibItem) {
        val k = key(m.src, m.id)
        try {
            if (m.src == "shinigami" || m.src == "westmanga") {
                noteDetailQuiet(KomikApi.detail(m.src, m.id))
            } else {
                val o = KomikApi.call(buildJsonObject { put("action", "latest"); put("source", m.src); put("comic_id", m.id) })
                val ch = o["ch"].str()
                if (ch.isNotEmpty()) latest[k] = KomikLatest(ch, o["at"].str(), latest[k]?.type.orEmpty())
            }
        } catch (_: Exception) { /* sumber sedang tidak terjangkau: coba lagi nanti */ }
        Supa.prefs().edit().putLong(checkedKey(k), System.currentTimeMillis()).apply()
    }

    private fun noteDetailQuiet(d: KomikDetail) {
        val top = d.chapters.maxByOrNull { it.ch.toDoubleOrNull() ?: -1.0 } ?: return
        latest[key(d.src, d.id)] = KomikLatest(top.ch, top.at, d.type.ifEmpty { latest[key(d.src, d.id)]?.type.orEmpty() })
    }

    // ---------- Koleksi & Riwayat dari akun ----------
    suspend fun refresh(force: Boolean = false) {
        if (Supa.session == null) { clear(); return }
        if (loading || (!force && !stale())) return
        loading = true; error = null
        try {
            val l = Supa.rest("library?select=source,comic_id,title,cover,notify,shelf,added_at&order=added_at.desc,comic_id.asc&limit=1000") as? JsonArray
            val h = Supa.rest("history?select=source,comic_id,title,cover,chapter,page,read_at&order=read_at.desc&limit=300") as? JsonArray
            val ll = l.orEmpty().mapNotNull { (it as? JsonObject)?.let { o ->
                val id = o["comic_id"].str(); if (id.isEmpty()) null
                else KomikLibItem(o["source"].str(), id, o["title"].str(), KomikImg.direct(o["cover"].str()), o["notify"].str() == "true", o["shelf"].str(), o["added_at"].str())
            } }
            val hh = h.orEmpty().mapNotNull { (it as? JsonObject)?.let { o ->
                val id = o["comic_id"].str(); if (id.isEmpty()) null
                else KomikHistItem(o["source"].str(), id, o["title"].str(), KomikImg.direct(o["cover"].str()), o["chapter"].str(), o["page"].str().toIntOrNull() ?: 1, o["read_at"].str())
            } }
            lib.clear(); lib.addAll(ll); hist.clear(); hist.addAll(hh)
            loaded = true; at = System.currentTimeMillis()
        } catch (e: Exception) {
            error = e.message ?: "Gagal memuat."
        } finally { loading = false }
    }

    /** Nyalakan/matikan lonceng chapter baru satu komik (PATCH baris milik sendiri). */
    suspend fun setNotify(src: String, id: String, on: Boolean) {
        val i = lib.indexOfFirst { it.src == src && it.id == id }
        if (i < 0) return
        val old = lib[i]
        lib[i] = old.copy(notify = on)
        try {
            Supa.patch("library?source=eq.${java.net.URLEncoder.encode(src, "UTF-8")}&comic_id=eq.${java.net.URLEncoder.encode(id, "UTF-8")}",
                JsonObject(mapOf("notify" to JsonPrimitive(on))))
        } catch (e: Exception) { lib[i] = old; throw e }
    }

    fun clear() { lib.clear(); hist.clear(); latest.clear(); latestLoaded = false; loaded = false; error = null; at = 0L }
}
