import com.ninonime.app.ui.player.SubtitleLogic
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class SubtitleDedupeTest {
    @Test fun sameLanguageAndLabelCollapse() {
        val keys = listOf(
            SubtitleLogic.dedupeKey("id", "Indonesia", false),
            SubtitleLogic.dedupeKey("ind", "indonesia ", false),   // kode 3 huruf + beda huruf besar/spasi
            SubtitleLogic.dedupeKey("en", "English", false),
            SubtitleLogic.dedupeKey("id", "Indonesia", true),       // forced = trek lain
        )
        assertEquals(listOf(0, 2, 3), SubtitleLogic.firstOfEach(keys))
        assertNotEquals(keys[0], keys[3])
    }
    @Test fun emptyAndOrder() {
        assertEquals(emptyList(), SubtitleLogic.firstOfEach(emptyList()))
        assertEquals(listOf(0, 1, 2), SubtitleLogic.firstOfEach(listOf("a", "b", "c")))
    }
}
