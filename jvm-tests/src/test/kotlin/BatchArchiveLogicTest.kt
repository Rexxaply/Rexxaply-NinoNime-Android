import com.ninonime.app.data.download.BatchArchiveLogic
import com.ninonime.app.data.download.BatchOfflineState
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BatchArchiveLogicTest {
    private data class Cand(val block: Int, val hoster: String, val url: String)

    @Test fun `satu blok banyak hoster hanya mengunduh hoster pertama yang berhasil`() = runBlocking {
        val candidates = listOf(
            Cand(0, "ACEFILE", "ace"),
            Cand(0, "PIXELDRAIN", "pixel"),
            Cand(0, "GDRIVE", "drive-1"),
            Cand(0, "GDRIVE", "drive-2"),
            Cand(1, "GDRIVE", "drive3"),
            Cand(1, "PIXELDRAIN", "pixel2"),
            Cand(1, "ACEFILE", "ace2"),
        )
        val tried = mutableListOf<String>()
        val groupSizes = mutableListOf<Int>()
        val rank = mapOf("GDRIVE" to 0, "PIXELDRAIN" to 1, "ACEFILE" to 2)
        val result = BatchArchiveLogic.firstSuccessPerBlock(
            candidates = candidates,
            blockOf = { it.block },
            hosterOf = { it.hoster },
            rankOf = { rank[it] ?: 9 },
            attempt = { group ->
                val key = "${group.first().block}:${group.first().hoster}"
                tried += key
                groupSizes += group.size
                when (key) {
                    "0:GDRIVE" -> "drive-ok"
                    "1:GDRIVE" -> null
                    "1:PIXELDRAIN" -> "pixel-ok"
                    else -> "fallback-tidak-seharusnya"
                }
            },
        )
        // Blok 0: Google Drive berhasil → PixelDrain & AceFile tidak dicoba sama sekali.
        // Blok 1: Google Drive gagal → PixelDrain dicoba dan berhasil → AceFile tidak dicoba.
        assertEquals(listOf("0:GDRIVE", "1:GDRIVE", "1:PIXELDRAIN"), tried)
        assertEquals(listOf(2, 1, 1), groupSizes)
        assertEquals(listOf(0 to "drive-ok", 1 to "pixel-ok"), result)
    }

    @Test fun `status sudah terunduh mengunci unduhan sampai data offline dihapus`() {
        val saved = mutableListOf(BatchOfflineState.Saved("360p", "Batch", "/offline/360/episode-01.mp4"))
        fun videoDownloaded() = BatchOfflineState.isDownloaded("360p", saved.toList(), emptyList()) { true }

        assertTrue(videoDownloaded())
        assertFalse(BatchOfflineState.canStart(active = false, downloaded = videoDownloaded()))
        assertFalse(BatchOfflineState.canStart(active = true, downloaded = false))

        saved.clear()
        assertFalse(videoDownloaded())
        assertTrue(BatchOfflineState.canStart(active = false, downloaded = videoDownloaded()))

        // Resolusi lain / server non-Batch tidak dianggap sudah terunduh.
        val other = listOf(
            BatchOfflineState.Saved("720p", "Batch", "/x.mp4"),
            BatchOfflineState.Saved("360p", "NinoNime 5", "/y.mp4"),
        )
        assertFalse(BatchOfflineState.isDownloaded("360p", other, emptyList()) { true })
        // Catatan masih ada tetapi berkasnya sudah hilang di disk → kunci terbuka.
        assertFalse(BatchOfflineState.isDownloaded("360p", saved + other[0], emptyList()) { false })

        val subs = mutableListOf("/offline/Judul/Subtitle (Softsub)/episode-01.ass")
        fun subtitleDownloaded() = BatchOfflineState.isDownloaded("Subtitle (Softsub)", emptyList(), subs.toList()) { true }
        assertTrue(subtitleDownloaded())
        assertFalse(BatchOfflineState.canStart(active = false, downloaded = subtitleDownloaded()))

        subs.clear()
        assertFalse(subtitleDownloaded())
        assertTrue(BatchOfflineState.canStart(active = false, downloaded = subtitleDownloaded()))
    }
}
