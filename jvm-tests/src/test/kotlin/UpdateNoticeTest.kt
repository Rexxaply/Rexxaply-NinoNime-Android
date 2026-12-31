import com.ninonime.app.data.UpdateNotice
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateNoticeTest {
    private fun open(settled: Boolean = true, offerable: Boolean = true, asked: Boolean = false, installing: Boolean = false, downloading: Boolean = false) =
        UpdateNotice.open(settled, offerable, asked, installing, downloading)

    @Test fun diberitahukanHanyaSaatTidakMengganggu() {
        assertTrue(open())
        assertFalse("animasi pembuka / catatan versi masih tampil", open(settled = false))
        assertFalse("di WiFi menunggu unduhan diam-diam", open(offerable = false))
        assertFalse("dari notifikasi: sudah ada dialognya", open(asked = true))
        assertFalse("layar unduh/pasang sedang terbuka", open(installing = true))
        assertFalse("unduhan anime/komik jangan terputus", open(downloading = true))
    }

    @Test fun diPemutarSekaliPerVersi() {
        fun go(open: Boolean = true, inPlayer: Boolean = true, loading: Boolean = false, version: String = "2.4.0", told: String = "") =
            UpdateNotice.startInPlayer(open, inPlayer, loading, version, told)
        assertTrue(go())
        assertFalse("sudah tampil, ditutup, atau terlihat di Beranda", go(told = "2.4.0"))
        assertTrue("versi yang lebih baru lagi boleh", go(version = "2.4.1", told = "2.4.0"))
        assertFalse(go(open = false)); assertFalse(go(inPlayer = false)); assertFalse(go(loading = true)); assertFalse(go(version = ""))
        assertEquals(10_000L, UpdateNotice.PLAYER_MS)
    }

    @Test fun bilahBerandaMenempelSaatDigulir() {
        assertEquals(96, UpdateNotice.top(0, 0, 96, 10))
        assertEquals(56, UpdateNotice.top(0, 40, 96, 10))
        assertEquals(10, UpdateNotice.top(0, 86, 96, 10))
        assertEquals(10, UpdateNotice.top(0, 900, 96, 10))
        assertEquals(10, UpdateNotice.top(3, 0, 96, 10))
    }

    @Test fun namaVersi() {
        assertEquals("v2.3.608", UpdateNotice.name("2.3.608-dev"))
        assertEquals("v2.4.0", UpdateNotice.name("2.4.0"))
    }
}
