package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.intOrNull
import java.time.LocalDate
import java.time.YearMonth

/** Kilas balik dan tawaran rekap bulan lalu di Beranda. Dibaca sekali sehari dari catatan tontonan sendiri. */
object Flashbacks {
    var now by mutableStateOf<Flashback?>(null); private set
    /** Bulan yang rekapnya sudah jadi dan belum dibuka. */
    var ready by mutableStateOf<YearMonth?>(null); private set
    /** Bulan yang harus dibuka halaman Rekap berikutnya. */
    var wanted: YearMonth? = null
    private var done: Pair<String, LocalDate>? = null
    private const val SEEN = "nn_rekap_dibuka"

    private fun rows(e: Any?): List<JsonObject> = (e as? JsonArray)?.mapNotNull { it as? JsonObject }.orEmpty()
    private fun JsonObject.int(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0

    suspend fun load() {
        val uid = Supa.session?.userId ?: return
        val today = LocalDate.now(RecapSync.WIB)
        if (done == uid to today) return
        if (done?.first != uid) { now = null; ready = null }
        try {
            val days = FlashbackLogic.days(today)
            val got = if (days.isEmpty()) emptyList() else rows(Supa.rest("nn_watch_log?user_id=eq.$uid&day=in.(${days.joinToString(",") { it.first.toString() }})&select=day,anime_id,episode,title,cover,genres,minutes&limit=400")).mapNotNull { o ->
                WatchRow(RecapSync.wibDateOf(o.str("day").orEmpty()) ?: return@mapNotNull null, o.int("anime_id"), o.int("episode"), o.str("title").orEmpty(), o.str("cover").orEmpty(), o.str("genres").orEmpty(), o.int("minutes"))
            }
            now = FlashbackLogic.pick(got, today)
            val m = FlashbackLogic.fresh(today)?.takeIf { Supa.prefs().getString(SEEN, null) != "$uid $it" }
            ready = m?.takeIf { rows(Supa.rest("nn_watch_log?user_id=eq.$uid&day=gte.${it.atDay(1)}&day=lte.${it.atEndOfMonth()}&minutes=gt.0&select=day&limit=1")).isNotEmpty() }
            done = uid to today
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* hiasan saja: dicoba lagi saat Beranda dibuka lagi */ }
    }

    /** Rekapnya dibuka: tawarannya tidak tampil lagi. */
    fun openReady() { val m = ready ?: return; wanted = m; ready = null; Supa.prefs().edit().putString(SEEN, "${Supa.session?.userId} $m").apply() }

    /** Judul yang dibuka lagi; sumbernya diambil dari riwayat di perangkat ini bila ada. */
    fun anime(f: Flashback): Anime = WatchHistory.entries.firstOrNull { it.animeId == f.animeId }?.anime ?: Anime(id = f.animeId, title = f.title, cover = f.cover)
}
