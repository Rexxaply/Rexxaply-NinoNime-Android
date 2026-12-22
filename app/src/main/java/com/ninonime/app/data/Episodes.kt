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

/** Status ditonton per episode, dibaca dari [WatchHistory] (diisi pemutar, tahap 6). */
object EpState {
    fun watched(animeId: Int, ep: Int): Boolean = WatchHistory.watched(animeId, ep)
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
    if (a.category == ContentCategory.DRAMA) return null     // Drama: nomor episode berupa kode season, tanpa jadwal/penanda NEW di kartu
    val total = a.eps?.takeIf { it > 0 }
    if (a.status == "Finished Airing") {
        total ?: return null
        // umur dihitung dari jadwal bila ada, jadi episode final yang baru tayang tetap dapat NEW (dan TAMAT)
        fun ageOf(k: Int) = epAirMs(a, k)?.let { ((now - it) / 3_600_000L).takeIf { h -> h >= 0 } }
        return EpSummary(listOfNotNull(EpRow(total, ageOf(total)), if (total > 1) EpRow(total - 1, ageOf(total - 1)) else null), true)
    }
    val bc = a.bc
    if (bc == null) {
        val ongoing = a.airing || a.status.contains("currently", true) || a.status.equals("Ongoing", true)
        return if (ongoing && total != null) EpSummary(listOf(EpRow(total, null)), tamat = false) else null
    }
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
    h < 24 * 30 -> "${h / 168} mgg"
    h < 24 * 365 -> "${h / 720} bln"
    else -> "${h / 8760} thn"
}

/** Waktu tayang episode ke-[k] dari jadwal siaran mingguan, sama persis dengan perhitungan Beranda. null bila jadwal tidak diketahui. */
fun epAirMs(a: Anime, k: Int): Long? {
    val bc = a.bc ?: return null
    val f = firstAirMs(a.from, bc) ?: return null
    return f + (k - 1) * WEEK_MS
}

/** Tanggal ISO dari sumber (Jikan) → epoch ms; tanggal tanpa jam dianggap 00:00 UTC seperti yang dikirim Jikan. */
fun isoMs(iso: String): Long? = runCatching { java.time.OffsetDateTime.parse(iso).toInstant().toEpochMilli() }.getOrNull()
    ?: runCatching { java.time.LocalDate.parse(iso.take(10)).atStartOfDay(java.time.ZoneOffset.UTC).toInstant().toEpochMilli() }.getOrNull()

/** Waktu tayang yang dipakai Info: jadwal siaran dulu (supaya sama dengan Beranda), kalau tidak ada pakai tanggal dari sumber. */
fun epAirTime(a: Anime, k: Int, aired: String?): Long? = epAirMs(a, k) ?: aired?.takeIf { it.isNotEmpty() }?.let { isoMs(it) }

/** Ingatan Beranda: posisi carousel Hot 10 (selama aplikasi hidup), daftar Hot 10, dan pilihan tampilan/urutan Musim ini (disimpan di HP). */
object HomeStore {
    private var sp: SharedPreferences? = null
    @Volatile var appCtx: Context? = null
    /** Rak Beranda yang isinya masih salinan lokal ([ShelfSnapshot]) dan perlu disegarkan di belakang layar. */
    val stale: MutableSet<String> = java.util.Collections.newSetFromMap(java.util.concurrent.ConcurrentHashMap())
    fun init(ctx: Context) {
        if (sp == null) {
            sp = ctx.getSharedPreferences("ninonime_ui", Context.MODE_PRIVATE)
            appCtx = ctx.applicationContext
            // salinan lokal rak Beranda: langsung tampil saat dibuka, disegarkan sesudahnya (ShelfLoader)
            for (k in listOf("anime", "donghua", "end", "movie", "drama")) {
                if (shelf[k] == null) ShelfSnapshot.load(ctx, k)?.let { shelf[k] = it; stale += k }
            }
        }
    }

    /** Halaman carousel Hot 10 yang terakhir berhenti; -1 = belum ada (mulai dari #1). Hanya di memori: aplikasi dibuka ulang → #1. */
    @Volatile var hotPage: Int = -1
    @Volatile var hot: List<Anime>? = null
    /** Isi banner rekomendasi Beranda, dipilih sekali per proses. */
    @Volatile var banner: List<Anime>? = null
    /** Rak Tamat / Movie: isi & posisi geser terakhir (selama aplikasi hidup). */
    val shelf = java.util.concurrent.ConcurrentHashMap<String, List<Anime>>()
    val shelfPage = HashMap<String, Int>()

    /** Daftar "Musim ini" yang sudah dimuat + halaman berikutnya + posisi gulir Beranda: bertahan selama proses hidup, jadi kembali dari tab lain tidak mengulang dari atas. */
    val season = ArrayList<Anime>()
    /** Donghua yang sedang tayang (bercampur di New Update), dimuat sekali per proses. */
    @Volatile var donghuaSeason: List<Anime>? = null
    /** Jumlah "blok 3 baris" New Update Anime yang sedang dibuka di Beranda (tombol Tampilkan lebih banyak). */
    var seasonBlocks = 1
    @Volatile var seasonPage: Int = 1
    @Volatile var seasonMore: Boolean = true
    @Volatile var homeScroll: Int = 0
    /** Posisi gulir Beranda (daftar lazy): item pertama yang terlihat + geserannya. */
    @Volatile var homeIndex: Int = 0
    @Volatile var homeOffset: Int = 0
    /** Beranda sedang digulir: carousel Top 10 menunda geser otomatis supaya tidak berebut frame di HP kelas menengah. */
    @Volatile var homeScrolling: Boolean = false

    var seasonGrid: Boolean
        get() = sp?.getBoolean("season_grid", false) ?: false
        set(v) { sp?.edit()?.putBoolean("season_grid", v)?.apply() }
    /** Saringan New Update: "all" (Anime + Donghua), "anime", atau "donghua". */
    var seasonFilter: String
        get() = sp?.getString("season_filter", "all") ?: "all"
        set(v) { sp?.edit()?.putString("season_filter", v)?.apply() }
    var seasonSort: String
        get() = sp?.getString("season_sort", "new") ?: "new"
        set(v) { sp?.edit()?.putString("season_sort", v)?.apply() }
}
