import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.TitleLink
import com.ninonime.app.data.TitleRef
import com.ninonime.app.data.TitleTarget
import com.ninonime.app.data.source.SourceRanges
import com.ninonime.app.data.source.stableId
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class TitleLinkTest {
    private val sources = setOf("komiku", "kiryuu", "shinigami", "westmanga", "bacakomik")
    private val all = listOf(
        Triple("samehadaku", ContentCategory.ANIME, "anime/sousou-no-frieren-season-2"), Triple("kuronime", ContentCategory.ANIME, "https://kuronime.sbs/anime/x"), Triple("nino3", ContentCategory.ANIME, "x"),
        Triple("nino4", ContentCategory.ANIME, "x"), Triple("alqanime", ContentCategory.ANIME, "x"), Triple("anichin", ContentCategory.DONGHUA, "btth"), Triple("drama", ContentCategory.DRAMA, "subject|123"),
        Triple("kisskh", ContentCategory.DRAMA, "9"), Triple("vip", ContentCategory.DRAMA, "tv/1"), Triple("blurayufr", ContentCategory.DRAMA, "f"), Triple("tap2play", ContentCategory.DRAMA, "f"),
    )
    private fun idOf(src: String, key: String) = stableId(SourceRanges.startOf(src)!!, key, SourceRanges.spanOf(src))
    private fun open(r: TitleRef, title: String = "Judul", cover: String = "https://x.id/a.jpg") = TitleLink.target(r, title, cover, sources)

    @Test fun `semua sumber tontonan bolak balik ke judul yang sama`() {
        for ((src, cat, key) in all) {
            val id = idOf(src, key); val r = assertNotNull(TitleLink.watch(id, cat, src, key), src)
            assertEquals(cat.name.lowercase(), r.kind)
            assertEquals(TitleTarget.Watch(id, cat, src, key, "Judul", "https://x.id/a.jpg"), open(r), src)
        }
    }

    @Test fun `komik bolak balik, juga Komiku yang idnya berupa alamat`() {
        for ((s, i) in listOf("komiku" to "https://komiku.org/manga/one-piece/", "kiryuu" to "233", "bacakomik" to "cerita-é-百", "shinigami" to "3f1a0c8e-1b2c-4d5e-8f90-a1b2c3d4e5f6")) {
            val r = assertNotNull(TitleLink.comic(s, i, sources)); assertEquals("comic", r.kind); assertFalse("/" in r.item)
            assertEquals(TitleTarget.Comic(s, i), open(r))
        }
    }

    @Test fun `18+, berkas HP, dan sumber asing tidak pernah bisa dibagikan`() {
        for (s in listOf("doujindesu", "local", "nekopoi", "", "mangadex")) { assertNull(TitleLink.comic(s, "x", sources), s); assertNull(open(TitleRef("comic", s, "x")), s) }
        val neko = idOf("nekopoi", "hentai/x")
        for (c in ContentCategory.entries) assertNull(TitleLink.watch(neko, c, "nekopoi", "hentai/x"), c.name)
        for (k in listOf("anime", "donghua", "drama", "mature", "MATURE", "chapter", "")) assertNull(open(TitleRef(k, "nekopoi", "$neko", "hentai/x")), k)
        assertNull(TitleLink.watch(idOf("samehadaku", "x"), ContentCategory.MATURE, "samehadaku", "x"))
    }

    @Test fun `jawaban server yang janggal ditolak`() {
        val id = idOf("samehadaku", "a"); val ok = TitleRef("anime", "samehadaku", "$id", "a"); assertNotNull(open(ok))
        for (r in listOf(
            ok.copy(key = "b"), ok.copy(key = ""), ok.copy(source = "kuronime"), ok.copy(kind = "donghua"), ok.copy(kind = "comic"), ok.copy(item = "${id + 1}"), ok.copy(item = "0$id"), ok.copy(item = "-$id"),
            ok.copy(item = "99999999999"), ok.copy(item = ""), ok.copy(item = "$id "), ok.copy(item = "x"), TitleRef("comic", "komiku", "../x"), TitleRef("comic", "komiku", "https://jahat.com"), TitleRef("comic", "kiryuu", "a/b"), TitleRef("comic", "kiryuu", ""),
        )) assertNull(open(r), "$r")
        val t = open(ok, "A\u0000B\n" + "x".repeat(300), "http://x.id/a.jpg") as TitleTarget.Watch
        assertEquals(150, t.title.length); assertTrue(t.title.none { it.isISOControl() }); assertEquals("", t.cover)
    }

    @Test fun `Segera Tayang memakai nomor MyAnimeList tanpa kunci`() {
        val r = assertNotNull(TitleLink.watch(59068, ContentCategory.ANIME, "mal", "apa saja")); assertEquals(TitleRef("anime", "mal", "59068"), r)
        assertEquals(59068, (open(r) as TitleTarget.Watch).id)
        assertNull(TitleLink.watch(SourceRanges.KISSKH, ContentCategory.ANIME, "mal", "")); assertNull(TitleLink.watch(0, ContentCategory.ANIME, "mal", "")); assertNull(TitleLink.watch(5, ContentCategory.DONGHUA, "mal", ""))
        assertNull(open(TitleRef("drama", "mal", "5"))); assertNull(TitleLink.watch(5, ContentCategory.ANIME, "jikan", "5"))
    }

    @Test fun `bentuk tautan dan kodenya`() {
        assertEquals("https://ninokuu.id/i/a7K9mP2x", TitleLink.url("a7K9mP2x"))
        for (c in listOf(null, "", "pendek", "a7K9mP2x123", "a7K9mP2/", "a7K9 P2x")) assertNull(TitleLink.url(c), "$c")
        for (u in listOf("https://ninokuu.id/i/a7K9mP2x", "https://ninokuu.id/i/a7K9mP2x/", "https://ninokuu.id/i/a7K9mP2x?fbclid=1", "ninonime://i/a7K9mP2x", "https://ninokuu.id/i/a7K9mP2x).")) assertEquals("a7K9mP2x", TitleLink.code(u), u)
        for (u in listOf("https://ninokuu.id/i/", "https://ninokuu.id/i/a7K9mP2x/lain", "https://ninokuu.id/i/a7K9mP2x.jpg", "https://ninokuu.id/i/" + "a".repeat(400))) { assertTrue(TitleLink.isLink(u)); assertNull(TitleLink.code(u), u) }
        for (u in listOf(null, "", "https://ninokuu.id/", "https://ninokuu.id.jahat.com/i/a7K9mP2x", "http://ninokuu.id/i/a7K9mP2x", "ninonime://u/0123456789ab")) assertFalse(TitleLink.isLink(u), "$u")
        assertEquals("Frieren · Anime\nhttps://ninokuu.id/i/a7K9mP2x", TitleLink.text(" Frieren ", "anime", "https://ninokuu.id/i/a7K9mP2x"))
    }
}
