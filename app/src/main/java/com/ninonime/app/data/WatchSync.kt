package com.ninonime.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/**
 * Sinkron riwayat tontonan antar perangkat (SQL: supabase/nn-resume.sql). Berkas ini murni Kotlin (tanpa Compose/Android)
 * supaya aturan gabung & antrean bisa diuji di JVM. Hemat egress: hanya baris yang berubah yang dikirim (dikumpulkan, tidak per detik),
 * pull memakai kursor `seq` dari server, dan tidak ada polling.
 */
data class SyncRow(
    val animeId: Int, val category: String, val sourceId: String, val sourceKey: String, val title: String, val cover: String,
    val episode: Int, val posMs: Long, val durMs: Long, val at: Long, val eps: Set<Int>,
    val deleted: Boolean = false, val seq: Long = 0,
)

/** Server/jaringan minta jeda (mis. fungsi belum ada, atau dibatasi laju). */
class SyncBackoff(val ms: Long) : Exception("backoff $ms")

interface SyncApi {
    /** Kirim baris (maks [SyncRules.BATCH]); [withEps] = id yang ikut membawa daftar episode tertonton. Lempar [SyncBackoff] bila perlu jeda. */
    suspend fun push(rows: List<SyncRow>, withEps: Set<Int>)
    suspend fun pull(since: Long): List<SyncRow>
    suspend fun delete(ids: List<Int>, at: Long)
}
interface SyncStore { fun load(): String?; fun save(s: String) }
/** Akses riwayat lokal; dijalankan di thread yang aman oleh implementasinya. */
interface SyncLocal {
    suspend fun rows(): List<SyncRow>
    suspend fun apply(rows: List<SyncRow>, removed: Set<Int>)
}

object SyncRules {
    const val MAX_ROWS = 200
    const val MAX_EPS = 1200
    const val BATCH = 50
    const val DEL_BATCH = 200
    const val PULL_PAGE = 200
    const val MAX_PAGES = 10
    const val MAX_PUSH_CALLS = 4
    const val MAX_EP = 100_000
    const val MAX_MS = 86_400_000L
    val CATEGORIES = setOf("ANIME", "DONGHUA", "DRAMA")        // 18+ (MATURE) tidak pernah ikut sinkron

    private fun capEps(s: Set<Int>): Set<Int> {
        val ok = s.filter { it in 0..99_999 }
        return if (ok.size <= MAX_EPS) ok.toSet() else ok.sortedDescending().take(MAX_EPS).toSet()
    }

    /** Bersihkan baris (keluar maupun masuk): batas panjang, rentang angka, sampul hanya http(s), kategori hanya ANIME/DONGHUA/DRAMA. */
    fun clean(r: SyncRow): SyncRow? {
        if (r.animeId <= 0 || r.category !in CATEGORIES) return null
        val dur = r.durMs.coerceIn(0, MAX_MS)
        var pos = r.posMs.coerceIn(0, MAX_MS)
        if (dur > 0 && pos > dur) pos = dur
        val cover = r.cover.take(1000).takeIf { it.startsWith("http://", true) || it.startsWith("https://", true) } ?: ""
        return r.copy(
            sourceId = r.sourceId.take(40), sourceKey = r.sourceKey.take(300), title = r.title.take(300), cover = cover,
            episode = r.episode.coerceIn(0, MAX_EP), posMs = pos, durMs = dur, at = r.at.coerceAtLeast(0), eps = capEps(r.eps),
        )
    }

    class Merged(val rows: List<SyncRow>, val removed: Set<Int>, val repush: Set<Int>, val redelete: Set<Int>, val untomb: Set<Int>)

    /**
     * Gabung riwayat lokal dengan baris dari server. Aturan: per anime yang `at`-nya lebih baru menang, episode tertonton selalu digabung,
     * baris hapus dari server menghapus lokal bila lokal tidak lebih baru, dan hapusan lokal yang belum terkirim ([tombs]) tidak dihidupkan lagi.
     */
    fun merge(local: List<SyncRow>, remote: List<SyncRow>, tombs: Map<Int, Long>, max: Int = MAX_ROWS): Merged {
        val cur = LinkedHashMap<Int, SyncRow>()
        local.forEach { cur[it.animeId] = it }
        val removed = HashSet<Int>(); val repush = HashSet<Int>(); val redelete = HashSet<Int>(); val untomb = HashSet<Int>()
        for (raw in remote) {
            val id = raw.animeId
            if (raw.deleted) {
                val l = cur[id] ?: continue
                if (l.at <= raw.at) { cur.remove(id); removed += id } else repush += id
                continue
            }
            val r = clean(raw) ?: continue
            val t = tombs[id]
            if (t != null && t >= r.at) { redelete += id; continue }
            if (t != null) untomb += id
            val l = cur[id]
            if (l == null) { cur[id] = r; continue }
            val eps = capEps(l.eps + r.eps)
            if (r.at > l.at) cur[id] = r.copy(eps = eps)
            else {
                cur[id] = l.copy(eps = eps)
                if (l.at > r.at || !r.eps.containsAll(l.eps)) repush += id
            }
        }
        val rows = cur.values.sortedByDescending { it.at }.take(max)
        val kept = rows.map { it.animeId }.toSet()
        return Merged(rows, removed, repush.filter { it in kept }.toSet(), redelete, untomb)
    }
}

/** Antrean & kursor yang disimpan per akun. dirty: id → ikut membawa episode tertonton? ; tombs: id → waktu hapus (ms). */
class SyncState(var since: Long = 0, var initDone: Boolean = false) {
    val dirty = LinkedHashMap<Int, Boolean>()
    val tombs = LinkedHashMap<Int, Long>()

    fun toJson(): String = buildJsonObject {
        put("s", since); put("i", initDone)
        put("d", buildJsonObject { dirty.forEach { (k, v) -> put(k.toString(), v) } })
        put("t", buildJsonObject { tombs.forEach { (k, v) -> put(k.toString(), v) } })
    }.toString()

    companion object {
        fun parse(raw: String?): SyncState {
            val st = SyncState()
            val o = runCatching { Json.parseToJsonElement(raw.orEmpty()) as? JsonObject }.getOrNull() ?: return st
            st.since = (o["s"] as? JsonPrimitive)?.longOrNull ?: 0
            st.initDone = (o["i"] as? JsonPrimitive)?.booleanOrNull ?: false
            (o["d"] as? JsonObject)?.forEach { (k, v) -> k.toIntOrNull()?.let { st.dirty[it] = (v as? JsonPrimitive)?.booleanOrNull ?: false } }
            (o["t"] as? JsonObject)?.forEach { (k, v) -> val id = k.toIntOrNull(); val at = (v as? JsonPrimitive)?.longOrNull; if (id != null && at != null) st.tombs[id] = at }
            return st
        }
    }
}

class SyncEngine(
    private val api: SyncApi, private val store: SyncStore, private val local: SyncLocal,
    private val now: () -> Long = { System.currentTimeMillis() },
) {
    private val lock = Mutex()
    private val state = SyncState.parse(store.load())
    private var blockedUntil = 0L
    private var fails = 0
    /** Kunci pemanggilan (UI/pemutar) tidak boleh menunggu jaringan: perubahan hanya menyentuh memori + satu tulis kecil. */
    private val mem = Any()

    val pending: Int get() = synchronized(mem) { state.dirty.size + state.tombs.size }
    val since: Long get() = synchronized(mem) { state.since }

    private fun persist() = synchronized(mem) { store.save(state.toJson()) }

    fun touch(id: Int, eps: Boolean) { synchronized(mem) { state.dirty[id] = (state.dirty[id] ?: false) || eps }; persist() }
    fun touchMany(ids: Collection<Int>, eps: Boolean) { synchronized(mem) { ids.forEach { state.dirty[it] = (state.dirty[it] ?: false) || eps } }; persist() }
    fun deleted(ids: Collection<Int>, at: Long) { synchronized(mem) { ids.forEach { state.dirty.remove(it); state.tombs[it] = at } }; persist() }

    private fun fail(e: Throwable) {
        if (e is kotlinx.coroutines.CancellationException) throw e
        if (e is SyncBackoff) { blockedUntil = now() + e.ms; return }
        fails++
        blockedUntil = now() + minOf(300_000L, 30_000L shl minOf(fails - 1, 4))
    }
    private fun ok() { fails = 0 }
    private fun blocked() = now() < blockedUntil

    /** Kirim hapusan lalu perubahan yang tertunda. Mengembalikan true bila antrean kosong. */
    suspend fun flush(): Boolean = lock.withLock {
        if (blocked()) return@withLock false
        try {
            // 1) hapusan (dikelompokkan per waktu hapus)
            while (true) {
                val group = synchronized(mem) { state.tombs.entries.firstOrNull()?.value?.let { at -> at to state.tombs.filterValues { it == at }.keys.take(SyncRules.DEL_BATCH) } } ?: break
                api.delete(group.second, group.first)
                synchronized(mem) { group.second.forEach { state.tombs.remove(it) } }; persist()
            }
            // 2) perubahan (maks 4 panggilan × 50 baris per flush)
            var calls = 0
            while (calls < SyncRules.MAX_PUSH_CALLS) {
                val ids = synchronized(mem) { state.dirty.keys.take(SyncRules.BATCH) }
                if (ids.isEmpty()) break
                val byId = local.rows().associateBy { it.animeId }
                val rows = ids.mapNotNull { byId[it]?.let(SyncRules::clean) }
                val withEps = synchronized(mem) { ids.filter { state.dirty[it] == true }.toSet() }
                if (rows.isNotEmpty()) { api.push(rows, withEps); calls++ }
                // bersihkan hanya yang tidak berubah selama pengiriman
                val after = local.rows().associateBy { it.animeId }
                synchronized(mem) {
                    for (r in rows) { val c = after[r.animeId]; if (c == null || (c.at == r.at && c.eps.size == r.eps.size)) state.dirty.remove(r.animeId) }
                    ids.filter { byId[it] == null }.forEach { state.dirty.remove(it) }      // anime sudah tidak ada lokal
                }
                persist()
            }
            ok()
            synchronized(mem) { state.dirty.isEmpty() && state.tombs.isEmpty() }
        } catch (e: Throwable) { fail(e); false }
    }

    /** Ambil perubahan dari server sejak kursor terakhir, gabungkan ke lokal. Mengembalikan jumlah baris yang diterima. */
    suspend fun pull(): Int = lock.withLock {
        if (blocked()) return@withLock 0
        var total = 0
        try {
            var pages = 0
            while (pages < SyncRules.MAX_PAGES) {
                val since = synchronized(mem) { state.since }
                val page = api.pull(since)
                pages++
                if (page.isEmpty()) break
                total += page.size
                val tombs = synchronized(mem) { HashMap(state.tombs) }
                val m = SyncRules.merge(local.rows(), page, tombs)
                local.apply(m.rows, m.removed)
                synchronized(mem) {
                    state.since = maxOf(state.since, page.maxOf { it.seq })
                    m.repush.forEach { state.dirty[it] = true }
                    m.untomb.forEach { state.tombs.remove(it) }
                    m.redelete.forEach { id -> if (id !in state.tombs) state.tombs[id] = now() }
                }
                persist()
                if (page.size < SyncRules.PULL_PAGE) break
            }
            ok()
        } catch (e: Throwable) { fail(e) }
        total
    }

    /** Sinkron lengkap: ambil dulu, unggah riwayat lama sekali (perangkat pertama), lalu kirim antrean. */
    suspend fun sync() {
        pull()
        if (!synchronized(mem) { state.initDone } && !blocked()) {
            val all = local.rows().mapNotNull { SyncRules.clean(it)?.animeId }
            synchronized(mem) { all.forEach { state.dirty[it] = true }; state.initDone = true }
            persist()
        }
        flush()
    }
}
