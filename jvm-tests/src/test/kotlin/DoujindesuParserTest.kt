import com.ninonime.app.data.komik.DoujinPageToken
import com.ninonime.app.data.komik.DoujindesuParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DoujindesuParserTest {

    private fun renderTokens(tokens: List<DoujinPageToken>): List<String> = tokens.map {
        when (it) {
            is DoujinPageToken.Num -> it.page.toString()
            DoujinPageToken.Ellipsis -> "..."
        }
    }

    @Test
    fun paginationTokens_middlePage_matchesExpectedFormat() {
        assertEquals(
            listOf("1", "...", "4", "5", "6", "...", "422"),
            renderTokens(DoujindesuParser.paginationTokens(current = 5, totalPages = 422)),
        )
    }

    @Test
    fun paginationTokens_nearStartAndEnd() {
        assertEquals(
            listOf("1", "2", "3", "4", "5", "...", "422"),
            renderTokens(DoujindesuParser.paginationTokens(current = 1, totalPages = 422)),
        )
        assertEquals(
            listOf("1", "...", "418", "419", "420", "421", "422"),
            renderTokens(DoujindesuParser.paginationTokens(current = 420, totalPages = 422)),
        )
        assertEquals(
            listOf("1", "2", "3", "4", "5"),
            renderTokens(DoujindesuParser.paginationTokens(current = 3, totalPages = 5)),
        )
    }

    @Test
    fun decodePayload_roundTripWithHourlyKey() {
        val nowMs = 1_776_000_000_000L
        val slot = nowMs / 3_600_000L
        val key = DoujindesuParser.deriveKey(slot)
        val plain = """{"title":"Sample Doujin","chapters":[1,2]}"""

        // Encode matching server XOR + running state
        val hex = StringBuilder(plain.length * 2)
        var state = 42
        for (idx in plain.indices) {
            val c = plain[idx].code
            val b = (c xor key[idx % key.length].code xor (idx * 13) xor state) and 255
            hex.append("%02x".format(b))
            state = (state + b) % 256
        }
        val wrapped = """{"_enc_resp_":"$hex"}"""
        assertEquals(plain, DoujindesuParser.decodePayload(wrapped, nowMs = nowMs))
    }

    @Test
    fun parseMangaList_arrayWithTotalHeader_calculatesTotalPages() {
        val raw = """
            [
              {
                "id": "101",
                "slug": "sample-doujin",
                "title": "Sample Doujin",
                "cover_url": "https://cdn.example/cover.jpg",
                "type": "doujinshi",
                "status": "completed",
                "rating": "8.45",
                "chapters": [{"chapter_number": "12.0"}],
                "manga_genres": [{"genres": {"name": "Romance"}}]
              }
            ]
        """.trimIndent()
        val page = DoujindesuParser.parseMangaList(raw, page = 2, limit = 24, totalCountHeader = 10116)
        assertEquals(2, page.page)
        assertEquals(422, page.totalPages)
        assertEquals(10116, page.total)
        assertEquals(1, page.items.size)
        val item = page.items.first()
        assertEquals("sample-doujin", item.slug)
        assertEquals("Doujinshi", item.type)
        assertEquals("Completed", item.status)
        assertEquals("12", item.latestChapter)
        assertEquals("8.5", item.rating)
        assertEquals(listOf("Romance"), item.genres)
    }

    @Test
    fun parseDetail_parsesInteractiveTaxonomyTermList() {
        val raw = """
            {
              "id": "55",
              "slug": "nekono-sample",
              "title": "Nekono Sample",
              "cover_url": "https://cdn.example/c.webp",
              "description": "Ringkasan uji.",
              "type": "doujinshi",
              "status": "completed",
              "alt_titles": "Alt One, Alt Two",
              "rating": "9.0",
              "views": 12345,
              "term_list": "Neko No Oyashiro:group:neko-no-oyashiro|Original:series:original|Mika:character:mika|Author X:author:author-x|Romance:genre:romance",
              "chapters": [
                {"id": "ch-2", "chapter_number": "2", "title": "Bab 2", "created_at": "2026-12-01T10:00:00Z"},
                {"id": "ch-1", "chapter_number": "1", "title": "Bab 1", "created_at": "2026-11-30T10:00:00Z"}
              ]
            }
        """.trimIndent()
        val d = DoujindesuParser.parseDetail(raw)
        assertEquals("Doujinshi", d.type)
        assertEquals("Completed", d.status)
        assertEquals(listOf("Alt One", "Alt Two"), d.altTitles)
        assertEquals("neko-no-oyashiro", d.groups.single().slug)
        assertEquals("groups", d.groups.single().taxonomy)
        assertEquals("original", d.series.single().slug)
        assertEquals("mika", d.characters.single().slug)
        assertEquals("author-x", d.authors.single().slug)
        assertEquals("romance", d.genres.single().slug)
        assertEquals(2, d.chapters.size)
        assertEquals("ch-2", d.chapters.first().id)
    }

    @Test
    fun parseChapterImages_andTaxonomyTerms() {
        val chJson = """{"id":"ch-1","content_urls":["https://img.example/1.jpg","https://img.example/2.webp","invalid"]}"""
        assertEquals(listOf("https://img.example/1.jpg", "https://img.example/2.webp"), DoujindesuParser.parseChapterImages(chJson))

        val taxJson = """
            {
              "terms": [{"id": 1, "name": "Neko No Oyashiro", "slug": "neko-no-oyashiro", "manga_count": 14}],
              "pagination": {"total": 140, "page": 1, "limit": 60, "totalPages": 3}
            }
        """.trimIndent()
        val tp = DoujindesuParser.parseTaxonomyTerms(taxJson, "groups")
        assertEquals(3, tp.totalPages)
        assertEquals(140, tp.total)
        assertEquals(14, tp.terms.single().count)
        assertTrue(tp.terms.single().taxonomy == "groups")
    }
}
