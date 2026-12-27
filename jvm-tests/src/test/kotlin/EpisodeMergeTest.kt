import com.ninonime.app.data.source.EpRow
import com.ninonime.app.data.source.EpisodeMerge
import com.ninonime.app.data.source.EpisodeReleaseKey
import com.ninonime.app.data.source.RegularBackup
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

    @Test fun mergeKeepsTvBdAndSpecialsBdApart() {
        val tv = "Isekai Meikyuu de Harem wo"
        val bd = "$tv BD"
        val sp = "$tv Specials BD"
        val groups = listOf(
            EpisodeMerge.Group("same", tv, "TV", listOf(EpRow(n = 1, title = "TV 1", key = "tv1", noText = "1"))),
            EpisodeMerge.Group("nino4", bd, "BD", listOf(
                EpRow(n = 1, title = "BD 1", key = "bd1", noText = "1"),
                EpRow(n = 2, title = "BD 2", key = "bd2", noText = "2"),
            )),
            EpisodeMerge.Group("nino4", sp, "Special", listOf(EpRow(n = 1, title = "SP 1", key = "sp1", noText = "1"))),
        )
        val tvMerged = EpisodeMerge.merge(tv, "TV", groups)
        assertEquals(listOf("1"), tvMerged.map { it.noText })
        assertEquals("tv1", tvMerged.single().key)
        val bdMerged = EpisodeMerge.merge(bd, "BD", groups)
        assertEquals(listOf("1", "2"), bdMerged.map { it.noText })
        assertEquals(listOf("bd1", "bd2"), bdMerged.map { it.key })
        val spMerged = EpisodeMerge.merge(sp, "Special", groups)
        assertEquals(listOf("sp1"), spMerged.map { it.key })
    }

    @Test fun mergeAnotherBdWithAnotherBdOvaAddsOvaEpisode() {
        val n4Eps = (1..12).map { EpRow(n = it, title = "NinoNime 4 $it", key = "nino4|ep$it", noText = it.toString().padStart(2, '0')) }
        val alqEps = (1..12).map { EpRow(n = it, title = "NinoNime 5 $it", key = "/another/|ep|$it", noText = it.toString()) } +
            EpRow(n = 13, title = "OVA", key = "/another/|ep|OVA", noText = "OVA")
        val merged = EpisodeMerge.merge(
            "Another BD", "BD",
            listOf(
                EpisodeMerge.Group("nino4", "Another BD", "BD", n4Eps),
                EpisodeMerge.Group("alqanime", "Another BD + OVA", "BD", alqEps),
            ),
        )
        // episode reguler 1..12 tetap dari primary, episode OVA dari NinoNime 5 masuk di belakang
        assertEquals((1..12).map { it.toString() } + "OVA", merged.map { it.noText })
        assertEquals("nino4|ep1", merged.first().key)
        assertEquals(12, merged.filter { it.sourceId == "nino4" }.size)
        assertEquals(listOf("OVA"), merged.filter { it.sourceId == "alqanime" }.map { it.noText })
        assertEquals("/another/|ep|OVA", merged.last().key)
        // episode reguler 1..12 NinoNime 5 terpetakan ke nomor yang sama sebagai cadangan server
        for (n in 1..12) {
            val found = RegularBackup.pickEpisode(n.toString(), alqEps) { it.noText }
            assertEquals("/another/|ep|$n", found?.key)
        }
        assertEquals("/another/|ep|OVA", RegularBackup.pickEpisode("OVA", alqEps) { it.noText }?.key)
        // TV dan BD tetap terpisah
        val tvMerged = EpisodeMerge.merge("Another", "TV", listOf(
            EpisodeMerge.Group("nino4", "Another BD", "BD", n4Eps),
            EpisodeMerge.Group("alqanime", "Another BD + OVA", "BD", alqEps),
        ))
        assertEquals(emptyList(), tvMerged)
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
        // TV, BD, dan Specials BD tidak pernah berbagi kunci rilis
        val tv = EpisodeReleaseKey.of("Isekai Meikyuu de Harem wo", "TV", 1)
        val bd = EpisodeReleaseKey.of("Isekai Meikyuu de Harem wo BD", "BD", 1)
        val sp = EpisodeReleaseKey.of("Isekai Meikyuu de Harem wo Specials BD", "Special", 1)
        assertEquals(3, setOf(tv, bd, sp).size)
        assertEquals(bd, EpisodeReleaseKey.of("Isekai Meikyuu de Harem wo Blu-ray", "BD", 1))
        assertNull(EpisodeReleaseKey.of("", "TV", 1))
        assertNull(EpisodeReleaseKey.of("Frieren", "TV", "abc"))
        assertEquals("frieren", EpisodeReleaseKey.animeKey("Frieren Sub Indo", "TV"))
    }

    private fun rows(vararg t: String) = t.map { EpRow(n = it.toDoubleOrNull()?.toInt() ?: 0, title = it, key = it, noText = it) }

    @Test fun decimalEpisodeDoesNotReplaceTheWholeOne() {
        val r = rows("11", "12", "12.5", "13", "OVA")
        val codes = EpisodeMerge.codes(r)
        assertEquals(listOf(11, 12, 14, 13, 15), codes)
        assertEquals(r.size, codes.toSet().size)
        assertEquals("12", r[codes.indexOf(12)].key)
    }

    @Test fun codesForUnusualLists() {
        assertEquals(listOf(1, 2, 3), EpisodeMerge.codes(rows("01", "002", "3.0")))      // "3.0" tetap episode bulat
        assertEquals(listOf(1, 2), EpisodeMerge.codes(rows("OVA", "Special")))
        assertEquals(listOf(0, 1, 2), EpisodeMerge.codes(rows("0", "1", "0.5")))
        assertEquals(emptyList(), EpisodeMerge.codes(emptyList()))
    }

    @Test fun decimalAndSpecialKeepTheirOwnLabel() {
        assertEquals("Episode 12.5", EpisodeMerge.label("12.5", "Episode 14"))
        assertEquals("Ep 12.5", EpisodeMerge.label(" 012.50 ", "Ep 14"))
        assertEquals("12.5", EpisodeMerge.label("12.5", "14"))
        assertEquals("OVA", EpisodeMerge.label("OVA", "Episode 15"))
        assertEquals("Episode 13", EpisodeMerge.label("13", "Episode 13"))
        assertEquals("S2 · E5", EpisodeMerge.label("5", "S2 · E5"))
        assertEquals("Episode 3", EpisodeMerge.label("", "Episode 3"))
    }
}
