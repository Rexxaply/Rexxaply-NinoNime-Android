import com.ninonime.app.data.TrailerPage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TrailerPageTest {
    private val page = TrailerPage.html("2z5nOlwq9XU")!!

    @Test fun `iframe resmi dengan referer dan asal situs sendiri`() {
        assertEquals("https://ninokuu.id/", TrailerPage.HOME)
        val src = Regex("<iframe[^>]* src=\"([^\"]+)\"").find(page)!!.groupValues[1]
        assertTrue(src.startsWith("https://www.youtube.com/embed/2z5nOlwq9XU?"))
        for (p in listOf("autoplay=1", "playsinline=1", "rel=0", "enablejsapi=1", "origin=https://ninokuu.id")) assertTrue(p in src.substringAfter('?').split('&'), p)
        assertTrue("referrerpolicy=\"strict-origin-when-cross-origin\"" in page)
    }
    @Test fun `ukurannya tidak bergantung pada tinggi halaman`() { assertTrue("height:56.25vw" in page); assertFalse("height:100%" in page) }
    @Test fun `hanya id video yang masuk ke halaman`() {
        for (id in listOf("", "pendek", "2z5nOlwq9XU1", "2z5nOlwq9X\"", "'><script>", "2z5nOlwq9X\n")) assertNull(TrailerPage.html(id), id)
    }
    @Test fun `alasan penolakan`() {
        for (c in listOf(100, 101, 150, 153)) assertTrue(TrailerPage.final(c)); for (c in listOf(-1, 0, 2, 5)) assertFalse(TrailerPage.final(c))
        assertTrue("tidak mengizinkan" in TrailerPage.reason(150)); assertTrue("dihapus" in TrailerPage.reason(100)); assertTrue("belum bisa" in TrailerPage.reason(-1))
    }
}
