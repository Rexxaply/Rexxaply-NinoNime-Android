import com.ninonime.app.data.source.alqanime.AlqanimeAdult
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals
import kotlin.test.assertTrue

class AlqanimeAdultTest {
    @Test fun `hentong dan hentai terdeteksi erotica dan ecchi tidak`() {
        for (g in listOf("Hentong", "hentong", "Hentai", "Hentai, Action", "Hentong|Fantasy", "A / Hentai", "Erotica, Hentong")) {
            assertTrue(AlqanimeAdult.isHentongGenre(g), g)
        }
        for (g in listOf("Erotica", "Ecchi", "Action", "Erotica, Ecchi", "Slice of Life", "", "Hentongx", "Hentai2")) {
            assertFalse(AlqanimeAdult.isHentongGenre(g), g)
        }
        assertTrue(AlqanimeAdult.isHentongGenres(listOf("Action", "Hentong")))
        assertFalse(AlqanimeAdult.isHentongGenres(listOf("Action", "Erotica", "Ecchi")))
        assertFalse(AlqanimeAdult.isHentongGenres(emptyList()))
    }

    @Test fun `slug hentong dan jalur isolasi`() {
        assertEquals("tag/hentong", AlqanimeAdult.slugOf("/Tag/Hentong/"))
        assertTrue(AlqanimeAdult.isHentongPath("/tag/hentong/", setOf("tag/hentong")))
        assertTrue(AlqanimeAdult.isHentongPath("/tag/Hentong", setOf("/tag/hentong/")))
        assertFalse(AlqanimeAdult.isHentongPath("/tag/hentai/", setOf("tag/hentong")))
        assertFalse(AlqanimeAdult.isHentongPath("/", setOf("tag/hentong")))
        assertFalse(AlqanimeAdult.isHentongPath("", setOf("tag/hentong")))
    }

    @Test fun `dedupeTitle menyamakan judul Nekopoi dan Alqanime tanpa memfilter erotica`() {
        val a = AlqanimeAdult.dedupeTitle("Kanojo x Kanojo [BD] Sub Indo")
        val b = AlqanimeAdult.dedupeTitle("Kanojo x Kanojo Sub Indo Batch (Episode 01 – 08) Uncensored")
        assertEquals("kanojo x kanojo", a)
        assertEquals(a, b)
        assertEquals("kanojo x kanojo", AlqanimeAdult.dedupeTitle("Kanojo: X Kanojo!! [Sub Indo] [1080p] Uncensored Episode 05"))
        assertEquals(
            AlqanimeAdult.dedupeTitle("Erotica Title [BD]"),
            AlqanimeAdult.dedupeTitle("Erotica Title Sub Indo (Episode 01 - 02)"),
        )
        assertTrue(AlqanimeAdult.dedupeTitle("Erotica Title").isNotEmpty())
        assertEquals("kanojo x kanojo 2", AlqanimeAdult.dedupeTitle("Kanojo x Kanojo 2 Sub Indo"))
        assertNotEquals(a, AlqanimeAdult.dedupeTitle("Kanojo x Kanojo 2"))
        assertEquals("", AlqanimeAdult.dedupeTitle(""))
        assertEquals("", AlqanimeAdult.dedupeTitle("  [BD] (Sub Indo)  "))
    }
}
