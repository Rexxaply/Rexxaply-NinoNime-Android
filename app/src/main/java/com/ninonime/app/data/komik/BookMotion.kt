package com.ninonime.app.data.komik

import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.pow

/** Kotak di layar, dalam piksel. */
data class BookBox(val left: Float, val top: Float, val width: Float, val height: Float) {
    val right get() = left + width
    val bottom get() = top + height

    /** Jarak titik ke kotak ini; 0 = titiknya di dalam. */
    fun far(x: Float, y: Float): Float = hypot(max(0f, max(left - x, x - right)), max(0f, max(top - y, y - bottom)))
    fun meets(w: Float, h: Float): Boolean = width >= 1f && height >= 1f && right > 0f && bottom > 0f && left < w && top < h
}

/**
 * Hitungan animasi buku rak Manga di Beranda Ninokuu → Info komik (gambarnya di `ui/komik/BookFlight.kt`). Semua fungsi memakai `v`: 0 = masih kartu di Beranda,
 * 1 = Info memenuhi layar. Menutup memakai angka yang sama dari 1 ke 0, jadi keduanya selalu cermin satu sama lain.
 */
object BookMotion {
    const val OPEN_MS = 400
    const val CLOSE_MS = 330

    /** Bukaan terakhir sampul (derajat). Lewat 90 sampulnya sudah menghadap ke belakang. */
    const val ANGLE = -128f
    private const val BLEND = .06f

    private fun mix(a: Float, b: Float, v: Float) = a + (b - a) * v
    private fun part(v: Float, from: Float, to: Float) = ((v - from) / (to - from)).coerceIn(0f, 1f)

    fun box(card: BookBox, w: Float, h: Float, v: Float): BookBox {
        val k = v.coerceIn(0f, 1f)
        return BookBox(mix(card.left, 0f, k), mix(card.top, 0f, k), mix(card.width, w, k), mix(card.height, h, k))
    }

    /** Sampul mulai berputar sedikit setelah mulai membesar, supaya putarannya terlihat dan tidak habis di awal. */
    fun angle(v: Float): Float = ANGLE * v.coerceIn(0f, 1f).pow(1.3f)
    fun facing(v: Float): Boolean = angle(v) > -90f

    /** Muncul dari dan melebur ke kartu aslinya di ujung bawah; menghilang setelah sampulnya membelakangi layar. */
    fun coverAlpha(v: Float): Float = edge(v) * (1f - part(-angle(v), 92f, -ANGLE))
    private fun edge(v: Float): Float = part(v, 0f, BLEND)
    /** Kertas di belakang sampul: baru muncul setelah sampulnya pekat, supaya sampul yang masih tembus pandang tidak menggelap. */
    fun paperAlpha(v: Float): Float = part(v, BLEND, .1f)
    fun pageAlpha(v: Float): Float = part(v, .08f, .6f)

    /** Skala halaman supaya memenuhi kotaknya (dipotong bagian bawah atau kanannya bila bentuknya beda). */
    fun pageScale(box: BookBox, w: Float, h: Float): Float = if (w <= 0f || h <= 0f) 1f else max(box.width / w, box.height / h)

    /** Jarak kamera mengikuti lebar sampul: terlalu dekat = sampul yang terbuka meledak melewati layar. Satu satuan = 72 px. */
    fun camera(width: Float): Float = max(8f, width * 3.2f / 72f)

    /** Komik yang sama bisa tampil lebih dari sekali: dipilih sampul yang paling dekat dengan jari, lalu yang paling kecil. null = tidak ada. */
    fun pick(boxes: List<BookBox>, x: Float, y: Float): Int? =
        boxes.indices.minWithOrNull(compareBy({ boxes[it].far(x, y) }, { boxes[it].width * boxes[it].height }))

    /**
     * Tempat pulang sampul saat Info ditutup, atau null = tutup dengan memudar. [live] = letak sampul komik itu sekarang di Beranda (hanya yang terlihat),
     * [filled] = Beranda sudah menampilkan sampul. Letaknya bisa bergeser, mis. baris Lanjut baca baru muncul setelah membaca.
     */
    fun landing(saved: BookBox, sameScreen: Boolean, live: List<BookBox>, filled: Boolean): BookBox? = when {
        !sameScreen -> null
        live.isNotEmpty() -> live.minBy { hypot(it.left - saved.left, it.top - saved.top) + hypot(it.width - saved.width, it.height - saved.height) }
        filled -> null
        else -> saved
    }
}

/** Cara halaman Info komik masuk. */
enum class ComicEnter { NONE, BOOK, FADE, SLIDE }

/** Mencatat buku yang sedang dibuka dan halaman miliknya. Murni, supaya janji "setiap ketukan pasti berpindah halaman" bisa diuji. */
class BookDesk<T : Any> {
    private var book: T? = null
    private var page: String? = null

    /** Ketukan ini datang dari rak Manga; hanya berlaku untuk satu ketukan. */
    var asBook = false

    /** [go] pindah halaman dan SELALU dijalankan tepat sekali, ada bukunya atau tidak. [find] mencari sampul yang diketuk, null = tidak ada. */
    fun open(find: () -> T?, go: () -> String?) {
        val found = if (asBook) find() else null
        asBook = false
        page = go()
        book = found
    }

    fun of(entry: String): T? = book?.takeIf { page == entry }

    fun enter(entry: String, still: Boolean, fromHome: Boolean): ComicEnter = when {
        still -> ComicEnter.NONE
        of(entry) != null -> ComicEnter.BOOK
        fromHome -> ComicEnter.FADE
        else -> ComicEnter.SLIDE
    }
}
