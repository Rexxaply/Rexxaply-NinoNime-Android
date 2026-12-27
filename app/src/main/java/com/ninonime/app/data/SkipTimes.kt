package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

enum class SkipType(val label: String) { INTRO("Lewati Intro"), ENDING("Lewati Ending") }

/** Satu bagian yang bisa dilewati: posisi mutlak di videonya, awal inklusif, akhir eksklusif. */
data class SkipSegment(val type: SkipType, val startMs: Long, val endMs: Long)

/** Dari mana tombol lewati sebuah judul berasal. */
enum class SkipPlan {
    /** Tidak pernah ada tombolnya: Film & Drama, 18+. */
    NONE,
    /** Donghua: AniSkip tidak punya datanya, jadi tidak ditanyakan. */
    GUESS,
    /** Anime, termasuk film anime: AniSkip dulu, lalu tombol cadangan. */
    LOOKUP,
}

/** Aturan murni tombol "Lewati Intro" dan "Lewati Ending", dipakai HP dan PC (tanpa Android/jaringan, diuji di jvm-tests). */
object SkipRules {
    /** Panjang yang masuk akal untuk satu lagu; di luar itu datanya dianggap rusak. */
    private const val MIN_LEN_MS = 3_000L
    private const val MAX_LEN_MS = 600_000L

    /** Tombol cadangan intro: maju sejauh ini, hanya di awal episode. */
    const val GUESS_JUMP_MS = 90_000L
    private const val GUESS_INTRO_UNTIL_MS = 300_000L
    /** Tombol cadangan ending: hanya selama sisa videonya di rentang ini. */
    private val GUESS_ENDING_LEFT_MS = 15_000L..120_000L
    /** Video sependek ini dianggap klip: tanpa tombol cadangan. */
    private const val GUESS_MIN_DUR_MS = 300_000L

    /**
     * Rentang id lebih dipercaya daripada [category]: judul rintisan (dari komentar, notifikasi, atau riwayat lama) bisa datang tanpa kategori dan
     * dianggap Anime, padahal idnya milik sumber Film & Drama. Film anime berasal dari sumber Anime, jadi tetap Anime.
     */
    fun plan(category: ContentCategory, id: Int): SkipPlan = when (com.ninonime.app.data.source.SourceRanges.of(id)?.category ?: category) {
        ContentCategory.ANIME -> SkipPlan.LOOKUP
        ContentCategory.DONGHUA -> SkipPlan.GUESS
        ContentCategory.DRAMA, ContentCategory.MATURE -> SkipPlan.NONE
    }

    /** Tombol cadangan di posisi ini; null = tidak ada. Ending hanya bila ada episode berikutnya, karena tujuannya memang ke sana. */
    fun guess(posMs: Long, durMs: Long, hasNext: Boolean): SkipType? {
        if (durMs <= GUESS_MIN_DUR_MS) return null
        val left = durMs - posMs
        return when {
            hasNext && left in GUESS_ENDING_LEFT_MS -> SkipType.ENDING
            posMs in 0 until GUESS_INTRO_UNTIL_MS && left >= GUESS_JUMP_MS -> SkipType.INTRO
            else -> null
        }
    }

    /** [main] dilengkapi jenis yang belum ada dari [extra]. */
    fun fill(main: List<SkipSegment>, extra: List<SkipSegment>): List<SkipSegment> = tidy(main + extra.filter { e -> main.none { it.type == e.type } })

    /**
     * Jawaban `GET /v2/skip-times/{malId}/{episode}`. `found:false` (HTTP 404) = daftar kosong; bentuk yang tidak dikenal = null (gagal, bukan
     * "tidak ada"). Hanya `op` dan `ed` yang dipakai, masing-masing yang pertama sah.
     */
    fun parse(body: String): List<SkipSegment>? {
        val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        if ((root["found"] as? JsonPrimitive)?.booleanOrNull == false) return emptyList()
        val results = root["results"] as? JsonArray ?: return null
        return tidy(results.mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            val type = when ((o["skipType"] as? JsonPrimitive)?.contentOrNull) { "op" -> SkipType.INTRO; "ed" -> SkipType.ENDING; else -> return@mapNotNull null }
            val iv = o["interval"] as? JsonObject ?: return@mapNotNull null
            SkipSegment(type, ms(iv["startTime"]) ?: return@mapNotNull null, ms(iv["endTime"]) ?: return@mapNotNull null)
        })
    }

    private val INTRO_NAME = Regex("""\b(?:op|opening|intro)\d*\b""", RegexOption.IGNORE_CASE)
    private val ENDING_NAME = Regex("""\b(?:ed|ending|outro)\d*\b""", RegexOption.IGNORE_CASE)

    /** Bab bawaan video (`chapter-list` mpv: `[{"title":"OP","time":90.0}]`) yang namanya lagu pembuka atau penutup; tiap bab berakhir di awal bab berikutnya. */
    fun fromChapters(list: JsonElement?, durMs: Long): List<SkipSegment> {
        val rows = (list as? JsonArray).orEmpty().mapNotNull { el ->
            val o = el as? JsonObject ?: return@mapNotNull null
            (ms(o["time"]) ?: return@mapNotNull null) to (o["title"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        }.sortedBy { it.first }
        return fit(tidy(rows.mapIndexedNotNull { i, (from, name) ->
            val type = if (INTRO_NAME.containsMatchIn(name)) SkipType.INTRO else if (ENDING_NAME.containsMatchIn(name)) SkipType.ENDING else return@mapIndexedNotNull null
            SkipSegment(type, from, rows.getOrNull(i + 1)?.first ?: durMs)
        }), durMs)
    }

    private fun ms(v: JsonElement?): Long? = (v as? JsonPrimitive)?.doubleOrNull?.takeIf { it.isFinite() && it >= 0 }?.let { Math.round(it * 1000) }
    private fun tidy(l: List<SkipSegment>) = l.filter { it.endMs - it.startMs in MIN_LEN_MS..MAX_LEN_MS }.distinctBy { it.type }.sortedBy { it.startMs }

    /** Disesuaikan dengan panjang video yang sebenarnya, supaya tujuannya tidak pernah di luar video. */
    fun fit(l: List<SkipSegment>, durMs: Long): List<SkipSegment> =
        if (durMs <= 0) emptyList() else tidy(l.map { it.copy(endMs = minOf(it.endMs, durMs)) })

    /** Bagian yang sedang diputar, atau null = tombolnya tidak tampil. */
    fun at(l: List<SkipSegment>, posMs: Long): SkipSegment? = l.firstOrNull { posMs in it.startMs until it.endMs }

    /** Hitung mundur dari sisa bagiannya yang sebenarnya, dibulatkan ke atas. */
    fun remainingSec(s: SkipSegment, posMs: Long): Long = ((s.endMs - posMs + 999) / 1000L).coerceAtLeast(1L)

    fun label(s: SkipSegment, posMs: Long): String = "${s.type.label} (${remainingSec(s, posMs)}s)"

    /**
     * Nomor episode untuk AniSkip, atau null bila episodenya tidak punya nomor sendiri: OVA dan episode desimal bernomor sesudah episode
     * reguler terakhir di aplikasi, jadi nomor itu bisa milik episode lain. Film = 1.
     */
    fun episodeNo(n: Int, noText: String, type: String): Int? {
        if (type.equals("Movie", ignoreCase = true)) return 1
        val no = if (noText.isBlank()) n.toDouble() else com.ninonime.app.data.source.EpisodeMerge.numberValue(noText) ?: return null
        return no.toInt().takeIf { it > 0 && it.toDouble() == no }
    }
}

/** Yang dikerjakan saat tombolnya diklik: lompat ke satu titik, atau pindah ke episode berikutnya. */
sealed interface SkipAction {
    data class Seek(val ms: Long) : SkipAction
    data object Next : SkipAction
}

/** Tombol lewati yang berlaku di satu posisi. [withControls] = tombol cadangan: hanya tampil selama kendali utama pemutar tampil. */
data class SkipLabel(val text: String, val withControls: Boolean) {
    /**
     * Tombol yang letaknya diketahui tetap tampil saat kendali tersembunyi, karena rentangnya pendek dan pasti. Cadangan hanya perkiraan dan
     * jendelanya panjang, jadi ikut tersembunyi. [controls] = kendali utama, bukan bilah waktu yang muncul sebentar saat ketuk ganda.
     * [locked] = layar HP dikunci.
     */
    fun visible(controls: Boolean, locked: Boolean = false): Boolean = !locked && (controls || !withControls)
}

/**
 * Tombol lewati untuk satu episode: bagian yang letaknya diketahui ([segments]), tombol cadangan bila letaknya tidak diketahui ([guess]),
 * dan ingatan tentang yang sudah diklik. Cadangan ditahan sampai jam [holdUntil] selagi datanya dicari, supaya tombolnya tidak muncul lalu
 * langsung berganti. Semua jam di sini adalah jam yang selalu maju.
 */
class SkipState private constructor(
    val segments: List<SkipSegment>, private val guess: Boolean, private val holdUntil: Long,
    /** Cadangan yang sudah diklik di episode ini; jenis itu tidak ditawarkan lagi. */
    private val used: MutableSet<SkipType>,
) {
    constructor(segments: List<SkipSegment> = emptyList(), guess: Boolean = false) : this(segments, guess, 0L, mutableSetOf())

    private var skipped: SkipSegment? = null
    private var skippedAt = 0L

    /** Datanya mulai dicari; yang sudah diketahui tetap dipakai. */
    fun loading(nowMs: Long) = SkipState(segments, guess, nowMs + HOLD_MS, used).also { it.skipped = skipped; it.skippedAt = skippedAt }
    /** Pencarian selesai dengan hasil [l] (boleh kosong). Yang sudah diklik tetap diingat. */
    fun loaded(l: List<SkipSegment>) = SkipState(l, guess, 0L, used).also { it.skipped = skipped; it.skippedAt = skippedAt }

    private class Offer(val type: SkipType, val segment: SkipSegment?)

    /**
     * Tombol yang tampil sekarang. Sesaat setelah diklik pemutar masih bisa melapor posisi lama atau mendarat beberapa milidetik sebelum
     * tujuannya; tombolnya tidak boleh berkedip muncul lagi.
     */
    private fun offer(posMs: Long, durMs: Long, hasNext: Boolean, nowMs: Long): Offer? {
        SkipRules.at(segments, posMs)?.let { s ->
            val fresh = s == skipped && (nowMs - skippedAt < SETTLE_MS || posMs >= s.endMs - LANDING_MS)
            return if (fresh || s.type in used) null else Offer(s.type, s)
        }
        if (!guess || nowMs < holdUntil) return null
        val type = SkipRules.guess(posMs, durMs, hasNext) ?: return null
        return if (type in used || segments.any { it.type == type }) null else Offer(type, null)
    }

    /** Tombol di posisi ini, terlepas dari kendalinya sedang tampil atau tidak ([SkipLabel.visible]); null = tidak ada. */
    fun button(posMs: Long, durMs: Long, hasNext: Boolean, nowMs: Long): SkipLabel? {
        val o = offer(posMs, durMs, hasNext, nowMs) ?: return null
        return SkipLabel(when {
            o.segment != null -> SkipRules.label(o.segment, posMs)
            o.type == SkipType.INTRO -> "${o.type.label} (+${SkipRules.GUESS_JUMP_MS / 1000}s)"
            else -> o.type.label
        }, withControls = o.segment == null)
    }

    /**
     * Tombolnya diklik. Intro: ke akhir bagiannya dari titik mana pun, atau maju 90 detik bila letaknya tidak diketahui. Ending: episode
     * berikutnya; di episode terakhir ke akhir bagiannya. null = tombolnya sudah tidak tampil.
     */
    fun click(posMs: Long, durMs: Long, hasNext: Boolean, nowMs: Long): SkipAction? {
        val o = offer(posMs, durMs, hasNext, nowMs) ?: return null
        if (o.segment != null) { skipped = o.segment; skippedAt = nowMs } else used += o.type
        return when {
            o.type == SkipType.ENDING && hasNext -> SkipAction.Next
            o.segment != null -> SkipAction.Seek(o.segment.endMs)
            else -> SkipAction.Seek(minOf(posMs + SkipRules.GUESS_JUMP_MS, durMs))
        }
    }

    private companion object { const val SETTLE_MS = 1_500L; const val LANDING_MS = 1_000L; const val HOLD_MS = 4_000L }
}
