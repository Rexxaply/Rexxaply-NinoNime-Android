import com.ninonime.app.ui.player.ResRow.Stream
import com.ninonime.app.ui.player.ResRow.Track
import com.ninonime.app.ui.player.resolutionRows
import kotlin.test.Test
import kotlin.test.assertEquals

class ResolutionRowsTest {
    private fun rows(labels: List<String>, current: Int, heights: List<Int>) = resolutionRows(labels.indices.toList(), { labels[it] }, current, heights)

    @Test fun `server dengan daftar resolusi tampil satu kali (NinoNime 4 Drive)`() =
        assertEquals(listOf(Stream(0), Stream(1), Stream(2)), rows(listOf("720p", "480p", "360p"), 0, listOf(0, 720)))

    @Test fun `HLS murni tetap punya Otomatis dan semua resolusinya`() {
        assertEquals(listOf(Track(0), Track(1), Track(2)), rows(listOf("Auto"), 0, listOf(0, 1080, 720)))
        assertEquals(listOf(Track(0), Track(1), Track(2)), rows(listOf("1080p"), 0, listOf(0, 1080, 720)))
    }

    @Test fun `satu berkas MP4 cukup satu baris`() = assertEquals(listOf(Stream(0)), rows(listOf("720p"), 0, listOf(0, 720)))

    @Test fun `entri adaptif di antara entri bernomor tidak mengulang resolusi yang sudah ada`() =
        assertEquals(listOf(Track(0), Track(1), Stream(1)), rows(listOf("Auto", "720p"), 0, listOf(0, 1080, 720)))

    @Test fun `entri bernomor yang diputar tidak memunculkan pilihan adaptif`() =
        assertEquals(listOf(Stream(0), Stream(1)), rows(listOf("Auto", "720p"), 1, listOf(0, 1080, 720)))

    @Test fun `berkas unduhan tanpa daftar server`() {
        assertEquals(listOf(Track(1)), rows(emptyList(), -1, listOf(0, 720)))
        assertEquals(emptyList(), rows(emptyList(), -1, emptyList()))
    }
}
