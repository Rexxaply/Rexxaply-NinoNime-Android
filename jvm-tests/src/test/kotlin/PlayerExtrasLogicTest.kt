import com.ninonime.app.data.ContentCategory
import com.ninonime.app.ui.player.DataSaver
import com.ninonime.app.ui.player.ReportLogic
import com.ninonime.app.ui.player.SleepLogic
import com.ninonime.app.ui.player.SubStyle
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PlayerExtrasLogicTest {
    @Test fun labelTimer() {
        assertEquals("15:00", SleepLogic.label(15 * 60_000L))
        assertEquals("1:00:00", SleepLogic.label(3_600_000L))
        assertEquals("00:01", SleepLogic.label(1L))
        assertEquals("00:00", SleepLogic.label(-5L))
        assertEquals(0L, SleepLogic.remaining(10L, 20L))
    }

    @Test fun gayaSubtitleTersimpanDanRusak() {
        val s = SubStyle(3, 1, 2, 1)
        assertEquals(s, SubStyle.decode(s.encode()))
        assertEquals(SubStyle(), SubStyle.decode(null))
        assertEquals(SubStyle(), SubStyle.decode("ngawur"))
        assertEquals(SubStyle(size = 2), SubStyle.decode("2,99,-1"))
        assertFalse(SubStyle(size = 3, position = 2).overridesEmbedded)
        assertTrue(SubStyle(color = 1).overridesEmbedded)
    }

    @Test fun hematDataMemilihResolusi() {
        assertEquals(2, DataSaver.pick(listOf(1080, 720, 480, 360)))
        assertEquals(1, DataSaver.pick(listOf(1080, 720)))      // semua di atas batas → terendah
        assertEquals(-1, DataSaver.pick(listOf(0, 0)))
        assertEquals(480, DataSaver.heightOf("MP4 480p"))
        assertEquals(0, DataSaver.heightOf("Direct"))
    }

    @Test fun hematDataTetapDiServerYangSama() {
        val names = listOf("Filedon", "Filedon #2", "Filedon", "PixelDrain", "Filedon")
        val web = listOf(false, false, false, false, true)
        val q = listOf("1080p", "480p", "720p", "360p", "360p")
        assertEquals(1, DataSaver.sibling(names, web, q, 0))
        assertEquals(2, DataSaver.sibling(names, web, q, 0) { it != 1 })      // saudara yang gagal dilewati
        assertEquals(3, DataSaver.sibling(names, web, q, 3))
        assertEquals(0, DataSaver.sibling(listOf("A"), listOf(false), listOf("Direct"), 0))
    }

    @Test fun laporanTidakMemuatDelapanBelasPlus() {
        assertFalse(ReportLogic.canReport(ContentCategory.MATURE, false, "PixelDrain"))
        assertFalse(ReportLogic.canReport(ContentCategory.ANIME, true, null))
        assertFalse(ReportLogic.canReport(ContentCategory.ANIME, false, "Unduhan"))
        assertFalse(ReportLogic.canReport(null, false, null))
        assertTrue(ReportLogic.canReport(ContentCategory.DRAMA, false, null))
        assertEquals("Filedon", ReportLogic.serverName("Filedon #2", false))
        assertEquals("Mega (WEB)", ReportLogic.serverName("Mega", true))
    }
}
