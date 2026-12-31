import com.ninonime.app.data.UpdateListState
import com.ninonime.app.data.UpdateListState.Foot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UpdateListStateTest {
    private fun of(
        filter: String = "all", shown: Int = 0, limit: Int = 9, more: Boolean = true,
        anime: Boolean = false, animeFailed: Boolean = false, donghua: Boolean = false, donghuaFailed: Boolean = false,
    ) = UpdateListState.of(filter, shown, limit, 9, more, anime, animeFailed, donghua, donghuaFailed)

    /** Kotak kosong di bawah tombol: donghua sudah tampil, anime masih dimuat. */
    @Test fun donghuaDatangDuluTanpaKotakKosong() {
        val s = of(shown = 12, anime = true)
        assertFalse(s.skeleton); assertTrue(s.button); assertEquals(Foot.LOADING, s.foot)
    }

    @Test fun kerangkaDanTombolTidakPernahBersamaan() {
        val b = listOf(false, true)
        for (f in listOf("all", "anime", "donghua")) for (n in listOf(0, 3, 9, 40)) for (m in b) for (a in b) for (af in b) for (d in b) for (df in b) {
            val s = of(f, n, 9, m, a, af, d, df)
            assertFalse("$f $n", s.skeleton && (s.button || s.foot != Foot.NONE || n > 0))
            assertFalse("tombol tanpa kartu: $f", s.button && n == 0)
        }
    }

    @Test fun disaringAnimeSelagiAnimeDimuat() {
        val s = of("anime", anime = true)
        assertTrue(s.skeleton); assertFalse(s.button); assertEquals(Foot.NONE, s.foot)
    }

    @Test fun kosongAtauGagalTanpaWadah() {
        assertEquals(UpdateListState(false, false, false, Foot.NONE), of(more = false))
        assertEquals(UpdateListState(false, false, false, Foot.FAILED), of(animeFailed = true))
        assertEquals(UpdateListState(false, true, false, Foot.FAILED), of(shown = 12, animeFailed = true))
    }

    @Test fun saringanHanyaMelihatDaftarnyaSendiri() {
        assertEquals(UpdateListState(false, false, false, Foot.NONE), of("donghua", shown = 5, anime = true, animeFailed = true))
        assertEquals(UpdateListState(false, true, false, Foot.NONE), of("anime", shown = 9, donghua = true, donghuaFailed = true))
        assertTrue(of("donghua", donghua = true).skeleton)
    }

    @Test fun tombolMengikutiBlokYangDibuka() {
        assertTrue(of(shown = 30, limit = 9, more = false).button)
        assertFalse(of(shown = 30, limit = 36, more = false).button)
        assertTrue(of(shown = 30, limit = 36, more = true).button)
        assertFalse(of("donghua", shown = 30, limit = 36, more = true).button)
    }

    @Test fun tampilkanLebihSedikitHanyaSetelahDibuka() {
        assertFalse("baru satu blok", of(shown = 30, limit = 9).fewer)
        assertTrue(of(shown = 30, limit = 18).fewer)
        assertTrue("sudah habis pun masih bisa diringkas", of(shown = 30, limit = 36, more = false).fewer)
        assertFalse("kartunya tidak sampai dua blok", of(shown = 7, limit = 18, more = false).fewer)
    }
}
