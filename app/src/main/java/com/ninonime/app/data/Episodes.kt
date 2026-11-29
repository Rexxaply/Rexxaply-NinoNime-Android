package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences

/** Satu baris episode: nomor + umur rilis (jam). ageH null = rilis lama / tidak diketahui. */
data class EpRow(val n: Int, val ageH: Long?) {
    /** Label NEW: episode rilis kurang dari 24 jam lalu (tetap tampil walau sudah ditonton). */
    val isNew get() = ageH != null && ageH < 24
}

/** Ringkasan episode untuk "Musim ini": episode terbaru + satu sebelumnya, dan apakah anime sudah tamat. */
data class EpSummary(val rows: List<EpRow>, val tamat: Boolean)

/** Status ditonton per episode. Diisi riwayat tontonan setelah pemutar ada (tahap 6); sekarang belum ada yang ditonton. */
object EpState {
    fun watched(animeId: Int, ep: Int): Boolean = false
}

private const val WEEK_MS = 7L * 24 * 3600 * 1000
private val JST = java.time.ZoneId.of("Asia/Tokyo")

/** Waktu tayang episode 1: tanggal mulai tayang (aired.from) → hari siaran pertama sesudahnya, pada jam siaran JST. */
private fun firstAirMs(from: String, bc: Broadcast): Long? {
    val d0 = runCatching { java.time.LocalDate.parse(from.take(10)) }.getOrNull() ?: return null
    val dayIdx = JP_DAYS.indexOf(bc.day); if (dayIdx < 0) return null
    val p = bc.time.split(":")
    val h = p.getOrNull(0)?.toIntOrNull() ?: return null
    val m = p.getOrNull(1)?.toIntOrNull() ?: 0
    var d = d0
    while (d.dayOfWeek.value % 7 != dayIdx) d = d.plusDays(1)     // Minggu = 0 … Sabtu = 6, sama dengan JP_DAYS
    return d.atTime(h, m).atZone(JST).toInstant().toEpochMilli()
}

/**
 * Perkiraan episode terbaru dari jadwal siaran mingguan (Jikan tidak punya data per episode):
 * nomor = jumlah minggu sejak tayang perdana + 1, dibatasi jumlah total episode.
 * Anime tamat → episode terakhir saja (tanpa umur). null bila tidak bisa diperkirakan.
 */
fun episodeSummary(a: Anime, now: Long = System.currentTimeMillis()): EpSummary? {
    val total = a.eps?.takeIf { it > 0 }
    if (a.status == "Finished Airing") {
        total ?: return null
        return EpSummary(listOfNotNull(EpRow(total, null), if (total > 1) EpRow(total - 1, null) else null), true)
    }
    val bc = a.bc ?: return null
    val first = firstAirMs(a.from, bc) ?: return null
    if (now < first) return null
    var n = ((now - first) / WEEK_MS).toInt() + 1
    if (total != null && n > total) n = total
    fun age(k: Int) = ((now - (first + (k - 1) * WEEK_MS)) / 3_600_000L).coerceAtLeast(0)
    val rows = listOfNotNull(EpRow(n, age(n)), if (n > 1) EpRow(n - 1, age(n - 1)) else null)
    return EpSummary(rows, total != null && n >= total)
}

fun agoText(h: Long): String = when {
    h < 1 -> "baru saja"
    h < 24 -> "$h jam"
    h < 168 -> "${h / 24} hari"
    else -> "${h / 168} mgg"
}

/** Ingatan Beranda: posisi carousel Hot 10 (selama aplikasi hidup), daftar Hot 10, dan pilihan tampilan/urutan Musim ini (disimpan di HP). */
object HomeStore {
    private var sp: SharedPreferences? = null
    fun init(ctx: Context) { if (sp == null) sp = ctx.getSharedPreferences("ninonime_ui", Context.MODE_PRIVATE) }

    /** Halaman carousel Hot 10 yang terakhir berhenti; -1 = belum ada (mulai dari #1). Hanya di memori: aplikasi dibuka ulang → #1. */
    @Volatile var hotPage: Int = -1
    @Volatile var hot: List<Anime>? = null

    /** Daftar "Musim ini" yang sudah dimuat + halaman berikutnya + posisi gulir Beranda: bertahan selama proses hidup, jadi kembali dari tab lain tidak mengulang dari atas. */
    val season = ArrayList<Anime>()
    @Volatile var seasonPage: Int = 1
    @Volatile var seasonMore: Boolean = true
    @Volatile var homeScroll: Int = 0

    var seasonGrid: Boolean
        get() = sp?.getBoolean("season_grid", false) ?: false
        set(v) { sp?.edit()?.putBoolean("season_grid", v)?.apply() }
    var seasonSort: String
        get() = sp?.getString("season_sort", "new") ?: "new"
        set(v) { sp?.edit()?.putString("season_sort", v)?.apply() }
}
