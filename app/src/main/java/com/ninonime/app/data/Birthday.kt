package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.source.TitleNorm
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate

/** Ulang tahun karakter di Beranda (AniList, sekali sehari) dan hadiah koinnya (`supabase/nn-ulang-tahun.sql`). Dipakai HP dan PC. */
object Birthday {
    var line by mutableStateOf<List<BirthdayPick>>(emptyList())
        private set
    /** Yang memberi hadiah: karakter pertama dari tontonan sendiri. */
    val host: BirthdayPick? get() = line.firstOrNull { it.watched != null }
    /** Tanggal milik [line]. */
    private val date: Pair<Int, Int>? get() = BirthdayLogic.dateOf(line.map { it.char })
    /** Jumlah koin yang bisa diambil sekarang; 0 = tidak ada, atau SQL-nya belum dipasang di server. */
    var gift by mutableStateOf(0)
        private set
    private var tried = 0L

    /**
     * AniList memakai tanggal Jepang, dua jam lebih cepat dari WIB: mulai pukul 22.00 yang dijawabnya sudah karakter besok. Karena itu jawabannya
     * disimpan menurut tanggalnya, dan yang tampil selalu milik tanggal di sini.
     */
    private val kept = Notes("nn_ultah", 3 * 86_400_000L, 3)

    private fun LocalDate.pair() = monthValue to dayOfMonth
    private fun key(d: Pair<Int, Int>) = "${d.first}-${d.second}"

    val title: String get() { val now = LocalDate.now(); return when (date) { now.pair() -> "Ulang tahun hari ini"; now.plusDays(1).pair() -> "Ulang tahun besok"; else -> "Ulang tahun karakter" } }

    /** "Jumat, 1 Januari 2027" untuk hari ini dan besok, selain itu tanggalnya saja. */
    val dayLine: String get() {
        val (m, d) = date ?: return ""; val now = LocalDate.now()
        val at = listOf(now, now.plusDays(1)).firstOrNull { it.pair() == m to d } ?: return PeopleLogic.date(0, m, d)
        return listOf("Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu", "Minggu")[at.dayOfWeek.value - 1] + ", " + PeopleLogic.date(at.year, m, d)
    }

    suspend fun load() {
        val today = LocalDate.now().pair()
        if (Supa.session == null || date == today) return
        try {
            val saved = kept.get(key(today))?.firstOrNull()?.let { t -> runCatching { BirthdayLogic.decode(Supa.json.parseToJsonElement(t) as JsonArray) }.getOrNull() }
            if (!saved.isNullOrEmpty()) { show(saved); return }
            if (System.currentTimeMillis() - tried < 10 * 60_000L) return
            tried = System.currentTimeMillis()
            val all = BirthdayLogic.parse(AnimeExtras.ask(BirthdayLogic.QUERY, JsonObject(emptyMap())))
            BirthdayLogic.dateOf(all)?.let { kept.put(key(it), BirthdayLogic.encode(all)) }
            show(all)
        } catch (e: CancellationException) { throw e } catch (e: Exception) { /* hiasan saja: gagal = tidak tampil, dicoba lagi nanti */ }
    }

    private suspend fun show(all: List<BirthdayChar>) {
        WatchHistory.ensure()
        val mine = HashMap<String, Int>()
        for (e in WatchHistory.entries) if (e.category != ContentCategory.DRAMA) TitleNorm.key(e.title).takeIf { it.isNotEmpty() }?.let { mine.putIfAbsent(it, e.animeId) }
        line = BirthdayLogic.line(all, mine, TitleNorm::key); gift = 0
        // hadiahnya baru dibuka di hari ulang tahunnya
        if (host != null && date == LocalDate.now().pair()) gift = ask(false)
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
