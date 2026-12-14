import com.ninonime.app.data.EpCode
import com.ninonime.app.data.source.drama.DramaEpisodeMerge
import com.ninonime.app.data.source.drama.EpSlot
import kotlin.test.Test
import kotlin.test.assertEquals

class DramaEpisodeMergeTest {
    @Test fun unionAddsNewerBackupEpisodeWithoutOverwritingSeason1() {
        val primary = listOf(
            EpSlot(1, 1, "episode|signal|1|1|p1"),
            EpSlot(1, 4, "episode|signal|1|4|p4"),
            EpSlot(2, 1, "episode|signal|2|1|p21"),
            EpSlot(2, 3, "episode|signal|2|3|p23"),
        )
        val vipBackup = listOf(
            EpSlot(1, 4, "vip_ep|s:/signal-season-1-episode-4-2016"),
            EpSlot(2, 3, "vip_ep|s:/signal-season-2-episode-3-2016"),
            EpSlot(2, 4, "vip_ep|s:/signal-season-2-episode-4-2016"),
        )

        val merged = DramaEpisodeMerge.union(primary, listOf(vipBackup))
        assertEquals(
            listOf(1 to 1, 1 to 4, 2 to 1, 2 to 3, 2 to 4),
            merged.map { it.season to it.no },
        )
        // Episode bersama tetap memakai kunci utama agar server utama + cadangan bergabung
        assertEquals("episode|signal|1|4|p4", merged.first { it.season == 1 && it.no == 4 }.key)
        assertEquals("episode|signal|2|3|p23", merged.first { it.season == 2 && it.no == 3 }.key)
        // Episode baru S2E4 hanya ada di cadangan → otomatis masuk & tidak menimpa S1E4
        val s2e4 = merged.first { it.season == 2 && it.no == 4 }
        assertEquals("vip_ep|s:/signal-season-2-episode-4-2016", s2e4.key)
        assertEquals(EpCode.code(2, 4), s2e4.code)
    }

    @Test fun unionAppendsEntireNewSeasonFromBackup() {
        val primary = listOf(
            EpSlot(1, 1, "ep|1|1"),
            EpSlot(1, 2, "ep|1|2"),
        )
        val backup = listOf(
            EpSlot(1, 1, "vip_ep|s:/show-season-1-episode-1"),
            EpSlot(2, 1, "vip_ep|s:/show-season-2-episode-1"),
            EpSlot(2, 2, "vip_ep|s:/show-season-2-episode-2"),
        )
        val merged = DramaEpisodeMerge.union(primary, listOf(backup))
        assertEquals(listOf(1 to 1, 1 to 2, 2 to 1, 2 to 2), merged.map { it.season to it.no })
        assertEquals("vip_ep|s:/show-season-2-episode-1", merged[2].key)
    }

    @Test fun unionNormalizesSeasonlessPrimaryWhenBackupHasSeasons() {
        val primary = listOf(EpSlot(0, 1, "ep|1"), EpSlot(0, 2, "ep|2"))
        val backup = listOf(EpSlot(1, 2, "vip|1|2"), EpSlot(1, 3, "vip|1|3"), EpSlot(2, 1, "vip|2|1"))
        val merged = DramaEpisodeMerge.union(primary, listOf(backup))
        assertEquals(listOf(1 to 1, 1 to 2, 1 to 3, 2 to 1), merged.map { it.season to it.no })
        assertEquals("ep|2", merged.first { it.season == 1 && it.no == 2 }.key)
        assertEquals("vip|1|3", merged.first { it.season == 1 && it.no == 3 }.key)
    }
}
