import com.ninonime.app.data.komik.KomikProbe
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class KomikProbeTest {
    @Test fun portalIsNotAReadingSite() {
        assertEquals(true, KomikProbe.readable(200, " [{\"id\":1}]")); assertEquals(true, KomikProbe.readable(200, "{\"data\":[]}"))
        assertEquals(false, KomikProbe.readable(200, "<!DOCTYPE html>")); assertEquals(false, KomikProbe.readable(404, "")); assertEquals(false, KomikProbe.readable(410, ""))
        // ditolak sementara atau galat server: jangan menuduh domainnya salah
        for (c in listOf(403, 429, 500, 503)) assertNull(KomikProbe.readable(c, "<html>"))
    }

    @Test fun readingSiteIsFoundOnThePortal() {
        val html = """<a href="https://kiryuu.io/apps/">Apps</a><a href="https://v8.kiryuu.to/">Mulai Baca</a><a href="https://v8.kiryuu.to/manga/one-piece/">One Piece</a>
            <a href="https://instagram.com/kiryuuid">IG</a><a href="https://kiryuu.to.jahat.example/">x</a><a href="https://bukankiryuu.to/">x</a>"""
        assertEquals(listOf("https://v8.kiryuu.to"), KomikProbe.links("kiryuu", "https://kiryuu.io", html))
    }

    @Test fun onlySourcesWithAKnownPathAreChecked() { assertNull(KomikProbe.path("shinigami")); assertNull(KomikProbe.path("bacakomik")) }
}
