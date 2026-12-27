import com.ninonime.app.data.source.drama.VipEmbeds
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class VipEmbedsTest {
    private val base = "https://tv1.nontondrama.vip/blind-season-1-episode-1-2022"

    // Potongan asli halaman episode Nontondrama: satu iframe #main-player + daftar server di tautan data-url.
    private val page = """
        <div class="main-player" data-post_id="21918" data-related_type="series">
        <div id="adContainer"><video id="videoAd" src="" poster="https://poster.assetsy.de/wp-content/uploads/2022/09/film-blind-2022-lk21-d21.jpg" preload="none"></video></div>
        <div class="iframe-loader" id="iframe-loader"><div class="loading-text"><div id="loading-status">Jika dalam 5 detik tidak memuat, silakan refresh halaman.</div></div></div>
        <iframe id="main-player" src="https://videonode.de/iframe3/p2p/ceF2TRONk-xdrjwlodo-6w?v=1" frameborder="0" name="main-player-iframe" scrolling="no" allowfullscreen="true" title="Media player Blind - Season 1 Episode 1 (2022)"></iframe>
        </div>
        <ul class="server-list">
        <li><a href="https://videonode.de/iframe3/p2p/ceF2TRONk-xdrjwlodo-6w" class="active" data-url="https://videonode.de/iframe3/p2p/ceF2TRONk-xdrjwlodo-6w" data-server="p2p">P2P</a></li>
        <li><a href="https://videonode.de/iframe3/cast/xcuxitAEu6S-uQnv822XEg" data-url="https://videonode.de/iframe3/cast/xcuxitAEu6S-uQnv822XEg" data-server="cast">Cast</a></li>
        <li><a href="https://videonode.de/iframe3/hydrax/3lAVMR7ErQtDyqFu66RXZA" data-url="https://videonode.de/iframe3/hydrax/3lAVMR7ErQtDyqFu66RXZA" data-server="hydrax">Hydrax</a></li>
        </ul>
    """.trimIndent()

    @Test fun iframeOfEpisodePageSurvives() {
        val urls = VipEmbeds.extract(page, base)
        assertTrue(urls.isNotEmpty(), "iframe pemutar harus terbaca")
        assertEquals("https://videonode.de/iframe3/p2p/ceF2TRONk-xdrjwlodo-6w?v=1", urls.first())
        assertTrue(VipEmbeds.isPlayer(urls.first()))
    }

    // Server lain di daftar data-url ikut terbaca (iframe p2p hanya satu, sisanya tidak boleh hilang).
    @Test fun serverListIsCollected() {
        val urls = VipEmbeds.extract(page, base)
        assertTrue(urls.any { it.contains("/iframe3/cast/") })
        assertTrue(urls.any { it.contains("/iframe3/hydrax/") })
    }

    // Duplikat kueri (`?v=1`) tidak menggandakan server yang sama.
    @Test fun queryVariantIsNotDuplicated() {
        val urls = VipEmbeds.extract(page, base)
        assertEquals(1, urls.count { it.contains("ceF2TRONk-xdrjwlodo-6w") })
    }

    // Poster `img data-src` (54 buah di halaman asli) tidak boleh masuk sebagai pemutar.
    @Test fun imageDataSrcDoesNotLeak() {
        val html = """<article><img src="data:image/gif;base64,R0lGOD" data-src="https://poster.assetsy.de/a.jpg" alt=""></article>"""
        assertTrue(VipEmbeds.extract(html, base).isEmpty())
    }

    @Test fun relativeAndProtocolRelativeResolved() {
        val html = """<iframe src="/embed/abc"></iframe><iframe src="//playhydrax.com/?v=x"></iframe>"""
        assertEquals(
            listOf("https://playhydrax.com/?v=x", "https://tv1.nontondrama.vip/embed/abc"),
            VipEmbeds.extract(html, base),
        )
    }

    @Test fun emptyPageGivesNothing() {
        assertTrue(VipEmbeds.extract("", base).isEmpty())
        assertTrue(VipEmbeds.extract("<iframe src=\"about:blank\"></iframe>", base).isEmpty())
        assertFalse(VipEmbeds.isPlayer("https://poster.assetsy.de/a.jpg"))
    }

    // Urutan server: p2p (bisa jadi HLS langsung) didahulukan walau tautannya muncul belakangan di halaman.
    @Test fun p2pComesBeforeCastAndHydrax() {
        val html = """
            <a data-url="https://videonode.de/iframe3/hydrax/3lAVMR7">hyd</a>
            <a data-url="https://videonode.de/iframe3/cast/xcuxit">cast</a>
            <a data-url="https://videonode.de/iframe3/p2p/ceF2TR">p2p</a>
        """.trimIndent()
        assertEquals(
            listOf("p2p", "cast", "hydrax"),
            VipEmbeds.extract(html, base).map { it.substringAfter("/iframe3/").substringBefore('/') },
        )
        assertTrue(VipEmbeds.rank("https://playcdn.de/abc") < VipEmbeds.rank("https://mfw09.org/e/x"))
        assertTrue(VipEmbeds.rank("https://mfw09.org/e/x") < VipEmbeds.rank("https://abyssplayer.com/x"))
        assertEquals(3, VipEmbeds.rank("https://contoh.example/video"))
    }

    @Test fun hydraxDerivativesAndControlButtonsExtracted() {
        val html = """
            <select id="server-list">
                <option value="https://short.icu/AbCdEf123">Hydrax</option>
                <option value="https://abysscdn.com/watch/xyz">Abyss</option>
            </select>
            <button data-url="https://videonode.de/iframe3/hydrax/abc123">Server Hydrax</button>
        """.trimIndent()
        val urls = VipEmbeds.extract(html, base)
        assertEquals(3, urls.size)
        assertTrue(urls.all { VipEmbeds.isHydrax(it) })
        assertTrue(urls.all { VipEmbeds.isPlayer(it) })
        assertTrue(urls.all { VipEmbeds.rank(it) == 2 })
    }

    @Test fun `Abyss mulai dari 1080p bila tersedia`() {
        assertEquals(1080, VipEmbeds.startHeight(listOf(1080, 720, 480)))
        assertEquals(1080, VipEmbeds.startHeight(listOf(2160, 1080, 720)))
        assertEquals(720, VipEmbeds.startHeight(listOf(720, 480)))
        assertEquals(720, VipEmbeds.startHeight(listOf(2160, 720)))
        assertEquals(2160, VipEmbeds.startHeight(listOf(2160)))
        assertEquals(0, VipEmbeds.startHeight(listOf(0)))
        assertEquals(0, VipEmbeds.startHeight(emptyList()))
    }
}
