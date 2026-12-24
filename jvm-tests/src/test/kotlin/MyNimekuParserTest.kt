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

    @Test fun bdCatalogMixFeedStripsMangaAndKeepsBdType() {
        val cards = MyNimekuParser.parseCards(Jsoup.parse(html("mynimeku-full-list-bd.html")), base)
        assertEquals(listOf("/series/oshi-no-ko-bd/", "/series/2-5-jigen-no-ririsa-bd/"), cards.map { it.path })
        assertEquals(listOf("BD", "BD"), cards.map { it.type })
        assertEquals("[Oshi no Ko] BD", cards[0].title)
        assertEquals("Finished Airing", cards[0].status)
        assertEquals("https://www.mynimeku.com/wp-content/uploads/2026/01/oshi.jpg", cards[0].cover)
        assertEquals("Currently Airing", cards[1].status)
        assertEquals("https://www.mynimeku.com/uploads/ririsa.jpg", cards[1].cover)
        assertTrue(cards.none { it.path.startsWith("/komik/") })
    }

    @Test fun streamServersGroupedByHostOrderAndQuality() {
        val eps = Jsoup.parse(html("mynimeku-episode.html"))
        val streams = MyNimekuParser.parseStreamServers(eps, base)
        assertEquals(
            listOf("NinoNime 4 - Drive", "NinoNime 4 - Proxy", "NinoNime 4 - Cloud"),
            streams.map { it.serverName },
        )
        assertEquals(listOf("720p", "480p", "360p"), streams.map { it.quality })
        assertEquals("https://players.myplayerku.my.id/drive/def456==", streams[0].url)
        assertEquals("https://players.myplayerku.my.id/proxy/ghi789==", streams[1].url)
        assertEquals("https://players.myplayerku.my.id/public/abc123==", streams[2].url)
        assertEquals("public", streams[2].type)
    }

    @Test fun streamServersMergeCloudPublicAndPrivateAndGroupQuality() {
        val page = Jsoup.parse(
            """
            <div class="mynimeku-episode-server-list">
              <button data-player-url="https://players.myplayerku.my.id/private/c1" data-player-host="CLOUD 720P" data-player-type="private">x</button>
              <button data-player-url="https://players.myplayerku.my.id/public/c2" data-player-host="CLOUD 720P" data-player-type="public">x</button>
              <button data-player-url="https://players.myplayerku.my.id/public/c3" data-player-host="CLOUD 480P" data-player-type="public">x</button>
              <button data-player-url="https://players.myplayerku.my.id/drive/d1" data-player-host="DRIVE 720P" data-player-type="public">x</button>
              <button data-player-url="https://players.myplayerku.my.id/drive/d2" data-player-host="DRIVE 480P" data-player-type="public">x</button>
              <button data-player-url="https://players.myplayerku.my.id/proxy/p1" data-player-host="PROXY 360P" data-player-type="private">x</button>
            </div>
            """.trimIndent(),
        )
        val streams = MyNimekuParser.parseStreamServers(page, base)
        assertEquals(
            listOf(
                "NinoNime 4 - Drive" to "720p",
                "NinoNime 4 - Drive" to "480p",
                "NinoNime 4 - Proxy" to "360p",
                "NinoNime 4 - Cloud" to "720p",
                "NinoNime 4 - Cloud" to "480p",
            ),
            streams.map { it.serverName to it.quality },
        )
        // Cloud 720p private & public digabung: yang dipakai public
        assertEquals("https://players.myplayerku.my.id/public/c2", streams[3].url)
        assertEquals("public", streams[3].type)
    }

    @Test fun hentaiCardsAreFilteredOutButTitleWordAndBdStay() {
        val cards = MyNimekuParser.parseCards(Jsoup.parse(html("mynimeku-hentai-filter.html")), base)
        // semua kartu bergenre/kelas/atribut Hentai dibuang, termasuk kartu beranda
        assertEquals(listOf("/series/dokyuu-hentai-hxeros-bd/", "/series/frieren/"), cards.map { it.path })
        // kata "Hentai" di judul saja (genrenya Action/Ecchi) tetap lolos
        assertEquals("Dokyuu Hentai HxEros BD", cards[0].title)
        assertEquals("BD", cards[0].type)
        assertTrue(cards.none { it.path.contains("helter") || it.path.contains("gibo") || it.path.contains("lingeries") })
        assertTrue(cards.none { it.path.contains("tsuma") || it.path.contains("update-hentai") })
    }

    @Test fun detailFlagsHentaiGenre() {
        val hentai = MyNimekuParser.parseDetail(Jsoup.parse(html("mynimeku-detail-hentai.html")), base, "/series/helter-skelter-hakudaku-no-mura/")
        assertTrue(hentai.hentai)
        assertEquals(listOf("Hentai"), hentai.genres)
        assertEquals("Helter Skelter: Hakudaku no Mura", hentai.title)

        val normal = MyNimekuParser.parseDetail(Jsoup.parse(html("mynimeku-detail.html")), base, "/series/frieren/")
        assertEquals(false, normal.hentai)
        assertEquals(listOf("Fantasy", "Adventure"), normal.genres)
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

    /** Kartu disalin dari `/full-list/mix/t:OVA/`: di sana judul Hentai bercampur dengan OVA biasa. */
    @Test fun katalogJenisHanyaMembuangGenreHentai() {
        fun card(slug: String, title: String, genre: String) = """<article class="mynimeku-mix-feed__item"><a class="mynimeku-mix-feed__cover" href="$base/series/$slug/"><img src="$base/x.jpg" alt="$title"></a>
            <span class="mynimeku-mix-feed__type">OVA</span><span class="mynimeku-mix-feed__status">Completed</span><a class="mynimeku-mix-feed__series-title" href="$base/series/$slug/">$title</a>
            <div class="mynimeku-mix-feed__genres"><a class="mynimeku-mix-feed__genre" href="$base/genre/${genre.lowercase()}/">$genre</a></div></article>"""
        val doc = Jsoup.parse(card("a", "Judul A", "Hentai") + card("b", "Judul B", "Erotica") + card("c", "High School DxD OVA BD", "Ecchi") + card("d", "Dokyuu Hentai HxEros OVA BD", "Comedy") + card("e", "Azur Lane OVA", "Sci-fi") + card("aki-sora-bd", "Aki-Sora BD", "Seinen"))
        assertEquals(listOf("/series/b/", "/series/c/", "/series/d/", "/series/e/", "/series/aki-sora-bd/"), MyNimekuParser.parseCards(doc, base).map { it.path })
    }

    @Test fun alamatKatalogJenis() {
        assertEquals("t:SPECIAL~o:popular", MyNimekuParser.mixPath("Special", "", "popular")); assertEquals("t:BD", MyNimekuParser.mixPath("BD", "", ""))
        assertEquals("t:OVA~s:completed~o:za", MyNimekuParser.mixPath("OVA", "done", "titlereverse")); assertEquals("t:ONA~s:on-going~o:modified", MyNimekuParser.mixPath("ONA", "on", "update"))
    }
}
