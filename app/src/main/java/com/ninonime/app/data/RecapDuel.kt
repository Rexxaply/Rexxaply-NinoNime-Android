package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.YearMonth

/** Angka tontonan satu orang dalam satu bulan. */
data class MonthStats(val minutes: Int, val episodes: Int, val anime: Int, val active: Int)

/** Rekapku di samping rekap teman pada bulan [month]. [common] = jumlah judul yang sama-sama ditonton, [titles] = sebagian (judul, sampul). */
data class RecapDuel(val month: YearMonth, val name: String, val username: String, val avatar: String, val me: MonthStats, val them: MonthStats, val common: Int, val titles: List<Pair<String, String>>) {
    /** Siapa yang lebih banyak menonton: 1 = aku, -1 = teman, 0 = seri. */
    val lead: Int get() = me.minutes.compareTo(them.minutes)
    val verdict: String get() = when { me.minutes == 0 && them.minutes == 0 -> "Kalian berdua belum menonton di bulan ini"; lead == 0 -> "Kalian seri"; else -> (if (lead > 0) "Kamu" else name) + " menonton ${FlashbackLogic.time(kotlin.math.abs(me.minutes - them.minutes))} lebih banyak" }
}

object RecapDuels {
    /** Bulan pertama yang punya catatan tontonan. */
    val FIRST: YearMonth = YearMonth.of(2026, 12)

    /** Bandingkan dengan [username]. Gagal = [ApiError] dengan alasannya. */
    suspend fun load(username: String, m: YearMonth): RecapDuel {
        val o = Supa.rpc("nn_recap_vs", buildJsonObject { put("p_name", username); put("p_month", m.atDay(1).toString()) }) as? JsonObject
        if (o == null || !o.bool("ok")) throw ApiError(o?.str("error") ?: "Rekapnya belum bisa dimuat. Coba lagi.")
        fun n(k: String, f: String) = ((o[k] as? JsonObject)?.get(f) as? JsonPrimitive)?.intOrNull ?: 0
        fun stats(k: String) = MonthStats(n(k, "minutes"), n(k, "episodes"), n(k, "anime"), n(k, "active"))
        return RecapDuel(m, o.str("name") ?: username, o.str("username") ?: username, o.str("avatar")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(), stats("me"), stats("them"),
            (o["common"] as? JsonPrimitive)?.intOrNull ?: 0, (o["titles"] as? JsonArray).orEmpty().mapNotNull { t -> (t as? JsonObject)?.let { it.str("title").orEmpty() to it.str("cover").orEmpty() } })
    }
}
