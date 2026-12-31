package com.ninonime.app.data

import android.content.Context
import android.content.SharedPreferences
import com.ninonime.app.BuildConfig
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.util.concurrent.TimeUnit

/** [ContentCategory] ada di ContentCategory.kt (murni, bisa diuji di JVM). */

/** Id sumber data. Kosong = belum diketahui (item rintisan dari komentar/chat/notifikasi; [AnimeCache] melengkapinya). */
const val SRC_JIKAN = "jikan"
/** Anime yang belum tayang ([SoonAnime]); id-nya nomor MyAnimeList dan tidak punya episode di sumber mana pun. */
const val SRC_SOON = "mal"
const val SRC_DEMO = "demo"
const val SRC_DEMO_DONGHUA = "demo-donghua"
/** Id sumber kategori DRAMA (lihat data/source/drama/). */
const val SRC_DRAMA = "drama"

/** Gabung dua daftar secara merata/selang-seling (urutan masing-masing terjaga); yang lebih panjang tersebar, tidak menumpuk di ujung. */
fun <T> mixEven(a: List<T>, b: List<T>): List<T> {
    val out = ArrayList<T>(a.size + b.size)
    var i = 0; var j = 0
    while (i < a.size || j < b.size) {
        if (j >= b.size || (i < a.size && i.toLong() * b.size <= j.toLong() * a.size)) out.add(a[i++]) else out.add(b[j++])
    }
    return out
}

/** Jam tayang (JST) dari MyAnimeList: hari ("mondays") + jam "23:30". */
data class Broadcast(val day: String, val time: String)

/** Slot tayang dalam WIB: hari 0 (Minggu)..6, menit sejak 00.00. */
data class Slot(val day: Int, val min: Int)

/** Satu anime. Sama dengan hasil mapA() di js/data.js versi web. */
data class Anime(
    val id: Int, val title: String, val alt: String = "", val cover: String = "", val score: Double? = null, val eps: Int? = null,
    val status: String = "", val airing: Boolean = false, val type: String = "", val year: Int? = null, val season: String = "",
    val members: Long = 0, val rating: String = "", val duration: String = "", val studios: List<String> = emptyList(),
    val genres: List<String> = emptyList(), val synopsis: String = "", val bc: Broadcast? = null, val trailer: String = "", val from: String = "",
    val category: ContentCategory = ContentCategory.ANIME, val sourceId: String = "",
    /** Kunci item di sumbernya (URL/slug eksternal; kosong = memakai [id]). [id] tetap dipakai Komentar, Diskusi, Notifikasi & nn_saved. */
    val sourceKey: String = "",
    /** Gambar latar horizontal (16:9) beresolusi tinggi bila sumber menyediakannya (Drama: backdrop TMDB w1280); kosong = hanya poster. */
    val backdrop: String = "",
)

data class AnimePage(val items: List<Anime>, val next: Boolean)

/** Genre pilihan di Beranda. [id] = id genre/tema MyAnimeList (dipakai parameter genres= di Jikan). */
/** [icon] = nama ikon garis di NnIcons (gambar SVG sendiri, bukan emoji). */
class GenreDef(val id: Int, val name: String, val color: Long, val icon: String)
val GENRE_LIST = listOf(
    GenreDef(1, "Action", 0xFFE5484D, "gAction"), GenreDef(2, "Adventure", 0xFF22A66B, "gAdventure"), GenreDef(4, "Comedy", 0xFFE0A21B, "gComedy"),
    GenreDef(10, "Fantasy", 0xFF3B82F6, "gFantasy"), GenreDef(22, "Romance", 0xFFE0468A, "gRomance"), GenreDef(8, "Drama", 0xFF8B5CF6, "gDrama"),
    GenreDef(7, "Mystery", 0xFF5B6B85, "gMystery"), GenreDef(36, "Slice of Life", 0xFF6FA81D, "gSlice"), GenreDef(24, "Sci-Fi", 0xFF0EA5C6, "gScifi"),
    GenreDef(30, "Sports", 0xFFEA6A12, "gSports"), GenreDef(37, "Supernatural", 0xFFA352E8, "gSuper"), GenreDef(23, "School", 0xFF12A594, "gSchool"),
    GenreDef(14, "Horror", 0xFFB3243F, "gHorror"), GenreDef(18, "Mecha", 0xFF6B7488, "gMecha"), GenreDef(17, "Martial Arts", 0xFFB76E22, "gMartial"),
)

/**
 * Halaman kategori: [kind] = "genre" (pakai [genre]), "movie", "end" (seri tamat), "season" (musim ini).
 * Urutan: "new" terbaru, "pop" populer, "score" skor tertinggi, "az" judul A–Z. Filter: status "" / "on" / "done", skor minimal, tahun rilis.
 */
data class Browse(val kind: String, val genre: Int = 0, val sort: String = "new", val status: String = "", val minScore: Int = 0, val year: Int = 0,
                  /** Jenis konten pilihan pengguna di filter: "" = bawaan halaman (Movie/Tamat campur Anime+Donghua, lainnya Anime), "anime", "donghua". 18+ tidak ada di sini. */
                  val cat: String = "",
                  /** Kata kunci/genre untuk kind Drama "drama-search" / "drama-genre" (kind lain mengabaikannya). */
                  val q: String = "")

/** Satu episode dari Jikan (/anime/{id}/episodes): nomor, judul, tanggal tayang (ISO), penanda filler. */
/** [key] = kunci episode di sumbernya untuk VideoSource.getStreams (kosong = dibentuk dari kunci anime + nomor, lihat SourceRegistry.episodeKey). */
/**
 * [n] = KODE episode dan satu-satunya identitas episode di riwayat, sinkron, unduhan, komentar & pemutar. Anime/Donghua: nomor biasa.
 * DRAMA: [EpCode.code] (season × 1000 + nomor; film/tanpa season = nomor biasa). [season] 0 = tanpa season (daftar lurus), [no] = nomor
 * di dalam season. Tampilkan nomor lewat [EpCode.label], jangan mencetak [n] mentah.
 */
data class EpInfo(
    val n: Int, val title: String, val aired: String, val filler: Boolean, val key: String = "", val season: Int = 0, val no: Int = n,
    /** Nomor episode apa adanya (mis. "12.5" atau "12"); kosong = pakai [n]. */
    val noText: String = "",
    /** Sumber asal episode backup (non-primer): id sumber + kunci seri di sumber itu; kosong = episode sumber utama. */
    val originSourceId: String = "", val originSourceKey: String = "",
)


/** Anime yang sudah pernah dimuat di daftar: halaman Info langsung menampilkan sampul & judul sambil data lengkap dimuat. */
object AnimeCache {
    private val m = HashMap<Int, Anime>()
    fun put(a: Anime) {
        if (a.id == 0) return
        val old = m[a.id]
        // item rintisan (sourceId kosong, mis. dari komentar) tidak menghapus kategori & sumber yang sudah diketahui
        m[a.id] = if (old != null && a.sourceId.isEmpty() && old.sourceId.isNotEmpty()) a.copy(category = old.category, sourceId = old.sourceId, sourceKey = old.sourceKey) else a
    }
    fun get(id: Int): Anime? = m[id]
}

/** Tanggal "05 Okt 2026" dalam WIB dari waktu ISO; kosong bila tidak terbaca. */
fun fmtDate(iso: String): String {
    val d = runCatching { java.time.OffsetDateTime.parse(iso).atZoneSameInstant(java.time.ZoneOffset.ofHours(7)).toLocalDate() }.getOrNull()
        ?: runCatching { java.time.LocalDate.parse(iso.take(10)) }.getOrNull() ?: return ""    // tanpa jam (data demo) → tanggal apa adanya
    return "%02d %s %d".format(d.dayOfMonth, MONTHS_ID[d.monthValue - 1], d.year)
}

/** Tanggal (WIB) dari epoch ms, format sama dengan [fmtDate]. */
fun fmtDateMs(ms: Long): String {
    val d = java.time.Instant.ofEpochMilli(ms).atZone(java.time.ZoneOffset.ofHours(7)).toLocalDate()
    return "%02d %s %d".format(d.dayOfMonth, MONTHS_ID[d.monthValue - 1], d.year)
}

/**
 * Jumlah episode yang SUDAH tayang, untuk judul "Episode (N)" di Info. Anime yang sedang tayang: yang terbanyak antara daftar dari sumber dan
 * perkiraan jadwal Beranda (jadi tidak pernah lebih rendah dari Beranda dan tidak menghitung episode yang belum tayang).
 */
fun airedCount(a: Anime, listed: Int): Int {
    val est = episodeSummary(a)
    return when {
        est?.tamat == true || a.status.contains("finished", true) -> maxOf(a.eps ?: 0, listed)
        a.status.contains("not yet", true) -> listed
        a.airing -> maxOf(listed, est?.rows?.firstOrNull()?.n ?: 0).let { if (it == 0) (a.eps ?: 0) else it }
        else -> maxOf(a.eps ?: 0, listed)
    }
}

/** Status dalam bahasa Indonesia (sama dengan statusName di web). */
fun statusName(a: Anime) = when {
    a.status.contains("finished", true) -> "Tamat"
    episodeSummary(a)?.tamat == true -> "Tamat"      // sama dengan label TAMAT di Beranda: episode terakhir sudah tayang walau MyAnimeList belum memperbarui statusnya
    a.airing || a.status.contains("currently", true) -> "Ongoing"
    a.status.contains("not yet", true) -> "Segera tayang"
    else -> a.status
}

val JP_DAYS = listOf("sundays", "mondays", "tuesdays", "wednesdays", "thursdays", "fridays", "saturdays")
val DAYS_ID = listOf("Minggu", "Senin", "Selasa", "Rabu", "Kamis", "Jumat", "Sabtu")
val MONTHS_ID = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

/** Waktu tayang JST → WIB (WIB = JST − 2 jam). null bila jamnya tidak ada. */
fun wibSlot(bc: Broadcast?): Slot? {
    if (bc == null || bc.time.isEmpty()) return null
    val jd = JP_DAYS.indexOf(bc.day); if (jd < 0) return null
    val p = bc.time.split(":"); val h = p.getOrNull(0)?.toIntOrNull() ?: return null; val m = p.getOrNull(1)?.toIntOrNull() ?: 0
    var min = h * 60 + m - 120; var day = jd
    if (min < 0) { min += 1440; day = (day + 6) % 7 }
    return Slot(day, min)
}
fun hhmm(min: Int) = "%02d:%02d".format(min / 60, min % 60)
/** Skor selalu 1 desimal, dipotong (bukan dibulatkan): 8,16 → 8,1; 8,10 → 8,1. Dipakai di semua tempat supaya konsisten. */
fun fmtScore(n: Double?) = if (n != null && n > 0) java.math.BigDecimal(n.toString()).setScale(1, java.math.RoundingMode.DOWN).toPlainString().replace('.', ',') else ""

/** Hari/jam sekarang di WIB, tidak bergantung zona waktu HP. */
class WibNow(val day: Int, val min: Int, val dayOfMonth: Int, val month: Int)
fun wibNow(): WibNow {
    val c = java.util.Calendar.getInstance(java.util.TimeZone.getTimeZone("GMT+07:00"))
    return WibNow(c.get(java.util.Calendar.DAY_OF_WEEK) - 1, c.get(java.util.Calendar.HOUR_OF_DAY) * 60 + c.get(java.util.Calendar.MINUTE), c.get(java.util.Calendar.DAY_OF_MONTH), c.get(java.util.Calendar.MONTH))
}

/**
 * Mesin katalog ANIME: Jikan (MyAnimeList) dengan antrean (±3 permintaan/detik) + cache di HP.
 * Mode demo (BuildConfig.DEMO_DATA): data contoh tanpa internet, seperti js/demo.js versi web.
 * Layar TIDAK memanggil ini langsung: semuanya lewat data/source/SourceRegistry (sumber Anime memakai mesin ini; Donghua & 18+ punya sumber sendiri).
 */
object AnimeApi {
    private const val JIKAN = "https://api.jikan.moe/v4"
    private const val SFW = "sfw=true"
    private val http = OkHttpClient.Builder().connectTimeout(15, TimeUnit.SECONDS).readTimeout(20, TimeUnit.SECONDS).build()
    private val gate = Mutex()
    private var lastAt = 0L
    private val mem = HashMap<String, Pair<Long, JsonObject>>()
    private var sp: SharedPreferences? = null

    fun init(ctx: Context) {
        sp = ctx.getSharedPreferences("jikan_cache", Context.MODE_PRIVATE)
        ScheduleCache.init(ctx)
        AnimeExtras.init(ctx)
        // buang cache lama (>2 hari)
        val p = sp ?: return
        val old = p.all.keys.filter { k -> (p.getString(k, null)?.substringBefore('|')?.toLongOrNull() ?: 0L) < System.currentTimeMillis() - 2 * 86_400_000L }
        if (old.isNotEmpty()) p.edit().apply { old.forEach(::remove) }.apply()
    }

    /** Ukuran cache data anime & jadwal di HP (karakter ≈ byte), dan pembersihnya. Gambar sampul dikelola terpisah. */
    fun cacheSize(): Long = (sp?.all?.values?.sumOf { (it as? String)?.length ?: 0 } ?: 0).toLong() + ScheduleCache.size()
    fun clearCache() { mem.clear(); sp?.edit()?.clear()?.apply(); ScheduleCache.clear(); AnimeExtras.clear() }

    private fun cached(k: String, ttlMin: Int): Pair<JsonObject?, JsonObject?> {   // (segar, basi)
        val now = System.currentTimeMillis()
        mem[k]?.let { (at, v) -> return (if (now - at < ttlMin * 60_000L) v else null) to v }
        val raw = sp?.getString(k, null) ?: return null to null
        val at = raw.substringBefore('|').toLongOrNull() ?: return null to null
        val v = runCatching { Supa.json.parseToJsonElement(raw.substringAfter('|')) as? JsonObject }.getOrNull() ?: return null to null
        mem[k] = at to v
        return (if (now - at < ttlMin * 60_000L) v else null) to v
    }

    /** Klien khusus tab Detail (karakter/staff/tema/relasi/gambar): murni untuk Jikan, TANPA header situs streaming, batas waktu lebih longgar. */
    private val httpDetail = http.newBuilder().connectTimeout(20, TimeUnit.SECONDS).readTimeout(30, TimeUnit.SECONDS).build()

    /**
     * [force] = abaikan cache segar & jangan diam-diam memakai cache lama saat gagal (untuk Refresh: galat harus kelihatan).
     * [detail] = jalur tab Detail: pesan galat spesifik ("HTTP 429 (Rate limit)", "Network: …", "Parse error: …"), klien longgar, hormati Retry-After.
     */
    private suspend fun jget(path: String, ttlMin: Int = 30, force: Boolean = false, detail: Boolean = false): JsonObject {
        val k = "jk:$path"
        val (fresh, stale) = cached(k, ttlMin)
        if (fresh != null && !force) return fresh
        val client = if (detail) httpDetail else http
        val tries = if (detail) 5 else 4
        return gate.withLock {
            var lastCode = 0
            for (i in 0 until tries) {
                val wait = lastAt + 380 - System.currentTimeMillis(); if (wait > 0) delay(wait)
                lastAt = System.currentTimeMillis()
                var retryAfter = 0L
                val res = try {
                    withContext(Dispatchers.IO) {
                        val req = Request.Builder().url(JIKAN + path).header("Accept", "application/json").build()
                        client.newCall(req).execute().use { r ->
                            retryAfter = (r.header("Retry-After")?.trim()?.toLongOrNull() ?: 0L).coerceIn(0L, 6L) * 1000
                            r.code to r.body?.string().orEmpty()
                        }
                    }
                } catch (e: IOException) {
                    if (stale != null && !force) return@withLock stale
                    throw ApiError(if (detail) "Network: ${e.javaClass.simpleName}${e.message?.let { ": $it" }.orEmpty()}" else "Tidak ada koneksi internet.")
                }
                val (code, body) = res
                lastCode = code
                if (code == 429 || code >= 500) { delay(maxOf(900L * (i + 1), retryAfter)); continue }
                if (code !in 200..299) throw ApiError(
                    if (detail) "HTTP $code" + if (code == 404) " (Tidak ditemukan)" else ""
                    else if (code == 404) "Anime tidak ditemukan." else "Gagal memuat data anime (HTTP $code).", code,
                )
                val v = if (detail) try { Supa.json.parseToJsonElement(body) as? JsonObject ?: throw ApiError("Parse error: respons bukan objek JSON") }
                    catch (e: ApiError) { throw e } catch (e: Exception) { throw ApiError("Parse error: ${e.message?.take(120) ?: e.javaClass.simpleName}") }
                else Supa.json.parseToJsonElement(body) as JsonObject
                val now = System.currentTimeMillis(); mem[k] = now to v
                if (body.length < 180_000) sp?.edit()?.putString(k, "$now|$body")?.apply()
                return@withLock v
            }
            stale?.takeIf { !force } ?: throw ApiError(
                if (detail) "HTTP $lastCode " + (if (lastCode == 429) "(Rate limit)" else "(Server Jikan bermasalah)") else "Server data anime sedang sibuk. Coba lagi sebentar.", lastCode,
            )
        }
    }

    /** Akses mentah ke Jikan lewat antrean & cache yang sama (dipakai tab Detail). Galat berisi sebab spesifik. [force] = lewati cache. */
    suspend fun raw(path: String, ttlMin: Int, force: Boolean = false): JsonObject = jget(path, ttlMin, force, detail = true)

    // ---------- pemetaan JSON Jikan → Anime (sama dengan mapA di web) ----------
    private fun JsonObject.o(k: String): JsonObject? = this[k] as? JsonObject
    private fun JsonObject.s(k: String): String? = (this[k] as? JsonPrimitive)?.takeIf { it !is JsonNull }?.contentOrNull
    private fun JsonObject.names(k: String): List<String> = (this[k] as? JsonArray)?.mapNotNull { (it as? JsonObject)?.s("name") } ?: emptyList()

    private fun mapA(a: JsonObject): Anime {
        val imgs = a.o("images")
        val cover = imgs?.o("webp")?.s("large_image_url") ?: imgs?.o("jpg")?.s("large_image_url") ?: imgs?.o("jpg")?.s("image_url") ?: ""
        val title = a.s("title") ?: a.s("title_english") ?: ""
        val en = a.s("title_english")
        val bcO = a.o("broadcast")
        val bc = bcO?.s("time")?.takeIf { it.isNotEmpty() }?.let { Broadcast((bcO.s("day") ?: "").lowercase(), it) }
        val aired = a.o("aired")
        val year = (a["year"] as? JsonPrimitive)?.intOrNull ?: (aired?.o("prop")?.o("from")?.get("year") as? JsonPrimitive)?.intOrNull
        return Anime(
            id = (a["mal_id"] as? JsonPrimitive)?.intOrNull ?: 0, title = title, alt = if (en != null && en != title) en else "", cover = cover,
            score = (a["score"] as? JsonPrimitive)?.doubleOrNull, eps = (a["episodes"] as? JsonPrimitive)?.intOrNull,
            status = a.s("status").orEmpty(), airing = (a["airing"] as? JsonPrimitive)?.booleanOrNull == true, type = a.s("type").orEmpty(), year = year,
            season = a.s("season").orEmpty(), members = (a["members"] as? JsonPrimitive)?.longOrNull ?: 0, rating = a.s("rating").orEmpty(),
            duration = a.s("duration").orEmpty(), studios = a.names("studios"), genres = a.names("genres") + a.names("themes"),
            synopsis = a.s("synopsis").orEmpty(), bc = bc, from = aired?.s("from").orEmpty(),
            category = ContentCategory.ANIME, sourceId = SRC_JIKAN,
        )
    }
    private fun JsonElement?.list(): List<Anime> = ((this as? JsonObject)?.get("data") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.let(::mapA) } ?: emptyList()
    private fun uniq(l: List<Anime>) = l.distinctBy { it.id }
    private fun JsonObject.hasNext() = (o("pagination")?.get("has_next_page") as? JsonPrimitive)?.booleanOrNull == true

    // ---------- API ----------
    /** Anime musim ini (ongoing), 24 per halaman. */
    suspend fun now(page: Int = 1, type: String = ""): AnimePage {
        if (BuildConfig.DEMO_DATA) return Demo.now(page, type)
        val r = jget("/seasons/now?$SFW&limit=24&page=$page" + if (type.isNotEmpty()) "&filter=$type" else "", 60)
        return AnimePage(uniq(r.list()), r.hasNext())
    }
    /** Seri TV anime yang sudah tamat, terbaru selesai lebih dulu (Donghua dicampur oleh SourceRegistry). */
    suspend fun finished(): List<Anime> {
        if (BuildConfig.DEMO_DATA) return Demo.browseAnime(Browse("end"), 1).items.take(10)
        return uniq(jget("/anime?$SFW&type=tv&status=complete&order_by=end_date&sort=desc&min_score=6.5&limit=10", 360).list()).take(10)
    }
    /** Movie anime terbaru (Donghua dicampur oleh SourceRegistry). */
    suspend fun movies(): List<Anime> {
        if (BuildConfig.DEMO_DATA) return Demo.browseAnime(Browse("movie"), 1).items.take(10)
        return uniq(jget("/anime?$SFW&type=movie&status=complete&order_by=start_date&sort=desc&min_score=6.5&limit=10", 360).list()).take(10)
    }
    /** Umur episode terbaru (jam); yang belum punya jadwal tayang diletakkan paling akhir. */
    internal fun updAge(a: Anime): Long = episodeSummary(a)?.rows?.firstOrNull()?.ageH ?: Long.MAX_VALUE
    /** Rak "Anime" di Beranda: 10 teratas, urut update episode terbaru. */
    suspend fun catalog(): List<Anime> {
        if (BuildConfig.DEMO_DATA) return Demo.browseAnime(Browse("anime", sort = "upd"), 1).items.take(10)
        return uniq(jget("/seasons/now?$SFW&filter=tv&limit=24", 60).list()).sortedBy { updAge(it) }.take(10)
    }
    /** Halaman kategori ANIME saja (20 per halaman). Musim ini diambil dari /seasons/now lalu diurutkan/disaring di HP (endpoint itu tidak punya urutan). */
    suspend fun browse(b: Browse, page: Int): AnimePage {
        if (BuildConfig.DEMO_DATA) return Demo.browseAnime(b, page)
        if (b.kind == "season") {
            val r = now(page)
            return AnimePage(localFilter(r.items, b), r.next)
        }
        val q = StringBuilder("/anime?$SFW&limit=20&page=$page")
        when (b.kind) {
            "genre" -> q.append("&genres=${b.genre}")
            "movie" -> q.append("&type=movie")
            "end" -> q.append("&type=tv&status=complete")
            "anime" -> q.append("&type=tv")
        }
        when (b.status) { "on" -> if (b.kind != "end") q.append("&status=airing"); "done" -> if (b.kind != "end") q.append("&status=complete") }
        if (b.minScore > 0) q.append("&min_score=${b.minScore}")
        if (b.year > 0) q.append("&start_date=${b.year}-01-01&end_date=${b.year}-12-31")
        q.append(when (b.sort) { "pop" -> "&order_by=popularity&sort=asc"; "score" -> "&order_by=score&sort=desc"; "upd" -> "&status=airing&order_by=start_date&sort=desc"; "az" -> "&order_by=title&sort=asc"; else -> "&order_by=start_date&sort=desc" })
        val r = jget(q.toString(), 120)
        return AnimePage(uniq(r.list()), r.hasNext())
    }
    internal fun localFilter(l: List<Anime>, b: Browse): List<Anime> {
        val f = l.filter { a ->
            (b.status.isEmpty() || (b.status == "on") == (statusName(a) == "Ongoing")) &&
                (b.minScore == 0 || (a.score ?: 0.0) >= b.minScore) && (b.year == 0 || a.year == b.year)
        }
        return when (b.sort) {
            "pop" -> f.sortedByDescending { it.members }
            "score" -> f.sortedByDescending { it.score ?: 0.0 }
            "upd" -> f.sortedWith(compareBy<Anime> { updAge(it) }.thenByDescending { it.from })
            "az" -> f.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            else -> f.sortedByDescending { it.from }
        }
    }
    /** Cari judul (saran "#judul" di chat publik): maks 6, paling populer dulu. Cache 60 menit seperti permintaan Jikan lain. */
    suspend fun search(q: String): List<Anime> {
        val t = q.trim().take(40)
        if (t.length < 2) return emptyList()
        if (BuildConfig.DEMO_DATA) return Demo.search(t)
        val r = jget("/anime?$SFW&limit=6&order_by=members&sort=desc&q=" + java.net.URLEncoder.encode(t, "UTF-8"), 60)
        return uniq(r.list())
    }
    /** 10 Hot Anime: anime musim ini dengan anggota MyAnimeList terbanyak. */
    suspend fun hot(): List<Anime> = now(1).items.sortedByDescending { it.members }.take(10)

    private suspend fun jpDay(d: Int, force: Boolean = false): List<Anime> {
        if (BuildConfig.DEMO_DATA) return Demo.jpDay(d)
        val out = ArrayList<Anime>()
        for (p in 1..3) {
            val r = jget("/schedules?filter=${JP_DAYS[d].dropLast(1)}&$SFW&kids=false&limit=25&page=$p", 180, force)
            out += r.list(); if (!r.hasNext()) break
        }
        return uniq(out)
    }
    /** Anime tayang pada hari WIB [day]: jadwal JST hari yang sama (jam ≥ 02.00) + JST hari berikutnya (jam < 02.00). */
    suspend fun scheduleFor(day: Int): List<Pair<Anime, Slot>> {
        val a = jpDay(day); val b = jpDay((day + 1) % 7)
        return uniq(a + b).mapNotNull { x -> wibSlot(x.bc)?.takeIf { it.day == day }?.let { x to it } }.sortedBy { it.second.min }
    }
    /**
     * Jadwal SATU sumber ([src]: lihat [ScheduleSources]) untuk seluruh minggu, hari-hari di [order] dulu. Jikan: tiap hari siaran JST
     * diambil sekali lalu dipakai untuk dua hari WIB. Melempar galat bila ada satu saja yang gagal (pemanggil mempertahankan cache lama).
     * [onDay] dipanggil tiap hari selesai (dipakai menampilkan hari ini lebih dulu saat belum ada cache).
     */
    suspend fun scheduleWeek(force: Boolean, order: List<Int>, onDay: (Int, List<ScheduleItem>) -> Unit): Map<Int, List<ScheduleItem>> {
        val out = LinkedHashMap<Int, List<ScheduleItem>>()
        val jp = HashMap<Int, List<Anime>>()
        for (d in order) {
            val a = jp.getOrPut(d) { jpDay(d, force) }; val b = jp.getOrPut((d + 1) % 7) { jpDay((d + 1) % 7, force) }
            // berjam: JST hari yang sama + hari berikutnya sebelum 02.00; jam kosong di Jikan: sesuai hari siarannya
            // hanya yang berstatus ongoing masuk hari rilisnya; yang tamat dibuang, yang ditunda masuk bagian Ditunda (di bawah)
            val timed = (a + b).filter { airState(it) == AirState.ONGOING }.mapNotNull { matchAir(it, d) }.filter { it.timed }
            val untimed = a.filter { airState(it) == AirState.ONGOING }.mapNotNull { x -> if (wibSlot(x.bc) == null) matchAir(x, d) else null }
            val l = sortSchedule((timed + untimed).distinctBy { it.anime.id })
            out[d] = l; onDay(d, l)
        }
        val delayed = delayedAnime(force)
        out[DITUNDA] = delayed; onDay(DITUNDA, delayed)
        return out
    }
    /** Anime berstatus ditunda (lihat [airState]): dicari di daftar musim ini karena jadwal harian Jikan hanya memuat yang punya hari siaran. */
    private suspend fun delayedAnime(force: Boolean): List<ScheduleItem> {
        val out = ArrayList<Anime>()
        if (BuildConfig.DEMO_DATA) { for (p in 1..3) { val r = Demo.now(p, ""); out += r.items; if (!r.next) break } }
        else for (p in 1..2) { val r = jget("/seasons/now?$SFW&limit=25&page=$p", 180, force); out += r.list(); if (!r.hasNext()) break }
        return uniq(out).filter { airState(it) == AirState.DITUNDA }.map { ScheduleItem(it) }
    }

    /**
     * Pencarian per section (20 per halaman). [type] = "" (semua) | TV | Movie | OVA | ONA | Special. [q] kosong = daftar terpopuler.
     * Hanya ANIME: Jikan (demo: katalog demo). Donghua dicari lewat sumbernya sendiri (SourceRegistry).
     */
    suspend fun searchIn(q: String, type: String, page: Int): AnimePage {
        val t = q.trim().take(60)
        if (BuildConfig.DEMO_DATA) return Demo.searchIn(ContentCategory.ANIME, t, type, page)
        val sb = StringBuilder("/anime?$SFW&limit=20&page=$page&order_by=members&sort=desc")
        if (t.isNotEmpty()) sb.append("&q=").append(java.net.URLEncoder.encode(t, "UTF-8"))
        if (type.isNotEmpty()) sb.append("&type=").append(type.lowercase())
        val r = jget(sb.toString(), 60)
        return AnimePage(uniq(r.list()), r.hasNext())
    }

    /** Info lengkap satu anime (sama dengan A.detail di web: /anime/{id}/full). */
    suspend fun detail(id: Int, category: ContentCategory = ContentCategory.ANIME, sourceId: String = ""): Anime {
        if (BuildConfig.DEMO_DATA || category == ContentCategory.DONGHUA || sourceId.startsWith("demo") || Demo.has(id)) return Demo.byId(id) ?: throw ApiError("Anime tidak ditemukan.")
        val d = jget("/anime/$id/full", 360).o("data") ?: throw ApiError("Anime tidak ditemukan.")
        return mapA(d)
    }
    /** Daftar episode halaman pertama Jikan (sama dengan A.episodes di web). */
    suspend fun episodes(id: Int): List<EpInfo> {
        if (BuildConfig.DEMO_DATA || Demo.has(id)) return Demo.episodes(id)
        return (jget("/anime/$id/episodes", 120)["data"] as? JsonArray)?.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            EpInfo(
                n = (o["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null, title = o.s("title").orEmpty(), aired = o.s("aired").orEmpty(),
                filler = (o["filler"] as? JsonPrimitive)?.booleanOrNull == true,
            )
        } ?: emptyList()
    }
    /** Gambar kecil per episode (/videos/episodes); kosong bila tidak ada → daftar memakai sampul anime. */
    suspend fun epThumbs(id: Int): Map<Int, String> {
        if (BuildConfig.DEMO_DATA || Demo.has(id)) return emptyMap()
        val out = HashMap<Int, String>()
        (jget("/anime/$id/videos/episodes", 360)["data"] as? JsonArray)?.forEach { e ->
            val o = e as? JsonObject ?: return@forEach
            val n = o.s("episode")?.filter { it.isDigit() }?.toIntOrNull() ?: (o["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@forEach
            val u = o.o("images")?.o("jpg")?.s("image_url") ?: return@forEach
            out[n] = u
        }
        return out
    }
    /** Anime Terkait: rekomendasi MyAnimeList untuk anime ini (judul + sampul), maksimal 12. */
    suspend fun related(id: Int, category: ContentCategory = ContentCategory.ANIME): List<Anime> {
        if (BuildConfig.DEMO_DATA || category == ContentCategory.DONGHUA || Demo.has(id)) return Demo.related(id)
        return (jget("/anime/$id/recommendations", 360)["data"] as? JsonArray)?.mapNotNull { r ->
            val e = (r as? JsonObject)?.o("entry") ?: return@mapNotNull null
            val imgs = e.o("images")
            Anime(
                id = (e["mal_id"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null, title = e.s("title").orEmpty(),
                cover = imgs?.o("webp")?.s("large_image_url") ?: imgs?.o("jpg")?.s("large_image_url") ?: imgs?.o("jpg")?.s("image_url") ?: "",
                sourceId = SRC_JIKAN,
            )
        }?.distinctBy { it.id }?.take(12) ?: emptyList()
    }
}

/** Data contoh (versi demo): judul rekaan, tanpa internet. Sama dengan js/demo.js versi web. Dipakai sumber demo di data/source/. */
internal object Demo {
    private val TITLES = listOf(
        "Pedang Langit Senja", "Akademi Sihir Kirana", "Detektif Kota Hujan", "Naga Terakhir di Utara", "Klub Memasak Tengah Malam",
        "Pilot Bintang Biru", "Ninja dari Desa Kabut", "Kafe di Ujung Waktu", "Ratu Es dan Pangeran Api", "Robot Penjaga Kebun",
        "Pemburu Roh Akhir Pekan", "Band Sekolah Fajar", "Kapten Laut Selatan", "Penyihir Pemula Lily", "Kesatria Kartu Cahaya",
        "Hari-hari Kucing Kantor", "Sang Penjelajah Dungeon", "Taman Bunga Bulan", "Pelari Lintas Dimensi", "Rumah Sewa Para Dewa",
        "Pertarungan di Arena Kristal", "Surat untuk Masa Depan", "Pengawal Putri Kecil", "Legenda Gunung Merapi",
        "Misi Rahasia Kelas 2-B", "Pahlawan Kesiangan", "Musim Panas di Pulau Kecil", "Raja Catur Jalanan",
        "Penjaga Mercusuar Terakhir", "Simfoni Hujan April", "Tim Penyelamat Galaksi", "Warung Ramen Pak Joko", "Bayangan di Balik Topeng",
        "Akademi Pedang Bintang", "Pengantar Surat Dunia Lain", "Detektif Cilik Ruri", "Gadis Penjinak Naga", "Kereta Malam ke Selatan",
        "Pemanah dari Hutan Perak", "Pulau Robot Raksasa", "Kisah Kos Melati", "Sang Pemimpi Kecil",
    )
    private val GENRES = listOf(listOf("Action", "Fantasy"), listOf("Fantasy", "School"), listOf("Mystery", "Drama"), listOf("Action", "Adventure"), listOf("Comedy", "Slice of Life"), listOf("Sci-Fi", "Mecha"), listOf("Action", "Martial Arts"), listOf("Romance", "Slice of Life"), listOf("Romance", "Fantasy"), listOf("Sci-Fi", "Comedy"), listOf("Sports", "Drama"), listOf("Horror", "Supernatural"), listOf("Mystery", "Supernatural"))
    private val TYPES = listOf("TV", "TV", "TV", "Movie", "TV", "ONA", "TV", "OVA", "Movie", "TV")
    private val STUDIOS = listOf("Studio Senja", "Kirana Works", "Animasi Fajar", "Bintang Pictures")
    private val TIMES = listOf("17:00", "19:30", "21:00", "22:30", "23:00", "00:30", "01:00", "18:00")

    /**
     * Semua tanggal dihitung dari waktu SEKARANG (JST), jadi demo berperilaku seperti data asli:
     * - Sedang tayang: sudah tayang 1…(total−1) episode, episode terakhir tayang 0–167 jam lalu (sebagian < 24 jam → NEW).
     *   Jadwal siaran (hari & jam JST) = waktu tayang sebenarnya, jadi Beranda, Jadwal, dan Info menghitung angka yang sama.
     * - Tamat: semua episode sudah tayang beberapa bulan lalu. Movie selalu tamat.
     * - Belum tayang: tayang perdana 2–6 minggu lagi, belum ada episode.
     */
    private val NOW_JST = java.time.ZonedDateTime.now(java.time.ZoneId.of("Asia/Tokyo")).withMinute(0).withSecond(0).withNano(0)

    private fun build(
        titles: List<String>, idBase: Int, salt: Int, cat: ContentCategory, src: String, genres: List<List<String>>, studios: List<String>,
    ): List<Anime> = titles.mapIndexed { idx, title ->
        val i = idx + salt          // salt: katalog lain memakai pola status/jadwal yang berbeda
        val type = TYPES[i % TYPES.size]
        val total = if (type == "Movie") 1 else listOf(12, 24, 13, 25)[i % 4]
        val kind = when { type == "Movie" -> 1; i % 4 == 3 || i % 9 == 8 -> 1; i % 7 == 6 -> 2; else -> 0 }      // 0 tayang, 1 tamat, 2 belum tayang
        val first = when (kind) {
            0 -> NOW_JST.minusHours((i * 29L) % 168).minusWeeks((i * 5L) % (total - 1))
            1 -> NOW_JST.minusHours((i * 7L) % 24).minusWeeks(total + 4L + (i % 10) * 6L)
            else -> NOW_JST.plusWeeks(2L + i % 5)
        }
        Anime(
            id = idBase + idx, title = title, cover = "",
            score = Math.round((7.1 + ((i * 37) % 21) / 10.0) * 100) / 100.0, eps = total,
            status = listOf("Currently Airing", "Finished Airing", "Not yet aired")[kind], airing = kind == 0, type = type, year = first.year,
            season = listOf("winter", "winter", "spring", "spring", "spring", "summer", "summer", "summer", "fall", "fall", "fall", "winter")[first.monthValue - 1],
            members = 250000L - i * 7300L, rating = "PG-13 - Teens 13 or older",
            duration = if (type == "Movie") "1 hr 52 min" else "24 min per ep", studios = listOf(studios[i % studios.size]), genres = genres[i % genres.size],
            synopsis = "Ini sinopsis contoh untuk \"$title\". Versi demo NinoNime memakai data rekaan supaya tata letak bisa dicek tanpa koneksi ke MyAnimeList.",
            bc = if (type == "Movie" || (kind == 0 && i % 6 == 5)) null else Broadcast(JP_DAYS[first.dayOfWeek.value % 7], "%02d:00".format(first.hour)), from = first.toLocalDate().toString(),
            category = cat, sourceId = src,
        )
    }

    val ANIME: List<Anime> = build(TITLES, 900001, 0, ContentCategory.ANIME, SRC_DEMO, GENRES, STUDIOS)

    private val DONGHUA_TITLES = listOf(
        "Kaisar Pedang Abadi", "Legenda Kultivator Bintang", "Dewi Teratai Giok", "Naga Hitam dari Lembah Awan", "Sekte Gunung Salju",
        "Penguasa Seribu Dunia", "Tabib Langit Kesembilan", "Pangeran Hantu Berjubah Merah", "Pedang Penakluk Iblis", "Pagoda Sembilan Nyawa",
        "Master Alkimia Muda", "Kota Kabut Sembilan Gerbang", "Raja Binatang Roh", "Pemanah Langit Timur", "Penjaga Segel Kuno",
        "Lonceng Perak di Puncak Awan", "Kultivator Dapur Sekte", "Putri Phoenix Terakhir", "Pelukis Roh Bambu", "Ksatria Bayangan Giok",
        "Guru Formasi Gunung Naga", "Murid Tanpa Bakat", "Dinasti Bulan Merah", "Ratu Rubah Ekor Sembilan",
    )
    private val DONGHUA_GENRES = listOf(
        listOf("Action", "Fantasy"), listOf("Martial Arts", "Adventure"), listOf("Fantasy", "Supernatural"), listOf("Action", "Martial Arts"),
        listOf("Romance", "Fantasy"), listOf("Adventure", "Comedy"),
    )
    private val DONGHUA_STUDIOS = listOf("Studio Naga Giok", "Awan Timur Works", "Pagoda Animasi")
    /** Katalog demo Donghua (id 910001+), disusun dengan pola yang sama dengan [ANIME] tetapi status/jadwal berbeda. */
    val DONGHUA: List<Anime> = build(DONGHUA_TITLES, 910001, 5, ContentCategory.DONGHUA, SRC_DEMO_DONGHUA, DONGHUA_GENRES, DONGHUA_STUDIOS)
    private val ALL: List<Anime> = ANIME + DONGHUA

    /** Termasuk item demo 18+ (hanya untuk Info/episode/terkait; daftar & pencarian umum tetap memakai [ALL]). */
    private val ANY: List<Anime> get() = ALL + MatureMode.DEMO
    fun has(id: Int) = ANY.any { it.id == id }
    private fun page(l: List<Anime>, p: Int, n: Int = 12) = AnimePage(l.drop((p - 1) * n).take(n), p * n < l.size)
    private suspend fun lag() = delay(250)

    suspend fun now(p: Int, t: String): AnimePage { lag(); return page(ANIME.filter { it.airing && (t.isEmpty() || it.type.equals(t, true)) }, p) }
    /** Basis daftar per jenis kategori. "anime" & "donghua" = seluruh katalog kategori itu. */
    private fun baseOf(src: List<Anime>, b: Browse): List<Anime> = when (b.kind) {
        "genre" -> { val g = GENRE_LIST.firstOrNull { it.id == b.genre }?.name; src.filter { g != null && g in it.genres } }
        "movie" -> src.filter { it.type == "Movie" }
        "end" -> src.filter { it.type != "Movie" && statusName(it) == "Tamat" }
        "season" -> src.filter { it.airing }
        else -> src
    }.filter { it.status != "Not yet aired" || b.kind == "genre" }
    /** Disaring (status, skor, tahun) & diurutkan dengan aturan yang sama dengan data asli (status pakai statusName, sama dengan Info). */
    private fun refine(base: List<Anime>, b: Browse): List<Anime> {
        val f = base.filter { a ->
            (b.status.isEmpty() || (b.status == "on") == (statusName(a) == "Ongoing")) &&
                (b.minScore == 0 || (a.score ?: 0.0) >= b.minScore) && (b.year == 0 || a.year == b.year)
        }
        return when (b.sort) {
            "pop" -> f.sortedByDescending { it.members }
            "score" -> f.sortedByDescending { it.score ?: 0.0 }
            "upd" -> f.sortedWith(compareBy<Anime> { AnimeApi.updAge(it) }.thenByDescending { it.from })
            "az" -> f.sortedWith(compareBy(String.CASE_INSENSITIVE_ORDER) { it.title })
            else -> f.sortedByDescending { it.from }
        }
    }
    /** Halaman kategori satu katalog saja (tanpa campuran): dipakai sumber Anime & Donghua; campuran dibuat SourceRegistry. */
    suspend fun browseAnime(b: Browse, p: Int): AnimePage { lag(); return page(refine(baseOf(ANIME, b), b), p, 20) }
    suspend fun browseDonghua(b: Browse, p: Int): AnimePage { lag(); return page(refine(baseOf(DONGHUA, b), b), p, 20) }
    suspend fun donghuaAiring(): List<Anime> { lag(); return DONGHUA.filter { it.airing } }
    suspend fun jpDay(d: Int): List<Anime> { lag(); return ANIME.filter { it.airing && it.bc?.day == JP_DAYS[d] } }
    /** Donghua demo untuk Jadwal: id genap berjam (hari bisa bergeser ke WIB), id ganjil tanpa jam (hanya hari siaran) → menguji kedua tampilan kartu. */
    suspend fun donghuaSchedule(day: Int): List<ScheduleItem> {
        lag()
        if (day == DITUNDA) return DONGHUA.filter { airState(it) == AirState.DITUNDA }.map { ScheduleItem(it) }
        return DONGHUA.filter { airState(it) == AirState.ONGOING }.mapNotNull { matchAir(it, day, timeKnown = it.id % 2 == 0) }
    }   // jadwal Jikan hanya berisi yang sedang tayang

    suspend fun byId(id: Int): Anime? { lag(); return ANY.firstOrNull { it.id == id } }
    /** Pencarian per section: judul/judul alternatif mengandung [q] (kosong = semua), disaring jenis, paling populer dulu. */
    suspend fun searchIn(cat: ContentCategory, q: String, type: String, p: Int): AnimePage {
        lag()
        val src = if (cat == ContentCategory.DONGHUA) DONGHUA else ANIME
        val l = src.filter { (q.isEmpty() || it.title.contains(q, true) || it.alt.contains(q, true)) && (type.isEmpty() || it.type.equals(type, true)) }
        return page(l.sortedByDescending { it.members }, p, 20)
    }
    suspend fun search(q: String): List<Anime> { lag(); return ALL.filter { it.title.contains(q, true) || it.alt.contains(q, true) }.take(6) }
    /**
     * Episode contoh meniru Jikan /anime/{id}/episodes: hanya episode yang SUDAH tayang, tanggalnya ditulis seperti Jikan
     * (tanggal JST, jam 00:00 UTC, tanpa jam siaran). Jumlahnya dihitung dengan rumus yang sama dengan Beranda.
     */
    suspend fun episodes(id: Int): List<EpInfo> {
        lag()
        val a = ANY.firstOrNull { it.id == id } ?: return emptyList()
        val n = when {
            a.status == "Finished Airing" -> a.eps ?: 0
            a.airing -> episodeSummary(a)?.rows?.firstOrNull()?.n ?: 0
            else -> 0
        }
        val jst = java.time.ZoneId.of("Asia/Tokyo")
        return (1..n).map { k ->
            val d = epAirMs(a, k)?.let { java.time.Instant.ofEpochMilli(it).atZone(jst).toLocalDate() } ?: java.time.LocalDate.parse(a.from.take(10))
            EpInfo(k, "", "${d}T00:00:00+00:00", filler = a.type == "TV" && k % 7 == 0)
        }
    }
    suspend fun related(id: Int): List<Anime> {
        lag()
        val pool = when { MatureMode.has(id) -> MatureMode.DEMO; DONGHUA.any { it.id == id } -> DONGHUA; else -> ANIME }     // anime terkait = sekategori
        val i = pool.indexOfFirst { it.id == id }.coerceAtLeast(0)
        return (1..8).map { pool[(i + it * 3) % pool.size] }.filter { it.id != id }.distinctBy { it.id }.map { it.copy(synopsis = "", genres = emptyList()) }
    }
}
