package com.ninonime.app.data

import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Latar Chat Publik yang bisa dipilih. [id] disimpan di pengaturan akun, jadi jangan diganti. [moves] = ada bagian yang bergerak. */
enum class ChatWall(val id: String, val title: String, val moves: Boolean) {
    DOODLE("coretan", "Coretan anime", false),
    SAKURA("sakura", "Malam sakura", true),
    LANTERN("lampion", "Festival lampion", true),
    CITY("hujan", "Kota hujan", true),
    FIREFLY("kunang", "Kunang-kunang", true),
    METEOR("bintang", "Bintang jatuh", true),
    MANGA("manga", "Halaman manga", false),
    WAVE("ombak", "Ombak Jepang", false),
    PLAIN("polos", "Polos", false);

    companion object { fun of(id: String?): ChatWall = entries.firstOrNull { it.id == id } ?: DOODLE }
}

/** Alat gambar latar chat. Semua ukuran dalam dp, warna 0xRRGGBB, [a] = keburaman 0..1. */
interface WallPen {
    /** Warna penuh dari atas ke bawah; [stops] = (letak 0..1, warna), [slant] = kemiringan ke kanan terhadap lebarnya. */
    fun sky(stops: List<Pair<Float, Int>>, slant: Float = 0f)
    /** Cahaya bulat yang memudar ke tepinya. */
    fun glow(x: Float, y: Float, r: Float, color: Int, a: Float)
    fun dot(x: Float, y: Float, r: Float, color: Int, a: Float)
    fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float)
    fun line(x1: Float, y1: Float, x2: Float, y2: Float, width: Float, color: Int, a: Float)
    fun box(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float)
    /** Bidang dari titik-titik [p] (x, y bergantian). [smooth] = tepinya melengkung halus. */
    fun area(p: FloatArray, color: Int, a: Float, smooth: Boolean = false)
    /** Gambar garis 24 x 24 ([d] = data path) berpusat di (x, y). [stroke] = tebal garis dalam dp, 0 = diisi. */
    fun art(d: String, x: Float, y: Float, turn: Float, scale: Float, color: Int, a: Float, stroke: Float = 0f)
}

/**
 * Isi tiap latar chat (murni, diuji jvm-tests). [back] digambar sekali lalu disimpan, [front] digambar ulang selama bergerak dengan `t` = detik.
 * Semuanya redup dan pelan supaya nama, jam, dan pesan tetap mudah dibaca.
 */
object ChatWallArt {
    /** Angka acak tetap 0..1 untuk benda ke-[i]; [k] = sifat yang mana. */
    private fun rnd(i: Int, k: Int): Float { val v = sin(i * 12.9898 + k * 78.233 + 4.1) * 43758.5453; return (v - floor(v)).toFloat() }
    private fun mod(x: Float, n: Float): Float { val r = x % n; return if (r < 0f) r + n else r }
    private fun wave(t: Float, period: Float, shift: Float = 0f) = sin(2.0 * PI * (t / period + shift)).toFloat()
    private fun mix(a: Int, b: Int, k: Float): Int {
        fun part(s: Int): Int { val x = (a shr s) and 255; val y = (b shr s) and 255; return (x + ((y - x) * k).toInt()) shl s }
        return part(16) or part(8) or part(0)
    }

    fun back(w: ChatWall, p: WallPen, width: Float, height: Float) = when (w) {
        ChatWall.DOODLE -> doodle(p, width, height)
        ChatWall.SAKURA -> sakura(p, width, height)
        ChatWall.LANTERN -> river(p, width, height)
        ChatWall.CITY -> city(p, width, height)
        ChatWall.FIREFLY -> forest(p, width, height)
        ChatWall.METEOR -> galaxy(p, width, height)
        ChatWall.MANGA -> manga(p, width, height)
        ChatWall.WAVE -> waves(p, width, height)
        ChatWall.PLAIN -> p.sky(listOf(0f to 0x0B1018, 1f to 0x0B1018))
    }

    fun front(w: ChatWall, p: WallPen, width: Float, height: Float, t: Float) = when (w) {
        ChatWall.SAKURA -> petals(p, width, height, t)
        ChatWall.LANTERN -> lanterns(p, width, height, t)
        ChatWall.CITY -> rain(p, width, height, t)
        ChatWall.FIREFLY -> fireflies(p, width, height, t)
        ChatWall.METEOR -> meteors(p, width, height, t)
        else -> Unit
    }

    // ---------------------------------------------------------------- Buatan sendiri
    /** Warna [c] yang cukup gelap supaya nama dan jam berwarna terang tetap terbaca di atasnya. */
    internal fun calm(c: Int): Int {
        val l = (.2126f * ((c shr 16) and 255) + .7152f * ((c shr 8) and 255) + .0722f * (c and 255)) / 255f
        return if (l <= CALM) c and 0xFFFFFF else mix(0, c, CALM / l)
    }
    private const val CALM = .24f

    fun back(o: OwnWall, p: WallPen, w: Float, h: Float) {
        val a = calm(o.a); val b = calm(o.b)
        p.sky(listOf(0f to a, 1f to b), if (o.slant) .9f else 0f)
        /** Tinta polanya: warna latar di situ, diterangkan. */
        fun ink(y: Float) = mix(mix(a, b, (y / h).coerceIn(0f, 1f)), 0xFFFFFF, .62f)
        when (o.pattern) {
            WallPattern.NONE -> Unit
            WallPattern.DOODLE -> { val c = 64f; for (y in 0..(h / c).toInt() + 2) for (x in 0..(w / c).toInt() + 2) { val i = y * 31 + x; val cy = y * c - 10f + (rnd(i, 2) - .5f) * 12f; p.art(DOODLES[(x * 4 + y * 6) % DOODLES.size], x * c - (if (y % 2 == 1) 0f else c / 2) + (rnd(i, 1) - .5f) * 12f, cy, (rnd(i, 3) - .5f) * 48f, 1.15f + rnd(i, 4) * .35f, ink(cy), .22f, 1.55f) } }
            WallPattern.WAVE -> { val r = 36f; for (j in 0..(h / (r / 2)).toInt() + 3) { val y = j * r / 2; val base = mix(a, b, (y / h).coerceIn(0f, 1f)); for (i in 0..(w / (r * 2)).toInt() + 1) { val x = i * r * 2 + if (j % 2 == 1) r else 0f; p.dot(x, y, r, base, 1f); for (q in 0..3) p.ring(x, y, r - 1f - q * 8.5f, 1.3f, ink(y), .24f - q * .02f) } } }
            WallPattern.DOTS -> { val st = maxOf(12f, sqrt(w * h) / 52f); for (j in 0..(h / st * 2).toInt()) for (i in 0..(w / st).toInt() + 1) { val y = j * st / 2; val k = .25f + .75f * y / h; p.dot(i * st + if (j % 2 == 1) st / 2 else 0f, y, st * .26f * k, ink(y), .24f) } }
            WallPattern.HEART -> { val c = 58f; for (y in 0..(h / c).toInt() + 1) for (x in 0..(w / c).toInt() + 1) { val i = y * 37 + x; val cy = y * c + (rnd(i, 231) - .5f) * 14f; p.art(HEART, x * c + (if (y % 2 == 1) c / 2 else 0f) + (rnd(i, 232) - .5f) * 14f, cy, (rnd(i, 233) - .5f) * 50f, .55f + rnd(i, 234) * .7f, ink(cy), .10f + .14f * rnd(i, 235)) } }
            WallPattern.STAR -> for (i in 0 until (w * h / 1_700f).toInt().coerceAtMost(420)) { val x = rnd(i, 241) * w; val y = rnd(i, 242) * h; if (i % 7 == 0) p.art(SPARK, x, y, 0f, .28f + .34f * rnd(i, 243), ink(y), .55f) else p.dot(x, y, .6f + .9f * rnd(i, 244), ink(y), .20f + .5f * rnd(i, 245)) }
            WallPattern.STRIPE -> { val st = 46f; var x = -h; while (x < w + st) { p.area(floatArrayOf(x, h, x + st / 2, h, x + st / 2 + h, 0f, x + h, 0f), 0xFFFFFF, .045f); x += st } }
            WallPattern.GRID -> { val st = 34f; var x = st / 2; while (x < w) { p.line(x, 0f, x, h, .8f, 0xFFFFFF, .075f); x += st }; var y = st / 2; while (y < h) { p.line(0f, y, w, y, .8f, 0xFFFFFF, .075f); y += st } }
        }
    }
    private const val HEART = "M12 20.500C5 15.500 2.500 12 2.500 8.400A4.900 4.900 0 0 1 12 6.700a4.900 4.900 0 0 1 9.500 1.700c0 3.600-2.500 7.100-9.500 12.100z"
    private const val SPARK = "M12 2c.9 6 3.100 9.100 10 10-6.900.9-9.100 4-10 10-.9-6-3.100-9.100-10-10 6.900-.9 9.100-4 10-10z"

    fun front(m: WallMotion, p: WallPen, w: Float, h: Float, t: Float) = when (m) {
        WallMotion.NONE -> Unit
        WallMotion.PETAL -> petals(p, w, h, t)
        WallMotion.RAIN -> drops(p, w, h, t)
        WallMotion.FIREFLY -> fireflies(p, w, h, t)
        WallMotion.METEOR -> meteors(p, w, h, t)
        WallMotion.SNOW -> for (i in 0 until 54) { val s = .5f + rnd(i, 251); val road = h + 30f; p.dot(mod(rnd(i, 252) * (w + 40f) + wave(t, 7f + rnd(i, 253) * 5f, rnd(i, 254)) * 16f, w + 40f) - 20f, mod(rnd(i, 255) * road + t * (12f + 20f * s), road) - 15f, 1f + 1.5f * s, 0xFFFFFF, .16f + .30f * s / 1.5f) }
    }

    // ---------------------------------------------------------------- Coretan anime
    private const val TORII = "M3 4.800c6 1.500 12 1.500 18 0M5 9.500h14M7.500 6.200V20M16.500 6.200V20M12 6.300v3.200"
    private const val PETAL = "M12 19C6.500 14.500 7 8.500 10.200 4.500L12 6.700 13.800 4.500C17 8.500 17.500 14.500 12 19z"
    private val FLOWER = "M12 11.2C9.6 9.3 9.6 5.6 11.1 3.6L12 4.7 12.9 3.6C14.4 5.6 14.4 9.3 12 11.2z" +
        "M12.8 11.8C13.8 8.9 17.3 7.7 19.7 8.6L18.9 9.7 20.2 10.200C18.8 12.300 15.300 13.400 12.800 11.800z" +
        "M12.500 12.700C15.500 12.700 17.700 15.700 17.600 18.200L16.300 17.800 16.200 19.200C13.800 18.500 11.600 15.500 12.500 12.700z" +
        "M11.500 12.700C12.400 15.500 10.200 18.500 7.800 19.200L7.700 17.800 6.400 18.200C6.300 15.700 8.500 12.700 11.500 12.700z" +
        "M11.200 11.800C8.700 13.400 5.200 12.300 3.800 10.200L5.100 9.700 4.300 8.600C6.700 7.700 10.200 8.900 11.200 11.800z"
    internal val DOODLES = listOf(
        "M12 3.500c1.300 0 2.200.8 2.900 2l5.300 9.600c1.300 2.400.2 4.900-2.600 4.900H6.400c-2.800 0-3.900-2.500-2.600-4.900L9.100 5.500c.7-1.200 1.600-2 2.900-2zM8.500 20v-5.200h7V20",                       // onigiri
        TORII,
        "M3 11.500h18c0 4.300-2.800 7-6 8H9c-3.200-1-6-3.700-6-8zM13.500 11.500l5-8M16.800 11.500l4-6.500M7 8.500c-1.200-1.500 1.200-2 0-3.800",                                     // ramen
        "M5 18.800C3.400 15.500 3.500 9 4.500 4.500l4 3c2-.7 5-.7 7 0l4-3c1 4.500 1.100 11-.5 14.300-3.500 2.300-10.500 2.300-14 0zM8.800 12.500v1.200M15.200 12.500v1.200M10.500 16.200c.7.8 1.500.7 1.500-.2 0 .9.800 1 1.500.2",      // kucing
        FLOWER,
        "M5 4.500h14a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2h-7l-4.500 4v-4H5a2 2 0 0 1-2-2v-8a2 2 0 0 1 2-2zM8 10.500h.01M12 10.500h.01M16 10.500h.01",                     // chat
        "M5 7.500h14a1.500 1.500 0 0 1 1.500 1.500v9a1.500 1.500 0 0 1-1.500 1.500H5A1.500 1.500 0 0 1 3.500 18V9A1.500 1.500 0 0 1 5 7.500zM8.500 3.500l3.500 4 3.500-4M10.500 11v5l4-2.500z",    // tv
        "M12 7c-2-1.500-4.800-2-8.500-2v13c3.700 0 6.500.5 8.500 2 2-1.500 4.800-2 8.500-2V5c-3.700 0-6.500.5-8.500 2zM12 7v13",                                          // buku
        "M12 3.500l2.500 5.600 6 .6-4.500 4 1.300 6L12 16.600l-5.300 3.100 1.300-6-4.500-4 6-.6z",                                                                  // bintang
        "M19.500 14.500A8.500 8.500 0 1 1 10 4a7 7 0 0 0 9.500 10.500z",                                                                                         // bulan
        "M4 20L20 4M9.200 17.800a3 3 0 1 1-3-3M13.500 13.500a3 3 0 1 1-4-4M17.800 9.200a3 3 0 1 1-4-4",                                                        // dango
        "M9.500 4h5M12 2.500V4M8 6.500h8c2 1.500 3 3.300 3 5.500s-1 4-3 5.500H8C6 16 5 14.200 5 12s1-4 3-5.500zM5.500 10h13M5.500 14h13M12 17.500V21",               // lampion
        "M12 4c.8 4.800 3.200 7.200 8 8-4.800.8-7.200 3.200-8 8-.8-4.800-3.200-7.200-8-8 4.800-.8 7.200-3.200 8-8z",                                               // kilau
    )

    private fun doodle(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x121B31, .55f to 0x10162A, 1f to 0x1D1428), .5f)
        val c = 64f; val cols = (w / c).toInt() + 2; val rows = (h / c).toInt() + 2
        for (y in 0..rows) for (x in 0..cols) {
            // langkah 4 dan 6 dari 13 gambar: yang bersebelahan tidak pernah sama
            val i = y * 31 + x; val cx = x * c - (if (y % 2 == 1) 0f else c / 2) + (rnd(i, 1) - .5f) * 12f; val cy = y * c - 10f + (rnd(i, 2) - .5f) * 12f
            p.art(DOODLES[(x * 4 + y * 6) % DOODLES.size], cx, cy, (rnd(i, 3) - .5f) * 48f, 1.15f + rnd(i, 4) * .35f, INK, .13f, 1.55f)
            p.dot(cx + c / 2, cy + (rnd(i, 5) - .5f) * 16f, 1.3f, INK, .13f)
        }
    }
    private const val INK = 0xA9BCF0

    // ---------------------------------------------------------------- Malam sakura
    private fun hill(w: Float, y: Float, tall: Float, seed: Int, h: Float): FloatArray {
        val n = 6; val l = ArrayList<Float>(); l += -60f; l += h + 60f; l += -60f; l += y - tall * rnd(seed, 0)
        for (i in 0..n) { l += w * i / n; l += y - tall * rnd(seed, i) }
        l += w + 60f; l += y - tall * rnd(seed, n); l += w + 60f; l += h + 60f
        return l.toFloatArray()
    }
    private fun stars(p: WallPen, w: Float, h: Float, n: Int, seed: Int, low: Float, a: Float) {
        for (i in 0 until n) { val y = rnd(i, seed) * low; p.dot(rnd(i, seed + 1) * w, y * h, .5f + rnd(i, seed + 2) * .8f, 0xFFFFFF, a * (.3f + .7f * rnd(i, seed + 3)) * (1f - y / low * .7f)) }
    }

    private fun sakura(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x0C1226, .5f to 0x1A1A3C, .82f to 0x35203F, 1f to 0x43233B))
        stars(p, w, h, 80, 10, .62f, .5f)
        val mx = w * .2f; val my = h * .17f
        p.glow(mx, my, 100f, 0xFFE3C2, .26f); p.dot(mx, my, 33f, 0xFFE9D2, .40f); p.dot(mx - 10f, my - 7f, 6f, 0x1A1A3C, .10f); p.dot(mx + 11f, my + 9f, 8f, 0x1A1A3C, .10f); p.dot(mx + 6f, my - 14f, 4f, 0x1A1A3C, .08f)
        p.area(hill(w, h - 128f, 70f, 3, h), 0x2A1C40, 1f, smooth = true); p.area(hill(w, h - 80f, 44f, 5, h), 0x1E1632, 1f, smooth = true)
        val x = w * .70f; val y = h - 176f; val ink = 0x150F26
        p.area(floatArrayOf(x - 62f, y, x - 30f, y + 6f, x + 30f, y + 6f, x + 62f, y, x + 58f, y + 14f, x + 30f, y + 18f, x - 30f, y + 18f, x - 58f, y + 14f), ink, 1f)
        p.box(x - 48f, y + 30f, 96f, 7f, ink, 1f); p.box(x - 39f, y + 12f, 9f, 150f, ink, 1f); p.box(x + 30f, y + 12f, 9f, 150f, ink, 1f); p.box(x - 4f, y + 14f, 8f, 18f, ink, 1f)
        p.area(hill(w, h - 28f, 26f, 8, h), 0x130E22, 1f, smooth = true)
    }

    private fun petals(p: WallPen, w: Float, h: Float, t: Float) {
        for (i in 0 until 8) { val k = wave(t, 3f + rnd(i, 41) * 3f, rnd(i, 42)).coerceAtLeast(0f); val x = rnd(i, 43) * w; val y = rnd(i, 44) * h * .4f; p.glow(x, y, 7f, 0xFFFFFF, .35f * k); p.dot(x, y, 1.1f, 0xFFFFFF, .8f * k) }
        for (i in 0 until 26) {
            val s = .55f + rnd(i, 21) * .7f; val fall = 10f + s * 22f
            val y = mod(rnd(i, 22) * (h + 60f) + t * fall, h + 60f) - 30f
            val x = mod(rnd(i, 23) * (w + 60f) + t * (4f + s * 7f), w + 60f) - 30f + wave(t, 5f + rnd(i, 24) * 3f, rnd(i, 25)) * 13f
            p.art(PETAL, x, y, rnd(i, 26) * 360f + t * (12f + rnd(i, 27) * 22f) * (if (i % 2 == 0) 1 else -1), s * (.86f + .14f * wave(t, 3.4f, rnd(i, 28))), 0xFF9DBB, .12f + s * .22f)
        }
    }

    // ---------------------------------------------------------------- Festival lampion
    private fun river(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x0B1026, .45f to 0x1B1538, .74f to 0x3B1D36, .85f to 0x4A2730, .86f to 0x1D1220, 1f to 0x0F0C1A))
        stars(p, w, h, 60, 50, .55f, .4f)
        val shore = h * .855f
        p.glow(w * .5f, shore, w * .62f, 0xFF9A4D, .16f)
        // atap kuil bertingkat dan rumah di tepi sungai
        val ink = 0x170E1C
        fun roof(x: Float, y: Float, r: Float) = p.area(floatArrayOf(x - r, y, x - r * .55f, y - r * .20f, x - r * .20f, y - r * .42f, x + r * .20f, y - r * .42f, x + r * .55f, y - r * .20f, x + r, y, x + r * .9f, y + 4f, x - r * .9f, y + 4f), ink, 1f)
        val px = w * .24f
        for (k in 0 until 4) { val y = shore - 22f - k * 25f; val r = 47f - k * 7.500f; p.box(px - r * .52f, y, r * 1.04f, 24f, ink, 1f); roof(px, y, r); for (q in -1..1) p.box(px + q * r * .30f - 2.5f, y + 8f, 5f, 8f, 0xFFC069, .42f) }
        p.box(px - 1.2f, shore - 142f, 2.4f, 28f, ink, 1f)
        var x = w * .42f; var i = 0
        while (x < w + 20f) { val r = 24f + rnd(i, 61) * 15f; val y = shore - 17f - rnd(i, 62) * 13f; p.box(x - r * .75f, y, r * 1.5f, shore - y, ink, 1f); roof(x, y, r); p.box(x - 7f, y + 6f, 5f, 6f, 0xFFC069, .38f); p.box(x + 3f, y + 6f, 5f, 6f, 0xFFC069, .30f); x += r * 1.55f; i++ }
        p.box(0f, shore, w, 1.500f, 0xFFB46A, .22f)
    }

    private fun lanterns(p: WallPen, w: Float, h: Float, t: Float) {
        val shore = h * .855f
        // pantulan cahaya di air
        for (i in 0 until 22) {
            val y = shore + 6f + (h - shore - 8f) * rnd(i, 71); val len = 12f + rnd(i, 72) * 40f; val x = rnd(i, 73) * w + wave(t, 6f, rnd(i, 74)) * 6f
            p.line(x - len / 2, y, x + len / 2, y, 1.4f, 0xFFB46A, .05f + .13f * (.5f + .5f * wave(t, 2.6f + rnd(i, 75) * 2f, rnd(i, 76))))
        }
        for (i in 0 until 15) {
            val s = .42f + (i / 14f).pow(1.5f) * .85f                                            // yang belakangan lebih dekat dan lebih besar
            val road = shore + 40f; val y = road - mod(rnd(i, 81) * road + t * (5f + s * 8f), road + 40f)
            val x = (i * .382f + rnd(i, 82) * .15f) % 1f * w + wave(t, 9f + rnd(i, 83) * 5f, rnd(i, 84)) * 10f
            val far = (((shore - y) / 70f).coerceIn(0f, 1f)) * ((y + 60f) / 90f).coerceIn(0f, 1f); val lit = (.86f + .14f * wave(t, 1.9f + rnd(i, 85), rnd(i, 86))) * far
            p.glow(x, y, 34f * s, 0xFF9A3D, .34f * lit)
            val a = 9.500f * s; val b = 13f * s; val lean = wave(t, 7f, rnd(i, 87)) * 1.6f * s
            p.area(floatArrayOf(x - a * .72f + lean, y - b, x + a * .72f + lean, y - b, x + a, y + b * .55f, x + a * .62f, y + b, x - a * .62f, y + b, x - a, y + b * .55f), 0xE8813A, .55f * lit)
            p.area(floatArrayOf(x - a * .38f, y - b * .1f, x + a * .38f, y - b * .1f, x + a * .5f, y + b * .92f, x - a * .5f, y + b * .92f), 0xFFD98A, .55f * lit)
        }
    }

    // ---------------------------------------------------------------- Kota hujan
    private fun city(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x0A0F1E, .5f to 0x131A35, .85f to 0x2A1E49, 1f to 0x1A1430))
        p.glow(w * .72f, h * .74f, w * .8f, 0xB04BD8, .15f); p.glow(w * .15f, h * .82f, w * .7f, 0x2FA8D8, .13f)
        val ink = listOf(0x1B1E3E, 0x141631, 0x0C0E20); val tall = listOf(.34f, .25f, .13f)
        for (row in 0..2) {
            var x = -12f - row * 9f; var i = 0
            while (x < w + 10f) {
                val bw = 34f + rnd(i, 90 + row) * 34f; val bh = h * tall[row] * (.55f + .45f * rnd(i, 95 + row)); val top = h - bh
                p.box(x, top, bw - 2f, bh + 4f, ink[row], 1f)
                if (i % 3 == 1) p.box(x + bw * .45f, top - 15f, 1.6f, 16f, ink[row], 1f)
                if (row < 2) {
                    val cw = 8f; val n = ((bw - 12f) / cw).toInt()
                    for (r in 0 until (bh / 13f).toInt()) for (c in 0 until n) { val k = rnd(i * 97 + r * 13 + c, 100 + row); if (k > .70f) p.box(x + 6f + c * cw, top + 8f + r * 13f, 4f, 6f, if (k > .93f) 0x7FD8FF else 0xFFCF87, if (row == 0) .16f else .30f) }
                }
                x += bw; i++
            }
        }
    }

    private fun rain(p: WallPen, w: Float, h: Float, t: Float) {
        // papan neon tegak; yang ketiga sesekali berkedip
        val signs = listOf(Triple(.16f, .20f, 0xFF4F8B), Triple(.55f, .15f, 0x46D7FF), Triple(.86f, .22f, 0xFFB13D))
        signs.forEachIndexed { i, (fx, fy, c) ->
            val x = w * fx; val y = h * (1f - fy); val blink = if (i == 2 && mod(t, 7f) in 5.6f..6.3f && mod(t, .24f) < .10f) .25f else 1f
            val k = (.86f + .14f * wave(t, 2.7f + i, i * .3f)) * blink
            p.glow(x, y + 24f, 58f, c, .24f * k); p.box(x - 7f, y, 14f, 49f, 0x0C0E20, .85f)
            for (q in 0..3) p.box(x - 3.500f, y + 5f + q * 10.500f, 7f, 6.500f, c, (if (q % 2 == 0) .62f else .44f) * k)
        }
        drops(p, w, h, t)
        // percikan kecil di jalan
        for (i in 0 until 10) { val k = mod(t / (.7f + rnd(i, 121) * .5f) + rnd(i, 122), 1f); p.ring(rnd(i, 123) * w, h - 4f - rnd(i, 124) * 16f, 1f + k * 7f, .8f, 0xBFD4FF, .20f * (1f - k)) }
    }

    private fun drops(p: WallPen, w: Float, h: Float, t: Float) {
        for (i in 0 until 76) {
            val near = rnd(i, 111); val v = 300f + near * 330f; val len = 9f + near * 17f; val road = h + 60f
            val y = mod(rnd(i, 112) * road + t * v, road) - 30f; val x = mod(rnd(i, 113) * (w + 90f) - (y + 30f) * .16f, w + 90f) - 30f
            p.line(x, y, x - len * .16f, y + len, .7f + near * .6f, 0xBFD4FF, .09f + near * .17f)
        }
    }

    // ---------------------------------------------------------------- Kunang-kunang
    private fun forest(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x0A1A26, .45f to 0x0C2228, .8f to 0x0B1E1E, 1f to 0x071312))
        p.glow(w * .62f, h * .20f, w * .75f, 0x8FE3D0, .15f); stars(p, w, h, 34, 130, .4f, .35f)
        // pohon jauh, dekat, lalu rumput
        for (i in 0 until 9) { val x = w * (i + rnd(i, 131) * .8f) / 9f; val s = 3f + rnd(i, 132) * 5f; p.area(floatArrayOf(x - s * .6f, -10f, x + s * .6f, -10f, x + s, h, x - s, h), 0x0D2A2C, .75f) }
        fun trunk(x: Float, s: Float, side: Int) {
            p.area(floatArrayOf(x - s * .7f, -10f, x + s * .7f, -10f, x + s * .8f, h * .6f, x + s * 1.5f, h + 10f, x - s * 1.5f, h + 10f, x - s * .8f, h * .6f), 0x061110, 1f, smooth = false)
            p.area(floatArrayOf(x, h * .22f, x + side * s * 3.6f, h * .13f, x + side * s * 3.7f, h * .138f, x, h * .26f), 0x061110, 1f)
        }
        trunk(w * .035f, 17f, 1); trunk(w * .985f, 21f, -1)
        for ((x, y, r) in listOf(Triple(.0f, .0f, 74f), Triple(.17f, -.02f, 50f), Triple(.30f, -.035f, 38f), Triple(.80f, -.03f, 50f), Triple(.95f, .0f, 78f), Triple(.10f, .06f, 34f), Triple(.90f, .075f, 40f))) p.dot(w * x, h * y, r, 0x071513, .96f)
        p.area(hill(w, h - 52f, 34f, 12, h), 0x081917, 1f, smooth = true)
        val n = (w / 6f).toInt()
        for (i in 0..n) { val x = w * i / n; val tall = 16f + rnd(i, 141) * 34f; val lean = (rnd(i, 142) - .5f) * 16f; p.area(floatArrayOf(x - 2.6f, h + 2f, x + lean, h - tall, x + 2.6f, h + 2f), 0x050F0D, 1f) }
    }

    private fun fireflies(p: WallPen, w: Float, h: Float, t: Float) {
        for (i in 0 until 26) {
            val s = .5f + rnd(i, 151) * .7f
            val x = w * (.05f + .9f * rnd(i, 152)) + wave(t, 11f + rnd(i, 153) * 8f, rnd(i, 154)) * 30f + wave(t, 4.7f, rnd(i, 155)) * 7f
            val y = h * (.22f + .74f * rnd(i, 156).pow(.8f)) + wave(t, 9f + rnd(i, 157) * 7f, rnd(i, 158)) * 24f
            val lit = (.5f + .5f * wave(t, 2.8f + rnd(i, 159) * 2.6f, rnd(i, 160))).pow(2f); val c = if (i % 5 == 0) 0xFFE08A else 0xCBF27A
            p.glow(x, y, 17f * s, c, .42f * lit); p.dot(x, y, 1.7f * s, 0xF6FFD0, .14f + .72f * lit)
        }
    }

    // ---------------------------------------------------------------- Bintang jatuh
    private fun galaxy(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x080C1C, .5f to 0x0F1432, .82f to 0x1C1A47, 1f to 0x141233), .35f)
        // pita bintang miring dari kiri bawah ke kanan atas
        for (i in 0 until 9) { val k = i / 8f; p.glow(w * (k * 1.1f - .05f), h * (.80f - .72f * k), w * (.26f + rnd(i, 171) * .16f), if (i % 2 == 0) 0x6B5BE0 else 0x3C7FD8, .13f) }
        for (i in 0 until 150) { val k = rnd(i, 172); val off = (rnd(i, 173) + rnd(i, 174) - 1f) * .2f; p.dot(w * (k * 1.1f - .05f), h * (.80f - .72f * k + off), .4f + rnd(i, 175) * .7f, if (i % 6 == 0) 0xFFD9B8 else 0xE4EAFF, .12f + rnd(i, 176) * .38f) }
        stars(p, w, h, 60, 180, .8f, .45f)
        fun peak(y: Float, tall: Float, seed: Int, color: Int) { val n = 9; val l = ArrayList<Float>(); l += -10f; l += h + 10f; for (i in 0..n) { l += w * i / n; l += y - (if (i % 2 == 0) .25f else 1f) * tall * (.5f + .5f * rnd(seed, i)) }; l += w + 10f; l += h + 10f; p.area(l.toFloatArray(), color, 1f) }
        peak(h - 46f, 92f, 14, 0x12133A); peak(h - 18f, 66f, 17, 0x0B0C26)
    }

    /** Selang antar bintang jatuh (detik) dan lama satu lintasannya. */
    private const val EVERY = 3.4f
    private const val FLASH = 1.15f

    private fun meteors(p: WallPen, w: Float, h: Float, t: Float) {
        for (i in 0 until 26) { val k = (.5f + .5f * wave(t, 2.4f + rnd(i, 191) * 3.4f, rnd(i, 192))).pow(3); val x = rnd(i, 193) * w; val y = rnd(i, 194) * h * .72f; if (k > .02f) { p.glow(x, y, 8f, 0xBFD0FF, .38f * k); p.dot(x, y, 1.2f, 0xFFFFFF, .9f * k) } }
        // dua giliran yang berselang supaya kadang berdekatan
        for (lane in 0..1) {
            val at = t + lane * EVERY * .62f; val n = floor(at / EVERY).toInt(); val q = (at - n * EVERY) / FLASH
            if (q > 1f) continue
            val id = n * 2 + lane; val x0 = w * (.35f + .8f * rnd(id, 201)); val y0 = h * (.02f + .42f * rnd(id, 202)); val far = 190f + rnd(id, 203) * 110f; val go = 1f - (1f - q) * (1f - q)
            val a = sin(PI * q).toFloat().pow(.7f); val hx = x0 - far * go; val hy = y0 + far * .52f * go
            for (k in 0 until 9) { val f = k / 9f; val g = (k + 1) / 9f; val len = 96f * a; p.line(hx + len * f, hy - len * .52f * f, hx + len * g, hy - len * .52f * g, 2.1f * (1f - f), 0xDCE6FF, .72f * a * (1f - f) * (1f - f)) }
            p.glow(hx, hy, 13f, 0xBFD0FF, .7f * a); p.dot(hx, hy, 1.7f, 0xFFFFFF, a)
        }
    }

    // ---------------------------------------------------------------- Halaman manga
    private fun manga(p: WallPen, w: Float, h: Float) {
        p.sky(listOf(0f to 0x1A1020, .45f to 0x0D1322, 1f to 0x0B1C30), 1f)
        p.glow(0f, 0f, w * 1.1f, 0xE0242B, .20f); p.glow(w, h, w * 1.1f, 0x2F7BE0, .20f)
        val st = maxOf(10f, sqrt(w * h) / 62f)
        for (j in 0..(h / st * 2).toInt()) for (i in 0..(w / st).toInt() + 1) {
            val x = i * st + if (j % 2 == 1) st / 2 else 0f; val y = j * st / 2; val a = x / w + y / h
            val red = 1f - a / .62f; val blue = (a - 1.36f) / .62f; val k = maxOf(red, blue)
            if (k > .05f) p.dot(x, y, st * .34f * k.pow(.8f), if (red > blue) 0xFF7A80 else 0x7DB7FF, .12f)
        }
        for (y in listOf(.34f, .70f)) { p.line(0f, h * y + 46f, w, h * y - 46f, 1.4f, 0xFFFFFF, .10f); p.line(0f, h * y + 53f, w, h * y - 39f, 1.4f, 0xFFFFFF, .05f) }
        val rise = 92f / w
        for (i in 0 until 34) { val y = h * .52f + (rnd(i, 211) - .5f) * h * .30f; val len = 60f + rnd(i, 212) * 130f; val x = if (i % 2 == 0) 0f else w; val d = if (i % 2 == 0) len else -len; p.line(x, y, x + d, y - d * rise, .6f + rnd(i, 213) * 1.2f, 0xC9D6FF, .03f + rnd(i, 214) * .06f) }
    }

    // ---------------------------------------------------------------- Ombak Jepang
    private fun waves(p: WallPen, w: Float, h: Float) {
        val top = 0x0E1B33; val mid = 0x10303F; val low = 0x171A33
        p.sky(listOf(0f to top, .5f to mid, 1f to low))
        val r = 36f; val rows = (h / (r / 2)).toInt() + 3
        for (j in 0..rows) {
            val y = j * r / 2; val k = (y / h).coerceIn(0f, 1f); val base = if (k < .5f) mix(top, mid, k * 2) else mix(mid, low, k * 2 - 1)
            for (i in 0..(w / (r * 2)).toInt() + 1) {
                val x = i * r * 2 + if (j % 2 == 1) r else 0f; val gold = rnd(j * 41 + i, 221) > .94f
                p.dot(x, y, r, base, 1f)
                for (q in 0..3) p.ring(x, y, r - 1f - q * 8.5f, 1.3f, if (gold) 0xF2B33D else 0x8FD0E8, (if (gold) .22f else .12f) - q * .012f)
            }
        }
    }

}
