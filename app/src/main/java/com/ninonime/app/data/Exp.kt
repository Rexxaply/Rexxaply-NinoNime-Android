package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.time.LocalDate

/**
 * EXP NinoNime, satu dompet EXP dengan Ninokuu (profiles.exp, exp_log, streaks). SQL: supabase/nn-exp.sql.
 * Login harian & streak memakai claim_daily()/daily_status() milik Ninokuu, jadi satu akun hanya bisa klaim sekali per hari di kedua aplikasi.
 * Semua batas harian dicek di server.
 */
object Exp {
    /** Status login harian (dari daily_status). */
    data class Daily(val streak: Int, val best: Int, val claimed: Boolean, val day: Int)
    /** Progres harian NinoNime + bacaan Ninokuu (reset 00.00 WIB). */
    data class Today(
        val watch: Int, val watchCap: Int,
        val episode: Int, val episodeCap: Int,
        val like: Int, val likeCap: Int,
        val coin: Int = 0, val coinCap: Int = 100,
        val read: Int = 0, val readCap: Int = 100,
        val likeComic: Int = 0, val likeComicCap: Int = 20,
        val likeChapter: Int = 0, val likeChapterCap: Int = 30,
        val library: Int = 0, val libraryCap: Int = 20,
    )
    data class Entry(val kind: String, val amount: Int, val note: String, val at: Long)
    data class Bar(val label: String, val v: Int)
    data class TopAnime(val id: Long, val title: String, val cover: String, val minutes: Int, val eps: Int)
    data class Recap(
        val period: String, val minutes: Int, val episodes: Int, val anime: Int, val active: Int, val likes: Int, val comments: Int, val exp: Int,
        val series: List<Bar>, val top: List<TopAnime>, val chats: Int = 0, val genres: List<Pair<String, Int>> = emptyList(),
        /** Bulan yang sudah lewat; null = periode yang sedang berjalan. */
        val month: java.time.YearMonth? = null,
    )
    data class Claim(val gained: Int, val bonus: Int, val already: Boolean, val day: Int, val streak: Int, val coins: Int)

    var daily by mutableStateOf<Daily?>(null); private set
    var today by mutableStateOf<Today?>(null); private set
    /** Popup login harian sedang tampil. */
    var loginPopup by mutableStateOf(false)
    /** Hasil klaim terakhir (untuk isi popup). */
    var lastClaim by mutableStateOf<Claim?>(null)

    /** EXP login untuk Day [n]: sama dengan login_exp() Ninokuu (10–40 di minggu 1, naik +10 tiap minggu sampai minggu ke-4). */
    fun loginExp(n: Int): Int = 5 + 5 * (((n - 1) % 7) + 1) + 10 * (minOf(4, ((n - 1) / 7) + 1) - 1)

    private fun JsonObject.i(k: String) = (this[k] as? JsonPrimitive)?.intOrNull ?: 0
    private fun JsonObject.b(k: String) = (this[k] as? JsonPrimitive)?.booleanOrNull ?: ((this[k] as? JsonPrimitive)?.contentOrNull == "true")
    private fun JsonObject.s(k: String) = (this[k] as? JsonPrimitive)?.contentOrNull.orEmpty()
    private fun dailyOf(o: JsonObject?) = o?.let { Daily(it.i("streak"), it.i("best"), it.b("claimed"), it.i("day").coerceAtLeast(1)) }

    /** Muat status login + progres hari ini (tontonan NinoNime + bacaan Ninokuu sejak 00.00 WIB). */
    suspend fun refresh() = coroutineScope {
        val todayDate = LocalDate.now(RecapSync.WIB)
        val rpcJob = async { Supa.rpc("nn_exp_today") as? JsonObject }
        val readTodayJob = async { runCatching { RecapSync.summarizeReadingToday(todayDate, expLogsSince(todayDate, maxPages = 1).rows) }.getOrDefault(ReadingTodayProgress()) }
        val o = rpcJob.await()
        val rt = readTodayJob.await()
        if (o == null) {
            // nn-exp.sql belum dijalankan: tetap ambil status login Ninokuu + progres bacaan hari ini dari exp_log
            daily = dailyOf(Supa.rpc("daily_status") as? JsonObject)
            today = Today(0, 90, 0, 200, 0, 30, 0, 100, rt.read, rt.readCap, rt.likeComic, rt.likeComicCap, rt.likeChapter, rt.likeChapterCap, rt.library, rt.libraryCap)
            return@coroutineScope
        }
        today = Today(
            watch = o.i("watch"), watchCap = o.i("watch_cap").takeIf { it > 0 } ?: 90,
            episode = o.i("episode"), episodeCap = o.i("episode_cap").takeIf { it > 0 } ?: 200,
            like = o.i("like"), likeCap = o.i("like_cap").takeIf { it > 0 } ?: 30,
            coin = o.i("coin"), coinCap = o.i("coin_cap").takeIf { it > 0 } ?: 100,
            read = o.i("read").takeIf { it > 0 } ?: rt.read, readCap = o.i("read_cap").takeIf { it > 0 } ?: rt.readCap,
            likeComic = o.i("like_comic").takeIf { it > 0 } ?: rt.likeComic, likeComicCap = o.i("like_comic_cap").takeIf { it > 0 } ?: rt.likeComicCap,
            likeChapter = o.i("like_chapter").takeIf { it > 0 } ?: rt.likeChapter, likeChapterCap = o.i("like_chapter_cap").takeIf { it > 0 } ?: rt.likeChapterCap,
            library = o.i("library").takeIf { it > 0 } ?: rt.library, libraryCap = o.i("library_cap").takeIf { it > 0 } ?: rt.libraryCap,
        )
        daily = dailyOf(o["daily"] as? JsonObject)
    }

    /** Klaim login harian (sekali sehari untuk akun, berbagi dengan Ninokuu) + bonus koin harian NinoNime. */
    suspend fun claim(): Claim {
        val o = Supa.rpc("claim_daily") as? JsonObject ?: error("Klaim gagal.")
        val cr = runCatching { Supa.rpc("nn_coin_daily") as? JsonObject }.getOrNull()
        val coin = if (cr?.b("ok") == true) (cr.i("added").takeIf { it > 0 } ?: 30) else 0
        val c = Claim(o.i("gained"), o.i("bonus"), o.b("already"), o.i("day"), o.i("streak"), coin)
        lastClaim = c
        daily = Daily(o.i("streak"), o.i("best"), true, o.i("day").coerceAtLeast(1))
        runCatching { Account.refreshProfile() }; runCatching { Wallet.refresh() }
        return c
    }

    /** Riwayat EXP gabungan Ninokuu + NinoNime (terbaru dulu). */
    /** Riwayat terakhir yang sudah dimuat: tab Riwayat langsung menampilkannya lalu diperbarui diam-diam. */
    var historyCache by mutableStateOf<List<Entry>?>(null); private set
    fun setHistoryEmpty() { historyCache = emptyList() }

    suspend fun history(limit: Int = 120): List<Entry> {
        val id = Supa.session?.userId ?: return emptyList()
        val arr = Supa.rest("exp_log?user_id=eq.$id&select=kind,amount,note,created_at&order=created_at.desc&limit=$limit") as? JsonArray ?: return emptyList()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val at = runCatching { java.time.OffsetDateTime.parse(o.s("created_at")).toInstant().toEpochMilli() }.getOrDefault(0L)
            Entry(o.s("kind"), o.i("amount"), o.s("note"), at)
        }.also { historyCache = it }
    }

    /** Hasil paginasi exp_log sejak tanggal mulai [from] (00:00 WIB). */
    data class ExpLogBatch(val rows: List<ExpLogRow>, val truncated: Boolean)

    /** Ambil baris exp_log gabungan NinoNime + Ninokuu sejak [from] (00:00 WIB) dengan paginasi agar tidak terpotong batas 1000 baris PostgREST. */
    suspend fun expLogsSince(from: LocalDate, maxPages: Int = 10): ExpLogBatch {
        val id = Supa.session?.userId ?: return ExpLogBatch(emptyList(), false)
        val sinceIso = RecapSync.sinceIso(from)
        val out = ArrayList<ExpLogRow>()
        val pageSize = 1000
        var truncated = false
        for (page in 0 until maxPages) {
            val off = page * pageSize
            val arr = Supa.rest("exp_log?user_id=eq.$id&select=kind,amount,created_at&created_at=gte.$sinceIso&order=created_at.desc&limit=$pageSize&offset=$off") as? JsonArray ?: break
            for (e in arr) {
                val o = e as? JsonObject ?: continue
                out.add(ExpLogRow(o.s("kind"), o.i("amount"), o.s("created_at")))
            }
            if (arr.size < pageSize) break
            if (page == maxPages - 1) truncated = true
        }
        return ExpLogBatch(out, truncated)
    }

    /** Ambil tanggal unik aktivitas menonton (nn_watch_log) sejak [from] (WIB). */
    suspend fun watchDatesSince(from: LocalDate, maxPages: Int = 5): Set<LocalDate> {
        val id = Supa.session?.userId ?: return emptySet()
        val out = LinkedHashSet<LocalDate>()
        val pageSize = 1000
        for (page in 0 until maxPages) {
            val off = page * pageSize
            val arr = Supa.rest("nn_watch_log?user_id=eq.$id&select=day&day=gte.$from&order=day.desc&limit=$pageSize&offset=$off") as? JsonArray ?: break
            for (e in arr) {
                val o = e as? JsonObject ?: continue
                RecapSync.wibDateOf(o.s("day"))?.let(out::add)
            }
            if (arr.size < pageSize) break
        }
        return out
    }

    /** Ambil tanggal unik aktivitas baca komik (read_log) sejak [from] (00:00 WIB). */
    suspend fun readDatesSince(from: LocalDate, maxPages: Int = 5): Set<LocalDate> {
        val sinceIso = RecapSync.sinceIso(from)
        val out = LinkedHashSet<LocalDate>()
        val pageSize = 1000
        for (page in 0 until maxPages) {
            val off = page * pageSize
            val arr = Supa.rest("read_log?select=read_at&read_at=gte.$sinceIso&order=read_at.desc&limit=$pageSize&offset=$off") as? JsonArray ?: break
            for (e in arr) {
                val o = e as? JsonObject ?: continue
                RecapSync.wibDateOf(o.s("read_at"))?.let(out::add)
            }
            if (arr.size < pageSize) break
        }
        return out
    }

    /**
     * Rekap tontonan: "week" (minggu ini WIB), "month" (bulan ini WIB), "year" (tahun ini WIB).
     * Metrik tontonan (menit, episode, series, grafik, top, genre) tetap murni dari nn_recap (khusus tontonan),
     * sedangkan EXP periodik & Hari aktif disinkronkan dari aktivitas gabungan NinoNime + Ninokuu.
     */
    suspend fun recap(period: String): Recap? = coroutineScope {
        val today = LocalDate.now(RecapSync.WIB)
        val w = RecapSync.window(period, today)
        val rpcJob = async { Supa.rpc("nn_recap", buildJsonObject { put("p_period", period) }) as? JsonObject }
        val expJob = async { runCatching { expLogsSince(w.from) }.getOrNull() }
        val watchDatesJob = async { runCatching { watchDatesSince(w.from) }.getOrDefault(emptySet()) }
        val readDatesJob = async { runCatching { readDatesSince(w.from) }.getOrDefault(emptySet()) }
        val o = rpcJob.await() ?: return@coroutineScope null
        val expBatch = expJob.await()
        val extraDates = watchDatesJob.await() + readDatesJob.await()
        val shared = expBatch?.let { RecapSync.summarizeActivity(period, today, it.rows, extraDates) }
        recapOf(o, period, expBatch, shared, w)
    }

    /** Rekap tontonan satu bulan penuh yang sudah lewat (`supabase/nn-paket-2.sql`). null = belum ada. */
    suspend fun recapMonth(m: java.time.YearMonth): Recap? = (Supa.rpc("nn_recap_month", buildJsonObject { put("p_month", m.atDay(1).toString()) }) as? JsonObject)?.let { recapOf(it, "month", null, null, null).copy(month = m) }

    private fun recapOf(o: JsonObject, period: String, expBatch: ExpLogBatch?, shared: SharedActivitySummary?, w: RecapPeriodWindow?): Recap {
        val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        val series = (o["series"] as? JsonArray).orEmpty().mapNotNull {
            (it as? JsonObject)?.let { b -> Bar(b.s("label").let { l -> if (period == "year") months.getOrNull((l.toIntOrNull() ?: 0) - 1) ?: l else l }, b.i("v")) }
        }
        val top = (o["top"] as? JsonArray).orEmpty().mapNotNull { e ->
            (e as? JsonObject)?.let { t -> TopAnime((t["anime_id"] as? JsonPrimitive)?.longOrNull ?: 0, t.s("title"), t.s("cover"), t.i("minutes"), t.i("eps")) }
        }
        val syncedExp = when {
            shared == null || expBatch == null -> o.i("exp")
            expBatch.truncated -> maxOf(shared.exp, o.i("exp"))
            else -> shared.exp
        }
        val syncedActive = when {
            shared == null || expBatch == null || w == null -> o.i("active")
            expBatch.truncated -> maxOf(shared.activeDays, o.i("active")).coerceAtMost(w.elapsedDays)
            else -> shared.activeDays
        }
        return Recap(period, o.i("minutes"), o.i("episodes"), o.i("anime"), syncedActive, o.i("likes"), o.i("comments"), syncedExp, series, top, o.i("chats"),
            (o["genres"] as? JsonArray).orEmpty().mapNotNull { g -> (g as? JsonObject)?.let { it.s("name") to it.i("n") } })
    }

    // ------------------------------------------------------------------ dari pemutar
    /** Satu menit putar nyata. Mengembalikan EXP yang didapat (0 bila batas harian tercapai). */
    suspend fun watchTick(a: Anime, ep: Int): Int {
        val o = Supa.rpc("nn_watch_tick", buildJsonObject { put("p_anime", a.id.toLong()); put("p_episode", ep); put("p_title", a.title); put("p_cover", a.cover); put("p_genres", a.genres.joinToString(",")) }) as? JsonObject
        return o?.i("gained") ?: 0
    }

    /** Selesai menonton: hadiah berjenjang menurut durasi video, divalidasi server (durasi, posisi ≥ 85%, menit aktif ≥ 70% durasi). */
    suspend fun episodeDone(a: Anime, ep: Int, durSec: Int, posSec: Int): Pair<Int, Int> {
        val o = Supa.rpc("nn_episode_done", buildJsonObject {
            put("p_anime", a.id.toLong()); put("p_episode", ep); put("p_title", a.title); put("p_cover", a.cover); put("p_genres", a.genres.joinToString(","))
            put("p_duration_sec", durSec); put("p_pos_sec", posSec)
        }) as? JsonObject
        return (o?.i("gained") ?: 0) to (o?.i("coins") ?: 0)
    }

    data class Like(val liked: Boolean, val count: Int, val gained: Int)
    suspend fun likeState(animeId: Int, ep: Int): Like {
        val o = Supa.rpc("nn_ep_like_state", buildJsonObject { put("p_anime", animeId.toLong()); put("p_episode", ep) }) as? JsonObject ?: return Like(false, 0, 0)
        return Like(o.b("liked"), o.i("count"), 0)
    }
    suspend fun like(a: Anime, ep: Int, on: Boolean): Like {
        val o = Supa.rpc("nn_ep_like", buildJsonObject { put("p_anime", a.id.toLong()); put("p_episode", ep); put("p_title", a.title); put("p_on", on) }) as? JsonObject
            ?: error("Like gagal.")
        return Like(o.b("liked"), o.i("count"), o.i("gained"))
    }

    /** Label jenis EXP untuk Riwayat. */
    fun label(kind: String): String = when (kind) {
        "login" -> "Login harian"; "streak7" -> "7 hari beruntun"
        "nn_watch" -> "Menonton video"; "nn_episode" -> "Selesai menonton"; "nn_like_ep" -> "Like episode"
        "read" -> "Baca chapter"; "like_comic" -> "Like seri komik"; "like_chapter" -> "Like chapter"; "library" -> "Simpan ke koleksi"
        else -> kind.replace('_', ' ').replaceFirstChar { it.uppercase() }
    }
    fun icon(kind: String): String = when (kind) {
        "login" -> "cal"; "streak7" -> "flame"; "nn_watch" -> "tv"; "nn_episode" -> "check"; "nn_like_ep", "like_comic", "like_chapter" -> "heart"
        "read" -> "book"; "library" -> "tag"; else -> "star"
    }
    /** Dari Ninokuu (manga) atau NinoNime (anime). */
    fun fromAnime(kind: String) = kind.startsWith("nn_")

    @Suppress("unused") private fun JsonElement?.obj() = this as? JsonObject
}
