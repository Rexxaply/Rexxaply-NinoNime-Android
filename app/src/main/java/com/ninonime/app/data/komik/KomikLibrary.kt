package com.ninonime.app.data.komik

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Satu komik di Koleksi akun (tabel `library` Ninokuu). [shelf] = nama rak (kosong = tanpa rak). */
data class KomikLibItem(val src: String, val id: String, val title: String, val cover: String, val notify: Boolean, val shelf: String, val addedAt: String)

/** Satu baris Riwayat baca akun (tabel `history` Ninokuu): posisi terakhir per komik. */
data class KomikHistItem(val src: String, val id: String, val title: String, val cover: String, val chapter: String, val page: Int, val readAt: String)

/**
 * Isi baris "Lanjut baca" di HP dan PC: satu kartu per komik, terbaru dulu. Hanya komik dari sumber Ninokuu biasa; Folder 18+ dan sumber yang
 * tidak dikenal tidak pernah ikut, walau barisnya sempat masuk ke riwayat (mis. lewat cadangan yang diimpor).
 */
fun readingRow(all: List<KomikHistItem>, max: Int = 12): List<KomikHistItem> =
    all.filter { h -> KOMIK_SOURCES.any { it.id == h.src } && h.id.isNotEmpty() }.distinctBy { it.src + "|" + it.id }.take(max)

/** Banyaknya chapter setelah yang terakhir dibaca; 0 bila salah satunya bukan angka. */
fun newChapters(latest: String?, read: String?): Int {
    val a = latest?.trim()?.toDoubleOrNull() ?: return 0; val b = read?.trim()?.toDoubleOrNull() ?: return 0
    return (a - b).let { if (it <= 0) 0 else kotlin.math.ceil(it).toInt() }
}

/**
 * Koleksi & Riwayat dari akun (sama dengan web Ninokuu). Hanya BACA dari server; skema database tidak diubah.
 * Label "Terbaru", "NEW UPDATE", lencana "+N" dan jenis komik berasal dari chapter terbaru tiap komik. Seperti di web,
 * itu dicek diam-diam: maks. 12 komik per putaran, 2 sekaligus, tiap komik paling sering 15 menit sekali.
 */
object KomikLibrary {
    private const val STALE_MS = 3 * 60_000L
    private const val CHECK_MS = 15 * 60_000L
    /** Paling banyak komik yang chapter terbarunya disimpan di perangkat; isi Koleksi didahulukan. */
    private const val MAX_LATEST = 4_000
    private const val PAGE = 500
    private const val MAX_LIB = 20_000
    /** Batas riwayat di server (trigger history_trim). */
    private const val MAX_HIST = 500
    val lib = mutableStateListOf<KomikLibItem>()
    val hist = mutableStateListOf<KomikHistItem>()
    val latest = mutableStateMapOf<String, KomikLatest>()
    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var loaded by mutableStateOf(false); private set
    private var at = 0L
    private var latestRun = false
    /** Komik yang chapter terbarunya baru saja dicek server (cron); tidak perlu di-scrape lagi dari HP. */
    private val serverFresh = HashSet<String>()
    private var latestLoaded = false

    fun key(src: String, id: String) = "$src|$id"
    fun stale() = !loaded || System.currentTimeMillis() - at > STALE_MS

    // ---------- tampilan & urutan (diingat) ----------
    var grid by mutableStateOf(true)
    var sort by mutableStateOf("update")
    private var prefsRead = false
    fun readPrefs(again: Boolean = false) {
        if (prefsRead && !again) return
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
        raw.split('\n').forEach { ln -> KomikFresh.parse(ln)?.let { (k, v) -> latest[k] = v } }
    }
    /** Chapter terbaru yang sudah tersimpan di perangkat (untuk label "chapter baru"), tanpa mengambil apa pun dari jaringan. */
    fun readLatest() = loadLatest()
    private fun saveLatest() {
        val mine = lib.mapTo(HashSet()) { key(it.src, it.id) }
        val s = latest.entries.toList().sortedBy { if (it.key in mine) 0 else 1 }.take(MAX_LATEST).joinToString("\n") { (k, v) -> KomikFresh.line(k, v) }
        Supa.prefs().edit().putString("nk_fav_latest", s).apply()
    }
    private fun checkedKey(k: String) = "nk_fav_chk:$k"

    /** Dipanggil saat detail komik dimuat: chapter terbaru & jenis ikut diperbarui tanpa permintaan tambahan. */
    fun noteDetail(d: KomikDetail) {
        loadLatest()
        val top = d.chapters.maxByOrNull { it.ch.toDoubleOrNull() ?: -1.0 } ?: return
        latest[key(d.src, d.id)] = KomikFresh.fromSource(latest[key(d.src, d.id)], top.ch, top.at, d.type)
        saveLatest()
    }

    /**
     * Sinkron ringan dari server: satu panggilan RPC (supabase/nn-komik-latest.sql) membaca comic_state milik komik di koleksi,
     * yang sudah diperbarui cron ninokuu-api. Hanya MENAIKKAN nomor chapter terbaru (tidak pernah menurunkan). Kolom `at`-nya adalah waktu
     * server mengecek, bukan waktu rilis, jadi tidak dipakai: komiknya langsung ditanyakan ke sumbernya. Gagal/belum ada SQL = diam, cek per
     * komik dari HP tetap jalan.
     */
    suspend fun syncServerLatest() {
        loadLatest()
        if (Supa.session == null || lib.isEmpty()) return
        val arr = runCatching { Supa.rpc("nn_komik_latest") as? JsonArray }.getOrNull() ?: return
        val e = Supa.prefs().edit()
        // sekali saja: versi lama menyimpan waktu cek server sebagai waktu rilis
        val old = !Supa.prefs().getBoolean("nk_fav_rilis", false)
        var changed = false
        val fresh = HashSet<String>()
        for (x in arr) {
            val o = x as? JsonObject ?: continue
            val k = key(o["source"].str(), o["comic_id"].str())
            val ch = o["ch"].str(); if (ch.isEmpty()) continue
            if ((o["age"].str().toLongOrNull() ?: Long.MAX_VALUE) < 3600L) fresh += k
            if (old) latest[k]?.let { latest[k] = it.copy(at = "", wait = true); e.remove(checkedKey(k)); changed = true }
            KomikFresh.fromServer(latest[k], ch, o["num"].str().toDoubleOrNull())?.let { latest[k] = it; e.remove(checkedKey(k)); changed = true }
        }
        e.putBoolean("nk_fav_rilis", true).apply()
        serverFresh.clear(); serverFresh.addAll(fresh)
        if (changed) saveLatest()
    }

    /**
     * Cek chapter terbaru + jenis komik. Komik yang datanya belum lengkap (belum ada chapter terbaru atau jenisnya) diisi dulu,
     * beberapa putaran berturut-turut (maks. 48 komik per pembukaan Koleksi); sesudahnya tiap komik dicek ulang paling cepat 15 menit sekali (selama Koleksi terlihat).
     */
    suspend fun refreshLatest() {
        loadLatest()
        if (latestRun || lib.isEmpty()) return
        latestRun = true
        try {
            syncServerLatest()
            var done = 0
            while (done < 48) {
                val now = System.currentTimeMillis(); val p = Supa.prefs()
                fun incomplete(m: KomikLibItem) = latest[key(m.src, m.id)]?.let { it.type.isEmpty() } ?: true
                val due = lib.toList().filter { m ->
                    val chk = p.getLong(checkedKey(key(m.src, m.id)), 0L)
                    // lengkapi yang kosong paling cepat 6 jam sekali (sumber yang memang tak punya jenis tidak dicoba terus)
                    if (latest[key(m.src, m.id)]?.wait == true) now - chk > CHECK_MS        // waktu rilisnya belum diambil
                    else if (incomplete(m)) now - chk > 6 * 3_600_000L else if (key(m.src, m.id) in serverFresh) false else now - chk > CHECK_MS
                }.sortedBy { if (latest[key(it.src, it.id)]?.wait == true) 0 else if (incomplete(it)) 1 else 2 }.take(12)
                if (due.isEmpty()) break
                for (batch in due.chunked(2)) {
                    coroutineScope { batch.map { m -> async { checkOne(m) } }.forEach { it.await() } }
                }
                saveLatest()
                done += due.size
            }
        } finally { latestRun = false }
    }

    private suspend fun checkOne(m: KomikLibItem) {
        val k = key(m.src, m.id)
        try {
            if (m.src == "shinigami" || m.src == "westmanga" || latest[k]?.type.isNullOrEmpty()) {
                noteDetailQuiet(KomikApi.detail(m.src, m.id))
            } else {
                val o = KomikApi.call(buildJsonObject { put("action", "latest"); put("source", m.src); put("comic_id", m.id) })
                val ch = o["ch"].str()
                if (ch.isNotEmpty()) latest[k] = KomikFresh.fromSource(latest[k], ch, o["at"].str(), "")
            }
        } catch (_: Exception) { /* sumber sedang tidak terjangkau: coba lagi nanti */ }
        Supa.prefs().edit().putLong(checkedKey(k), System.currentTimeMillis()).apply()
    }

    private fun noteDetailQuiet(d: KomikDetail) {
        val top = d.chapters.maxByOrNull { it.ch.toDoubleOrNull() ?: -1.0 } ?: return
        latest[key(d.src, d.id)] = KomikFresh.fromSource(latest[key(d.src, d.id)], top.ch, top.at, d.type)
    }

    // ---------- Koleksi & Riwayat dari akun (+ cadangan lokal di HP) ----------
    private val localJson = Json { ignoreUnknownKeys = true; isLenient = true }

    /** Muat salinan lokal di HP (dipakai saat belum masuk akun atau sebelum jaringan merespons). */
    fun loadLocalSnapshot() {
        val raw = Supa.prefs().getString("nk_local_backup_v1", null) ?: return
        val parsed = runCatching { KomikBackup.parseBackupFile(raw) as? ParsedBackup.Ninokuu }.getOrNull() ?: return
        if (lib.isEmpty() && parsed.lib.isNotEmpty()) {
            lib.addAll(parsed.lib.map { KomikLibItem(it.src, it.id, it.title, it.cover, it.notify, it.shelf, it.addedAt) })
        }
        if (hist.isEmpty() && parsed.hist.isNotEmpty()) {
            hist.addAll(parsed.hist.map { KomikHistItem(it.src, it.id, it.title, it.cover, it.chapter, it.page, it.readAt) })
        }
        if (lib.isNotEmpty() || hist.isNotEmpty()) loaded = true
    }

    /** Simpan snapshot koleksi & riwayat komik di HP agar hasil restore/impor tetap utuh walau offline/belum login. */
    fun saveLocalSnapshot() {
        runCatching {
            val obj = KomikBackup.buildNinokuuJson(
                lib = lib.map { BackupLibRow(it.src, it.id, it.title, it.cover, it.notify, it.shelf, it.addedAt) },
                hist = hist.map { BackupHistRow(it.src, it.id, it.title, it.cover, it.chapter, it.page, it.readAt) },
            )
            Supa.prefs().edit().putString("nk_local_backup_v1", obj.toString()).apply()
        }
    }

    private const val PULL_GAP_MS = 15_000L                               // aturan egress: tarik-segarkan paling cepat tiap 15 dtk
    private var lastPullAt = 0L

    /**
     * Tarik-untuk-segarkan di Koleksi: muat ulang koleksi dari akun, ambil chapter terbaru dari server, lalu cek komik yang jatuh tempo.
     * Mengembalikan false (tanpa permintaan apa pun) bila tarikan sebelumnya belum lewat [PULL_GAP_MS].
     */
    suspend fun pullRefresh(): Boolean {
        val now = android.os.SystemClock.elapsedRealtime()
        if (lastPullAt != 0L && now - lastPullAt < PULL_GAP_MS) return false
        lastPullAt = now
        refresh(true)
        refreshLatest()   // mulai dengan syncServerLatest()
        return true
    }

    /** Aplikasi kembali dipakai: Koleksi dan Riwayat mungkin berubah di perangkat lain, jadi diambil lagi begitu dibutuhkan. */
    fun expire() { if (System.currentTimeMillis() - at > 15_000L) at = 0L }

    /** Semua baris [path], diambil per [PAGE]. */
    private suspend fun rows(path: String, max: Int) = readAllPages(PAGE, max) { from ->
        Supa.rest("$path&limit=$PAGE&offset=$from") as? JsonArray ?: throw com.ninonime.app.data.ApiError("Koleksi belum bisa dimuat. Coba lagi.")
    }

    suspend fun refresh(force: Boolean = false) {
        if (Supa.session == null) { loadLocalSnapshot(); return }
        if (loading || (!force && !stale())) return
        loading = true; error = null
        try {
            suspend fun shelf(cols: String) = rows("library?select=$cols&order=added_at.desc,comic_id.asc,source.asc", MAX_LIB)
            val l = try {
                shelf("source,comic_id,title,cover,notify,shelf,added_at")
            } catch (e: Exception) { if (e.message?.contains("shelf", true) == true) shelf("source,comic_id,title,cover,notify,added_at") else throw e }
            val h = rows("history?select=source,comic_id,title,cover,chapter,page,read_at&order=read_at.desc,comic_id.asc,source.asc", MAX_HIST)
            val ll = l.mapNotNull { (it as? JsonObject)?.let { o ->
                val id = o["comic_id"].str(); if (id.isEmpty()) null
                else KomikLibItem(o["source"].str(), id, o["title"].str(), KomikImg.direct(o["cover"].str()), o["notify"].str() == "true", o["shelf"].str(), o["added_at"].str())
            } }.distinctBy { key(it.src, it.id) }
            val hh = h.mapNotNull { (it as? JsonObject)?.let { o ->
                val id = o["comic_id"].str(); if (id.isEmpty()) null
                else KomikHistItem(o["source"].str(), id, o["title"].str(), KomikImg.direct(o["cover"].str()), o["chapter"].str(), o["page"].str().toIntOrNull() ?: 1, o["read_at"].str())
            } }.distinctBy { key(it.src, it.id) }
            // yang baru saja dibaca di sini mungkin belum sampai ke server: jangan dimundurkan
            val mine = hist.firstOrNull()?.takeIf { h -> hh.none { it.src == h.src && it.id == h.id && (KomikTime.epochMs(it.readAt) ?: 0L) >= (KomikTime.epochMs(h.readAt) ?: 0L) } && System.currentTimeMillis() - (KomikTime.epochMs(h.readAt) ?: 0L) < 120_000L }
            lib.clear(); lib.addAll(ll); hist.clear(); hist.addAll(hh)
            mine?.let(::putHist)
            loaded = true; at = System.currentTimeMillis()
            saveLocalSnapshot()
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

    /** Sampul baru dari sumbernya untuk Koleksi dan Riwayat. Tampil langsung; akun ikut diperbarui, dan bila gagal cukup dicoba lagi lain kali. */
    suspend fun setCover(src: String, id: String, cover: String) {
        if (cover.isBlank() || cover.length > 1000) return
        val body = JsonObject(mapOf("cover" to JsonPrimitive(cover)))
        val i = lib.indexOfFirst { it.src == src && it.id == id }; if (i >= 0) lib[i] = lib[i].copy(cover = cover)
        val h = hist.indexOfFirst { it.src == src && it.id == id }; if (h >= 0) hist[h] = hist[h].copy(cover = cover)
        saveLocalSnapshot()
        if (Supa.session == null) return
        for (table in listOfNotNull("library".takeIf { i >= 0 }, "history".takeIf { h >= 0 })) {
            try { Supa.patch("$table?${rowFilter(src, id)}", body) } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (_: Exception) {}
        }
    }

    // ---------- tulis ke akun (optimis: tampilan langsung berubah, dikembalikan bila server menolak) ----------
    private fun enc(s: String) = java.net.URLEncoder.encode(s, "UTF-8")
    private fun rowFilter(src: String, id: String) = "source=eq.${enc(src)}&comic_id=eq.${enc(id)}"
    fun isFav(src: String, id: String) = lib.any { it.src == src && it.id == id }
    fun libItem(src: String, id: String) = lib.firstOrNull { it.src == src && it.id == id }

    /** Simpan ke Koleksi (tombol hati). Komik yang sudah ada dibiarkan (lonceng & rak tidak tertimpa). */
    suspend fun add(src: String, id: String, title: String, cover: String) {
        if (Supa.session == null) throw IllegalStateException("Masuk dulu agar Koleksi tersimpan di akunmu.")
        if (isFav(src, id)) return
        val item = KomikLibItem(src, id, title.take(300), cover, false, "", java.time.Instant.now().toString())
        lib.add(0, item)
        try {
            Supa.upsert("library", buildJsonObject {
                put("source", src); put("comic_id", id); put("title", title.take(300))
                if (cover.isNotEmpty() && cover.length <= 1000) put("cover", cover)
            }, "user_id,source,comic_id")
        } catch (e: Exception) { lib.remove(item); throw e }
    }

    /** Hapus dari Koleksi (satu atau banyak). Yang gagal dikembalikan, lalu galat pertama dilempar. */
    suspend fun remove(keys: Collection<Pair<String, String>>) {
        var fail: Exception? = null
        for ((s, i) in keys) {
            val old = libItem(s, i) ?: continue
            val at = lib.indexOf(old)
            lib.remove(old)
            try { Supa.delete("library?${rowFilter(s, i)}") } catch (e: Exception) { lib.add(at.coerceIn(0, lib.size), old); if (fail == null) fail = e }
        }
        fail?.let { throw it }
    }

    /** Pindahkan ke rak [shelf] (null = tanpa rak). Nama rak maks. 30 huruf, satu komik di satu rak. */
    suspend fun setShelf(keys: Collection<Pair<String, String>>, shelf: String?) {
        val v = shelf?.trim()?.replace(Regex("\\s+"), " ")?.take(30)?.ifEmpty { null }
        var fail: Exception? = null
        for ((s, i) in keys) {
            val idx = lib.indexOfFirst { it.src == s && it.id == i }
            if (idx < 0) continue
            val old = lib[idx]
            lib[idx] = old.copy(shelf = v.orEmpty())
            try { Supa.patch("library?${rowFilter(s, i)}", JsonObject(mapOf("shelf" to (if (v == null) kotlinx.serialization.json.JsonNull else JsonPrimitive(v))))) }
            catch (e: Exception) { lib[lib.indexOfFirst { it.src == s && it.id == i }.coerceAtLeast(0)] = old; if (fail == null) fail = e }
        }
        fail?.let { throw it }
    }

    /** Ganti nama rak untuk semua komik di dalamnya; [to] null = hapus rak (komiknya tetap di Koleksi). */
    suspend fun renameShelf(from: String, to: String?) {
        val v = to?.trim()?.replace(Regex("\\s+"), " ")?.take(30)?.ifEmpty { null }
        val before = lib.toList()
        for (i in lib.indices) if (lib[i].shelf == from) lib[i] = lib[i].copy(shelf = v.orEmpty())
        try { Supa.patch("library?shelf=eq.${enc(from)}", JsonObject(mapOf("shelf" to (if (v == null) kotlinx.serialization.json.JsonNull else JsonPrimitive(v))))) }
        catch (e: Exception) { lib.clear(); lib.addAll(before); throw e }
    }

    /** Perbarui/menambah satu baris riwayat di daftar lokal (dipakai pembaca; paling baru di atas). */
    fun putHist(h: KomikHistItem) {
        val i = hist.indexOfFirst { it.src == h.src && it.id == h.id }
        if (i == 0) { hist[0] = h; return }
        if (i > 0) hist.removeAt(i)
        hist.add(0, h)
    }

    /** Hapus riwayat baca (satu atau banyak). */
    suspend fun removeHist(keys: Collection<Pair<String, String>>) {
        var fail: Exception? = null
        for ((s, i) in keys) {
            val old = hist.firstOrNull { it.src == s && it.id == i } ?: continue
            val at = hist.indexOf(old)
            hist.remove(old)
            try { Supa.delete("history?${rowFilter(s, i)}") } catch (e: Exception) { hist.add(at.coerceIn(0, hist.size), old); if (fail == null) fail = e }
        }
        fail?.let { throw it }
    }

    /** Kosongkan seluruh riwayat akun (milik sendiri; sumber tidak pernah bernama "__"). */
    suspend fun clearHist() {
        val before = hist.toList()
        hist.clear()
        try { Supa.delete("history?source=neq.__") } catch (e: Exception) { hist.addAll(before); throw e }
    }

    /** Hasil penggabungan massal (restore / impor BK). */
    data class BulkMergeResult(
        val addedLib: Int,
        val skippedLib: Int,
        val updatedHist: Int,
        val skippedHist: Int,
        val syncError: String? = null,
    )

    /**
     * Gabungkan (merge) koleksi & riwayat secara massal tanpa duplikasi (sama seperti `S.importBulk` di Ninokuu):
     * - Koleksi yang `src|id`-nya sudah ada dilewati (lonceng & rak lama tidak ditimpa).
     * - Riwayat hanya diperbarui bila belum ada atau `readAt` lebih baru.
     * - Disimpan ke snapshot lokal HP dan (bila sudah login) dikirim ke Supabase per 100 baris.
     */
    suspend fun importBulk(libRows: List<BackupLibRow>, histRows: List<BackupHistRow>): BulkMergeResult {
        if (Supa.session != null && !loaded) runCatching { refresh(true) } else if (!loaded) loadLocalSnapshot()
        val nowIso = java.time.Instant.now().toString()
        val haveLib = lib.map { key(it.src, it.id) }.toHashSet()
        val newLibItems = ArrayList<KomikLibItem>()
        var skippedLib = 0
        for (m in libRows) {
            if (m.src.isBlank() || m.id.isBlank()) continue
            val k = key(m.src, m.id)
            if (!haveLib.add(k)) { skippedLib++; continue }
            newLibItems.add(
                KomikLibItem(
                    src = m.src,
                    id = m.id,
                    title = m.title.take(300).ifEmpty { m.id },
                    cover = KomikImg.direct(m.cover).take(1000),
                    notify = m.notify,
                    shelf = m.shelf.trim().take(30),
                    addedAt = m.addedAt.ifBlank { nowIso },
                ),
            )
        }
        if (newLibItems.isNotEmpty()) lib.addAll(0, newLibItems)

        val histMap = LinkedHashMap<String, KomikHistItem>()
        hist.forEach { histMap[key(it.src, it.id)] = it }
        val changedHist = LinkedHashMap<String, KomikHistItem>()
        var skippedHist = 0
        for (h in histRows) {
            if (h.src.isBlank() || h.id.isBlank() || h.chapter.isBlank()) continue
            val k = key(h.src, h.id)
            val incomingAt = h.readAt.ifBlank { nowIso }
            val incomingMs = KomikTime.epochMs(incomingAt) ?: 0L
            val cur = histMap[k]
            val curMs = cur?.let { KomikTime.epochMs(it.readAt) } ?: -1L
            if (cur == null || incomingMs > curMs) {
                val item = KomikHistItem(
                    src = h.src,
                    id = h.id,
                    title = h.title.take(300).ifEmpty { cur?.title ?: h.id },
                    cover = KomikImg.direct(h.cover.ifEmpty { cur?.cover.orEmpty() }).take(1000),
                    chapter = h.chapter.take(40),
                    page = h.page.coerceIn(1, 10000),
                    readAt = incomingAt,
                )
                histMap[k] = item
                changedHist[k] = item
            } else {
                skippedHist++
            }
        }
        if (changedHist.isNotEmpty()) {
            val sortedHist = histMap.values.sortedByDescending { KomikTime.epochMs(it.readAt) ?: 0L }
            hist.clear()
            hist.addAll(sortedHist)
        }
        loaded = true
        at = System.currentTimeMillis()
        saveLocalSnapshot()

        var syncErr: String? = null
        if (Supa.session != null) {
            try {
                for (chunk in newLibItems.chunked(100)) {
                    val payloadWithShelf = buildJsonArray {
                        chunk.forEach { m ->
                            add(buildJsonObject {
                                put("source", m.src); put("comic_id", m.id); put("title", m.title)
                                if (m.cover.isNotEmpty()) put("cover", m.cover)
                                put("notify", m.notify)
                                if (m.shelf.isNotEmpty()) put("shelf", m.shelf)
                            })
                        }
                    }
                    try {
                        Supa.upsert("library", payloadWithShelf, "user_id,source,comic_id", ignoreDuplicates = true)
                    } catch (e: Exception) {
                        if (e.message?.contains("shelf", true) == true) {
                            val payloadNoShelf = buildJsonArray {
                                chunk.forEach { m ->
                                    add(buildJsonObject {
                                        put("source", m.src); put("comic_id", m.id); put("title", m.title)
                                        if (m.cover.isNotEmpty()) put("cover", m.cover)
                                        put("notify", m.notify)
                                    })
                                }
                            }
                            Supa.upsert("library", payloadNoShelf, "user_id,source,comic_id", ignoreDuplicates = true)
                        } else throw e
                    }
                }
                for (chunk in changedHist.values.chunked(100)) {
                    val payloadHist = buildJsonArray {
                        chunk.forEach { h ->
                            add(buildJsonObject {
                                put("source", h.src); put("comic_id", h.id); put("title", h.title)
                                if (h.cover.isNotEmpty()) put("cover", h.cover)
                                put("chapter", h.chapter); put("page", h.page); put("read_at", h.readAt)
                            })
                        }
                    }
                    Supa.upsert("history", payloadHist, "user_id,source,comic_id", ignoreDuplicates = false)
                }
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                syncErr = e.message ?: "Sebagian data belum tersinkron ke server."
            }
        }
        return BulkMergeResult(
            addedLib = newLibItems.size,
            skippedLib = skippedLib,
            updatedHist = changedHist.size,
            skippedHist = skippedHist,
            syncError = syncErr,
        )
    }

    fun clear() { Supa.prefs().edit().remove("nk_local_backup_v1").apply(); lib.clear(); hist.clear(); latest.clear(); latestLoaded = false; loaded = false; error = null; at = 0L }
}
