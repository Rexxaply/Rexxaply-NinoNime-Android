import com.ninonime.app.data.MusicConfig
import com.ninonime.app.data.OwnDomain
import com.ninonime.app.data.StickerConfig
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class OwnDomainTest {
    @Test fun `alamat baru dan lama menunjuk berkas yang sama`() {
        for (d in listOf("ninokuu.id", "ninokuu.site")) {
            assertEquals("a/u/x.gif", StickerConfig.key("https://stiker.$d/a/u/x.gif"))
            assertEquals("m/u/x.mp3", MusicConfig.key("https://musik.$d/m/u/x.mp3"))
        }
        assertEquals("https://stiker.ninokuu.id/a/u/x.gif", StickerConfig.url("a/u/x.gif"))
    }

    @Test fun `alamat orang lain ditolak`() {
        for (u in listOf("", "https://stiker.ninokuu.id/", "https://stiker.ninokuu.id.jahat.com/a/x.gif", "https://stiker.ninokuu.idx/a", "http://stiker.ninokuu.id/a", "https://musik.ninokuu.id/m/a.mp3", "https://x@stiker.ninokuu.id/a"))
            assertNull(u, StickerConfig.key(u))
        assertTrue(OwnDomain.isSite("ninokuu.id")); assertTrue(OwnDomain.isSite("ninokuu.site"))
        assertFalse(OwnDomain.isSite("ninokuu.id.jahat.com")); assertFalse(OwnDomain.isSite(null))
    }
}
