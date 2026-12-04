package com.ninonime.app.data

import java.time.LocalDate
import java.time.ZoneOffset
import kotlinx.serialization.json.put

/**
 * Satu baris jadwal. Jam tayang OPSIONAL karena tidak semua sumber punya jam pasti:
 * [airTimeWib] "HH:mm" (WIB) dan [airTimestampUtc] (epoch ms, minggu berjalan) keduanya null bila jamnya tidak diketahui.
 * [nextEpisode] = nomor episode yang tayang pada slot ini (null bila tidak bisa diperkirakan).
 */
data class ScheduleItem(val anime: Anime, val airTimeWib: String? = null, val airTimestampUtc: Long? = null, val nextEpisode: Int? = null) {
    val timed get() = airTimeWib != null && airTimestampUtc != null
    /** SEKARANG: waktu sekarang berada di jendela [mulai, mulai + 60 menit). Kartu tanpa jam tidak pernah SEKARANG. */
    fun onAir(nowMs: Long) = airTimestampUtc?.let { nowMs >= it && nowMs < it + AIR_WINDOW_MS } == true
}

const val AIR_WINDOW_MS = 60L * 60 * 1000

/** Tanggal (WIB) hari [wibDay] (Minggu = 0) pada minggu berjalan Senin–Minggu. */
fun wibDateOf(wibDay: Int): LocalDate {
    val t = LocalDate.now(ZoneOffset.ofHours(7))
    return t.minusDays((t.dayOfWeek.value - 1).toLong()).plusDays(((wibDay + 6) % 7).toLong())
}

/**
 * Pencocokan jam tayang opsional: apakah [a] tayang pada hari WIB [wibDay]?
 * Ada jam → ScheduleItem berjam (hari dihitung setelah JST→WIB, bisa bergeser sehari). Tanpa jam → ScheduleItem tanpa jam
 * bila hari siarannya ([Broadcast.day]) sama dengan [wibDay]. Tidak cocok / tidak ada hari siaran → null.
 * [timeKnown] false memaksa perlakuan tanpa jam (sumber yang jamnya tidak bisa dipercaya).
 */
fun matchAir(a: Anime, wibDay: Int, timeKnown: Boolean = true): ScheduleItem? {
    val bc = a.bc ?: return null
    val slot = if (timeKnown) wibSlot(bc) else null
    if (slot != null) {
        if (slot.day != wibDay) return null
        val ts = wibDateOf(wibDay).atStartOfDay(ZoneOffset.ofHours(7)).plusMinutes(slot.min.toLong()).toInstant().toEpochMilli()
        return ScheduleItem(a, hhmm(slot.min), ts, episodeSummary(a, ts + 60_000L)?.rows?.firstOrNull()?.n)
    }
    return if (JP_DAYS.indexOf(bc.day) == wibDay) ScheduleItem(a) else null
}

/** Hari "Ditunda" pada daftar jadwal & kunci cache (hari biasa 0..6, Minggu = 0). */
const val DITUNDA = 7

/** Keadaan tayang berdasarkan status anime (statusName). Hanya ONGOING yang punya hari rilis di Jadwal; TAMAT tidak masuk Jadwal. */
enum class AirState { ONGOING, DITUNDA, TAMAT, OTHER }

/**
 * ONGOING = sedang tayang dan hari siarannya jelas → masuk Jadwal pada harinya.
 * TAMAT = sudah tamat → dihapus dari Jadwal.
 * DITUNDA = status ongoing tapi hari siarannya tidak ada, atau "segera tayang" padahal tanggal tayang perdananya sudah lewat
 * (MyAnimeList tidak punya status "ditunda" resmi, jadi ini perkiraan dari dua tanda itu) → masuk bagian Ditunda.
 */
private val BROADCAST_SOURCES = setOf("", SRC_JIKAN, SRC_DEMO, SRC_DEMO_DONGHUA)

fun airState(a: Anime): AirState {
    val st = statusName(a)
    if (st == "Tamat") return AirState.TAMAT
    val dayKnown = a.bc?.day?.let { JP_DAYS.indexOf(it) >= 0 } == true
    if (st == "Ongoing") {
        if (dayKnown) return AirState.ONGOING
        return if (a.sourceId in BROADCAST_SOURCES) AirState.DITUNDA else AirState.OTHER
    }
    if (st == "Segera tayang") {
        val d = runCatching { LocalDate.parse(a.from.take(10)) }.getOrNull()
        if (d != null && d.isBefore(LocalDate.now(ZoneOffset.ofHours(7)))) return AirState.DITUNDA
    }
    return AirState.OTHER
}

/** Keterangan jadwal rilis untuk hasil pencarian: "Tayang tiap Sabtu · 00:16 WIB" / "Ditunda · jadwal belum pasti"; null bila tamat/lainnya. */
fun airLabel(a: Anime): String? = when (airState(a)) {
    AirState.ONGOING -> {
        val slot = wibSlot(a.bc)
        if (slot != null) "Tayang tiap ${DAYS_ID[slot.day]} · ${hhmm(slot.min)} WIB"
        else a.bc?.day?.let { JP_DAYS.indexOf(it) }?.takeIf { it >= 0 }?.let { "Tayang tiap ${DAYS_ID[it]} · jam belum diumumkan" }
    }
    AirState.DITUNDA -> "Ditunda · jadwal belum pasti"
    else -> null
}

/** Versi singkat untuk sampul grid: "Sab · 00:16" / "Ditunda". */
fun airShort(a: Anime): String? = when (airState(a)) {
    AirState.ONGOING -> {
        val slot = wibSlot(a.bc)
        if (slot != null) "${DAYS_ID[slot.day].take(3)} · ${hhmm(slot.min)}"
        else a.bc?.day?.let { JP_DAYS.indexOf(it) }?.takeIf { it >= 0 }?.let { DAYS_ID[it].take(3) }
    }
    AirState.DITUNDA -> "Ditunda"
    else -> null
}

/** Berjam dulu (paling awal → malam), lalu yang tanpa jam di bagian bawah; urutan stabil. */
fun sortSchedule(l: List<ScheduleItem>): List<ScheduleItem> =
    l.sortedWith(compareBy<ScheduleItem> { it.airTimestampUtc == null }.thenBy { it.airTimestampUtc ?: 0L })

/** Sumber jadwal. Nilainya sama dengan [Anime.sourceId] sumber itu. */
object ScheduleSources {
    /** Diambil dari sumber terdaftar per kategori (sumber asli otomatis ikut); konstanta lama hanya cadangan. */
    val anime: String get() = com.ninonime.app.data.source.SourceRegistry.forCategory(ContentCategory.ANIME)?.sourceId
        ?: if (com.ninonime.app.BuildConfig.DEMO_DATA) SRC_DEMO else SRC_JIKAN
    val donghua: String get() = com.ninonime.app.data.source.SourceRegistry.forCategory(ContentCategory.DONGHUA)?.sourceId ?: SRC_DEMO_DONGHUA
    val all: List<String> get() = listOf(anime, donghua)
    fun label(src: String) = if (src == donghua) "Donghua" else "Anime"
}

/**
 * Cache sementara jadwal PER SUMBER dan hari, hanya di HP (memori + SharedPreferences, tidak ke Supabase).
 * Aturannya: fetch sumber berhasil → daftar lama sumber itu DITIMPA PENUH (judul yang sudah tidak tayang ikut hilang);
 * fetch gagal → cache lama sumber itu dipertahankan. Cache dari minggu sebelumnya dibuang (tanggal & jamnya sudah tidak berlaku).
 */
object ScheduleCache {
    /** Kunci "sumber|hari". Dipantau UI (state Compose). */
    val items = androidx.compose.runtime.mutableStateMapOf<String, List<ScheduleItem>>()
    private val at = HashMap<String, Long>()
    private var sp: android.content.SharedPreferences? = null
    private fun week() = wibDateOf(1).toString()

    fun init(ctx: android.content.Context) {
        if (sp != null) return
        sp = ctx.getSharedPreferences("schedule_cache", android.content.Context.MODE_PRIVATE)
        val all = sp!!.all
        val w = week()
        for ((k, v) in all) {
            if (k.endsWith("@at")) { (v as? Long)?.let { at[k.removeSuffix("@at")] = it }; continue }
            val parts = (v as? String)?.split("|", limit = 2) ?: continue
            if (parts.size < 2 || parts[0] != w) { sp!!.edit().remove(k).apply(); continue }      // minggu lama
            runCatching { items[k] = (Supa.json.parseToJsonElement(parts[1]) as kotlinx.serialization.json.JsonArray).mapNotNull { dec(it) } }
        }
    }

    fun size(): Long = (sp?.all?.values?.sumOf { (it as? String)?.length ?: 0 } ?: 0).toLong()
    fun clear() { items.clear(); at.clear(); sp?.edit()?.clear()?.apply() }

    fun has(src: String) = items.keys.any { it.startsWith("$src|") }
    /** Umur cache sumber (ms); Long.MAX_VALUE bila belum ada. */
    fun age(src: String): Long = at[src]?.let { System.currentTimeMillis() - it } ?: Long.MAX_VALUE

    /** Timpa penuh seluruh hari milik [src] dengan [week] (hari yang tidak ada di [week] dihapus). */
    fun replace(src: String, week: Map<Int, List<ScheduleItem>>) {
        items.keys.filter { it.startsWith("$src|") }.forEach { items.remove(it) }
        val ed = sp?.edit()
        for (d in 0..DITUNDA) ed?.remove("$src|$d")
        for ((d, l) in week) putTo(ed, src, d, l)
        at[src] = System.currentTimeMillis(); ed?.putLong("$src@at", at[src]!!)
        ed?.apply()
    }
    private fun putTo(ed: android.content.SharedPreferences.Editor?, src: String, day: Int, l: List<ScheduleItem>) {
        items["$src|$day"] = l
        ed?.putString("$src|$day", week() + "|" + kotlinx.serialization.json.JsonArray(l.map(::enc)))
    }
    /** Simpan satu hari (dipakai menampilkan hari ini lebih dulu bila sumber belum punya cache). */
    fun put(src: String, day: Int, l: List<ScheduleItem>) { val ed = sp?.edit(); putTo(ed, src, day, l); ed?.apply() }

    /**
     * Ambil ulang [src]. true = berhasil (cache sumber ditimpa penuh); false = gagal (cache lama utuh).
     * Bila sumber belum punya cache, hari yang sudah selesai langsung dimunculkan (tidak ada yang ditimpa).
     */
    suspend fun refresh(src: String, force: Boolean, order: List<Int>): Boolean {
        val hadOld = has(src)
        return try {
            val w = com.ninonime.app.data.source.SourceRegistry.scheduleWeek(src, force, order) { d, l -> if (!hadOld) put(src, d, l) }
            replace(src, w); true
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { false }
    }

    private fun enc(i: ScheduleItem): kotlinx.serialization.json.JsonObject {
        val a = i.anime
        return kotlinx.serialization.json.buildJsonObject {
            put("id", a.id); put("t", a.title); put("al", a.alt); put("c", a.cover); a.score?.let { put("sc", it) }; a.eps?.let { put("ep", it) }
            put("st", a.status); put("ai", a.airing); put("ty", a.type); a.year?.let { put("y", it) }; put("se", a.season); put("mb", a.members)
            put("g", kotlinx.serialization.json.JsonArray(a.genres.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            put("sd", kotlinx.serialization.json.JsonArray(a.studios.map { kotlinx.serialization.json.JsonPrimitive(it) }))
            a.bc?.let { put("bd", it.day); put("bt", it.time) }
            put("fr", a.from); put("ca", a.category.name); put("so", a.sourceId); if (a.sourceKey.isNotEmpty()) put("sk", a.sourceKey)
            i.airTimeWib?.let { put("tw", it) }; i.airTimestampUtc?.let { put("ts", it) }; i.nextEpisode?.let { put("ne", it) }
        }
    }
    private fun dec(e: kotlinx.serialization.json.JsonElement): ScheduleItem? {
        val o = e as? kotlinx.serialization.json.JsonObject ?: return null
        fun s(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content
        fun n(k: String) = (o[k] as? kotlinx.serialization.json.JsonPrimitive)?.content?.toDoubleOrNull()
        fun l(k: String) = (o[k] as? kotlinx.serialization.json.JsonArray)?.mapNotNull { (it as? kotlinx.serialization.json.JsonPrimitive)?.content }.orEmpty()
        val a = Anime(
            id = n("id")?.toInt() ?: return null, title = s("t").orEmpty(), alt = s("al").orEmpty(), cover = s("c").orEmpty(), score = n("sc"), eps = n("ep")?.toInt(),
            status = s("st").orEmpty(), airing = s("ai") == "true", type = s("ty").orEmpty(), year = n("y")?.toInt(), season = s("se").orEmpty(),
            members = n("mb")?.toLong() ?: 0L, genres = l("g"), studios = l("sd"),
            bc = s("bd")?.let { Broadcast(it, s("bt").orEmpty()) }, from = s("fr").orEmpty(),
            category = runCatching { ContentCategory.valueOf(s("ca").orEmpty()) }.getOrDefault(ContentCategory.ANIME), sourceId = s("so").orEmpty(), sourceKey = s("sk").orEmpty(),
        )
        return ScheduleItem(a, s("tw"), n("ts")?.toLong(), n("ne")?.toInt())
    }
}
