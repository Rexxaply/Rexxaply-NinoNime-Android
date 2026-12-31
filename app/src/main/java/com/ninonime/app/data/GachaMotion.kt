package com.ninonime.app.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/**
 * Gerak kartu Gacha sebagai fungsi waktu (murni, diuji jvm-tests). `s` = detik sejak mulai mengacak, `r` = detik sejak kartunya mulai dibuka.
 * Semuanya pelan dan mulus, tanpa getaran. Urutan membuka: kartu menciut sedikit, berbalik sambil membesar dan berkilau ([POP]), lalu mengendap diam.
 */
object GachaMotion {
    /** Saat sampulnya mulai terlihat: kilat, gelombang, dan percikan dimulai di sini. */
    const val POP = .72f
    private const val HOLD = .34f
    private const val FLIP_END = 1.10f
    /** Saat judul dan tombolnya boleh muncul. */
    const val TEXT_AT = 1.15f

    private fun wave(hz: Float, t: Float, shift: Float = 0f) = sin(2f * PI.toFloat() * hz * t + shift)
    private fun part(x: Float, from: Float, to: Float) = ((x - from) / (to - from)).coerceIn(0f, 1f)
    private fun out(x: Float) = 1f - (1f - x).pow(3)

    /** Sudut balik: 0 = "?", 180 = sampul menghadap depan. */
    fun flip(r: Float): Float = 180f * soft(part(r, HOLD, FLIP_END))
    /** true = sisi sampul yang menghadap ke depan pada sudut [deg]. */
    fun front(deg: Float): Boolean = cos(deg * PI.toFloat() / 180f) < 0f

    fun popScale(r: Float): Float = when {
        r < HOLD -> 1f - .07f * soft(part(r, 0f, HOLD))
        r < POP -> .93f + .23f * soft(part(r, HOLD, POP))
        else -> (r - POP).let { 1f + .16f * exp(-3.6f * it) * cos(5f * it) }
    }

    /** Kilat putih di atas kartu dan pancarannya. */
    fun flash(r: Float): Float = if (r < POP) 0f else exp(-5.2f * (r - POP))
    /** Sinar berputar di belakang kartu: meledak saat terbuka, lalu tinggal redup. */
    fun rays(r: Float): Float = if (r < POP) 0f else .20f + .60f * exp(-1.5f * (r - POP))
    /** Umur gelombang ke-[n] (0..1); 1 = habis. */
    fun ring(r: Float, n: Int): Float = part(r, POP + n * .13f, POP + n * .13f + .75f)
    /** Letak kilau yang menyapu sampul (0..1), -1 = tidak ada: sekali saat terbuka, lalu berulang. */
    fun shine(r: Float): Float {
        val x = r - POP - .22f
        if (x < 0f) return -1f
        val y = x % 3.6f
        return if (y < .75f) y / .75f else -1f
    }
    /** Kilau pada kartu tertutup yang sedang menunggu diketuk. */
    fun idleShine(t: Float): Float = (t % 3.2f).let { if (it < .9f) it / .9f else -1f }
    fun idleFloat(t: Float): Float = wave(.32f, t)

    /** Kartu lain menepi ke balik kartu terpilih saat ditahan, lalu mengembang lagi bersama letupannya. */
    fun spreadPop(r: Float): Float = if (r < POP) 1f - .45f * soft(part(r, 0f, HOLD)) else 1f - .45f * exp(-3.4f * (r - POP)) * cos(4f * (r - POP))

    // ---- Lima kartu: tempat duduk, kocokan, dan pengambilan

    const val CARDS = 5
    const val MID = 2
    /** Semua kartu menutup dan berkumpul sebelum dikocok. */
    const val GATHER = .60f
    /** Lama satu kocokan: tumpukan dibelah dua, lalu disatukan lagi berselang-seling. */
    const val STEP = 1.0f
    /** Lama satu kartu ditarik lalu maju ke tengah. */
    const val PICK = 1.25f

    /** Letak satu kartu. x, y dalam dp dari tengah panggung; [z] = makin besar makin di depan; [turn] = sudut balik (0 "?", 180 sampul); [dim] = redup. */
    class Pose(val x: Float, val y: Float, val z: Float, val rot: Float, val scale: Float, val turn: Float, val dim: Float)

    private fun mix(a: Float, b: Float, k: Float) = a + (b - a) * k
    private fun soft(x: Float) = x * x * (3f - 2f * x)
    private fun mix(a: Pose, b: Pose, k: Float) =
        Pose(mix(a.x, b.x, k), mix(a.y, b.y, k), if (k < .5f) a.z else b.z, mix(a.rot, b.rot, k), mix(a.scale, b.scale, k), mix(a.turn, b.turn, k), mix(a.dim, b.dim, k))

    /** Tempat diam dari yang paling belakang: kedua sisi terluar, lalu kedua sisi dalam, lalu tengah. */
    val DEPTH = intArrayOf(0, 4, 1, 3, MID)

    /** Tempat diam: satu di tengah, dua di tiap sisi. Makin ke luar makin kecil dan makin di belakang. */
    fun rest(slot: Int, turn: Float): Pose {
        val z = if (slot == MID) 3f else 1f + DEPTH.indexOf(slot) * .1f
        return when (slot) {
            MID -> Pose(0f, 0f, z, 0f, 1f, turn, 0f)
            1, 3 -> (slot - MID).let { Pose(it * 84f, 8f, z, it * 8f, .78f, turn, .45f) }
            else -> ((slot - MID) / 2f).let { Pose(it * 134f, 18f, z, it * 15f, .62f, turn, .64f) }
        }
    }
    /** Tempat di kipas saat dikocok: sama besar dan saling menindih. */
    fun fan(slot: Int): Pose = (slot - MID).let { Pose(it * 46f, it * it * 3f, 1f + slot * .1f, it * 6f, .84f, 0f, 0f) }

    /** Panggung menunggu: kartu tengah tertutup dan melayang pelan, yang lain memperlihatkan sampulnya. */
    fun idle(slot: Int, t: Float): Pose = rest(slot, if (slot == MID) 0f else 180f).let { Pose(it.x, it.y + (if (slot == MID) 4f else 3f) * idleFloat(t + slot * 1.3f), it.z, it.rot, it.scale, it.turn, it.dim) }

    /** Belahan tumpukan saat dikocok: [side] -1 kiri / 1 kanan, [i] = urutannya di belahan itu. Kedua belahan tidak bersentuhan, jadi urutan depan-belakangnya bisa berganti tanpa terlihat meloncat. */
    fun half(side: Int, i: Int, z: Float): Pose = Pose(side * 78f + (i - 1) * 5f, side * 7f - i * 3f, z, side * 5f + (i - 1) * 2f, .80f, 0f, 0f)

    /** Mengocok, mulai dari tempat diamnya ([home]): [open] = kartu tengahnya sedang terbuka (sisa gacha sebelumnya), [stop] = kocokan terakhir. */
    fun shuffle(deck: GachaDeck, id: Int, home: Int, s: Float, open: Boolean, stop: Int): Pose {
        if (s < GATHER) return mix(rest(home, if (home == MID && !open) 0f else 180f), fan(deck.slot(0, id)), soft(part(s, 0f, GATHER)))
        val x = ((s - GATHER) / STEP).coerceAtMost(stop.toFloat()); val n = floor(x).toInt(); val p = x - n
        val from = fan(deck.slot(n, id))
        if (p == 0f) return from
        val to = fan(deck.slot(n + 1, id)); val pile = deck.pile(n, id)
        val mid = half(if (pile < 0) -1 else 1, abs(pile) - 1, if (p < .5f) from.z else to.z)
        return (if (p < .5f) mix(from, mid, soft(p * 2f)) else mix(mid, to, soft(p * 2f - 1f))).let { Pose(it.x, it.y, mid.z, it.rot, it.scale, 0f, 0f) }
    }

    /** Pengambilan: kartu di kanannya menepi membuka celah selagi kartu terpilih ([hero] = tempatnya di kipas) ditarik ke atas, lalu ia maju ke tengah dan yang lain mengecil ke belakang. */
    fun pick(from: Int, to: Int, hero: Int, q: Float): Pose {
        val a = fan(from); val lift = soft(part(q, 0f, .48f))
        if (from != hero) {
            val k = soft(part(q, .50f, 1.15f)); val aside = if (from > hero) 64f else 0f
            return mix(a, rest(to, 0f), k).let { Pose(it.x + aside * lift * (1f - k), it.y + 8f * lift * (1f - k), it.z, it.rot, it.scale, 0f, it.dim) }
        }
        val go = soft(part(q, .50f, 1.15f))
        return Pose(mix(a.x - (if (hero < CARDS - 1) 30f else -12f) * lift, 0f, go), mix(a.y - 54f * lift, 0f, go), if (go > 0f) 6f else a.z, a.rot * (1f - lift), mix(a.scale + .05f * lift, 1f, go) + .06f * sin(PI.toFloat() * go), 0f, 0f)
    }

    /** Terbuka: kartu tengah meletup, lalu yang lain ikut membuka sampulnya bergantian. */
    fun reveal(slot: Int, r: Float, t: Float): Pose {
        if (slot == MID) return Pose(0f, 0f, 6f, 0f, popScale(r), flip(r), 0f)
        val o = rest(slot, 180f * soft(part(r, 1.35f + slot * .12f, 1.95f + slot * .12f))); val k = spreadPop(r)
        return Pose(o.x * k, o.y + 3f * idleFloat(t + slot * 1.3f) * part(r, 1f, 3f), o.z, o.rot * k, o.scale, o.turn, o.dim)
    }
}

/**
 * Urutan kocokan lima kartu. Tiap kocokan membelah tumpukan jadi dua (urutan di dalam belahannya tetap), lalu menyisipkannya berselang-seling.
 * [start] = tempat tiap kartu saat mulai. Dibuat sesuai kebutuhan, karena lama mengocok mengikuti lama mengambil datanya.
 */
class GachaDeck(start: IntArray, private val roll: (Int) -> Int) {
    private val steps = arrayListOf(start.copyOf())
    private val piles = ArrayList<IntArray>()

    private fun grow(n: Int) {
        while (steps.size <= n) {
            val now = steps.last(); val order = now.indices.sortedBy { now[it] }
            var next = order; val pile = IntArray(now.size)
            while (next == order) {
                val some = order.toMutableList().also { l -> repeat(3 - roll(2)) { l.removeAt(roll(l.size)) } }      // 2 atau 3 kartu ke satu belahan
                val left = if (roll(2) == 0) some else order - some.toSet(); val right = order - left.toSet()
                left.forEachIndexed { i, id -> pile[id] = -(i + 1) }; right.forEachIndexed { i, id -> pile[id] = i + 1 }
                val a = left.toMutableList(); val b = right.toMutableList()
                next = List(order.size) { if (b.isEmpty() || a.isNotEmpty() && roll(2) == 0) a.removeAt(0) else b.removeAt(0) }
            }
            steps += IntArray(now.size).also { s -> next.forEachIndexed { i, id -> s[id] = i } }; piles += pile
        }
    }
    fun slot(n: Int, id: Int): Int { grow(n); return steps[n][id] }
    /** Belahan kartu pada kocokan ke-[n]: negatif = kiri, positif = kanan; besarnya = urutan di belahan itu mulai 1. */
    fun pile(n: Int, id: Int): Int { grow(n + 1); return piles[n][id] }
    fun slots(n: Int): IntArray { grow(n); return steps[n].copyOf() }

    /** Kocokan pertama sejak [n] yang kartu [id]-nya tidak di tengah: yang terambil selalu dari samping. */
    fun side(n: Int, id: Int): Int { var k = n; while (slot(k, id) == GachaMotion.MID) k++; return k }

    companion object {
        /** Tempat awal di kipas dari tempat diam [to]. Urutan depan-belakangnya sama, jadi tidak ada kartu yang meloncat ke depan saat berkumpul. */
        fun gather(to: IntArray): IntArray = IntArray(to.size) { GachaMotion.DEPTH.indexOf(to[it]) }

        /** Tempat diam setelah kartu [id] maju ke tengah: yang paling belakang di kipas menepi ke sisi terluar, juga tanpa mengubah urutannya. */
        fun settle(slots: IntArray, id: Int): IntArray {
            val out = IntArray(slots.size); out[id] = GachaMotion.MID
            slots.indices.filter { it != id }.sortedBy { slots[it] }.forEachIndexed { i, k -> out[k] = GachaMotion.DEPTH[i] }
            return out
        }
    }
}
