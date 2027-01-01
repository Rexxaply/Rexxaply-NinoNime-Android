package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.TitleNorm
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Ulang tahun karakter di Beranda (AniList, sekali sehari) dan hadiah koinnya (`supabase/nn-ulang-tahun.sql`). Dipakai HP dan PC. */
object Birthday {
    var line by mutableStateOf<List<BirthdayPick>>(emptyList())
        private set
    /** Yang memberi hadiah: karakter pertama dari tontonan sendiri. */
    val host: BirthdayPick? get() = line.firstOrNull { it.watched != null }
    /** Tanggalnya menurut AniList, yang bisa berganti hari lebih lambat daripada di sini. */
    val date: Pair<Int, Int>? get() = line.firstNotNullOfOrNull { it.char.date }
    /** Jumlah koin yang bisa diambil sekarang; 0 = tidak ada, atau SQL-nya belum dipasang di server. */
    var gift by mutableStateOf(0)
        private set
    private var day = 0L
    private var tried = 0L

    /** [line] memang milik hari ini. */
    fun today(): Boolean = java.time.LocalDate.now().let { date == it.monthValue to it.dayOfMonth }

    /** "Jumat, 1 Januari 2027" bila memang hari ini, selain itu tanggalnya saja. */
    fun dayLine(): String {
        val (m, d) = date ?: return ""
        if (!today()) return PeopleLogic.date(0, m, d)
        val now = java.time.LocalDate.now()
        return listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")[now.dayOfWeek.value - 1] + ", " + PeopleLogic.date(now.year, m, d)
    }

    suspend fun load() {
        val now = java.time.LocalDate.now().toEpochDay(); val rest = System.currentTimeMillis() - tried
        // lewat tengah malam jawabannya bisa masih milik kemarin; ditanya lagi sesekali sampai berganti
        if (Supa.session == null || rest < 10 * 60_000L || day == now && (line.isEmpty() || today() || rest < 30 * 60_000L)) return
        tried = System.currentTimeMillis()
        try {
            WatchHistory.ensure()
            val all = BirthdayLogic.parse(AnimeExtras.ask(BirthdayLogic.QUERY, JsonObject(emptyMap())))
            val mine = HashMap<String, Int>()
            for (e in WatchHistory.entries) if (e.category != ContentCategory.DRAMA) TitleNorm.key(e.title).takeIf { it.isNotEmpty() }?.let { mine.putIfAbsent(it, e.animeId) }
            val l = BirthdayLogic.line(all, mine, TitleNorm::key)
            day = now; gift = 0; line = l
            if (host != null) gift = ask(false)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* hiasan saja: gagal = tidak tampil, dicoba lagi nanti */ }
    }

    private suspend fun ask(take: Boolean): Int = try {
        val o = Supa.rpc("nn_birthday_gift", buildJsonObject { put("p_take", take) }) as? JsonObject
        if ((o?.get("ok") as? JsonPrimitive)?.booleanOrNull == true) (o["coins"] as? JsonPrimitive)?.intOrNull ?: 0 else 0
    } catch (e: CancellationException) { throw e } catch (e: Exception) { 0 }

    /** Mengambil hadiahnya; kembaliannya pesan untuk ditampilkan. */
    suspend fun take(): String {
        val got = ask(true); gift = 0
        if (got <= 0) return "Hadiahnya sudah diambil."
        runCatching { Wallet.refresh() }
        return "+$got koin dari ${host?.char?.name ?: "karakter favoritmu"}"
    }
}
