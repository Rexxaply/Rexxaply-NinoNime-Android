package com.ninonime.app.data

import kotlin.math.abs

/**
 * Pembuat kode QR untuk tautan pendek (murni, uji `QrCodeTest`). Koreksi tertinggi (H) supaya logo kecil di tengahnya aman; paling panjang 58 huruf.
 * [dark] (x, y) = kotak itu gelap.
 */
class QrCode private constructor(val size: Int, private val on: BooleanArray) {
    fun dark(x: Int, y: Int) = on[y * size + x]

    companion object {
        /** Tiap versi: jumlah kata koreksi per blok, lalu isi tiap blok datanya. */
        private class Plan(val ec: Int, val blocks: List<Int>) { val data = blocks.sum() }
        private val PLANS = listOf(Plan(17, listOf(9)), Plan(28, listOf(16)), Plan(22, listOf(13, 13)), Plan(16, listOf(9, 9, 9, 9)), Plan(22, listOf(11, 11, 12, 12)), Plan(28, listOf(15, 15, 15, 15)))

        private val EXP = IntArray(510).also { var x = 1; for (i in 0 until 255) { it[i] = x; it[i + 255] = x; x = x shl 1; if (x > 255) x = x xor 0x11D } }
        private val LOG = IntArray(256).also { for (i in 0 until 255) it[EXP[i]] = i }

        /** Kata koreksi Reed-Solomon untuk [data]. */
        private fun correct(data: IntArray, n: Int): IntArray {
            var gen = intArrayOf(1)
            for (i in 0 until n) { val next = IntArray(gen.size + 1); for (j in gen.indices) { next[j] = next[j] xor gen[j]; if (gen[j] != 0) next[j + 1] = next[j + 1] xor EXP[LOG[gen[j]] + i] }; gen = next }
            val rest = data.copyOf(data.size + n)
            for (i in data.indices) { val f = rest[i]; if (f != 0) for (j in gen.indices) if (gen[j] != 0) rest[i + j] = rest[i + j] xor EXP[LOG[gen[j]] + LOG[f]] }
            return rest.copyOfRange(data.size, rest.size)
        }

        /** null = tulisannya kosong atau terlalu panjang. */
        fun of(text: String): QrCode? {
            val raw = text.toByteArray(Charsets.UTF_8)
            val v = PLANS.indexOfFirst { raw.size + 2 <= it.data }
            if (raw.isEmpty() || v < 0) return null
            val plan = PLANS[v]
            // mode byte (0100), panjang 8 bit, isinya, lalu empat nol
            val bits = ArrayList<Boolean>(plan.data * 8)
            fun put(x: Int, n: Int) { for (i in n - 1 downTo 0) bits += (x shr i) and 1 == 1 }
            put(4, 4); put(raw.size, 8); raw.forEach { put(it.toInt() and 255, 8) }; put(0, 4)
            val words = IntArray(plan.data) { i -> if (i * 8 < bits.size) (0 until 8).fold(0) { a, b -> a * 2 + if (bits[i * 8 + b]) 1 else 0 } else if ((i - bits.size / 8) % 2 == 0) 0xEC else 0x11 }
            var at = 0
            val data = plan.blocks.map { n -> words.copyOfRange(at, at + n).also { at += n } }
            val ecc = data.map { correct(it, plan.ec) }
            val flow = ArrayList<Int>()
            for (i in 0 until plan.blocks.max()) data.forEach { if (i < it.size) flow += it[i] }
            for (i in 0 until plan.ec) ecc.forEach { flow += it[i] }
            return (0 until 8).map { draw(v + 1, flow, it) }.minBy { it.penalty() }
        }

        private fun draw(version: Int, flow: List<Int>, mask: Int): QrCode {
            val n = 17 + version * 4; val on = BooleanArray(n * n); val fixed = BooleanArray(n * n)
            fun set(x: Int, y: Int, v: Boolean) { if (x in 0 until n && y in 0 until n) { on[y * n + x] = v; fixed[y * n + x] = true } }
            for (i in 0 until n) { set(i, 6, i % 2 == 0); set(6, i, i % 2 == 0) }
            for ((cx, cy) in listOf(3 to 3, n - 4 to 3, 3 to n - 4)) for (dy in -4..4) for (dx in -4..4) { val r = maxOf(abs(dx), abs(dy)); set(cx + dx, cy + dy, r != 2 && r != 4) }
            if (version > 1) for (dy in -2..2) for (dx in -2..2) set(n - 7 + dx, n - 7 + dy, maxOf(abs(dx), abs(dy)) != 1)
            // keterangan format: koreksi H (10) dan nomor pola
            val info = (2 shl 3) or mask; var rem = info
            repeat(10) { rem = (rem shl 1) xor ((rem shr 9) * 0x537) }
            val f = ((info shl 10) or rem) xor 0x5412
            fun bit(i: Int) = (f shr i) and 1 == 1
            for (i in 0..5) set(8, i, bit(i)); set(8, 7, bit(6)); set(8, 8, bit(7)); set(7, 8, bit(8)); for (i in 9..14) set(14 - i, 8, bit(i))
            for (i in 0..7) set(n - 1 - i, 8, bit(i)); for (i in 8..14) set(8, n - 15 + i, bit(i)); set(8, n - 8, true)
            var k = 0; var right = n - 1
            while (right >= 1) {
                if (right == 6) right = 5
                for (s in 0 until n) for (j in 0..1) {
                    val x = right - j; val y = if (((right + 1) and 2) == 0) n - 1 - s else s
                    if (fixed[y * n + x]) continue
                    val v = k < flow.size * 8 && (flow[k shr 3] shr (7 - (k and 7))) and 1 == 1; k++
                    val flip = when (mask) { 0 -> (x + y) % 2; 1 -> y % 2; 2 -> x % 3; 3 -> (x + y) % 3; 4 -> (x / 3 + y / 2) % 2; 5 -> x * y % 2 + x * y % 3; 6 -> (x * y % 2 + x * y % 3) % 2; else -> ((x + y) % 2 + x * y % 3) % 2 } == 0
                    on[y * n + x] = v != flip
                }
                right -= 2
            }
            return QrCode(n, on)
        }
    }

    /** Makin kecil makin mudah dibaca kamera: tidak ada barisan panjang sewarna, kotak besar, atau gelap terang yang timpang. */
    private fun penalty(): Int {
        var p = 0
        for (turn in 0..1) for (a in 0 until size) {
            fun at(b: Int) = if (turn == 0) dark(b, a) else dark(a, b)
            var run = 1
            for (b in 1..size) { if (b < size && at(b) == at(b - 1)) run++ else { if (run >= 5) p += run - 2; run = 1 } }
            for (b in 0..size - 11) { val w = (0 until 11).fold(0) { s, i -> s * 2 + if (at(b + i)) 1 else 0 }; if (w == 0x5D0 || w == 0x05D) p += 40 }
        }
        for (y in 0 until size - 1) for (x in 0 until size - 1) { val c = dark(x, y); if (dark(x + 1, y) == c && dark(x, y + 1) == c && dark(x + 1, y + 1) == c) p += 3 }
        return p + abs(on.count { it } * 20 - on.size * 10) / on.size * 10
    }
}

/** Kode dari isi QR yang dipindai (domain baru, domain lama, atau tautan aplikasi); null = bukan tautan profil NinoNime. */
object ProfileLink {
    private val PATH = Regex("^(?:/ninonime/u/|u/)([0-9a-f]{12})/?(?:[?#].*)?$")
    fun code(text: String): String? {
        val t = text.trim().lowercase()
        val path = when { t.startsWith("ninonime://") -> t.removePrefix("ninonime://"); t.startsWith("https://") && OwnDomain.isSite(t.removePrefix("https://").substringBefore('/')) -> "/" + t.removePrefix("https://").substringAfter('/', ""); else -> return null }
        return PATH.find(path)?.groupValues?.get(1)
    }
}
