import com.ninonime.app.data.komik.BookBox
import com.ninonime.app.data.komik.BookDesk
import com.ninonime.app.data.komik.BookMotion
import com.ninonime.app.data.komik.ComicEnter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BookMotionTest {
    private val w = 1080f; private val h = 2340f
    private val card = BookBox(60f, 900f, 300f, 450f)
    private val steps = (0..100).map { it / 100f }

    @Test fun berangkat_dari_kartu_dan_berakhir_selayar_penuh() {
        assertEquals(card, BookMotion.box(card, w, h, 0f))
        assertEquals(BookBox(0f, 0f, w, h), BookMotion.box(card, w, h, 1f))
        assertEquals(card, BookMotion.box(card, w, h, -.2f))
        assertEquals(BookBox(0f, 0f, w, h), BookMotion.box(card, w, h, 1.3f))
    }

    @Test fun kotaknya_selalu_menutupi_kartu_aslinya() = steps.forEach { v ->
        val b = BookMotion.box(card, w, h, v)
        assertTrue(b.left <= card.left && b.top <= card.top && b.right >= card.right && b.bottom >= card.bottom, "v=$v")
    }

    @Test fun sampul_membuka_ke_kiri_tanpa_pernah_berbalik() {
        assertEquals(0f, abs(BookMotion.angle(0f)))
        assertEquals(BookMotion.ANGLE, BookMotion.angle(1f))
        assertTrue(BookMotion.ANGLE in -140f..-110f)
        steps.zipWithNext { a, b -> assertTrue(BookMotion.angle(b) <= BookMotion.angle(a)) }
    }

    @Test fun sampul_melebur_di_kartu_dan_hilang_saat_terbuka() {
        assertEquals(0f, BookMotion.coverAlpha(0f))
        assertEquals(0f, BookMotion.coverAlpha(1f))
        steps.filter { BookMotion.coverAlpha(it) < 1f && BookMotion.facing(it) }.forEach { assertEquals(0f, BookMotion.paperAlpha(it), "v=$it") }
        // selama masih menghadap layar, sampulnya pekat
        steps.filter { it > .06f && BookMotion.facing(it) }.forEach { assertEquals(1f, BookMotion.coverAlpha(it), "v=$it") }
    }

    @Test fun halaman_sudah_jelas_sebelum_sampul_membelakangi_layar() {
        assertEquals(0f, BookMotion.pageAlpha(0f))
        assertEquals(1f, BookMotion.pageAlpha(steps.first { !BookMotion.facing(it) }))
    }

    @Test fun halaman_selalu_memenuhi_kotaknya_juga_di_layar_mendatar() {
        for ((sw, sh) in listOf(w to h, 1800f to 1080f)) steps.forEach { v ->
            val b = BookMotion.box(card, sw, sh, v); val s = BookMotion.pageScale(b, sw, sh)
            assertTrue(sw * s >= b.width - .01f && sh * s >= b.height - .01f, "v=$v")
        }
        assertEquals(1f, BookMotion.pageScale(BookBox(0f, 0f, 0f, 0f), 0f, 0f))
    }

    @Test fun sampul_yang_mendekat_tidak_melewati_kamera() = steps.forEach { v ->
        val b = BookMotion.box(card, w, h, v)
        val near = b.width * sin(-BookMotion.angle(v) * PI.toFloat() / 180f)          // sejauh mana tepi kanannya maju
        val zoom = BookMotion.camera(b.width) * 72f / (BookMotion.camera(b.width) * 72f - near)
        assertTrue(zoom in 1f..1.5f, "v=$v zoom=$zoom")
    }

    @Test fun durasi_sesuai_permintaan() {
        assertTrue(BookMotion.OPEN_MS in 350..420); assertTrue(BookMotion.CLOSE_MS in 300..350)
    }

    @Test fun komik_yang_tampil_dua_kali_memakai_sampul_yang_diketuk() {
        val lower = card.copy(top = 1800f)
        assertEquals(1, BookMotion.pick(listOf(card, lower), 100f, 1900f))
        assertEquals(1, BookMotion.pick(listOf(card, lower), 100f, 2300f))          // jari di judul, di bawah sampulnya
        assertEquals(1, BookMotion.pick(listOf(BookBox(0f, 0f, w, h), card), 100f, 1000f))          // bertumpuk: yang kecil
        assertNull(BookMotion.pick(emptyList(), 0f, 0f))
    }

    @Test fun menutup_pulang_ke_letak_kartu_sekarang() {
        val moved = card.copy(top = card.top + 210f)          // baris Lanjut baca baru muncul di atasnya
        assertEquals(moved, BookMotion.landing(card, true, listOf(card.copy(top = 2000f), moved), true))
        assertEquals(card, BookMotion.landing(card, true, emptyList(), false))          // Beranda belum tertata: letak semula
    }

    @Test fun menutup_memudar_bila_kartunya_tidak_ada() {
        assertNull(BookMotion.landing(card, false, listOf(card), true))          // layar diputar
        assertNull(BookMotion.landing(card, true, emptyList(), true))          // kartunya sudah tergeser keluar
    }

    @Test fun kotak_di_luar_layar_dianggap_tidak_terlihat() {
        assertTrue(card.meets(w, h))
        assertTrue(card.copy(left = -200f).meets(w, h))
        assertTrue(!card.copy(left = -300f).meets(w, h))
        assertTrue(!card.copy(top = h).meets(w, h))
        assertTrue(!card.copy(width = 0f).meets(w, h))
    }
}

/** v2.3.600-dev: kartu selain rak Manga tidak berpindah halaman sama sekali. */
class BookDeskTest {
    private val desk = BookDesk<String>()
    private var moves = 0
    private fun tap(manga: Boolean, page: String, cover: String? = "sampul") {
        if (manga) desk.asBook = true
        desk.open({ cover }) { moves++; page }
    }

    @Test fun kartu_selain_rak_manga_tetap_membuka_info_dengan_memudar() {
        tap(manga = false, page = "info")
        assertEquals(1, moves)
        assertNull(desk.of("info"))
        assertEquals(ComicEnter.FADE, desk.enter("info", still = false, fromHome = true))
    }

    @Test fun kartu_rak_manga_membuka_sebagai_buku() {
        tap(manga = true, page = "info")
        assertEquals(1, moves)
        assertEquals(ComicEnter.BOOK, desk.enter("info", still = false, fromHome = true))
    }

    @Test fun rak_lain_setelah_rak_manga_tidak_ikut_jadi_buku() {
        tap(manga = true, page = "a"); tap(manga = false, page = "b")
        assertEquals(2, moves)
        assertEquals(ComicEnter.FADE, desk.enter("b", still = false, fromHome = true))
        assertNull(desk.of("a"))
    }

    @Test fun rak_manga_tanpa_sampul_yang_ditemukan_tetap_berpindah() {
        tap(manga = true, page = "info", cover = null)
        assertEquals(1, moves)
        assertEquals(ComicEnter.FADE, desk.enter("info", still = false, fromHome = true))
    }

    @Test fun animasi_hp_dimatikan_langsung_pindah() {
        tap(manga = true, page = "info", cover = null)
        assertEquals(1, moves)
        assertEquals(ComicEnter.NONE, desk.enter("info", still = true, fromHome = true))
    }

    @Test fun dari_luar_beranda_tetap_bergeser() = assertEquals(ComicEnter.SLIDE, desk.enter("info", still = false, fromHome = false))
}
