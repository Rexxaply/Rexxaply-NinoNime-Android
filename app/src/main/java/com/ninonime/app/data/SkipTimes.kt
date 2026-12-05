package com.ninonime.app.data

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull

/** Satu rentang lewati (milidetik, awal inklusif, akhir eksklusif). */
data class SkipSeg(val startMs: Long, val endMs: Long) {
    operator fun contains(posMs: Long) = posMs >= startMs && posMs < endMs
}

/** Hasil AniSkip satu episode: [op] = Intro, [ed] = Ending; null = tidak ada datanya. Objek kosong = AniSkip menjawab "tidak ada". */
data class SkipTimes(val op: SkipSeg? = null, val ed: SkipSeg? = null)

/**
 * Aturan murni (tanpa Android/jaringan, supaya bisa diuji di JVM): parsing jawaban AniSkip dan kapan tombol "Lewati" tampil.
 */
object SkipRules {
    /** Tanpa data AniSkip: tombol manual hanya di 6 menit pertama, maju 85 detik (panjang lagu pembuka TV pada umumnya). */
    const val FALLBACK_WINDOW_MS = 360_000L
    const val FALLBACK_JUMP_MS = 85_000L
    /** Episode ≤ 5 menit dianggap klip pendek: tombol manual tidak dipasang. */
    const val FALLBACK_MIN_DUR_MS = 300_000L
    /** Rentang yang masuk akal untuk satu intro/ending (3 detik – 10 menit); di luar itu data dianggap rusak. */
    private const val MIN_LEN_S = 3.0
    private const val MAX_LEN_S = 600.0

    /**
     * Jawaban `GET /v2/skip-times/{malId}/{ep}`. `found:false` (HTTP 404) → [SkipTimes] kosong. Format tak dikenal → null (gagal, bukan "tidak ada").
     * Hanya jenis `op` dan `ed` yang dipakai (mixed-op/mixed-ed/recap diabaikan); bila ada beberapa, yang pertama valid yang dipakai.
     */
    fun parse(body: String): SkipTimes? {
        val root = runCatching { Json.parseToJsonElement(body) as? JsonObject }.getOrNull() ?: return null
        if ((root["found"] as? JsonPrimitive)?.booleanOrNull == false) return SkipTimes()
        val results = root["results"] as? JsonArray ?: return null
        var op: SkipSeg? = null
        var ed: SkipSeg? = null
        for (el in results) {
            val o = el as? JsonObject ?: continue
            val type = (o["skipType"] as? JsonPrimitive)?.contentOrNull ?: continue
            val iv = o["interval"] as? JsonObject ?: continue
            val s = (iv["startTime"] as? JsonPrimitive)?.doubleOrNull ?: continue
            val e = (iv["endTime"] as? JsonPrimitive)?.doubleOrNull ?: continue
            if (!s.isFinite() || !e.isFinite() || s < 0 || e - s < MIN_LEN_S || e - s > MAX_LEN_S) continue
            val seg = SkipSeg((s * 1000).toLong(), (e * 1000).toLong())
            if (type == "op" && op == null) op = seg
            if (type == "ed" && ed == null) ed = seg
        }
        return SkipTimes(op, ed)
    }

    /**
     * Tombol "Lewati Intro". Ada data `op` → hanya di dalam rentangnya. Tanpa data: bila AniSkip masih dimuat tetap disembunyikan (menghindari
     * tombol yang muncul lalu hilang); selebihnya manual di 0–6 menit pertama dan hilang setelah dipakai sekali pada episode itu.
     */
    fun showIntro(t: SkipTimes?, loading: Boolean, usedOnce: Boolean, posMs: Long, durMs: Long): Boolean {
        val op = t?.op
        if (op != null) return posMs in op
        if (loading || usedOnce || durMs <= FALLBACK_MIN_DUR_MS) return false
        return posMs in 0..FALLBACK_WINDOW_MS
    }

    /** Tombol "Lewati Ending" bila ada data `ed`: hanya di dalam rentangnya. Tanpa data → null (pemanggil memakai perkiraan lama). */
    fun showEnding(t: SkipTimes?, posMs: Long): Boolean? = t?.ed?.let { posMs in it }

    /** Tujuan lompat ending: null = rentang ending menyentuh akhir video (pindah ke episode berikutnya bila ada). */
    fun endingTarget(ed: SkipSeg, durMs: Long): Long? =
        if (durMs > 0 && ed.endMs >= durMs - 2_000) null else ed.endMs
}
