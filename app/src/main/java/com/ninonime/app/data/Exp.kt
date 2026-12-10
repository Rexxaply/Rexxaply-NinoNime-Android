package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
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

/**
 * EXP NinoNime, satu dompet EXP dengan Ninokuu (profiles.exp, exp_log, streaks). SQL: supabase/nn-exp.sql.
 * Login harian & streak memakai claim_daily()/daily_status() milik Ninokuu, jadi satu akun hanya bisa klaim sekali per hari di kedua aplikasi.
 * Semua batas harian dicek di server.
 */
object Exp {
    /** Status login harian (dari daily_status). */
    data class Daily(val streak: Int, val best: Int, val claimed: Boolean, val day: Int)
    /** Progres harian NinoNime. */
    data class Today(val watch: Int, val watchCap: Int, val episode: Int, val episodeCap: Int, val like: Int, val likeCap: Int, val coin: Int = 0, val coinCap: Int = 100)
    data class Entry(val kind: String, val amount: Int, val note: String, val at: Long)
    data class Bar(val label: String, val v: Int)
    data class TopAnime(val id: Long, val title: String, val cover: String, val minutes: Int, val eps: Int)
    data class Recap(
        val period: String, val minutes: Int, val episodes: Int, val anime: Int, val active: Int, val likes: Int, val comments: Int, val exp: Int,
        val series: List<Bar>, val top: List<TopAnime>, val chats: Int = 0, val genres: List<Pair<String, Int>> = emptyList(),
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

    /** Muat status login + progres hari ini. */
    suspend fun refresh() {
        val o = Supa.rpc("nn_exp_today") as? JsonObject ?: run {
            // nn-exp.sql belum dijalankan: tetap ambil status login Ninokuu
            daily = dailyOf(Supa.rpc("daily_status") as? JsonObject); return
        }
        today = Today(o.i("watch"), o.i("watch_cap"), o.i("episode"), o.i("episode_cap"), o.i("like"), o.i("like_cap"), o.i("coin"), o.i("coin_cap").takeIf { it > 0 } ?: 100)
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

    /** Rekap tontonan: "week" (7 hari), "month" (30 hari), "year" (12 bulan). */
    suspend fun recap(period: String): Recap? {
        val o = Supa.rpc("nn_recap", buildJsonObject { put("p_period", period) }) as? JsonObject ?: return null
        val months = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")
        val series = (o["series"] as? JsonArray).orEmpty().mapNotNull {
            (it as? JsonObject)?.let { b -> Bar(b.s("label").let { l -> if (period == "year") months.getOrNull((l.toIntOrNull() ?: 0) - 1) ?: l else l }, b.i("v")) }
        }
        val top = (o["top"] as? JsonArray).orEmpty().mapNotNull { e ->
            (e as? JsonObject)?.let { t -> TopAnime((t["anime_id"] as? JsonPrimitive)?.longOrNull ?: 0, t.s("title"), t.s("cover"), t.i("minutes"), t.i("eps")) }
        }
        return Recap(period, o.i("minutes"), o.i("episodes"), o.i("anime"), o.i("active"), o.i("likes"), o.i("comments"), o.i("exp"), series, top, o.i("chats"),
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
