import com.ninonime.app.data.source.animeindo.AnimeIndoParser
import org.jsoup.Jsoup
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AnimeIndoParserTest {
    private val base = "https://anime-indo.lol"
    private fun html(name: String): String = checkNotNull(javaClass.classLoader.getResource(name)).readText()

    @Test fun homeCards() {
        val cards = AnimeIndoParser.parseHome(Jsoup.parse(html("animeindo-home.html")), base)
        assertEquals(2, cards.size)
        assertEquals("/frieren-episode-12/", cards[0].path)
        assertEquals("Frieren Subtitle Indonesia", cards[0].title)
        assertEquals("https://cdn.anime-indo.lol/cover/frieren.jpg", cards[0].cover)
        assertEquals(12, cards[0].eps)
        assertEquals("/jigokuraku-2nd-season-episode-10/", cards[1].path)
        assertEquals("https://anime-indo.lol/cover/jigokuraku.jpg", cards[1].cover)
        assertEquals(10, cards[1].eps)
    }

    @Test fun searchTableCardsAndCleanTitle() {
        val cards = AnimeIndoParser.parseSearch(Jsoup.parse(html("animeindo-search.html")), base)
        assertEquals(listOf("/anime/frieren/", "/anime/frieren-movie/"), cards.map { it.path })
        assertEquals(listOf("Frieren", "Frieren Movie"), cards.map { it.title })
        assertEquals("https://cdn.anime-indo.lol/cover/frieren.jpg", cards[0].cover)
        assertEquals("https://anime-indo.lol/cover/frieren-movie.jpg", cards[1].cover)
    }

    @Test fun detailAndEpisodesNormalized() {
        val d = AnimeIndoParser.parseDetail(Jsoup.parse(html("animeindo-detail.html")), base, "/anime/frieren/")
        assertEquals("Frieren", d.title)
        assertEquals("https://cdn.anime-indo.lol/cover/frieren.jpg", d.cover)
        assertEquals("Seorang penyihir elf melakukan perjalanan panjang.", d.synopsis)
        assertEquals(listOf("Fantasy", "Adventure"), d.genres)
        assertEquals(listOf("1", "10", "12", "12.5"), d.episodes.map { it.noText })
        assertEquals(listOf(1, 10, 12, 12), d.episodes.map { it.number })
        assertEquals("https://anime-indo.lol/frieren-episode-01/", d.episodes[0].href)
        assertEquals("Episode 12.5", d.episodes.last().title)
    }

    @Test fun episodeServersUnwrapYupAndIframe() {
        val doc = Jsoup.parse(html("animeindo-episode.html"))
        val servers = AnimeIndoParser.parseServers(doc, base)
        assertEquals(4, servers.size)
        assertEquals("https://play.xtwap.top/hls.php?id=abc", servers[0].url)
        assertEquals("B-TUBE", servers[0].label)
        assertEquals("https://play.xtwap.top/btube3.php?id=xyz", servers[1].url)
        assertEquals("https://blogger.com/file/123.mp4", servers[2].url)
        assertEquals("https://play.xtwap.top/cepat2.php?id=def", servers[3].url)
        assertEquals("Utama", servers[3].label)
    }

    @Test fun threeServersGdriveMp4AndMp4HdLabels() {
        val doc = Jsoup.parse(html("animeindo-episode-3server.html"))
        val servers = AnimeIndoParser.parseServers(doc, base)
        assertEquals(3, servers.size)
        assertEquals(
            listOf("NinoNime 3 - Gdrive", "NinoNime 3 - MP4", "NinoNime 3 - MP4"),
            servers.map { AnimeIndoParser.displayLabel(it.label) },
        )
        // MP4 HD & MP4 digabung jadi satu kartu "NinoNime 3 - MP4" dengan kualitas berbeda
        assertEquals(listOf("", "480p", "720p"), servers.map { AnimeIndoParser.qualityFromLabel(it.label) })
        assertTrue(AnimeIndoParser.isXtwap(servers[0].url))
        assertTrue(AnimeIndoParser.isMp4Upload(servers[1].url))
        assertTrue(AnimeIndoParser.isMp4Upload(servers[2].url))
        assertFalse(AnimeIndoParser.isXtwap(servers[1].url))

        // halaman embed mp4upload memuat video langsung di tag <video src>
        val direct = AnimeIndoParser.xtwapMp4(html("mp4upload-embed.html"))
        assertEquals("https://a1.mp4upload.com:183/d/ezo3nvq3xxcxvrufuqx5bn2qxwxjopag3c72da5dozcyhnuoca5v3pfjtgcf7ei7zgyrdthm/video.mp4", direct)
    }

    @Test fun xtwapStreamsAndQuality() {
        val hlsPage = "https://play.xtwap.top/hls.php?id=abc"
        val hls = AnimeIndoParser.xtwapHls(html("xtwap-hls.html"), hlsPage)
        assertEquals("https://play.xtwap.top/stream/frieren-12/master.m3u8?token=abc", hls)
        assertEquals("https://play.xtwap.top/stream/frieren-12/master.m3u8?token=abc",
            AnimeIndoParser.xtwapHls("""{"file":"\/stream\/frieren-12\/master.m3u8?token=abc"}""", hlsPage))
        assertNull(AnimeIndoParser.xtwapHls("<html></html>", hlsPage))

        val mp4 = AnimeIndoParser.xtwapMp4(html("xtwap-mp4.html"))
        assertEquals("https://redirect.xtwap.top/video?id=1&itag=22", mp4)
        assertEquals("720p", AnimeIndoParser.qualityFromItag(mp4!!))
        assertEquals("360p", AnimeIndoParser.qualityFromItag("https://x/video?itag=18"))
        assertEquals("480p", AnimeIndoParser.qualityFromItag("https://x/video?itag=59"))
        assertEquals("1080p", AnimeIndoParser.qualityFromItag("https://x/video?itag=37"))
        assertEquals("Direct", AnimeIndoParser.qualityFromItag("https://x/video"))
    }

    @Test fun pathsOriginAndFlags() {
        assertTrue(AnimeIndoParser.isXtwap("https://play.xtwap.top/hls.php?id=abc"))
        assertFalse(AnimeIndoParser.isXtwap("https://blogger.com/file/123.mp4"))
        assertEquals("https://play.xtwap.top", AnimeIndoParser.originOf("https://play.xtwap.top/hls.php?id=abc"))
        assertEquals("/anime/frieren/", AnimeIndoParser.episodeToAnimePath("/frieren-episode-12/"))
        assertEquals("/anime/jigokuraku-2nd-season/", AnimeIndoParser.episodeToAnimePath("/jigokuraku-2nd-season-episode-10/"))
        val epDoc = Jsoup.parse(html("animeindo-episode.html"))
        assertEquals("/anime/frieren/", AnimeIndoParser.animePathFromEpisode(epDoc, base, "/frieren-episode-12/"))
        assertEquals("/anime/frieren/", AnimeIndoParser.pathOf(base, "https://anime-indo.lol/anime/frieren/?x=1"))
        assertEquals("B-Tube", AnimeIndoParser.prettyLabel("b-tube"))
        assertEquals("MP4", AnimeIndoParser.prettyLabel("mp4"))
        assertEquals("MP4 HD", AnimeIndoParser.prettyLabel("mp4 hd"))
        assertEquals("Gdrive", AnimeIndoParser.prettyLabel("GDRIVE"))
        assertEquals("Server", AnimeIndoParser.prettyLabel("  "))
    }
}
