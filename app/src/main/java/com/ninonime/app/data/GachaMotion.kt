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
    /** Cara satu kartu diambil dari kipasnya. */
    enum class Take {
        /** Ditarik ke atas. */ UP,
        /** Ditarik dari bawah. */ DOWN,
        /** Digeser keluar ke samping. */ SIDE,
        /** Ditarik ke atas, lalu berputar sekali selagi maju. */ TWIRL,
        /** Kartu terangkat bergiliran seperti sedang dipilih, lalu satu diambil. */ SCAN,
    }
    private const val SCAN_S = 1.6f
    private fun goEnd(t: Take) = if (t == Take.TWIRL) 1.45f else 1.15f
    /** Lama pengambilan sampai kartunya diam di tengah. */
    fun takeTime(t: Take): Float = goEnd(t) + .10f + if (t == Take.SCAN) SCAN_S else 0f

    /** Cara mengocok satu kali. */
    enum class Mix {
        /** Dibelah dua ke kiri dan kanan. */ SPLIT,
        /** Dibelah dua, satu naik dan satu turun. */ CROSS,
        /** Satu kartu keluar lalu diselipkan di tempat lain. */ SINGLE,
        /** Dirapatkan jadi satu tumpukan lalu dikembangkan lagi. */ STACK,
    }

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

    /**
     * Letak kartu di tengah satu kocokan. [side] -1 kiri / 1 kanan, [i] = urutannya di belahan itu, [alone] = ia satu-satunya di sana, [tilt] = arah miringnya (1 atau -1). Kedua belahan
     * tidak bersentuhan, jadi urutan depan-belakangnya bisa berganti tanpa terlihat meloncat.
     */
    fun half(mix: Mix, side: Int, i: Int, alone: Boolean, tilt: Int, z: Float): Pose = when (mix) {
        Mix.SPLIT -> Pose(side * 78f + (i - 1) * 5f, side * 7f * tilt - i * 3f, z, side * 5f * tilt + (i - 1) * 2f, .80f, 0f, 0f)
        Mix.CROSS -> Pose(side * 82f + (i - 1) * 5f, side * 24f * tilt - i * 2f, z, side * -4f * tilt + (i - 1) * 1.5f, .80f, 0f, 0f)
        Mix.SINGLE -> if (alone) Pose(side * 100f, -14f * tilt, z, side * 12f * tilt, .80f, 0f, 0f) else Pose(side * 48f + (i - 1) * 5f, 6f - i * 2f, z, side * 2f + (i - 1) * 2f, .80f, 0f, 0f)
        Mix.STACK -> Pose((i - 3) * 3f, 4f - i * 3f, z, (i - 3) * -1.5f * tilt, .88f, 0f, 0f)
    }

    /** Mengocok, mulai dari tempat diamnya ([home]): [open] = kartu tengahnya sedang terbuka (sisa gacha sebelumnya), [stop] = kocokan terakhir. */
    fun shuffle(deck: GachaDeck, id: Int, home: Int, s: Float, open: Boolean, stop: Int): Pose {
        if (s < GATHER) return mix(rest(home, if (home == MID && !open) 0f else 180f), fan(deck.slot(0, id)), soft(part(s, 0f, GATHER)))
        val x = ((s - GATHER) / STEP).coerceAtMost(stop.toFloat()); val n = floor(x).toInt(); val p = x - n
        val from = fan(deck.slot(n, id))
        if (p == 0f) return from
        val to = fan(deck.slot(n + 1, id)); val pile = deck.pile(n, id)
        val mid = half(deck.mix(n), if (pile < 0) -1 else 1, abs(pile) - 1, deck.alone(n, id), deck.tilt(n), if (p < .5f) from.z else to.z)
        return (if (p < .5f) mix(from, mid, soft(p * 2f)) else mix(mid, to, soft(p * 2f - 1f))).let { Pose(it.x, it.y, mid.z, it.rot, it.scale, 0f, 0f) }
    }

    /**
     * Pengambilan dengan cara [take], arah putar dan arah memilihnya [dir] (1 atau -1): kartu yang menutupi kartu terpilih ([hero] = tempatnya di kipas) menepi membuka celah, kartunya keluar dari
     * tumpukan, lalu maju ke tengah dan yang lain mengecil ke belakang.
     */
    fun pick(from: Int, to: Int, hero: Int, take: Take, time: Float, dir: Int = 1): Pose {
        val a = fan(from)
        // giliran terangkat: dari satu ujung ke ujung lain, lalu kembali dan berhenti di kartu terpilih
        if (take == Take.SCAN && time < SCAN_S) {
            val d = (8f - if (dir > 0) hero else 4 - hero) * soft(time / SCAN_S); val far = if (d <= 4f) d else 8f - d; val at = if (dir > 0) far else 4f - far
            return Pose(a.x, a.y - HOP * soft(part(time, 0f, .35f)) * (1f - abs(at - from)).coerceAtLeast(0f), a.z, a.rot, a.scale, 0f, 0f)
        }
        val q = if (take == Take.SCAN) time - SCAN_S else time; val hop = if (take == Take.SCAN) HOP else 0f
        val lift = soft(part(q, 0f, .48f)); val go = soft(part(q, .50f, goEnd(take)))
        if (from != hero) {
            val aside = if (from > hero) 64f else 0f; val push = if (take == Take.DOWN) -8f else if (take == Take.SIDE) 0f else 8f
            val near = hop * (1f - abs(hero - from)).coerceAtLeast(0f)
            return mix(a, rest(to, 0f), go).let { Pose(it.x + aside * lift * (1f - go), it.y - near + push * lift * (1f - go), it.z, it.rot, it.scale, 0f, it.dim) }
        }
        val last = hero == CARDS - 1; val side = if (last) 1f else -1f
        val x = when { take == Take.SIDE -> side * if (hero == 0) 36f else 60f; last -> 12f; else -> -30f }
        val y = when (take) { Take.DOWN -> 50f; Take.SIDE -> 4f; else -> -54f }
        val lean = if (take == Take.SIDE) side * 9f else 0f
        return Pose(
            mix(a.x + x * lift, 0f, go), mix(a.y - hop + (y + hop) * lift, 0f, go), if (go > 0f) 6f else a.z,
            mix(a.rot + (lean - a.rot) * lift, if (take == Take.TWIRL) 360f * dir else 0f, go), mix(a.scale + .05f * lift, 1f, go) + .06f * sin(PI.toFloat() * go), 0f, 0f,
        )
    }
    private const val HOP = 16f

    /** Terbuka: kartu tengah berbalik ke arah [flip] (1 kanan, -1 kiri) dan meletup, lalu yang lain ikut membuka sampulnya bergantian. */
    fun reveal(slot: Int, r: Float, t: Float, flip: Float = 1f): Pose {
        if (slot == MID) return Pose(0f, 0f, 6f, 0f, popScale(r), flip(r) * flip, 0f)
        val o = rest(slot, 180f * soft(part(r, 1.35f + slot * .12f, 1.95f + slot * .12f))); val k = spreadPop(r)
        return Pose(o.x * k, o.y + 3f * idleFloat(t + slot * 1.3f) * part(r, 1f, 3f), o.z, o.rot * k, o.scale, o.turn, o.dim)
    }
}

/**
 * Urutan kocokan lima kartu. Tiap kocokan memakai cara yang berbeda dari sebelumnya ([GachaMotion.Mix]); urutan di dalam satu belahan tetap, dan yang
 * berselang-seling hanya antarbelahan. [start] = tempat tiap kartu saat mulai. Dibuat sesuai kebutuhan, karena lama mengocok mengikuti lama mengambil datanya.
 */
class GachaDeck(start: IntArray, private val roll: (Int) -> Int) {
    private val steps = arrayListOf(start.copyOf())
    private val piles = ArrayList<IntArray>()
    private val mixes = ArrayList<GachaMotion.Mix>()
    private val tilts = ArrayList<Int>()

    private fun grow(n: Int) {
        while (steps.size <= n) {
            val now = steps.last(); val order = now.indices.sortedBy { now[it] }; val pile = IntArray(now.size)
            // tumpukan rapat tidak mengubah urutan, jadi tidak pernah jadi pembuka
            val mix = GachaMotion.Mix.entries.filter { it != mixes.lastOrNull() && (mixes.isNotEmpty() || it != GachaMotion.Mix.STACK) }.let { it[roll(it.size)] }
            var next = order
            if (mix == GachaMotion.Mix.STACK) order.forEachIndexed { i, id -> pile[id] = i + 1 }
            else while (next == order) {
                val out = if (mix == GachaMotion.Mix.SINGLE) order.size - 1 else 3 - roll(2)          // kartu yang tidak ikut belahan ini
                val some = order.toMutableList().also { l -> repeat(out) { l.removeAt(roll(l.size)) } }
                val left = if (roll(2) == 0) some else order - some.toSet(); val right = order - left.toSet()
                left.forEachIndexed { i, id -> pile[id] = -(i + 1) }; right.forEachIndexed { i, id -> pile[id] = i + 1 }
                val a = left.toMutableList(); val b = right.toMutableList()
                next = List(order.size) { if (b.isEmpty() || a.isNotEmpty() && roll(2) == 0) a.removeAt(0) else b.removeAt(0) }
            }
            steps += IntArray(now.size).also { s -> next.forEachIndexed { i, id -> s[id] = i } }; piles += pile; mixes += mix; tilts += if (roll(2) == 0) 1 else -1
        }
    }
    fun slot(n: Int, id: Int): Int { grow(n); return steps[n][id] }
    /** Belahan kartu pada kocokan ke-[n]: negatif = kiri, positif = kanan; besarnya = urutan di belahan itu mulai 1. */
    fun pile(n: Int, id: Int): Int { grow(n + 1); return piles[n][id] }
    fun alone(n: Int, id: Int): Boolean { val p = pile(n, id); return piles[n].count { it * p > 0 } == 1 }
    fun mix(n: Int): GachaMotion.Mix { grow(n + 1); return mixes[n] }
    fun tilt(n: Int): Int { grow(n + 1); return tilts[n] }
    fun slots(n: Int): IntArray { grow(n); return steps[n].copyOf() }

    /** Kocokan pertama sejak [n] yang kartu [id]-nya tidak di tengah, jadi yang terambil selalu dari samping. Letak [last] (pengambilan sebelumnya) juga dihindari bila cukup menunggu dua kocokan. */
    fun side(n: Int, id: Int, last: Int = -1): Int {
        (n..n + 2).firstOrNull { slot(it, id) != GachaMotion.MID && slot(it, id) != last }?.let { return it }
        var k = n; while (slot(k, id) == GachaMotion.MID) k++; return k
    }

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
