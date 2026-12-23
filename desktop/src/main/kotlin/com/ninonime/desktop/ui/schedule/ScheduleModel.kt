package com.ninonime.desktop.ui.schedule

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.AirState
import com.ninonime.app.data.ScheduleCache
import com.ninonime.app.data.ScheduleItem
import com.ninonime.app.data.ScheduleSources
import com.ninonime.app.data.airState
import com.ninonime.app.data.sortSchedule
import com.ninonime.app.data.wibNow
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope

/** Senin sampai Minggu (Minggu = 0, sama dengan HP). */
val WEEK = listOf(1, 2, 3, 4, 5, 6, 0)

/** Satu jam tayang dan judul-judulnya; [time] null = jamnya belum diumumkan. */
data class Slot(val time: String?, val items: List<ScheduleItem>)

/** Jadwal dari cache yang sama dengan HP: tampil seketika, lalu disegarkan bila sudah lebih dari 10 menit. */
object ScheduleModel {
    var loading by mutableStateOf(false); private set
    var failed by mutableStateOf(false); private set

    suspend fun load(force: Boolean = false) {
        if (loading) return
        val old = ScheduleSources.all.filter { force || ScheduleCache.age(it) > 600_000 }
        if (old.isEmpty()) return
        loading = true; failed = false
        val today = wibNow().day
        val order = listOf(today) + WEEK.filter { it != today }
        try { failed = coroutineScope { old.map { async { ScheduleCache.refresh(it, true, order) } }.awaitAll() }.none { it } } finally { loading = false }
    }

    /** [kind]: "all", "anime", "donghua". null = hari itu belum ada datanya. */
    fun day(day: Int, kind: String): List<Slot>? {
        val src = when (kind) { "anime" -> listOf(ScheduleSources.anime); "donghua" -> listOf(ScheduleSources.donghua); else -> ScheduleSources.all }
        return src.mapNotNull { ScheduleCache.items["$it|$day"] }.takeIf { it.isNotEmpty() }?.let { slots(it.flatten()) }
    }

    internal fun slots(items: List<ScheduleItem>): List<Slot> =
        sortSchedule(items.distinctBy { it.anime.id }.filter { airState(it.anime) != AirState.TAMAT }).groupBy { it.airTimeWib.takeIf { _ -> it.timed } }.map { Slot(it.key, it.value) }
}
