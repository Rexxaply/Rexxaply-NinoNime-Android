import com.ninonime.app.data.source.mynimeku.MyNimekuParser
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class MyNimekuParserTest {
    private val base = "https://www.mynimeku.com"
    private fun html(name: String): String = checkNotNull(javaClass.classLoader.getResource(name)).readText()

    @Test fun homeCardsSkipMangaAndKomik() {
        val cards = MyNimekuParser.parseCards(Jsoup.parse(html("mynimeku-home.html")), base)
        assertEquals(listOf("/series/frieren/", "/series/solo-leveling/"), cards.map { it.path })
        assertEquals("Frieren Sub Indo", cards[0].title)
        assertEquals("TV", cards[0].type)
        assertEquals("Currently Airing", cards[0].status)
        assertEquals(12, cards[0].eps)
        assertEquals("https://cdn.mynimeku.com/cover/frieren.webp", cards[0].cover)
        // BD dibaca sebagai tipe BD (bukan TV); cover relatif diselesaikan ke domain dasar
        assertEquals("BD", cards[1].type)
        assertEquals("Finished Airing", cards[1].status)
        assertEquals(25, cards[1].eps)
        assertEquals("https://www.mynimeku.com/uploads/solo.jpg", cards[1].cover)
    }

    @Test fun searchCardsKeepTypeMovie() {
        val cards = MyNimekuParser.parseCards(Jsoup.parse(html("mynimeku-search.html")), base)
        assertEquals(listOf("/series/frieren/", "/series/frieren-movie/"), cards.map { it.path })
        assertEquals("TV", cards[0].type)
        assertEquals("Movie", cards[1].type)
        assertEquals("https://cdn.mynimeku.com/cover/frieren.webp", cards[0].cover)
        assertEquals("https://www.mynimeku.com/uploads/frieren-movie.jpg", cards[1].cover)
    }

    @Test fun searchIsekaiKeepsBdAndSpecialAndSkipsKomik() {
        val cards = MyNimekuParser.parseCards(Jsoup.parse(html("mynimeku-search-isekai.html")), base)
        assertEquals(
            listOf("/series/isekai-meikyuu-de-harem-wo-specials-bd/", "/series/isekai-meikyuu-de-harem-wo-bd/"),
            cards.map { it.path },
        )
        assertEquals(listOf("Special", "BD"), cards.map { it.type })
        assertEquals(
            listOf("Isekai Meikyuu de Harem wo Specials BD", "Isekai Meikyuu de Harem wo BD"),
            cards.map { it.title },
        )
        assertTrue(cards.none { it.path.startsWith("/komik/") })
    }

    @Test fun detailMetadataAndEpisodeNumbers() {
        val d = MyNimekuParser.parseDetail(Jsoup.parse(html("mynimeku-detail.html")), base, "/series/frieren/")
        assertEquals("Frieren", d.title)
        assertEquals("Frieren: Beyond Journey's End", d.alt)
        assertEquals("https://cdn.mynimeku.com/cover/frieren.webp", d.cover)
        assertEquals("Seorang penyihir elf melakukan perjalanan.\n\nPetualangan setelah pahlawan pergi.", d.synopsis)
        assertEquals(listOf("Fantasy", "Adventure"), d.genres)
        assertEquals("Currently Airing", d.status)
        assertTrue(d.airing)
        assertEquals("BD", d.type)
        assertEquals(2023, d.year)
        assertEquals("fall", d.season)
        assertEquals("24 min", d.duration)
        assertEquals(listOf("Madhouse"), d.studios)
        assertEquals(9.2, d.score)
        // urut naik, nomor leading-zero & desimal dinormalkan; fallback nomor dari href
        assertEquals(listOf("1", "2", "12", "12.5"), d.episodes.map { it.noText })
        assertEquals(listOf(1, 2, 12, 12), d.episodes.map { it.number })
        assertEquals("https://www.mynimeku.com/frieren-episode-01/", d.episodes[0].href)
        assertEquals("Episode 12.5", d.episodes.last().title)
    }

    @Test fun episodeServersAndLabels() {
        val servers = MyNimekuParser.parseEpisodeServers(Jsoup.parse(html("mynimeku-episode.html")), base)
        assertEquals(3, servers.size)
        assertEquals("https://players.myplayerku.my.id/public/abc123==", servers[0].url)
        assertEquals("CLOUD 360P", servers[0].label)
        assertEquals("https://players.myplayerku.my.id/drive/def456==", servers[1].url)
        assertEquals("DRIVE 720P", servers[1].label)
        assertEquals("PROXY 480P", servers[2].label)
        assertEquals("public", servers[1].type)

        assertEquals("Drive 720p", MyNimekuParser.hostLabel("DRIVE 720P"))
        assertEquals("Proxy 480p", MyNimekuParser.hostLabel("PROXY 480P"))
        assertEquals("Cloud 360p", MyNimekuParser.hostLabel("CLOUD 360P"))
        assertEquals("720p", MyNimekuParser.qualityOfLabel("DRIVE 720P"))
        assertEquals("480p", MyNimekuParser.qualityOfLabel("PROXY 480P"))
        assertEquals("", MyNimekuParser.qualityOfLabel("Server"))
    }

    @Test fun typeAndPathHelpers() {
        assertEquals("BD", MyNimekuParser.normalizeType("bd"))
        assertEquals("BD", MyNimekuParser.normalizeType("Blu-ray"))
        assertEquals("TV", MyNimekuParser.normalizeType("TV"))
        assertEquals("Movie", MyNimekuParser.normalizeType("MOVIE"))
        assertEquals("OVA", MyNimekuParser.normalizeType("OVA"))
        assertEquals("", MyNimekuParser.normalizeType("MANGA"))
        assertEquals("/series/frieren/", MyNimekuParser.pathOf(base, "https://www.mynimeku.com/series/frieren/?x=1#top"))
        assertEquals("/series/frieren/", MyNimekuParser.pathOf(base, "/series/frieren"))
    }
}
