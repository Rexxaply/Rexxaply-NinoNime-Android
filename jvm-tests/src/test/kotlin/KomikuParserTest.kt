import com.ninonime.app.data.config.DomainProbe
import com.ninonime.app.data.config.ProbeStatus
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.KomikuParser
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** API `komiku.to` (potongan jawaban aslinya, 27 Desember 2026). */
class KomikuParserTest {
    private fun j(s: String) = Json.parseToJsonElement(s).jsonObject
    private val site = KomikuParser.SITE

    private val list = """{"items":[
        {"id":8117,"slug":"this-field-mouse-has-taken-cinderella","title":"This Field Mouse Has Taken Cinderella","age_rating":0,
         "thumbnail":{"width":640,"height":960,"variants":{"w250":"https://image.komiku.to/pub/a/cover/1/kecil.webp","w640":"https://image.komiku.to/pub/a/cover/1/cover.webp"}},
         "status":{"id":1,"name":"Ongoing","slug":"ongoing"},"type":{"id":18,"name":"Manhwa","slug":"manhwa"},"genres":[{"id":6,"name":"Comedy","slug":"comedy"},{"id":11,"name":"Romance","slug":"romance"}],"latest_chapter":{"number":27,"slug":"chapter-27"}},
        {"id":811,"slug":"black-clover","title":"Black Clover","thumbnail":{"variants":{"w250":"https://image.komiku.to/pub/black-clover/cover/2/cover.webp"}},
         "status":{"slug":"completed"},"type":{"slug":"manga"}},
        {"id":5,"slug":"tanpa-jenis","title":"Tanpa Jenis","thumbnail":null,"status":null,"type":{"slug":"komik"}},
        {"id":6,"title":"tanpa slug"}],"page":1,"per_page":24,"total":8077,"filters":{}}"""

    @Test fun listKeepsOldIds() {
        val p = KomikuParser.list(j(list))
        assertTrue(p.hasNext)
        assertEquals(listOf("https://komiku.org/manga/this-field-mouse-has-taken-cinderella/", "https://komiku.org/manga/black-clover/", "https://komiku.org/manga/tanpa-jenis/"), p.items.map { it.id })
        assertEquals("https://image.komiku.to/pub/a/cover/1/cover.webp", p.items[0].cover)
        assertEquals(listOf("manhwa", "manga", ""), p.items.map { it.type })
        assertEquals("", p.items[2].cover)
        assertEquals(listOf("27", "", ""), p.items.map { it.chapter })
        assertEquals(listOf(listOf("Comedy", "Romance"), emptyList(), emptyList()), p.items.map { it.genres })
    }

    @Test fun searchIsFilteredByTypeAndStatus() {
        assertEquals(listOf("Black Clover"), KomikuParser.list(j(list), type = "manga").items.map { it.title })
        assertEquals(listOf("Black Clover"), KomikuParser.list(j(list), status = "completed").items.map { it.title })
        assertEquals(0, KomikuParser.list(j(list), type = "manga", status = "ongoing").items.size)
    }

    @Test fun lastPageHasNoNext() {
        assertFalse(KomikuParser.list(j("""{"items":[],"page":9999,"per_page":24,"total":8077}""")).hasNext)
        assertFalse(KomikuParser.list(j("""{"items":[],"page":2,"per_page":24,"total":48}""")).hasNext)
    }

    @Test fun changedSiteIsAnErrorNotAnEmptyList() {
        assertTrue(assertFailsWith<KomikError> { KomikuParser.list(j("{}")) }.blocked)
        assertTrue(assertFailsWith<KomikError> { KomikuParser.chapters("a", j("{}"), site) }.blocked)
        assertTrue(assertFailsWith<KomikError> { KomikuParser.pages(j("{}")) }.blocked)
        assertTrue(assertFailsWith<KomikError> { KomikuParser.detail("x", j("{}"), null, site) }.blocked)
    }

    private val chapters = """{"redirect":null,"chapters":[
        {"id":1,"number":1,"slug":"chapter-1","published_at":"2019-12-11T08:19:39.000Z","is_premium":false,"page_count":52},
        {"id":2,"number":92,"slug":"chapter-92","published_at":"2026-12-26T18:22:14.000Z","is_premium":false},
        {"id":3,"number":92.2,"slug":"chapter-92.2","published_at":"2026-12-26T18:22:14.000Z","is_premium":true},
        {"id":4,"slug":"rusak"}]}"""

    @Test fun chaptersNewestFirstWithOldIds() {
        val l = KomikuParser.chapters("black-clover", j(chapters), site)
        assertEquals(listOf("92.2", "92", "1"), l.map { it.ch })
        assertEquals("https://komiku.org/black-clover-chapter-92-2/", l[0].id)
        assertEquals("https://komiku.to/black-clover-chapter-92.2", l[0].url)
        assertEquals("Premium", l[0].title); assertEquals("", l[1].title)
        assertEquals("2019-12-11T08:19:39.000Z", l[2].at)
        l.forEach { assertEquals("black-clover" to it.ch, KomikuParser.chapterRef(it.id)); assertEquals("black-clover" to it.ch, KomikuParser.chapterRef(it.url)) }
    }

    @Test fun detail() {
        val d = KomikuParser.detail("https://komiku.org/manga/black-clover/", j("""{"comic":{"slug":"black-clover","title":"Black Clover",
            "thumbnail":{"variants":{"w250":"https://image.komiku.to/pub/black-clover/cover/2/cover.webp"}},"status":{"name":"Ongoing","slug":"ongoing"},
            "genres":[{"name":"Action","slug":"action"},{"name":"Magic","slug":"magic"}],"type":{"slug":"manga"},"stats":{"views_total":54202},
            "synopsis":"Asta bermimpi menjadi Raja Penyihir.","alt_titles":["Klover Hitam"]},"trending":true}"""), j(chapters), site)
        assertEquals("https://komiku.org/manga/black-clover/", d.id); assertEquals("https://komiku.to/manga/black-clover", d.url)
        assertEquals(3, d.chapters.size); assertEquals("ongoing", d.status); assertEquals(listOf("Action", "Magic"), d.tags)
        assertEquals("manga", d.type); assertEquals("54202", d.views); assertNull(d.moreOffset)
    }

    @Test fun pages() {
        assertEquals(
            listOf("https://img.mangaku.top/upload5/black-clover/393/2026-10-11/1.webp", "https://img.mangaku.top/upload5/black-clover/393/2026-10-11/2.webp"),
            KomikuParser.pages(j("""{"chapter_id":38075,"is_premium":false,"pages":[{"page_number":1,"src":"https://img.mangaku.top/upload5/black-clover/393/2026-10-11/1.webp","srcset":{}},
                {"page_number":2,"src":"https://img.mangaku.top/upload5/black-clover/393/2026-10-11/2.webp"},{"page_number":3,"src":null}]}""")),
        )
        assertTrue("premium" in assertFailsWith<KomikError> { KomikuParser.pages(j("""{"is_premium":true,"pages":[]}""")) }.message!!)
    }

    @Test fun oldAndNewAddresses() {
        for (u in listOf("https://komiku.org/manga/black-clover/", "https://komiku.to/manga/black-clover", "https://komiku.id/manga/black-clover/", "black-clover"))
            assertEquals("black-clover", KomikuParser.slug(u), u)
        for (u in listOf("https://contoh.com/manga/black-clover/", "https://bukankomiku.org/manga/a/", "https://komiku.org/manga/a/../../b/", "https://komiku.org/")) assertNull(KomikuParser.slug(u), u)
        fun ref(p: String) = KomikuParser.chapterRef("https://komiku.org/$p")
        assertEquals("one-piece" to "1203", ref("one-piece-chapter-1203/"))
        assertEquals("one-piece" to "1.1", ref("one-piece-chapter-01-1/"))
        assertEquals("one-piece" to "0", ref("one-piece-chapter-0/"))
        assertEquals("one-piece" to "12", ref("one-piece-chapter-12-bahasa-indonesia/"))
        assertEquals("a-chapter-2-of-life" to "7", ref("a-chapter-2-of-life-chapter-7/"))
        assertNull(ref("manga/one-piece/")); assertNull(KomikuParser.chapterRef("https://contoh.com/one-piece-chapter-1/"))
    }

    @Test fun renamedSlugs() {
        assertEquals(listOf("komik-one-piece-indo", "one-piece", "one-piece-indo"), KomikuParser.guesses("komik-one-piece-indo"))
        assertTrue("one-punch-man" in KomikuParser.guesses("manga-one-punch-man"))
        assertTrue("kimetsu-no-yaiba" in KomikuParser.guesses("kimetsu-no-yaiba-indonesia"))
        assertTrue("solo-leveling" in KomikuParser.guesses("solo-leveling-id"))
        assertEquals(listOf("black-clover"), KomikuParser.guesses("black-clover"))
    }

    /** Situs baru memotong slug di 100 huruf dan membuang huruf ber-%XX (contoh asli dari koleksi pengguna dan katalog komiku.to). */
    @Test fun longSlugsAreCutLikeTheSite() {
        fun first(s: String) = KomikuParser.guesses(s).first()
        assertEquals(
            "sono-akuyaku-kizoku-mama-heroine-ga-suki-sugiru-shinshi-na-doryoku-de-saikyou-to-nari-fuguu-na-oshi",
            first("sono-akuyaku-kizoku-mama-heroine-ga-suki-sugiru-shinshi-na-doryoku-de-saikyou-to-nari-fuguu-na-oshi-chara-tasukemakuru"),
        )
        assertEquals(
            "nakama-ni-uragirare-shokei-sareta-necromancer-undead-ka-shiteita-eiyuu-10000-nin-wo-sosei-shi-saikyo",
            first("nakama-ni-uragirare-shokei-sareta-necromancer-undead-ka-shiteita-eiyuu-10000-nin-wo-sosei-shi-saikyou-no-oukoku-wo-tsukuri-fukushuu-wo-kaishi-suru-anei-no-gyokuza-ni-eirei-wo-tsudou"),
        )
        assertEquals("gotoubun-no-hanayome", first("gotoubun-no-hanayome-%ce%b2"))
        assertEquals("a".repeat(100), first("a".repeat(100)))
        // id chapter lama membawa slug yang belum dipotong
        val (s, n) = KomikuParser.chapterRef("https://komiku.org/" + "ab-".repeat(40) + "z-chapter-05-1/")!!
        assertEquals("5.1", n); assertEquals(("ab-".repeat(34)).take(100).trimEnd('-'), first(s))
    }

    @Test fun unguessableSlugsAreSearched() {
        assertEquals("otherworld livestream", KomikuParser.words("the-heavenly-demons-otherworld-livestream").first())
        assertEquals(listOf("no ikezuna konyakusha", "konyakusha"), KomikuParser.words("boku-no-ikezuna-konyakusha"))
        val found = j("""{"items":[{"slug":"the-heroine","title":"The Heroine"},{"slug":"the-hero-can-t-rest","title":"The Hero Can't Rest"}]}""")
        assertEquals("the-hero-can-t-rest", KomikuParser.match("the-hero-cant-rest", found))
        // judul yang hanya mirip tidak boleh dianggap sama
        assertNull(KomikuParser.match("the-hero", found))
        assertNull(KomikuParser.match("alone-leveling-ragnarok", j("""{"items":[{"slug":"solo-leveling-ragnarok","title":"Solo Leveling: Ragnarok"}]}""")))
        assertEquals(
            "dungeon-de-tatakaitsuzukete-20-nen-no-doutei-yuusha-chijou-ni-modottara-danjoubi-1-1000-no-sekai-dat",
            KomikuParser.match("dungeon-de-tatakaitsuzukete-20-nen-no-doutei-yuusha-chijou-ni-modottara-danjoubi-11000-no-sekai-datta",
                j("""{"items":[{"slug":"dungeon-de-tatakaitsuzukete-20-nen-no-doutei-yuusha-chijou-ni-modottara-danjoubi-1-1000-no-sekai-dat","title":"Dungeon"}]}""")),
        )
        assertEquals(emptyList(), KomikuParser.words("10-20"))
    }

    @Test fun twinGenresBecomeOne() {
        val f = KomikuParser.filters(Json.parseToJsonElement("""[{"key":"status","terms":[{"name":"Ongoing","slug":"ongoing","object_count":9}]},{"key":"genre","terms":[
            {"name":"Romance","slug":"romance-2","object_count":88},{"name":"Action","slug":"action","object_count":4204},{"name":"Romance","slug":"romance","object_count":2664},
            {"name":"Kosong","slug":"kosong","object_count":0}]}]""").jsonArray)
        assertEquals(listOf("Action" to "action", "Romance" to "romance-2,romance"), f.genres.map { it.name to it.id })
        assertEquals(1, f.maxGenres); assertTrue("hiatus" in f.status)
        assertFailsWith<KomikError> { KomikuParser.filters(Json.parseToJsonElement("[]").jsonArray) }
    }

    @Test fun retiredDomainIsReplaced() {
        assertEquals("https://komiku.to", KomikuParser.site("")); assertEquals("https://komiku.to", KomikuParser.site("https://komiku.org"))
        assertEquals("https://komiku.baru", KomikuParser.site("https://komiku.baru/"))
        // panel developer memberi peringatan pindah domain untuk alamat lamanya
        val r = DomainProbe.evaluate("https://komiku.org", "https://komiku.to/", 200, "<html>" + "Baca Komik ".repeat(500) + "</html>")
        assertEquals(ProbeStatus.MOVED, r.status); assertEquals("https://komiku.to", r.detectedUrl)
    }

    @Test fun pageImagesAreAskedWithoutReferer() {
        assertTrue(KomikImg.prefersNoRef("https://image2.komiku.to/upload5/black-clover/393/2026-10-11/1.webp"))
        assertFalse(KomikImg.prefersNoRef("https://thumbnail.komiku.to/uploads/a.jpg"))
    }
}
