import com.ninonime.app.data.source.drama.VipKeys
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VipKeysTest {
    // Baris API `search.php` untuk Blind (2022): type=series + judul berakhiran "- Series" → kartu Series.
    @Test fun seriesRowStaysSeries() {
        assertTrue(VipKeys.isSeriesCard("series", "Blind (2022) - Series"))
        assertEquals("s:/blind-2022", VipKeys.of(VipKeys.isSeriesCard("series", "Blind (2022) - Series"), "/blind-2022"))
    }

    @Test fun seriesDetectedFromTitleWhenTypeMissing() {
        assertTrue(VipKeys.isSeriesCard(null, "Blind (2022) - Series"))
        assertTrue(VipKeys.isSeriesCard("", "Blind (2022) - Series"))
        assertFalse(VipKeys.isSeriesCard("movie", "Blind (2023)"))
        assertFalse(VipKeys.isSeriesCard(null, "Blind (2022)"))
    }

    @Test fun movieAndSeriesPrefixes() {
        assertEquals("m:/blind-2023", VipKeys.of(false, "/blind-2023"))
        assertEquals("s:/blind-2022", VipKeys.of(true, "/blind-2022"))
    }

    // Referensi episode Series tidak boleh dibiarkan memakai kunci film walau kandidatnya berkunci m:.
    @Test fun seriesReferenceForcesSeriesKey() {
        assertEquals("s:/blind-2022", VipKeys.forceSeries("m:/blind-2022", series = true))
        assertEquals("m:/blind-2023", VipKeys.forceSeries("m:/blind-2023", series = false))
        assertEquals("s:/blind-2022", VipKeys.forceSeries("s:/blind-2022", series = true))
    }
}
