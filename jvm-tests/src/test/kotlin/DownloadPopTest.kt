import com.ninonime.app.data.download.DlPhase
import com.ninonime.app.data.download.DlSnap
import com.ninonime.app.data.download.DlText
import com.ninonime.app.data.download.PopState
import com.ninonime.app.data.download.SpeedMeter
import com.ninonime.app.data.download.end
import com.ninonime.app.data.download.guessTotal
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DownloadPopTest {
    private val mb = 1048576L
    private fun open() = PopState().seen(emptySet())

    @Test fun `unduhan baru terbuka besar lalu mengecil`() {
        val s = open().seen(setOf("e1"))
        assertTrue(s.expanded); assertEquals(1, s.turn)
        assertFalse(s.collapse().expanded)
        assertEquals(5_000L, PopState.OPEN_MS)
    }

    @Test fun `antrean lama saat aplikasi dibuka hanya tampil mini`() = assertFalse(PopState().seen(setOf("e1", "e2")).expanded)

    @Test fun `episode berikutnya di antrean tidak membukanya lagi`() {
        val s = open().seen(setOf("e1", "e2", "e3")).collapse()
        assertEquals(s, s.seen(setOf("e2", "e3")))
        assertFalse(s.seen(setOf("e3")).expanded)
    }

    @Test fun `unduhan tambahan membukanya lagi dan mengulang hitungan`() {
        val s = open().seen(setOf("e1")).collapse().seen(setOf("e1", "b1"))
        assertTrue(s.expanded); assertEquals(2, s.turn)
    }

    @Test fun `sekali ditutup tidak muncul lagi selama antreannya masih ada`() {
        var s = open().seen(setOf("e1", "e2")).dismiss()
        assertTrue(s.dismissed); assertFalse(s.expanded)
        s = s.seen(setOf("e2"))                 // episode pertama selesai
        s = s.seen(setOf("e2", "e3"))           // antreannya ditambah
        assertTrue(s.dismissed); assertFalse(s.expanded)
        s = s.seen(setOf("e3")).collapse()
        assertTrue(s.dismissed)
    }

    @Test fun `antrean baru sesudah yang ditutup habis tampil lagi`() {
        val s = open().seen(setOf("e1")).dismiss().seen(emptySet())
        assertFalse(s.dismissed)
        assertTrue(s.seen(setOf("e2")).expanded)
    }

    @Test fun `teks angka`() {
        assertEquals("5.7 MB/s", DlText.speed((5.7 * mb).toLong()))
        assertEquals("50 KB/s", DlText.speed(50 * 1024L))
        assertEquals("", DlText.speed(0))
        assertEquals("42%", DlText.percent(.42f)); assertEquals("100%", DlText.percent(1.3f))
        assertEquals("110 MB / 262 MB", DlText.progress(110 * mb, 262 * mb))
        assertEquals("110 MB", DlText.progress(110 * mb, 0))
        assertEquals("12 MB / ±48 MB", DlText.progress(12 * mb, 48 * mb, guess = true))
        assertEquals("1.5 GB", DlText.size(1536 * mb))
        assertEquals("A · C", DlText.line("A", "", "C"))
    }

    @Test fun `perkiraan ukuran komik`() {
        assertEquals(0L, guessTotal(5 * mb, .01f)); assertEquals(0L, guessTotal(0, .5f))
        assertEquals(40 * mb, guessTotal(10 * mb, .25f))
    }

    @Test fun `kecepatan dihitung per jendela waktu`() {
        val m = SpeedMeter(700)
        assertEquals(0L, m.add(1000, 10_000))
        assertEquals(0L, m.add(1000, 10_300))
        assertEquals(3000L, m.add(1000, 11_000))
        assertEquals(3000L, m.add(500, 11_200))
        m.reset(); assertEquals(0L, m.value)
    }

    @Test fun `keadaan akhir`() {
        val s = DlSnap("e1", "Judul", "", "Episode 1", DlPhase.RUNNING, .97f, 97 * mb, 100 * mb, 5 * mb)
        s.end(DlPhase.DONE).let { assertEquals("Selesai", it.speedText); assertEquals("100%", it.percentText); assertEquals("100 MB / 100 MB", it.sizeText) }
        s.end(DlPhase.FAILED).let { assertEquals("Gagal", it.speedText); assertEquals("97%", it.percentText) }
        assertEquals("Menyiapkan", s.copy(speed = 0).speedText)
        assertEquals("Mengekstrak", s.copy(speed = 0, note = "Mengekstrak").speedText)
    }
}
