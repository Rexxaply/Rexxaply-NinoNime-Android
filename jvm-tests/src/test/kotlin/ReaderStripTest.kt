import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikPageSet
import com.ninonime.app.data.komik.ReaderGuard
import com.ninonime.app.data.komik.ReaderStrip
import com.ninonime.app.data.komik.StripPart
import com.ninonime.app.data.komik.StripRow
import com.ninonime.app.data.komik.StripSpot
import com.ninonime.app.data.komik.StripTail
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class ReaderStripTest {
    private fun part(id: String, n: Int) = StripPart(id, KomikPageSet("https://$id/", (1..n).map { "https://img/$id/$it.jpg" }))
    private fun ch(n: Int) = KomikChapter("c$n", "$n", "", "", "")
    /** Terbaru dulu, seperti di Info komik. */
    private val chapters = (45 downTo 38).map(::ch)
    private val two = listOf(part("c40", 17), part("c41", 16))

    @Test fun `susunan baris halaman lalu pembatas lalu chapter berikutnya`() {
        val r = ReaderStrip.rows(two, StripTail.NEXT)
        assertEquals(17 + 1 + 16 + 1 + 1, r.size)
        assertTrue(r[0] is StripRow.PageItem); assertEquals("c40", (r[17] as StripRow.ChapterDividerItem).chapterId)
        assertEquals(StripRow.PageItem(1, "c41", 0, "https://img/c41/1.jpg", "https://c41/"), r[18])
        assertEquals(StripRow.LoadingNextItem("c41"), r.last())
        assertTrue(ReaderStrip.rows(two, StripTail.END).last() is StripRow.EndOfComicItem)
        assertTrue(ReaderStrip.rows(two, StripTail.NONE).last() is StripRow.ChapterDividerItem)
        assertTrue(ReaderStrip.rows(emptyList(), StripTail.END).isEmpty())
    }

    @Test fun `kunci baris unik dan tidak berubah saat chapter ditempel`() {
        val a = ReaderStrip.rows(two.take(1), StripTail.NEXT).map { it.key }
        val b = ReaderStrip.rows(two, StripTail.NEXT).map { it.key }
        assertEquals(b.size, b.toSet().size)
        assertEquals(a.dropLast(1), b.take(a.size - 1))
        // gambar yang sama di dua halaman tidak membuat kunci kembar
        val same = StripPart("x", KomikPageSet("", listOf("u", "u", "u")))
        assertEquals(4, ReaderStrip.rows(listOf(same), StripTail.NONE).map { it.key }.toSet().size)
    }

    @Test fun `nomor halaman berganti tepat di chapter berikutnya dan kembali saat digulir naik`() {
        assertEquals(StripSpot(0, 1), ReaderStrip.at(two, 0))
        assertEquals(StripSpot(0, 17), ReaderStrip.at(two, 16))
        assertEquals(StripSpot(0, 17, true), ReaderStrip.at(two, 17))      // kartu pembatas masih chapter 40, 17/17
        assertEquals(StripSpot(1, 1), ReaderStrip.at(two, 18))              // 1/16
        assertEquals(StripSpot(1, 16), ReaderStrip.at(two, 33))
        assertEquals(StripSpot(1, 16, true), ReaderStrip.at(two, 35))       // tanda "menyiapkan" ikut chapter terakhir
        assertEquals(StripSpot(0, 1), ReaderStrip.at(emptyList(), 3))
    }

    @Test fun `penggeser halaman tetap di dalam chapternya`() {
        assertEquals(0, ReaderStrip.first(two, 0)); assertEquals(18, ReaderStrip.first(two, 1))
        assertEquals(17, ReaderStrip.divider(two, 0)); assertEquals(34, ReaderStrip.divider(two, 1))
        for (p in 0..1) for (n in 1..two[p].total) assertEquals(StripSpot(p, n), ReaderStrip.at(two, ReaderStrip.first(two, p) + n - 1))
    }

    @Test fun `chapter berikutnya disiapkan saat sisa empat halaman dan hanya satu di depan`() {
        val one = two.take(1)
        assertFalse(ReaderStrip.wantsNext(one, StripSpot(0, 12))); assertTrue(ReaderStrip.wantsNext(one, StripSpot(0, 13)))
        assertFalse(ReaderStrip.wantsNext(two, StripSpot(0, 17)))            // 41 sudah siap: 42 menunggu
        assertFalse(ReaderStrip.wantsNext(two, StripSpot(1, 1))); assertTrue(ReaderStrip.wantsNext(two, StripSpot(1, 12)))
        assertTrue(ReaderStrip.wantsNext(listOf(part("a", 3)), StripSpot(0, 1)))
        assertFalse(ReaderStrip.wantsNext(emptyList(), StripSpot(0, 1)))
    }

    @Test fun `urutan chapter dan akhir komik`() {
        assertEquals("c41", ReaderStrip.nextOf(chapters, listOf(part("c40", 2)))?.id)
        assertEquals("c42", ReaderStrip.nextOf(chapters, two)?.id)
        assertNull(ReaderStrip.nextOf(chapters, listOf(part("c45", 2))))
        assertNull(ReaderStrip.nextOf(chapters, listOf(part("asing", 2)))); assertNull(ReaderStrip.nextOf(chapters, emptyList()))
        assertNull(ReaderStrip.nextOf(listOf(ch(1), ch(2), ch(1)), listOf(part("c1", 1), part("c2", 1))))      // daftar ganjil: tidak berputar
    }

    @Test fun `chapter yang sama tidak ditempel dua kali`() {
        assertEquals(two, ReaderStrip.append(two, part("c41", 16))); assertEquals(3, ReaderStrip.append(two, part("c42", 5)).size)
    }

    @Test fun `gambar di depan menyambung ke chapter berikutnya dengan Referer yang benar`() {
        val a = ReaderStrip.ahead(two, StripSpot(0, 15), 5)
        assertEquals(listOf("https://img/c40/16.jpg", "https://img/c40/17.jpg", "https://img/c41/1.jpg", "https://img/c41/2.jpg", "https://img/c41/3.jpg"), a.map { it.first })
        assertEquals(listOf("https://c40/", "https://c40/", "https://c41/", "https://c41/", "https://c41/"), a.map { it.second })
        assertEquals("https://img/c41/1.jpg", ReaderStrip.ahead(two, StripSpot(0, 17, true), 1).single().first)
        assertEquals("https://img/c40/1.jpg", ReaderStrip.ahead(two, StripSpot(0, 0), 1).single().first)
        assertTrue(ReaderStrip.ahead(two, StripSpot(1, 16), 5).isEmpty())
    }

    @Test fun `pembatas yang terlihat dikenali dari kuncinya`() {
        val keys = ReaderStrip.rows(two, StripTail.END).map { it.key }
        assertEquals(listOf("c40", "c41"), ReaderStrip.dividers(keys)); assertTrue(ReaderStrip.dividers(keys.take(17)).isEmpty())
        assertTrue(ReaderStrip.dividers(listOf(3, "lain")).isEmpty())
    }

    @Test fun `chapter hanya sekali ditandai walau bolak balik`() {
        val g = ReaderGuard()
        assertTrue(g.enter("c40", 0)); assertTrue(g.enter("c41", 1000)); assertFalse(g.enter("c40", 2000)); assertFalse(g.enter("c41", 3000))
        assertEquals(listOf("c40", "c41"), g.chapters)
    }

    @Test fun `riwayat hanya maju kecuali pengguna memilih chapter lain`() {
        val g = ReaderGuard()
        assertTrue(g.ahead(0)); assertTrue(g.ahead(1)); assertFalse(g.ahead(0)); assertTrue(g.ahead(1)); assertTrue(g.ahead(2)); assertFalse(g.ahead(1))
        g.restart(); assertTrue(g.ahead(0))
    }

    @Test fun `EXP sekali per chapter setelah lima belas detik dan sampai akhir`() {
        val g = ReaderGuard(15_500)
        g.enter("c40", 0)
        assertNull(g.payIn("c40", 60_000))                                  // belum sampai akhir
        g.reachedEnd("c40")
        assertEquals(5_500, g.payIn("c40", 10_000)); assertEquals(0, g.payIn("c40", 20_000))
        assertTrue(g.pay("c40")); assertNull(g.payIn("c40", 30_000)); assertFalse(g.pay("c40"))
        // bolak-balik lalu membuka ulang gulungan: tetap tidak dobel
        g.enter("c41", 31_000); g.enter("c40", 32_000); g.reachedEnd("c40"); g.restart(); assertNull(g.payIn("c40", 99_000))
    }

    @Test fun `chapter yang dilewati cepat tidak dapat EXP dan waktunya tidak bertambah di chapter lain`() {
        val g = ReaderGuard(15_500)
        g.enter("c40", 0); g.reachedEnd("c40"); g.enter("c41", 3_000)
        assertEquals(12_500, g.payIn("c40", 100_000))
        g.enter("c40", 100_000); assertEquals(2_500, g.payIn("c40", 110_000)); assertEquals(0, g.payIn("c40", 112_500))
    }

    /** Membaca dari chapter 40 sampai habis, bolak-balik di tiap pembatas. */
    @Test fun `simulasi baca sampai chapter terakhir`() {
        var parts = listOf(part("c40", 17)); val g = ReaderGuard(); val asked = ArrayList<String>(); val hist = ArrayList<String>(); val paid = ArrayList<String>()
        var now = 0L; var row = 0; var most = 0
        fun look(at: Int) {
            now += 2_000
            val s = ReaderStrip.at(parts, at); val id = parts[s.part].id
            g.enter(id, now); if (g.ahead(s.part) && hist.lastOrNull() != id) hist += id
            if (s.divider) g.reachedEnd(id)
            if (g.payIn(id, now) == 0L && g.pay(id)) paid += id
            if (ReaderStrip.wantsNext(parts, s)) ReaderStrip.nextOf(chapters, parts)?.let { asked += it.id; parts = ReaderStrip.append(parts, part(it.id, 17)) }
            most = maxOf(most, parts.lastIndex - s.part)
        }
        while (row < ReaderStrip.divider(parts, parts.lastIndex)) {
            row++; look(row)
            if (ReaderStrip.at(parts, row).divider && row + 1 < ReaderStrip.divider(parts, parts.lastIndex)) repeat(3) { look(row + 1); look(row - 2); look(row) }
        }
        val all = (40..45).map { "c$it" }
        assertEquals(all.drop(1), asked); assertEquals(all, hist); assertEquals(all, paid); assertEquals(1, most)
        assertNull(ReaderStrip.nextOf(chapters, parts))
    }
}
