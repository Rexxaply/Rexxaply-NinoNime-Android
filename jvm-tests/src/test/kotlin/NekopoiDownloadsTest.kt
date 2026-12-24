import com.ninonime.app.data.source.nekopoi.NekopoiDownloads
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class NekopoiDownloadsTest {
    private fun doc(html: String) = Jsoup.parse(html, "https://nekopoi.care/episode/")

    private val rows = """
        <div class="nk-download-section">
          <div class="nk-download-row">
            <div class="nk-download-name">[3D] Judul [4K] [1080p]</div>
            <div class="nk-download-links"><b>LINK</b><p>
              <a href="https://ouo.io/Mp4x">Mp4Upload</a>
              <a href="https://ouo.io/o01A93">Pixeldrain</a>
              <a href="https://ouo.io/go6">GoFile</a>
            </p></div>
          </div>
          <div class="nk-download-row">
            <div class="nk-download-name">Judul [720p]</div>
            <div class="nk-download-links"><p>
              <a href="https://pixeldrain.com/u/Direct1">Pixeldrain</a>
              <a href="https://ouo.io/other">Mirror</a>
            </p></div>
          </div>
          <div class="nk-download-row">
            <div class="nk-download-name">Judul [4K]</div>
            <div class="nk-download-links"><p>
              <a href="https://ouo.io/fourk1">Pixeldrain</a>
            </p></div>
          </div>
          <div class="nk-download-row">
            <div class="nk-download-name">Judul [480p]</div>
            <div class="nk-download-links"><p>
              <a href="https://ouo.io/notpixel">GoFile</a>
              <a href="https://ouo.io/nolabel"></a>
            </p></div>
          </div>
        </div>
    """.trimIndent()

    @Test fun `hanya pixeldrain ouo dan langsung yang diambil beserta kualitasnya`() {
        val links = NekopoiDownloads.parse(doc(rows))
        assertEquals(
            listOf(
                NekopoiDownloads.Link("1080p", ouoUrl = "https://ouo.io/o01A93"),
                NekopoiDownloads.Link("720p", directId = "Direct1"),
                NekopoiDownloads.Link("4K", ouoUrl = "https://ouo.io/fourk1"),
            ),
            links,
        )
    }

    @Test fun `kualitas 4K tanpa angka lain menjadi 4K`() {
        assertEquals("4K", NekopoiDownloads.qualityOf("Judul [4K]"))
        assertEquals("1080p", NekopoiDownloads.qualityOf("Judul [4K] [1080p]"))
        assertEquals("Direct", NekopoiDownloads.qualityOf("Judul"))
        assertEquals("480p", NekopoiDownloads.qualityOf("Judul [480P]"))
    }

    @Test fun `pixelDrainId menerima u dan api file`() {
        assertEquals("AbC123", NekopoiDownloads.pixelDrainId("https://pixeldrain.com/u/AbC123"))
        assertEquals("AbC123", NekopoiDownloads.pixelDrainId("https://pixeldrain.com/api/file/AbC123"))
        assertNull(NekopoiDownloads.pixelDrainId("https://pixeldrain.com/l/AbC123"))
        assertNull(NekopoiDownloads.pixelDrainId("https://ouo.io/AbC123"))
    }

    @Test fun `label Pixeldrain dari title atau aria-label ikut dikenali`() {
        val html = """
            <div class="nk-download-row">
              <div class="nk-download-name">Judul [360p]</div>
              <div class="nk-download-links">
                <a href="https://ouo.io/title1" title="Pixeldrain">Server</a>
                <a href="https://ouo.io/aria1" aria-label="Pixeldrain mirror">Link</a>
              </div>
            </div>
        """.trimIndent()
        assertEquals(
            listOf(
                NekopoiDownloads.Link("360p", ouoUrl = "https://ouo.io/title1"),
                NekopoiDownloads.Link("360p", ouoUrl = "https://ouo.io/aria1"),
            ),
            NekopoiDownloads.parse(doc(html)),
        )
    }

    @Test fun `tautan langsung pixeldrain di luar baris unduhan tetap terbaca`() {
        val html = """<div class="nk-download-section"><a href="https://pixeldrain.com/u/OldPost">Pixeldrain</a></div>"""
        assertEquals(
            listOf(NekopoiDownloads.Link("Direct", directId = "OldPost")),
            NekopoiDownloads.parse(doc(html)),
        )
    }
}
