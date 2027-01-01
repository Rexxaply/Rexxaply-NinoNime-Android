package com.ninonime.app.data

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.pow
import kotlin.math.sin

/** Huruf untuk nama. [id] disimpan di server, jangan diganti. [scale] = pengali supaya semua huruf tampak sama besar. */
enum class NameFont(val id: String, val title: String, val scale: Float) {
    PLAIN("biasa", "Biasa", 1f), TEMPO("tempo", "Tempo", 1.08f), SAKURA("sakura", "Sakura", 1f), JELLY("jelly", "Jellybean", 1.16f), MODERN("modern", "Modern", 1f), MEDIEVAL("medieval", "Medieval", 1.18f),
    PIXEL("pixel", "8Bit", 1.08f), VAMPIRE("vampir", "Vampyre", 1.06f), MONKEY("monkey", "Monkey Bars", .98f), MAINFRAME("mainframe", "Mainframe", .94f), HEADBANG("headbang", "Headbang", 1.06f), JOURNAL("journal", "Journal", 1.1f),
    BOLD("tegas", "Tegas", 1.02f), COMIC("komik", "Komik", 1.16f), SWEET("manis", "Manis", 1.08f), BRUSH("santai", "Santai", .98f), MARKER("spidol", "Spidol", 1.02f), CODE("kode", "Kode", .98f), CLASSIC("klasik", "Klasik", 1.04f), POSTER("poster", "Poster", 1.22f);
}

/**
 * Efek untuk nama. [id] disimpan di server, jangan diganti. [title] memakai bahasa Inggris atas permintaan Reza. [parts] = bagian yang warnanya bisa diatur, [palette] = warna aslinya, [min] = level terendah bila
 * daftar dari server belum datang (yang berlaku `nn_name_fx` di supabase/nn-gaya-nama.sql). [special] = efek ramai. [first] = sudah bisa diwarnai sejak versi pertama.
 */
enum class NameFx(val id: String, val title: String, val moves: Boolean, val special: Boolean, val min: Int, val first: Boolean, val parts: List<String>, val palette: List<Int>) {
    PLAIN("polos", "Solid", false, false, 1, true, listOf("Huruf"), listOf(0xFFFFFF)),
    GRADIENT("gradasi", "Gradient", false, false, 1, true, listOf("Kiri", "Kanan"), listOf(0xFFD36B, 0xFF5FA8)),
    NEON("neon", "Neon", true, false, 1, true, listOf("Cahaya"), listOf(0x5BC8FF)),
    TOON("toon", "Toon", false, false, 1, false, listOf("Huruf", "Garis tepi"), listOf(0xFFD36B, 0x38270E)),
    POP("pop", "Pop", false, false, 1, true, listOf("Huruf", "Bayangan"), listOf(0xFFFFFF, 0x3DBB7E)),
    FLOW("mengalir", "Flow", true, false, 1, true, listOf("Warna 1", "Warna 2"), listOf(0x6FA8FF, 0xE58BFF)),
    SHINE("kilau", "Shine", true, false, 1, true, listOf("Kiri", "Kanan"), listOf(0xFFD36B, 0xFF9A45)),
    RAINBOW("pelangi", "Rainbow", true, false, 1, false, listOf("Warna 1", "Warna 2", "Warna 3", "Warna 4", "Warna 5"), listOf(0xFF6B70, 0xFFC04D, 0x5DD39E, 0x5BB8FF, 0xB78CFF)),
    GLITCH("glitch", "Glitch", true, true, 3, false, listOf("Huruf", "Kiri", "Kanan"), listOf(0xFFFFFF, 0x00E5FF, 0xFF1F5A)),
    SAKURA("sakura", "Sakura", true, true, 3, false, listOf("Huruf", "Kelopak", "Cahaya"), listOf(0xFF9CC2, 0xFFA9C6, 0xFF6FA5)),
    WAVE("ombak", "Wave", true, true, 5, false, listOf("Huruf", "Air"), listOf(0xD9F3FF, 0x2FA4F5)),
    ICE("beku", "Frost", true, true, 5, false, listOf("Huruf", "Es", "Cahaya"), listOf(0xFFFFFF, 0x7FD0F5, 0x4FC3FF)),
    FIRE("api", "Fire", true, true, 8, false, listOf("Inti", "Api", "Ujung"), listOf(0xFFE58A, 0xFF9A22, 0xF0401A)),
    GHOST("hantu", "Ghost", true, true, 8, false, listOf("Huruf", "Cahaya", "Asap"), listOf(0xDAD2FF, 0x8E7BFF, 0x55E0D0)),
    HOLO("hologram", "Hologram", true, true, 10, false, listOf("Warna 1", "Warna 2", "Warna 3", "Warna 4", "Warna 5"), listOf(0x7CF5FF, 0xB69CFF, 0xFF9CE6, 0xFFF3A6, 0x8CFFC9)),
    MATRIX("matrix", "Matrix", true, true, 10, false, listOf("Huruf", "Kode"), listOf(0x2BE668, 0x1FD655)),
    THUNDER("petir", "Thunder", true, true, 12, false, listOf("Huruf", "Kilat"), listOf(0x8FCEFF, 0x3AA0FF)),
    GOLD("emas", "Gold", true, true, 15, false, listOf("Logam", "Bayangan"), listOf(0xFFD25A, 0xB9770F)),
    GALAXY("galaksi", "Galaxy", true, true, 18, false, listOf("Langit", "Kabut 1", "Kabut 2", "Tepi"), listOf(0x3B1E86, 0xFF5FC8, 0x4FA8FF, 0xC9BBFF)),
    DEMON("iblis", "Demon", true, true, 20, false, listOf("Huruf", "Tetesan", "Cahaya"), listOf(0xE0142A, 0xB00D1C, 0xFF1024));

    /** Warna siap pakai: yang asli, lalu yang ronanya diputar. Terang dan gelapnya tetap, jadi efeknya masih terbaca. */
    val ready: List<List<Int>> by lazy {
        if (this == PLAIN) NameLook.COLORS.map { listOf(it) } else (0 until 8).map { k -> palette.map { c -> ColorPick.hsv(c).let { ColorPick.rgb(it.copy(h = (it.h + k * 45f) % 360f)) } } }
    }
}

/** Gaya nama satu orang. [colors] = 0xRRGGBB, satu untuk tiap [NameFx.parts]. */
data class NameLook(val font: NameFont, val fx: NameFx, val colors: List<Int>) {
    /** Warna yang tidak disebut memakai warna asli efeknya. */
    constructor(font: NameFont, fx: NameFx, vararg c: Int) : this(font, fx, fx.palette.mapIndexed { i, d -> c.getOrElse(i) { d } })

    /**
     * Bentuk yang disimpan di server: "komik:api:FFE58A:FF9A22:F0401A", 2 sampai 5 warna. Versi pertama selalu menulis dua warna walau efeknya tidak memakainya,
     * jadi efek yang dulu belum bisa diwarnai ditulis dengan tiga warna atau lebih supaya bisa dibedakan.
     */
    val code: String get() = (listOf(font.id, fx.id) + (0 until maxOf(colors.size, if (fx.first) 2 else 3)).map { "%06X".format(colors.getOrElse(it) { colors.last() } and 0xFFFFFF) }).joinToString(":")

    companion object {
        val COLORS = listOf(0xFFFFFF, 0xFFD36B, 0xFF9A45, 0xFF6B70, 0xFF5FA8, 0xE58BFF, 0xA78BFF, 0x6FA8FF, 0x5BC8FF, 0x3FE0D0, 0x6EE7A8, 0xC9F26B)
        /** Sama dengan nama biasa: titik awal di pengaturannya. */
        val START = NameLook(NameFont.PLAIN, NameFx.PLAIN)
        private val SHAPE = Regex("^([a-z]{3,10}):([a-z]{3,10})((?::[0-9A-F]{6}){2,5})$")

        /** null = nama biasa, atau gaya dari versi aplikasi yang lebih baru. */
        fun parse(s: String?): NameLook? {
            val (f, x, c) = SHAPE.find(s.orEmpty())?.destructured ?: return null
            val font = NameFont.entries.firstOrNull { it.id == f } ?: return null; val fx = NameFx.entries.firstOrNull { it.id == x } ?: return null
            val l = c.drop(1).split(':').map { it.toInt(16) }
            return if (l.size == 2 && !fx.first) NameLook(font, fx) else NameLook(font, fx, *l.toIntArray())
        }
    }
}

/**
 * Alat gambar gaya nama. Titik nol = ujung kiri nama di garis dasar hurufnya, y ke bawah, satuannya piksel. Warna 0xRRGGBB, [a] = keburaman, [add] = cahayanya
 * menumpuk seperti api. [Stop] = (letak 0..1, warna, keburaman).
 */
interface NamePen {
    data class Stop(val at: Float, val color: Int, val a: Float = 1f)

    /** Seluruh nama digeser [dx], [dy]. */
    fun text(color: Int, a: Float = 1f, dx: Float = 0f, dy: Float = 0f)
    /** Seluruh nama berisi gradien dari (x0, y0) ke (x1, y1). */
    fun paint(stops: List<Stop>, x0: Float, y0: Float, x1: Float, y1: Float)
    /** Cahaya lembut di sekeliling huruf. */
    fun halo(color: Int, r: Float, a: Float)
    /** Garis tepi huruf; dibelah oleh hurufnya sendiri, jadi digambar sebelum isinya. */
    fun edge(color: Int, width: Float, a: Float = 1f)
    /** Isi [draw] hanya terlihat di dalam huruf. */
    fun inside(draw: () -> Unit)
    /** Isi [draw] hanya terlihat di antara dua ketinggian. */
    fun band(y0: Float, y1: Float, draw: () -> Unit)
    /** Isi [draw] untuk huruf ke-[i] saja, digeser [dy]. */
    fun letter(i: Int, dy: Float, draw: () -> Unit)
    /** Gradien menutupi seluruh tempatnya. */
    fun sheet(stops: List<Stop>, x0: Float, y0: Float, x1: Float, y1: Float)
    fun glow(x: Float, y: Float, r: Float, color: Int, a: Float, tall: Float = 1f, add: Boolean = false)
    fun dot(x: Float, y: Float, r: Float, color: Int, a: Float)
    fun ring(x: Float, y: Float, r: Float, width: Float, color: Int, a: Float)
    fun rect(x: Float, y: Float, w: Float, h: Float, color: Int, a: Float)
    /** Garis patah lewat titik-titik [p]. */
    fun path(p: FloatArray, width: Float, color: Int, a: Float)
    fun fill(p: FloatArray, color: Int, a: Float)
    /** Kilau bersudut empat. */
    fun star(x: Float, y: Float, r: Float, color: Int, a: Float)
    fun petal(x: Float, y: Float, size: Float, squash: Float, turn: Float, color: Int, a: Float)
    fun glyph(c: Char, x: Float, y: Float, size: Float, color: Int, a: Float)
}

/** Ukuran nama yang digambar: [w] = lebarnya, [s] = tinggi hurufnya, [spans] = tepi kiri dan kanan tiap huruf bergantian, [text] = namanya. */
class NameBox(val w: Float, val s: Float, val spans: FloatArray, val text: String) {
    val count get() = spans.size / 2
    /** Kaki-kaki huruf, tempat es dan tetesan menggantung. */
    val legs: List<Float> = (0 until spans.size / 2).filter { it < text.length && !text[it].isWhitespace() }.flatMap { i ->
        val l = spans[i * 2]; val b = spans[i * 2 + 1] - l
        if (text[i] in "ilItj1!|fr") listOf(l + b * .5f) else listOf(l + b * .22f, l + b * .80f)
    }
}

/** Rumus tiap efek (murni, diuji jvm-tests). `t` = detik. [dense] = kepadatan percikan; nama kecil di chat cukup sebagian. */
object NameFxArt {
    private fun fr(x: Float) = x - floor(x)
    private fun rnd(i: Int, k: Int = 0): Float { val v = sin(i * 12.9898 + k * 78.233 + 3.7) * 43758.5453; return (v - floor(v)).toFloat() }
    private fun wave(t: Float, period: Float, shift: Float = 0f) = sin(2.0 * PI * (t / period + shift)).toFloat()
    private fun hump(p: Float) = sin(PI * p).toFloat().coerceAtLeast(0f)
    private fun mix(a: Int, b: Int, k: Float): Int {
        fun part(s: Int): Int { val x = (a shr s) and 255; val y = (b shr s) and 255; return (x + ((y - x) * k.coerceIn(0f, 1f)).toInt()) shl s }
        return part(16) or part(8) or part(0)
    }
    private fun dark(c: Int, k: Float) = mix(0, c, k)
    private fun lite(c: Int, k: Float) = mix(c, 0xFFFFFF, k)
    private fun stops(vararg s: Pair<Float, Int>) = s.map { NamePen.Stop(it.first, it.second) }
    private fun sheen(at: Float, wide: Float, a: Float) = listOf(NamePen.Stop(0f, 0xFFFFFF, 0f), NamePen.Stop(.5f, 0xFFFFFF, a), NamePen.Stop(1f, 0xFFFFFF, 0f)) to floatArrayOf(at - wide, at + wide)

    fun draw(look: NameLook, p: NamePen, b: NameBox, t: Float, dense: Float = 1f) {
        val l = look.colors; val a = l[0]; val c = l.getOrElse(1) { a }; val e = l.getOrElse(2) { c }
        when (look.fx) {
            NameFx.PLAIN -> p.text(a)
            NameFx.GRADIENT -> p.paint(stops(0f to a, 1f to c), 0f, 0f, b.w, 0f)
            NameFx.NEON -> { val k = .74f + .26f * wave(t, 2.9f); p.halo(a, b.s * .62f, .62f * k); p.halo(a, b.s * .26f, .9f * k); p.edge(a, b.s * .09f, .9f); p.text(lite(a, .9f)) }
            NameFx.TOON -> { for (i in 1..2) p.text(c, 1f, 0f, b.s * .06f * i); p.edge(c, b.s * .17f); p.text(a) }
            NameFx.POP -> { for (i in 3 downTo 1) p.text(c, 1f, b.s * .032f * i, b.s * .032f * i); p.text(a) }
            NameFx.FLOW -> { val o = fr(t * .28f) * 2f * b.w; p.paint(stops(0f to a, .25f to c, .5f to a, .75f to c, 1f to a), o - 2f * b.w, 0f, o + 2f * b.w, 0f) }
            NameFx.SHINE -> { val (s, x) = sheen((fr(t / 2.8f) * 2.4f - .45f) * b.w, b.w * .2f + b.s * .15f, .95f); p.inside { p.sheet(stops(0f to a, 1f to c), 0f, 0f, b.w, 0f); p.sheet(s, x[0], 0f, x[1], b.s * .3f) } }
            NameFx.RAINBOW -> { val o = fr(t * .2f) * b.w * 1.4f; p.paint((0..10).map { NamePen.Stop(it / 10f, l[it % 5]) }, o - b.w * 1.4f, 0f, o + b.w * 1.4f, 0f) }
            NameFx.GLITCH -> glitch(p, b, t, a, c, e); NameFx.FIRE -> fire(p, b, t, dense, a, c, e); NameFx.THUNDER -> thunder(p, b, t, a, c); NameFx.ICE -> ice(p, b, t, dense, a, c, e)
            NameFx.HOLO -> holo(p, b, t, l); NameFx.SAKURA -> sakura(p, b, t, dense, a, c, e); NameFx.GOLD -> gold(p, b, t, a, c); NameFx.MATRIX -> matrix(p, b, t, dense, a, c)
            NameFx.GALAXY -> galaxy(p, b, t, dense, l); NameFx.GHOST -> ghost(p, b, t, dense, a, c, e); NameFx.WAVE -> water(p, b, t, a, c); NameFx.DEMON -> demon(p, b, t, a, c, e)
        }
    }

    /** Sebentar-sebentar saja, lalu diam, supaya tidak mengganggu yang sedang membaca. */
    private fun glitch(p: NamePen, b: NameBox, t: Float, ink: Int, left: Int, right: Int) {
        val s = b.s; val at = t % 2.6f; val on = at < .5f || at in 1.5f..1.72f; val q = floor(t * 9f).toInt(); val d = if (on) s * (.045f + .04f * rnd(q, 1)) else s * .02f
        val cut = FloatArray(7) { if (it == 0) -1.05f else if (it == 6) .4f else -.95f + (it - 1 + .4f + .5f * rnd(q * 7 + it - 1, 3)) * .25f }
        for (i in 0 until 6) {
            val o = if (on && rnd(q * 7 + i, 4) > .45f) (rnd(q * 7 + i, 5) - .5f) * s * .34f else 0f
            p.band(cut[i] * s, cut[i + 1] * s) { p.text(left, .9f, o - d); p.text(right, .9f, o + d); p.text(ink, 1f, o) }
            if (o != 0f && rnd(q * 7 + i, 6) > .4f) p.rect(rnd(q + i, 7) * b.w, cut[i] * s, s * (.15f + .35f * rnd(q + i, 8)), s * .035f, if (i % 3 == 0) left else if (i % 3 == 1) right else ink, .85f)
        }
    }

    private fun fire(p: NamePen, b: NameBox, t: Float, dense: Float, core: Int, flame: Int, tip: Int) {
        val s = b.s; val n = (b.w / s * 30f * dense).toInt().coerceIn(8, 130)
        fun puff(i: Int, k: Float) {
            val q = fr(t * (.8f + rnd(i, 1) * .6f) + rnd(i, 2)); val tall = (.6f + .7f * rnd(i, 5)) * k
            val x = s * .05f + rnd(i, 3) * (b.w - s * .1f) + sin(t * 3.3f + i * 1.7f + q * 4f) * s * .07f * q; val r = s * .20f * (1f - q * .75f) * (.7f + .5f * rnd(i, 4)) * (if (dense < 1f) 1.4f else 1f)
            val c = if (q < .3f) mix(core, flame, q / .3f) else if (q < .7f) mix(flame, tip, (q - .3f) / .4f) else mix(tip, dark(tip, .6f), (q - .7f) / .3f)
            p.glow(x, -s * .28f - q * s * tall, r * .74f, c, .95f * (1f - q * q) * (q * 7f).coerceAtMost(1f), 2.1f, add = true)
        }
        p.glow(b.w / 2, -s * .4f, b.w * .55f + s * .3f, tip, .22f + .05f * wave(t, 1.1f), .7f, add = true)
        for (i in 0 until n) puff(i, 1f)
        p.edge(dark(tip, .3f), s * .07f); p.paint(stops(0f to tip, .45f to flame, 1f to lite(core, .35f)), 0f, -s * .8f, 0f, s * .08f)
        // nama kecil harus tetap terbaca, jadi api di depan hurufnya sedikit saja
        for (i in 0 until n * (if (dense < 1f) 1 else 3) / 10) puff(i + 300, .55f)
        for (i in 0 until (9 * dense).toInt().coerceAtLeast(4)) { val q = fr(t * .5f + rnd(i, 9)); p.dot(rnd(i, 8) * b.w + wave(t, 1.7f, rnd(i, 7)) * s * .12f, -s * .5f - q * s * 1.15f, s * .022f, mix(core, flame, .45f), 1f - q) }
    }

    /** Kilat menyambar sebentar, lalu tenang. */
    private fun thunder(p: NamePen, b: NameBox, t: Float, ink: Int, bolt: Int) {
        val s = b.s; val at = t % 2.4f; val q = floor(t * 12f).toInt(); val on = at < .55f || at in 1.15f..1.32f; val f = if (on) .7f + .3f * rnd(q, 1) else .35f + .1f * wave(t, 1.9f)
        p.halo(bolt, s * .5f, f); p.halo(lite(bolt, .35f), s * .18f, f); p.paint(stops(0f to lite(ink, .95f), .55f to lite(ink, .55f), 1f to ink), 0f, -s * .8f, 0f, 0f)
        if (!on) return
        for (n in 0 until 3) {
            val k = q * 5 + n; val x0 = (rnd(k, 2) * 1.1f - .05f) * b.w; val y0 = -s * (1.02f + .2f * rnd(k, 3)); val x1 = (rnd(k, 4) * 1.1f - .05f) * b.w; val y1 = s * (.05f + .25f * rnd(k, 5))
            val l = FloatArray(18); for (i in 0..8) { val u = i / 8f; val j = if (i in 1..7) 1f else 0f; l[i * 2] = x0 + (x1 - x0) * u + j * (rnd(k * 9 + i, 6) - .5f) * s * .42f; l[i * 2 + 1] = y0 + (y1 - y0) * u + j * (rnd(k * 9 + i, 7) - .5f) * s * .16f }
            p.path(l, s * .15f, bolt, .22f); p.path(l, s * .06f, lite(bolt, .45f), .65f); p.path(l, s * .024f, lite(bolt, .95f), 1f)
        }
    }

    private fun ice(p: NamePen, b: NameBox, t: Float, dense: Float, ink: Int, ice: Int, light: Int) {
        val s = b.s
        p.halo(light, s * .35f, .55f); p.edge(dark(mix(ice, light, .5f), .55f), s * .07f); p.paint(stops(0f to ink, .42f to mix(ink, ice, .4f), .5f to ice, 1f to mix(ink, ice, .2f)), 0f, -s * .8f, 0f, s * .05f)
        b.legs.forEachIndexed { i, x -> p.fill(floatArrayOf(x - s * .042f, -s * .03f, x + s * .042f, -s * .03f, x, s * (.07f + .16f * rnd(i, 2))), mix(ink, ice, .2f), .9f) }
        for (i in 0 until (16 * dense).toInt().coerceAtLeast(7)) {
            val q = fr(t * (.13f + .1f * rnd(i, 3)) + rnd(i, 4)); val x = -s * .25f + rnd(i, 5) * (b.w + s * .5f) + wave(t, 4f, rnd(i, 6)) * s * .12f; val y = -s * 1.2f + q * s * 1.65f; val r = s * (.035f + .045f * rnd(i, 7))
            for (j in 0 until 3) { val a = t * .6f + i + j * PI.toFloat() / 3f; val cx = cos(a) * r; val sy = sin(a) * r; p.path(floatArrayOf(x - cx, y - sy, x + cx, y + sy), s * .022f, mix(ink, ice, .15f), .85f * hump(q)) }
        }
        for (i in 0 until 4) { val k = wave(t, 2.1f, rnd(i, 10)).coerceAtLeast(0f).pow(2); if (k > .03f) p.star(rnd(i, 8) * b.w, -s * rnd(i, 9) * .75f, s * .17f * k, lite(ink, .6f), 1f) }
    }

    private fun holo(p: NamePen, b: NameBox, t: Float, c: List<Int>) {
        val s = b.s
        val l = (0..10).map { i -> val u = fr(i / 10f * 1.2f + t * .3f) * 5f; val k = floor(u).toInt().coerceIn(0, 4); NamePen.Stop(i / 10f, mix(c[k], c[(k + 1) % 5], u - k)) }
        p.halo(mix(c[0], c[1], .5f), s * .32f, .5f); p.text(c[2], .5f, s * .03f); p.text(c[0], .5f, -s * .03f)
        p.inside {
            p.sheet(l, 0f, -s * .8f, b.w, 0f)
            var y = -s * 1.1f + (t * s * .25f) % (s * .09f); while (y < s * .4f) { p.rect(-s, y, b.w + s * 2, s * .034f, 0x080E22, .30f); y += s * .09f }
            val (g, r) = sheen((fr(t / 2.4f) * 2.2f - 1.4f) * s, s * .35f, .75f); p.sheet(g, 0f, r[0], 0f, r[1])
        }
    }

    private fun sakura(p: NamePen, b: NameBox, t: Float, dense: Float, ink: Int, leaf: Int, light: Int) {
        val s = b.s
        p.halo(light, s * .35f, .55f); p.edge(dark(light, .42f), s * .08f); p.paint(stops(0f to lite(ink, .88f), .6f to lite(ink, .25f), 1f to mix(ink, light, .55f)), 0f, -s * .8f, 0f, 0f)
        for (i in 0 until (15 * dense).toInt().coerceAtLeast(8)) {
            val q = fr(t * (.15f + .1f * rnd(i, 1)) + rnd(i, 2)); val a = (q * 6f).coerceAtMost(1f) * ((1f - q) * 5f).coerceAtMost(1f)
            p.petal(-s * .5f + rnd(i, 4) * (b.w + s * .6f) + q * s * .5f + wave(t, 2.6f, rnd(i, 5)) * s * .1f, -s * 1.2f + q * s * 1.7f, s * (.20f + .14f * rnd(i, 3)), .55f + .45f * abs(wave(t, 1.9f, rnd(i, 7))), (t * (1f + rnd(i, 6)) * (if (i % 2 == 0) -1 else 1) + i) * 57.3f % 360f, if (i % 3 == 0) lite(leaf, .5f) else leaf, .95f * a)
        }
    }

    private fun gold(p: NamePen, b: NameBox, t: Float, metal: Int, shade: Int) {
        val s = b.s; val (g, r) = sheen((fr(t / 2.8f) * 2.1f - .45f) * b.w, b.w * .16f + s * .2f, .95f)
        p.halo(metal, s * .3f, .38f); p.edge(dark(shade, .48f), s * .1f)
        p.inside { p.sheet(stops(0f to lite(metal, .68f), .38f to metal, .5f to shade, .56f to mix(metal, shade, .12f), 1f to lite(metal, .5f)), 0f, -s * .8f, 0f, 0f); p.sheet(g, r[0], 0f, r[1], s * .35f) }
        for (i in 0 until 7) { val c = t / 1.7f + rnd(i, 1); val n = floor(c).toInt(); val k = hump(c - n).pow(2) * (.5f + .5f * rnd(i, 4)); if (k > .04f) p.star((rnd(i + n * 7, 2) * 1.06f - .03f) * b.w, -s * (rnd(i + n * 7, 3) * .95f - .08f), s * .26f * k, lite(metal, .88f), 1f) }
    }

    private const val CODE = "アカサタナハマヤラ01273859"
    private fun matrix(p: NamePen, b: NameBox, t: Float, dense: Float, ink: Int, rain: Int) {
        val s = b.s; val g = (s * (if (dense < 1f) .3f else .18f)).coerceAtLeast(b.w / 32f); val q = floor(t * 5f).toInt()
        for (i in 0 until ((b.w + s * .4f) / g).toInt()) {
            val h = fr(t * (1.1f + rnd(i, 1) * 1.3f) * .3f + rnd(i, 2)) * 2.3f * s - s * 1.45f
            for (j in 0 until 7) { val y = h - j * g; if (y in -s * 1.1f..s * .4f) p.glyph(CODE[(rnd(i * 31 + j + q, 3) * CODE.length).toInt().coerceIn(0, CODE.length - 1)], -s * .2f + i * g, y, g, if (j == 0) lite(rain, .75f) else rain, (if (j == 0) .9f else .5f) * (1f - j / 7f)) }
        }
        p.edge(dark(rain, .09f), s * .16f); p.halo(ink, s * .3f, .6f)
        p.inside {
            p.sheet(stops(0f to lite(ink, .82f), 1f to ink), 0f, -s * .8f, 0f, 0f); p.rect(-s, fr(t / 1.8f) * 1.9f * s - s * 1.1f, b.w + s * 2, s * .05f, 0xFFFFFF, .85f)
            var y = -s; while (y < s * .3f) { p.rect(-s, y, b.w + s * 2, s * .03f, dark(rain, .1f), .28f); y += s * .085f }
        }
    }

    private fun galaxy(p: NamePen, b: NameBox, t: Float, dense: Float, c: List<Int>) {
        val s = b.s; val (sky, one, two, rim) = c
        p.halo(mix(mix(one, two, .5f), sky, .45f), s * .45f, .6f); p.edge(rim, s * .055f, .95f)
        p.inside {
            p.sheet(stops(0f to dark(sky, .5f), .5f to sky, 1f to mix(dark(sky, .5f), two, .15f)), 0f, -s * .8f, b.w, 0f)
            for (i in 0 until 8) p.glow(fr(rnd(i, 1) + t * .05f) * b.w * 1.2f - b.w * .1f, -s * (.1f + .6f * rnd(i, 2)), s * .6f, if (i % 4 == 0) one else if (i % 4 == 1) two else if (i % 4 == 2) mix(one, two, .6f) else lite(one, .3f), .6f)
            for (i in 0 until (b.w / s * 15f * dense).toInt().coerceIn(8, 70)) p.dot(rnd(i, 3) * b.w, -s * rnd(i, 4) * .85f, s * (.012f + .017f * rnd(i, 7)), 0xFFFFFF, .25f + .75f * wave(t, 1.1f + rnd(i, 5) * 1.6f, rnd(i, 6)).coerceAtLeast(0f))
        }
        // bintang yang mengitari namanya
        val ex = b.w / 2 + s * .32f
        for (j in 0 until 18) { val q = t * 1.5f - j * .08f; p.dot(b.w / 2 + cos(q) * ex, -s * .36f + sin(q) * s * .34f + cos(q) * s * .12f, s * .05f * (1f - j / 22f), if (j < 2) 0xFFFFFF else rim, (1f - j / 18f).pow(1.5f)) }
    }

    private fun ghost(p: NamePen, b: NameBox, t: Float, dense: Float, ink: Int, light: Int, mist: Int) {
        val s = b.s; val f = .55f + .35f * wave(t, 3.2f)
        for (i in 0 until (20 * dense).toInt().coerceAtLeast(9)) { val q = fr(t * (.18f + .1f * rnd(i, 1)) + rnd(i, 2)); p.glow(rnd(i, 3) * b.w + sin(t * 1.4f + i * 2f) * s * .22f * q, -s * .15f - q * s * 1.05f, s * (.13f + .27f * q), if (i % 3 == 0) mist else light, .34f * hump(q)) }
        for (j in 3 downTo 1) p.text(mix(ink, light, .5f), .17f * (1f - f * .4f), wave(t, 2.6f, j * .13f) * s * .13f * j, -j * s * .055f)
        p.halo(light, s * .4f, f * .8f); p.inside { p.sheet(listOf(NamePen.Stop(0f, lite(ink, .9f), .66f + .34f * f), NamePen.Stop(.55f, ink, .66f + .34f * f), NamePen.Stop(1f, light, .35f)), 0f, -s * .8f, 0f, s * .12f) }
    }

    private fun water(p: NamePen, b: NameBox, t: Float, ink: Int, sea: Int) {
        val s = b.s
        p.halo(sea, s * .24f, .4f); val deep = dark(sea, .68f)
        for (i in 0 until b.count) p.letter(i, wave(t, 1.8f, -i * .13f) * s * .085f) {
            val l = b.spans[i * 2]; val r = b.spans[i * 2 + 1]
            p.edge(dark(sea, .42f), s * .08f); p.text(ink)
            p.inside {
                val f = FloatArray(26); for (u in 0..10) { val x = l - 2f + (r - l + 4f) * u / 10f; f[u * 2] = x; f[u * 2 + 1] = -s * .36f + sin(x / s * 5f + t * 3.6f) * s * .06f }
                f[22] = r + 2f; f[23] = s * .5f; f[24] = l - 2f; f[25] = s * .5f
                p.fill(f, sea, 1f); p.sheet(listOf(NamePen.Stop(0f, deep, 0f), NamePen.Stop(1f, deep, .9f)), 0f, -s * .30f, 0f, s * .1f)
            }
        }
        for (i in 0 until 9) { val q = fr(t * .4f + rnd(i, 1)); p.ring(rnd(i, 2) * b.w + wave(t, 1.6f, rnd(i, 3)) * s * .05f, -s * .05f - q * s * 1.05f, s * (.03f + .045f * rnd(i, 4)), s * .02f, lite(sea, .7f), .85f * hump(q)) }
    }

    private fun demon(p: NamePen, b: NameBox, t: Float, ink: Int, drip: Int, light: Int) {
        val s = b.s; fun beat(x: Float, n: Int) = sin(x * 2f * PI.toFloat() / 1.4f).coerceAtLeast(0f).pow(n)
        val k = (beat(t, 6) + .6f * beat(t - .2f, 8)).coerceAtMost(1f)
        p.halo(light, s * (.25f + .35f * k), .5f + .45f * k)
        b.legs.forEachIndexed { i, x ->
            val q = fr(t * (.15f + .1f * rnd(i, 2)) + rnd(i, 3)); val len = s * (.06f + .34f * (q * 1.4f).coerceAtMost(1f) * (.3f + .7f * rnd(i, 4))); val r = s * .026f * (1f + .4f * rnd(i, 5)); val a = if (q > .86f) (1f - q) / .14f else 1f
            p.fill(floatArrayOf(x - r * 1.5f, -s * .05f, x - r * .85f, len * .45f, x - r, len, x + r, len, x + r * .85f, len * .45f, x + r * 1.5f, -s * .05f), drip, a); p.dot(x, len, r * 1.3f, drip, a)
        }
        p.edge(dark(drip, .22f), s * .1f); p.paint(stops(0f to lite(ink, .32f), .45f to ink, 1f to dark(ink, .55f)), 0f, -s * .8f, 0f, s * .04f)
        for (i in 0 until 8) { val q = fr(t * .33f + rnd(i, 6)); p.dot(rnd(i, 7) * b.w + wave(t, 2f, rnd(i, 8)) * s * .1f, -q * s * 1.15f, s * .022f, lite(light, .15f), .9f * hump(q)) }
    }
}
