package com.ninonime.app.data

import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.add
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import kotlin.math.abs

/**
 * Antrean EXP menonton yang belum sampai ke server (SQL: supabase/nn-exp-offline.sql). Berkas ini murni Kotlin supaya bisa diuji di JVM;
 * penghubung ke aplikasi ada di ExpSync.kt. Isinya disimpan di HP per akun, jadi tetap ada walau aplikasi ditutup.
 *
 * Anti dobel: tiap menit disimpan bersama JAM-nya dan tiap paket punya id. Paket yang pernah dikirim dikunci (tidak ditambah menit lagi) dan
 * dikirim ulang apa adanya, sehingga server mengenali id yang sama walau balasan pertamanya hilang di jalan.
 */
data class ExpEpisode(val animeId: Int, val episode: Int, val title: String = "", val cover: String = "", val genres: String = "") {
    fun same(o: ExpEpisode) = animeId == o.animeId && episode == o.episode
}

/** Menit putar nyata satu episode; [at] = jam tiap menit itu genap (detik epoch, jam HP). [sent] = sudah pernah dicoba kirim. */
data class ExpMinutes(val id: String, val what: ExpEpisode, val at: List<Long>, val sent: Boolean = false)
data class ExpDone(val what: ExpEpisode, val durSec: Int, val posSec: Int, val at: Long)
data class ExpGain(val exp: Int = 0, val coins: Int = 0)

interface ExpApi {
    /** Kirim paket menit; [now] = jam HP saat ini (server memakainya untuk membetulkan jam HP yang meleset). Hasil: EXP yang didapat. */
    suspend fun minutes(items: List<ExpMinutes>, now: Long): Int
    /** Klaim "Selesai menonton". Aturan & hadiahnya sama dengan pemutar online; ditolak server = tidak melempar, hasilnya 0. */
    suspend fun done(d: ExpDone): ExpGain
}
interface ExpStore { fun load(): String?; fun save(s: String) }

class ExpQueue(private val store: ExpStore, private val api: ExpApi, private val now: () -> Long, private val newId: () -> String) {
    companion object {
        /** Sama dengan jeda antar menit di server. Pemutar cuma satu, jadi dua menit yang lebih rapat dari ini pasti menit yang sama. */
        const val GAP = 50L
        /** Lebih tua dari ini tidak diterima server lagi. */
        const val MAX_AGE = 7 * 86_400L
        const val BATCH = 20
        /** Menit per paket; episode yang lebih panjang disambung di paket berikutnya. */
        const val PACK = 200

        /** Gagal kirim dengan [status] ini patut dicoba lagi (0 = tidak tersambung, sesi perlu diperbarui, dibatasi, server bermasalah). */
        fun retryable(status: Int) = status == 0 || status == 401 || status == 403 || status == 408 || status == 429 || status >= 500
    }

    private val lock = Any()
    private val sending = Mutex()
    private var minutes: List<ExpMinutes> = emptyList()
    private var dones: List<ExpDone> = emptyList()
    @Volatile private var pauseUntil = 0L

    init { runCatching { read(store.load()) } }

    val size: Int get() = synchronized(lock) { minutes.sumOf { it.at.size } + dones.size }
    /** Server minta jeda (mis. SQL belum dijalankan): antrean ditahan, jangan menahan menit baru yang bisa dikirim langsung. */
    val paused: Boolean get() = now() < pauseUntil
    /** Masih ada menit episode ini yang belum sampai ke server, jadi klaim "selesai"-nya harus menunggu. */
    fun waiting(what: ExpEpisode) = synchronized(lock) { minutes.any { it.what.same(what) } }

    /** Catat satu menit. false = menit itu sudah ada di antrean. */
    fun addMinute(what: ExpEpisode, at: Long = now()): Boolean = synchronized(lock) {
        prune()
        if (minutes.any { m -> m.at.any { abs(it - at) < GAP } }) return false
        val i = minutes.indexOfLast { !it.sent && it.what.same(what) && it.at.size < PACK }
        minutes = if (i < 0) minutes + ExpMinutes(newId(), what, listOf(at)) else minutes.mapIndexed { n, m -> if (n == i) m.copy(at = m.at + at) else m }
        write(); true
    }

    /** Catat "selesai menonton". Satu episode hanya satu klaim. */
    fun addDone(what: ExpEpisode, durSec: Int, posSec: Int, at: Long = now()): Boolean = synchronized(lock) {
        prune()
        if (dones.any { it.what.same(what) }) return false
        dones = dones + ExpDone(what, durSec, posSec, at)
        write(); true
    }

    /** Kirim semuanya: menit dulu, lalu "selesai" (server menghitung syarat 70% dari menit). Yang gagal tetap di antrean. */
    suspend fun flush(): ExpGain = sending.withLock {
        var exp = 0; var coins = 0
        if (paused) return ExpGain()
        try {
            while (true) {
                val batch = synchronized(lock) {
                    prune()
                    val ids = minutes.take(BATCH).map { it.id }.toSet()
                    minutes = minutes.map { if (it.id in ids) it.copy(sent = true) else it }
                    write()
                    minutes.filter { it.id in ids }
                }
                if (batch.isEmpty()) break
                exp += api.minutes(batch, now())
                val ok = batch.map { it.id }.toSet()
                synchronized(lock) { minutes = minutes.filter { it.id !in ok }; write() }
            }
            while (true) {
                val d = synchronized(lock) { dones.firstOrNull { d -> minutes.none { it.what.same(d.what) } } } ?: break
                val g = api.done(d)
                exp += g.exp; coins += g.coins
                synchronized(lock) { dones = dones.filter { it != d }; write() }
            }
        } catch (e: SyncBackoff) {
            pauseUntil = now() + e.ms / 1000
        } catch (e: kotlinx.coroutines.CancellationException) {
            throw e
        } catch (e: Exception) {
            // belum tersambung / server bermasalah: isinya tetap tersimpan, dicoba lagi saat online atau aplikasi dibuka
        }
        ExpGain(exp, coins)
    }

    private fun prune() {
        val min = now() - MAX_AGE
        minutes = minutes.filter { m -> m.at.last() >= min }
        dones = dones.filter { it.at >= min }
    }

    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun JsonObject.l(k: String) = (this[k] as? JsonPrimitive)?.longOrNull ?: 0L
    private fun what(o: JsonObject) = ExpEpisode(o.l("a").toInt(), o.l("e").toInt(), o.s("t"), o.s("c"), o.s("g"))
    private fun kotlinx.serialization.json.JsonObjectBuilder.what(w: ExpEpisode) { put("a", w.animeId); put("e", w.episode); put("t", w.title); put("c", w.cover); put("g", w.genres) }

    private fun read(raw: String?) {
        val root = raw?.let { Json.parseToJsonElement(it) as? JsonObject } ?: return
        minutes = (root["m"] as? JsonArray).orEmpty().mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val at = (o["at"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonPrimitive)?.longOrNull }
            if (o.s("id").isEmpty() || at.isEmpty()) null else ExpMinutes(o.s("id"), what(o), at, (o["s"] as? JsonPrimitive)?.booleanOrNull == true)
        }
        dones = (root["d"] as? JsonArray).orEmpty().mapNotNull { e -> (e as? JsonObject)?.let { ExpDone(what(it), it.l("dur").toInt(), it.l("pos").toInt(), it.l("at")) } }
    }

    private fun write() = store.save(buildJsonObject {
        put("m", buildJsonArray { minutes.forEach { m -> add(buildJsonObject { put("id", m.id); what(m.what); put("at", buildJsonArray { m.at.forEach { add(it) } }); put("s", m.sent) }) } })
        put("d", buildJsonArray { dones.forEach { d -> add(buildJsonObject { what(d.what); put("dur", d.durSec); put("pos", d.posSec); put("at", d.at) }) } })
    }.toString())
}
