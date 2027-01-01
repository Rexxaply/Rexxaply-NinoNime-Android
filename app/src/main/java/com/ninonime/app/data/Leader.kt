package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put

/** Satu baris peringkat. [exp] = EXP pada periode terpilih, [total] = EXP semua waktu (dipakai menghitung level). */
data class LeaderEntry(
    val rank: Int, val uid: String, val name: String, val username: String, val avatar: String, val verified: Boolean,
    val role: String, val frame: String, val exp: Long, val total: Long,
)

data class LeaderBoard(val items: List<LeaderEntry>, val me: LeaderEntry?)

/** Periode papan peringkat: kode server, nama di saklar periodenya (sama di HP dan PC), dan keterangannya. */
enum class LeaderPeriod(val code: String, val label: String, val tag: String) {
    Day("day", "Today", "Hari ini"), Week("week", "7D", "Minggu ini"), LastWeek("lastweek", "Last Week", "Minggu lalu"),
    Month("month", "30D", "Bulan ini"), All("all", "ALL", "Semua waktu"),
}

/** Top Leader (supabase/nn-leader.sql): urut EXP tertinggi, akun developer disaring di server. Cache 90 dtk per periode. */
object Leader {
    private const val TTL_MS = 90_000L
    val boards = mutableStateMapOf<LeaderPeriod, LeaderBoard>()
    /** Periode yang dibuka halaman penuh Top Leader (diisi tombol "Lihat semua" di kartu Beranda). */
    @Volatile var openPeriod: LeaderPeriod = LeaderPeriod.All
    var failed by mutableStateOf(false)
    private val at = HashMap<LeaderPeriod, Long>()
    private val lim = HashMap<LeaderPeriod, Int>()   // jumlah baris yang dimuat; widget (3 baris) tidak boleh menggantikan halaman penuh

    private fun entry(o: JsonObject) = LeaderEntry(
        rank = (o["rank"] as? JsonPrimitive)?.intOrNull ?: 0, uid = o.str("uid").orEmpty(),
        name = o.str("name").orEmpty().ifBlank { "pengguna" }, username = o.str("username").orEmpty(),
        avatar = o.str("avatar")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(),
        verified = o.bool("verified"), role = o.str("role") ?: "user", frame = o.str("frame") ?: "rank",
        exp = (o["exp"] as? JsonPrimitive)?.longOrNull ?: 0L, total = (o["total"] as? JsonPrimitive)?.longOrNull ?: 0L,
    )

    private fun ranks(b: LeaderBoard?): Map<String, Int> = (b?.items.orEmpty() + listOfNotNull(b?.me)).filter { it.uid.isNotEmpty() && it.rank > 0 }.associate { it.uid to it.rank }

    /** Naik turunnya peringkat di papan [p]. Yang bisa dibandingkan hanya minggu ini dengan minggu lalu; peringkat lama periode lain tidak disimpan. */
    fun moves(p: LeaderPeriod): Map<String, Int> = if (p != LeaderPeriod.Week) emptyMap() else LeaderRules.moves(ranks(boards[p]), ranks(boards[LeaderPeriod.LastWeek]))

    /** Papan [p] untuk halaman penuh, beserta pembandingnya. */
    suspend fun loadPage(p: LeaderPeriod) { load(p); if (p == LeaderPeriod.Week) load(LeaderPeriod.LastWeek) }

    fun clear() { boards.clear(); at.clear(); lim.clear(); failed = false }

    /** Muat papan [p]; lewati bila masih segar kecuali [force]. Papan lama tetap tampil bila gagal (tanpa kedip). */
    suspend fun load(p: LeaderPeriod, limit: Int = LeaderRules.MAX, force: Boolean = false) {
        if (Supa.session == null) return
        val last = at[p]
        if (!force && last != null && System.currentTimeMillis() - last < TTL_MS && boards[p] != null && (lim[p] ?: 0) >= limit) return
        try {
            val o = Supa.rpc("nn_leaderboard", buildJsonObject { put("p_period", p.code); put("p_limit", limit) }) as? JsonObject
                ?: throw ApiError("Kosong")
            val items = (o["items"] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::entry) }.orEmpty().take(LeaderRules.MAX)
            boards[p] = LeaderBoard(items, (o["me"] as? JsonObject)?.let(::entry))
            at[p] = System.currentTimeMillis(); lim[p] = limit
            failed = false
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { if (boards[p] == null) failed = true }
    }
}
