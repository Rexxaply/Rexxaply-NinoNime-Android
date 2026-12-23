package com.ninonime.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Penghubung sinkron riwayat tontonan ke aplikasi: satu mesin ([SyncEngine]) per akun, antrean disimpan di SharedPreferences.
 * Hemat egress: perubahan dikumpulkan dan dikirim paling cepat tiap 45 detik (+ saat aplikasi ke latar belakang / episode selesai),
 * pull hanya saat aplikasi dibuka (maks sekali per 20 detik, hanya baris yang berubah), tanpa polling. 18+ & Folder Lokal tidak pernah ikut.
 * Bila SQL (supabase/nn-resume.sql) belum dijalankan, panggilan gagal diam-diam lalu dijeda 1 jam; riwayat lokal tetap normal.
 */
object WatchSync {
    private const val FLUSH_DELAY_MS = 45_000L
    private const val PULL_EVERY_MS = 20_000L
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var engine: SyncEngine? = null
    private var forUser: String? = null
    private var flushJob: Job? = null
    private var lastPull = 0L

    @Synchronized private fun eng(): SyncEngine? {
        val uid = Supa.session?.userId ?: return null
        if (forUser != uid) {
            flushJob?.cancel(); lastPull = 0
            engine = SyncEngine(SupaSyncApi, PrefsSyncStore("wsync_$uid"), HistorySyncLocal); forUser = uid
        }
        return engine
    }

    fun touch(id: Int, eps: Boolean) { eng()?.touch(id, eps); schedule() }
    fun touchMany(ids: Collection<Int>) { if (ids.isEmpty()) return; eng()?.touchMany(ids, true); schedule() }
    fun deleted(ids: Collection<Int>) { if (ids.isEmpty()) return; eng()?.deleted(ids, System.currentTimeMillis()); schedule() }

    /** Kirim tertunda: satu penjadwal saja, jadi puluhan catatan posisi menjadi satu panggilan. */
    private fun schedule() {
        if (flushJob?.isActive == true) return
        val e = eng() ?: return
        flushJob = scope.launch { delay(FLUSH_DELAY_MS); e.flush() }
    }

    /** Aplikasi ke latar belakang atau episode selesai: kirim sekarang. */
    suspend fun flushWait() { eng()?.flush() }
    fun flushNow() { val e = eng() ?: return; scope.launch { e.flush() } }

    /** Aplikasi dibuka / masuk akun: ambil perubahan perangkat lain lalu kirim antrean. [force] melewati batas itu. */
    fun onForeground(force: Boolean = false) {
        val e = eng() ?: return
        val t = System.currentTimeMillis()
        if (!force && t - lastPull < PULL_EVERY_MS) return
        lastPull = t
        scope.launch { e.sync() }
    }

    fun forget() { flushJob?.cancel(); engine = null; forUser = null; lastPull = 0 }
}

private class PrefsSyncStore(private val key: String) : SyncStore {
    override fun load(): String? = Supa.prefs().getString(key, null)
    override fun save(s: String) { Supa.prefs().edit().putString(key, s).apply() }
}

/** Akses riwayat lokal dari thread latar: dibaca/ditulis di thread utama (keadaan Compose). */
private object HistorySyncLocal : SyncLocal {
    override suspend fun rows(): List<SyncRow> = withContext(Dispatchers.Main) { WatchHistory.syncRows() }
    override suspend fun apply(rows: List<SyncRow>, removed: Set<Int>) = withContext(Dispatchers.Main) { WatchHistory.applySync(rows, removed) }
}

private object SupaSyncApi : SyncApi {
    private fun backoff(e: ApiError): Nothing {
        // 404/PGRST202 = fungsi belum dipasang di server; 429 = dibatasi → jeda lama supaya tidak membebani server
        throw if (e.status == 404 || e.status == 400 && (e.message ?: "").contains("function", true)) SyncBackoff(3_600_000L)
        else if (e.status == 429) SyncBackoff(120_000L) else e
    }

    private fun throttled(r: kotlinx.serialization.json.JsonElement?) {
        val o = r as? JsonObject ?: return
        if ((o["throttled"] as? JsonPrimitive)?.booleanOrNull == true) throw SyncBackoff(60_000L)
    }

    override suspend fun push(rows: List<SyncRow>, withEps: Set<Int>) {
        val items = buildJsonArray {
            rows.forEach { r ->
                add(buildJsonObject {
                    put("a", r.animeId); put("c", r.category); put("s", r.sourceId); put("k", r.sourceKey); put("t", r.title); put("v", r.cover)
                    put("e", r.episode); put("p", r.posMs); put("d", r.durMs); put("at", r.at)
                    if (r.animeId in withEps) put("w", buildJsonArray { r.eps.sorted().forEach { add(JsonPrimitive(it)) } })
                })
            }
        }
        try { throttled(Supa.rpc("nn_resume_push", buildJsonObject { put("p_items", items) })) } catch (e: ApiError) { backoff(e) }
    }

    override suspend fun pull(since: Long): List<SyncRow> {
        val arr = try { Supa.rpc("nn_resume_pull", buildJsonObject { put("p_since", since) }) as? JsonArray } catch (e: ApiError) { backoff(e) } ?: return emptyList()
        return arr.mapNotNull { (it as? JsonObject)?.let(::rowOf) }
    }

    override suspend fun delete(ids: List<Int>, at: Long) {
        val a = buildJsonArray { ids.forEach { add(JsonPrimitive(it)) } }
        try { throttled(Supa.rpc("nn_resume_delete", buildJsonObject { put("p_ids", a); put("p_at", at) })) } catch (e: ApiError) { backoff(e) }
    }

    private fun rowOf(o: JsonObject): SyncRow? {
        fun s(k: String) = (o[k] as? JsonPrimitive)?.takeIf { it.isString }?.content.orEmpty()
        fun l(k: String) = (o[k] as? JsonPrimitive)?.longOrNull ?: 0L
        val id = l("anime_id").takeIf { it in 1..Int.MAX_VALUE.toLong() }?.toInt() ?: return null
        val eps = (o["eps_done"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.intOrNull }.take(SyncRules.MAX_EPS + 1).toSet()
        return SyncRow(
            id, s("category"), s("source_id"), s("source_key"), s("title"), s("cover"), l("episode").toInt(), l("pos_ms"), l("dur_ms"), l("at_ms"),
            eps, (o["deleted"] as? JsonPrimitive)?.booleanOrNull == true, l("seq"),
        )
    }
}
