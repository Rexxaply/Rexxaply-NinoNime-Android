import com.ninonime.app.data.MatureGuard
import kotlin.test.Test
import kotlin.test.assertEquals

class MatureGuardTest {
    @Test fun `tag loli dan shota disembunyikan`() {
        for (t in listOf("Loli", "loli", "LOLICON", "Lolita", " Shota ", "Shotacon")) assertEquals(true, MatureGuard.hiddenGenre(t), t)
    }

    @Test fun `tag biasa tetap tampil`() {
        for (t in listOf("Schoolgirl", "School Life", "Romance", "Action", "Vanilla", "Teen", "SMA", "")) assertEquals(false, MatureGuard.hiddenGenre(t), t)
        assertEquals(listOf("Romance", "Schoolgirl", "Vanilla"), MatureGuard.filterGenres(listOf("Romance", "Loli", "Schoolgirl", "Shota", "Vanilla")))
    }
}
