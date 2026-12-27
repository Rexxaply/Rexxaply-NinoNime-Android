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

/** Aturan murni tombol "Lewati Intro" dan "Lewati Ending", dipakai HP dan PC (tanpa Android/jaringan, diuji di jvm-tests). */
object SkipRules {
    /** Panjang yang masuk akal untuk satu lagu; di luar itu datanya dianggap rusak. */
    private const val MIN_LEN_MS = 3_000L
    private const val MAX_LEN_MS = 600_000L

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

/** Bagian yang bisa dilewati di video yang sedang diputar, termasuk ingatan bahwa satu bagian baru saja dilewati. */
class SkipState(val segments: List<SkipSegment> = emptyList()) {
    private var skipped: SkipSegment? = null
    private var skippedAt = 0L

    /**
     * Bagian yang tombolnya tampil. Sesaat setelah diklik pemutar masih bisa melapor posisi lama atau mendarat beberapa milidetik sebelum
     * tujuannya; tombolnya tidak boleh berkedip muncul lagi. [nowMs] = jam yang selalu maju.
     */
    fun at(posMs: Long, nowMs: Long): SkipSegment? =
        SkipRules.at(segments, posMs)?.takeUnless { it == skipped && (nowMs - skippedAt < SETTLE_MS || posMs >= it.endMs - LANDING_MS) }

    fun label(posMs: Long, nowMs: Long): String = at(posMs, nowMs)?.let { SkipRules.label(it, posMs) }.orEmpty()

    /** Tombolnya diklik: tujuan lompatannya, selalu akhir bagian itu dari titik mana pun diklik. null = sudah di luar bagiannya. */
    fun skip(posMs: Long, nowMs: Long): Long? = at(posMs, nowMs)?.also { skipped = it; skippedAt = nowMs }?.endMs

    private companion object { const val SETTLE_MS = 1_500L; const val LANDING_MS = 1_000L }
}
