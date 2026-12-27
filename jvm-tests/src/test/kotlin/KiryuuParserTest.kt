import com.ninonime.app.data.komik.KiryuuParser
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikImg
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Halaman `kiryuu.net` (potongan data aslinya, 27 Desember 2026). */
class KiryuuParserTest {
    private val site = KiryuuParser.SITE
    private fun html(props: String) = "<!DOCTYPE html><html><body class=\"antialiased\"><div id=\"app\" data-page=\"" +
        """{"component":"Manga/X","props":$props}""".replace("&", "&amp;").replace("\"", "&quot;").replace("<", "&lt;") + "\"></div></body></html>"
    private fun props(s: String) = KiryuuParser.props(html(s))

    private val edge = "https://112.edgerelay.cc/komikdesu/images/baca/hatsu/01a0b430/01a2b3da/0001-ed80.jpg"
    private val stor = "https://direct-stor.berkasdrive.com/komikcast_info/gambar_komik/hatsu/01a0b430/01a2b3da/0001-ed80.jpg"

    @Test fun list() {
        val p = KiryuuParser.list(props("""{"mangas":{"current_page":1,"last_page":345,"next_page_url":"/manga?sort=latest_update&page=2","data":[
            {"id":8330,"slug":"the-young-werthers-fraudulent-marriage","title":"The Young Werther's <3 & Co","poster":"https://cdn.hatsu.id/featured/a.webp","type":"Manhwa","rating":null,"alternative_titles":"젊은"},
            {"id":7800,"slug":"black-clover","title":"Black Clover","poster":"https://direct-stor.berkasdrive.com/komikcast_info/cover_komik/7800.webp?v=e6","type":"Manga","rating":"9.7"},
            {"id":1,"slug":"sebuah-novel","title":"Novel","type":"Novel"}]}}"""))
        assertTrue(p.hasNext)
        assertEquals(listOf("the-young-werthers-fraudulent-marriage", "black-clover"), p.items.map { it.id })
        assertEquals("The Young Werther's <3 & Co", p.items[0].title); assertEquals("", p.items[0].score); assertEquals("9.7", p.items[1].score)
        assertEquals("manhwa", p.items[0].type)
    }

    @Test fun detail() {
        val d = KiryuuParser.detail(props("""{"manga":{"id":7800,"slug":"black-clover","title":"Black Clover","author":"Yūki Tabata","artist":"-","status":"Ongoing","type":"Manga","rating":"9.7","views_count":355206,
            "poster":"https://direct-stor.berkasdrive.com/komikcast_info/cover_komik/7800.webp","synopsis":"Sihir.","genres":[{"name":"Action","slug":"action"}],
            "chapters":[{"chapter_number":393,"title":"Chapter 393","created_at":"2026-10-11T17:35:55.000000Z"},{"chapter_number":1.1,"title":"Chapter 1.1 - Sumpah"},{"chapter_number":null}]}}"""), site)
        assertEquals(listOf("393", "1.1"), d.chapters.map { it.ch })
        assertEquals("https://kiryuu.net/manga/black-clover/chapter/393", d.chapters[0].id)
        assertEquals("", d.chapters[0].title); assertEquals("Chapter 1.1 - Sumpah", d.chapters[1].title)
        assertEquals("Yūki Tabata", d.author); assertEquals("ongoing", d.status); assertEquals("manga", d.type)
        assertFailsWith<KomikError> { KiryuuParser.detail(props("{}"), site) }
    }

    @Test fun blockedMirrorIsReplacedByItsOrigin() {
        val l = KiryuuParser.pages(props("""{"chapter":{"images":[
            {"order":1,"r2_url":null,"image_path":"https://img.mangaku.top/upload5/batsu-harem/219/2026-12-15/1.webp"},
            {"order":0,"r2_url":"$edge","image_path":"$stor"},
            {"order":2,"r2_url":"","image_path":"/storage/a.jpg"}]}}"""), site)
        assertEquals(listOf(stor, "https://img.mangaku.top/upload5/batsu-harem/219/2026-12-15/1.webp", "https://kiryuu.net/storage/a.jpg"), l)
        assertFailsWith<KomikError> { KiryuuParser.pages(props("""{"chapter":{"images":[]}}"""), site) }
    }

    /** Daftar halaman dari server `ninokuu-api` masih memuat alamat cermin: pembaca, unduhan, dan bagikan semuanya lewat [KomikImg.direct]. */
    @Test fun serverPagesAvoidTheBlockedMirror() {
        assertEquals(stor, KomikImg.direct(edge)); assertEquals(stor, KomikImg.direct(stor))
        assertEquals("https://edgerelay.cc.contoh.com/komikdesu/images/baca/a.jpg", KomikImg.direct("https://edgerelay.cc.contoh.com/komikdesu/images/baca/a.jpg"))
        assertTrue(KomikImg.prefersNoRef(edge), "penyimpanannya menolak permintaan ber-Referer kiryuu.net")
        KomikImg.rememberProxy(edge, "https://x.supabase.co/functions/v1/ninokuu-api?img=a&sig=b")
        assertNull(KomikImg.proxyFor(edge), "server juga ditolak cermin itu")
        val other = "https://img.mangaku.top/upload5/a/1/1.webp"
        KomikImg.rememberProxy(other, "https://x.supabase.co/functions/v1/ninokuu-api?img=c&sig=d")
        assertEquals("https://x.supabase.co/functions/v1/ninokuu-api?img=c&sig=d", KomikImg.proxyFor(other))
        assertFalse(KomikImg.prefersNoRef(other))
    }

    @Test fun addresses() {
        assertEquals("black-clover", KiryuuParser.slug("https://kiryuu.net/manga/black-clover")); assertEquals("black-clover", KiryuuParser.slug("black-clover"))
        assertEquals("https://kiryuu.baru/manga/ao-ashi/chapter/410.5", KiryuuParser.chapterUrl("https://kiryuu.net/manga/ao-ashi/chapter/410.5", "https://kiryuu.baru"))
        assertTrue("situs lama" in assertFailsWith<KomikError> { KiryuuParser.slug("12345") }.message!!)
        assertFailsWith<KomikError> { KiryuuParser.slug("../admin") }
        assertFailsWith<KomikError> { KiryuuParser.chapterUrl("https://kiryuu.net/ao-ashi-chapter-1/", site) }
    }

    @Test fun challengePageIsAnError() {
        assertTrue(assertFailsWith<KomikError> { KiryuuParser.props("<html><title>Just a moment...</title></html>") }.blocked)
        assertTrue(assertFailsWith<KomikError> { KiryuuParser.list(props("{}")) }.blocked)
    }
}
