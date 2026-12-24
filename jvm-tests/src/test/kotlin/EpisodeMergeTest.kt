import com.ninonime.app.data.source.EpRow
import com.ninonime.app.data.source.EpisodeMerge
import com.ninonime.app.data.source.EpisodeReleaseKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull

class EpisodeMergeTest {
    @Test fun normalizesLeadingZerosAndDecimals() {
        assertEquals("1", EpisodeMerge.normNumber("01"))
        assertEquals("1", EpisodeMerge.normNumber("001"))
        assertEquals("1.5", EpisodeMerge.normNumber("001.50"))
        assertEquals("12.5", EpisodeMerge.normNumber("12.5"))
        assertEquals("12", EpisodeMerge.normNumber("Episode 12"))
        assertEquals("3", EpisodeMerge.normNumber("#03"))
        assertEquals("0", EpisodeMerge.normNumber("00"))
        assertNull(EpisodeMerge.normNumber("abc"))
        assertNull(EpisodeMerge.normNumber(""))
        assertEquals(12.5, EpisodeMerge.numberValue("12.50"))
        assertEquals(1.0, EpisodeMerge.numberValue("01"))
        assertNull(EpisodeMerge.numberValue("x"))
    }

    @Test fun mergeFirstAvailableByNormalizedNumber() {
        val groups = listOf(
            EpisodeMerge.Group("samehadaku", "Frieren", "TV", listOf(
                EpRow(n = 1, title = "Eps 1", key = "same|ep1", noText = "1"),
                EpRow(n = 2, title = "Eps 2", key = "same|ep2", noText = "2"),
            )),
            EpisodeMerge.Group("nino4", "Frieren Sub Indo", "TV", listOf(
                EpRow(n = 1, title = "Backup 1", key = "nino4|ep1", noText = "01"),
                EpRow(n = 3, title = "Backup 3", key = "nino4|ep3", noText = "003.0"),
                EpRow(n = 12, title = "Backup 12.5", key = "nino4|ep12.5", noText = "12.5"),
            )),
            // judul ternormalisasi beda -> seluruh kelompok diabaikan
            EpisodeMerge.Group("nino3", "Frieren Movie", "Movie", listOf(
                EpRow(n = 4, title = "Movie", key = "nino3|ep4", noText = "4"),
            )),
        )
        val merged = EpisodeMerge.merge("Frieren", "TV", groups)
        assertEquals(listOf("1", "2", "3", "12.5"), merged.map { it.noText })
        // episode 1 dari sumber utama (first available), bukan ditimpa backup
        assertEquals("same|ep1", merged[0].key)
        assertEquals("samehadaku", merged[0].sourceId)
        assertEquals("nino4|ep3", merged[2].key)
        assertEquals("nino4", merged[2].sourceId)
        assertEquals(12, merged[3].n)
    }

    @Test fun mergeSkipsDuplicateNumbersInsideOneGroup() {
        val merged = EpisodeMerge.merge("Frieren", "TV", listOf(
            EpisodeMerge.Group("nino4", "Frieren", "TV", listOf(
                EpRow(n = 1, title = "A", key = "a", noText = "1"),
                EpRow(n = 1, title = "B", key = "b", noText = "01"),
            )),
        ))
        assertEquals(1, merged.size)
        assertEquals("a", merged.single().key)
    }

    @Test fun releaseKeyUsesNormalizedTitleAndEpisodeNotUrl() {
        val a = EpisodeReleaseKey.of("Frieren Sub Indo", "TV", "01")
        val b = EpisodeReleaseKey.of("frieren", "TV", 1)
        assertEquals("frieren|1", a)
        assertEquals(a, b)
        assertEquals("frieren|12.5", EpisodeReleaseKey.of("Frieren", "TV", "12.50"))
        assertEquals("frieren|m|1", EpisodeReleaseKey.of("Frieren", "Movie", 1))
        assertNotEquals(EpisodeReleaseKey.of("Frieren", "TV", 1), EpisodeReleaseKey.of("Frieren", "TV", 2))
        assertNotEquals(EpisodeReleaseKey.of("Frieren", "TV", 1), EpisodeReleaseKey.of("Frieren", "Movie", 1))
        assertNull(EpisodeReleaseKey.of("", "TV", 1))
        assertNull(EpisodeReleaseKey.of("Frieren", "TV", "abc"))
        assertEquals("frieren", EpisodeReleaseKey.animeKey("Frieren Sub Indo", "TV"))
    }
}
