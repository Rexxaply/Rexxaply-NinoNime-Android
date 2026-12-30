import com.ninonime.app.data.GiphyKind
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.StickerConfig
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class GiphyRulesTest {
    private val id = "3o7527pa7qs9kCG78A"
    private val full = "https://media2.giphy.com/media/v1.Y2lkPTEyMw/$id/200w.webp?cid=123&ep=v1_gifs_search&rid=200w.webp&ct=g"

    @Test fun `hanya alamat kecil di server gambar GIPHY yang diterima`() {
        for (u in listOf(full, "https://media.giphy.com/media/$id/200.webp", "https://i.giphy.com/media/$id/100w.gif", "https://media0.giphy.com/media/$id/200w_d.webp")) assertTrue(GiphyRules.isGif(u), u)
        for (u in listOf(
            null, "", "u/aaaa/bbbb.webp", "http://media.giphy.com/media/$id/200w.webp", "https://media.giphy.com.jahat.com/media/$id/200w.webp", "https://jahat.com/https://media.giphy.com/media/$id/200w.webp",
            "https://media.giphy.com@jahat.com/media/$id/200w.webp", "https://api.giphy.com/media/$id/200w.webp", "https://media.giphy.com/media/$id/giphy.gif", "https://media.giphy.com/media/../$id/200w.webp",
            "https://media.giphy.com/media/$id/200w.webp#a", "https://media.giphy.com/media/$id/200w.webp\nx", "$full\"><script>", full + "a".repeat(600), "javascript:alert(1)",
        )) assertFalse(GiphyRules.isGif(u), "$u")
    }

    @Test fun `alamat gambar stiker dan GIF`() {
        assertEquals(full, StickerConfig.url(full))
        assertEquals("${StickerConfig.PUBLIC_BASE}/u/a/b.webp", StickerConfig.url("u/a/b.webp"))
        // alamat asing dari server tidak pernah dibuka apa adanya
        assertTrue(StickerConfig.url("https://jahat.com/a.gif").startsWith(StickerConfig.PUBLIC_BASE + "/"))
        assertEquals("GIF", GiphyRules.label(full)); assertEquals("Stiker", GiphyRules.label("u/a/b.webp"))
    }

    @Test fun `aturan di SQL sama dengan di aplikasi`() {
        val sql = generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, "supabase/nn-stiker-giphy.sql") }.first { it.exists() }.readText()
        val rule = Regex("""p_url ~ '\^(.+)\$', false""").find(sql)!!.groupValues[1]
        val code = GiphyRules::class.java.getDeclaredField("MEDIA").apply { isAccessible = true }.get(GiphyRules).toString()
        assertEquals(rule, code)
    }

    @Test fun `permintaan selalu memakai batas aman`() {
        val s = GiphyRules.request(GiphyKind.GIF, "kucing & \"anjing\"", 48, "k+1")
        assertTrue(s.startsWith("https://api.giphy.com/v1/gifs/search?q=kucing+%26+%22anjing%22&")); assertTrue("&rating=pg-13&" in s); assertTrue("&offset=48&" in s); assertTrue(s.endsWith("&api_key=k%2B1"))
        val t = GiphyRules.request(GiphyKind.STICKER, "", 0, "k")
        assertTrue(t.startsWith("https://api.giphy.com/v1/stickers/trending?limit=")); assertTrue("&rating=pg-13&" in t); assertFalse("q=" in t)
        assertTrue(GiphyRules.TYPING_MS in 600..800)
    }

    @Test fun `ketikan pendek tetap trending`() {
        assertEquals("", GiphyRules.query("  a ")); assertEquals("ha ha", GiphyRules.query("  ha   ha ")); assertEquals(GiphyRules.MAX_QUERY, GiphyRules.query("a".repeat(90)).length)
    }

    @Test fun `jatah penuh ditulis ramah tanpa kode galat`() {
        assertEquals(GiphyRules.FULL, GiphyRules.message(429))
        for (c in listOf(429, 401, 500)) GiphyRules.message(c).let { m -> assertFalse(Regex("""\d{3}|HTTP|error|gagal""", RegexOption.IGNORE_CASE).containsMatchIn(m), m) }
        assertEquals(429, GiphyRules.status(GiphyRules.json("""{"data":[],"meta":{"status":429,"msg":"Too Many Requests"}}""")!!))
        assertEquals(200, GiphyRules.status(GiphyRules.json("""{"data":[]}""")!!))
        assertNull(GiphyRules.json("<html>"))
    }

    private fun gif(i: String, wide: String = "https://media1.giphy.com/media/$id$i/200w", small: String = "https://media1.giphy.com/media/$id$i/100w") =
        """{"id":"$id$i","title":"Kucing $i","images":{"fixed_width":{"width":"200","height":"113","url":"$wide.gif","webp":"$wide.webp?cid=1&ct=g"},"fixed_width_small":{"url":"$small.gif","webp":"$small.webp?cid=1&ct=g"}}}"""

    @Test fun `membaca hasil`() {
        val p = GiphyRules.parse(GiphyRules.json("""{"data":[${gif("1")},${gif("1")},${gif("2", wide = "https://jahat.com/200w")},{"id":"x"},${gif("3", small = "https://jahat.com/100w")}],"pagination":{"total_count":500,"count":5,"offset":0}}""")!!, 0)
        assertEquals(listOf(id + "1", id + "3"), p.items.map { it.id })
        p.items[0].let { assertEquals("https://media1.giphy.com/media/${id}1/200w.webp?cid=1&ct=g", it.url); assertTrue("/100w.webp" in it.preview); assertEquals(200 to 113, it.w to it.h); assertEquals("Kucing 1", it.title) }
        assertEquals(p.items[1].url, p.items[1].preview)          // pratinjaunya asing: pakai yang aman
        assertEquals(5, p.next)
    }

    @Test fun `halaman terakhir dan jawaban kosong`() {
        fun next(total: Int, from: Int) = GiphyRules.parse(GiphyRules.json("""{"data":[${gif("1")}],"pagination":{"total_count":$total}}""")!!, from).next
        assertNull(next(1, 0)); assertEquals(1, next(2, 0)); assertNull(next(9999, 499))
        assertEquals(emptyList(), GiphyRules.parse(GiphyRules.json("""{"data":[],"pagination":{"total_count":0}}""")!!, 0).items)
    }

    @Test fun `bentuk tempatnya`() {
        assertEquals(1f, GiphyRules.ratio(0, 0)); assertEquals(2f, GiphyRules.ratio(200, 100)); assertEquals(2.2f, GiphyRules.ratio(2000, 100)); assertEquals(.5f, GiphyRules.ratio(10, 900))
    }
}
