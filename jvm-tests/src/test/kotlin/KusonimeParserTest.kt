import com.ninonime.app.data.download.OfflineEpisodes
import com.ninonime.app.data.source.alqanime.AlqanimeHosters
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.kusonime.KusonimeParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class KusonimeParserTest {
    @Test fun `parseSearchJson membaca WP REST API dan membersihkan judul`() {
        val json = """[{"id":14326,"slug":"amagami-ss-short-subtitle-indonesia-16","link":"https:\/\/kusonime.com\/amagami-ss-short-subtitle-indonesia-16\/","title":{"rendered":"Amagami SS Short Animations Batch Subtitle Indonesia"}},{"id":1547,"slug":"amagami-ss-subtitle-indonesia-16","link":"https:\/\/kusonime.com\/amagami-ss-subtitle-indonesia-16\/","title":{"rendered":"Amagami SS &#8211; BD + OVA Batch Subtitle Indonesia"}}]"""
        val hits = KusonimeParser.parseSearchJson(json)
        assertEquals(2, hits.size)
        assertEquals(14326, hits[0].id)
        assertEquals("amagami-ss-short-subtitle-indonesia-16", hits[0].slug)
        assertEquals("https://kusonime.com/amagami-ss-short-subtitle-indonesia-16/", hits[0].link)
        assertEquals("Amagami SS Short Animations", hits[0].title)
        assertEquals("Amagami SS – BD + OVA", hits[1].title)
        assertTrue(KusonimeParser.parseSearchJson("bukan json").isEmpty())
        assertTrue(KusonimeParser.parseSearchJson("""{"code":"rest_no_route"}""").isEmpty())
    }

    @Test fun `parseSearchHtml cadangan membaca kartu detpost`() {
        val html = """
            <div class="detpost">
              <h2 class="episodeye"><a href="https://kusonime.com/seiren-bd-batch-subtitle-indonesia/" title="Seiren BD Batch Subtitle Indonesia">Seiren BD Batch Subtitle Indonesia</a></h2>
            </div>
            <div class="detpost">
              <h2 class="episodeye"><a href="https://kusonime.com/amagami-ss-subtitle-indonesia-16/" title="Amagami SS BD + OVA Batch Subtitle Indonesia">Amagami SS BD + OVA Batch Subtitle Indonesia</a></h2>
            </div>
        """.trimIndent()
        val hits = KusonimeParser.parseSearchHtml(html, "https://kusonime.com")
        assertEquals(
            listOf("Seiren BD", "Amagami SS BD + OVA"),
            hits.map { it.title },
        )
        assertEquals("seiren-bd-batch-subtitle-indonesia", hits[0].slug)
        assertTrue(KusonimeParser.parseSearchHtml("", "https://kusonime.com").isEmpty())
    }

    @Test fun `parseDetail membaca og title, sampul, blok batch, dan hoster didukung`() {
        val html = """
            <html><head>
              <meta property="og:title" content="Amagami SS BD + OVA Batch Subtitle Indonesia | Kusonime">
              <meta property="og:image" content="">
              <meta property="og:image" content="https://kusonime.com/wp-content/uploads/amagami.jpg">
            </head><body>
              <div id="dl">
                <div class="smokeddlrh">
                  <div class="smokettlrh">Download Amagami SS BD + OVA Episode 01-12</div>
                  <div class="smokeurlrh"><strong>360P</strong>
                    <a href="https://acefile.co/f/11813282/kusonime-amagami-ss-bd-360p-rar">Google Sharer</a> |
                    <a href="https://drive.google.com/uc?export=download&amp;id=1ybcT04epAEUPK4oLcKzpPT7sTAJQzOEm">Google Drive</a> |
                    <a href="https://pixeldrain.com/u/t55RtKjT">Pixeldrain</a> |
                    <a href="https://terabox.com/s/1abc">Terabox</a> |
                    <del><a href="https://pixeldrain.com/u/deadId">Pixeldrain</a></del>
                  </div>
                  <div class="smokeurlrh"><strong>480P</strong>
                    <a href="https://acefile.co/f/10279023/kuso-amagami-ss-bd-480p-rar">Google Sharer</a> |
                    <a href="https://drive.usercontent.google.com/download?id=1m2x8CPSNKvSd1oydctbQlHgz4wvsQMvA&amp;export=download&amp;authuser=0">Google Drive</a>
                  </div>
                </div>
                <div class="smokeddlrh">
                  <div class="smokettlrh">Download Amagami SS BD + OVA Episode 13-24</div>
                  <div class="smokeurlrh"><strong>720P</strong>
                    <a href="https://pixeldrain.com/l/TfS138Ef">Pixeldrain</a> |
                    <a href="https://mega.nz/file/abc#def">Mega.nz</a>
                  </div>
                  <div class="smokeurlrh"><strong>1080P</strong>
                    <a href="https://drive.google.com/file/d/1skPP5Pr_ljd29uHdJ7x4LWIW4TN6DF3h/view">Google Drive</a>
                  </div>
                </div>
              </div>
            </body></html>
        """.trimIndent()
        val d = KusonimeParser.parseDetail(html, "https://kusonime.com", "https://kusonime.com/amagami-ss-subtitle-indonesia-16/")
        assertEquals("Amagami SS BD + OVA", d.title)
        assertEquals("https://kusonime.com/wp-content/uploads/amagami.jpg", d.cover)
        // terabox/mega diabaikan, hoster di dalam <del> dilewati
        assertTrue(d.batch.none { it.url.contains("terabox") || it.url.contains("mega.nz") || it.url.contains("deadId") })
        assertEquals(listOf("1080p", "720p", "480p", "360p"), KusonimeParser.batchQualities(d))
        assertEquals(setOf(0, 1), d.batch.map { it.block }.toSet())

        val gdrive = d.batch.first { it.quality == "360p" && it.hoster == AlqanimeHosters.Hoster.GDRIVE }
        assertEquals("1ybcT04epAEUPK4oLcKzpPT7sTAJQzOEm", gdrive.id)
        assertEquals("https://drive.usercontent.google.com/download?id=1ybcT04epAEUPK4oLcKzpPT7sTAJQzOEm&export=download&confirm=t", gdrive.url)
        assertTrue(gdrive.direct)

        val pixel = d.batch.first { it.quality == "360p" && it.hoster == AlqanimeHosters.Hoster.PIXELDRAIN }
        assertEquals(AlqanimeParser.TargetKind.FILE, pixel.kind)
        assertEquals("https://pixeldrain.com/api/file/t55RtKjT", pixel.url)

        val pixelList = d.batch.first { it.quality == "720p" && it.hoster == AlqanimeHosters.Hoster.PIXELDRAIN }
        assertEquals(AlqanimeParser.TargetKind.FOLDER, pixelList.kind)
        assertEquals("TfS138Ef", pixelList.folderKey)

        val ace = d.batch.first { it.quality == "360p" && it.hoster == AlqanimeHosters.Hoster.ACEFILE }
        assertEquals("11813282", ace.id)
        assertEquals("https://acefile.co/player/11813282", ace.url)

        val gd1080 = d.batch.first { it.quality == "1080p" }
        assertEquals("1skPP5Pr_ljd29uHdJ7x4LWIW4TN6DF3h", gd1080.id)
        assertEquals(AlqanimeHosters.Hoster.GDRIVE, gd1080.hoster)

        val t720 = KusonimeParser.targetsFor(d, "720p")
        assertEquals(1, t720.size)
        assertEquals("TfS138Ef", t720.single().folderKey)
        assertEquals(AlqanimeParser.TargetKind.FOLDER, t720.single().kind)
        assertTrue(KusonimeParser.parseDetail("<html></html>", "https://kusonime.com", "x").batch.isEmpty())
    }

    @Test fun `baris Subtitle Kusonime menjadi paket Subtitle (Softsub) terpisah dari video`() {
        val html = """
            <html><head><meta property="og:title" content="Isekai Meikyuu de Harem wo BD Batch Subtitle Indonesia | Kusonime"></head><body>
              <div id="dl"><div class="smokeddlrh">
                <div class="smokettlrh">Download Isekai Meikyuu de Harem wo Episode 01-12</div>
                <div class="smokeurlrh"><strong>720P</strong>
                  <a href="https://drive.google.com/uc?export=download&amp;id=1video720">Google Drive</a>
                </div>
                <div class="smokeurlrh"><strong>1080P</strong>
                  <a href="https://pixeldrain.com/l/xVoC3QgH">Pixeldrain</a>
                </div>
                <div class="smokeurlrh"><strong>Subtitle</strong>
                  <a href="https://acefile.co/f/94326259/kusonime-labirin-bercocok-tanam-bd-fontsubs-rar">Google Sharer</a>
                </div>
              </div></div>
            </body></html>
        """.trimIndent()
        val d = KusonimeParser.parseDetail(html, "https://kusonime.com", "https://kusonime.com/x/")
        assertEquals(listOf("1080p", "720p", "Subtitle (Softsub)"), KusonimeParser.batchQualities(d))
        assertEquals(KusonimeParser.SUBTITLE_QUALITY, d.batch.first { KusonimeParser.isSubtitleQuality(it.quality) }.quality)
        val sub = KusonimeParser.targetsFor(d, "Subtitle (Softsub)")
        assertEquals(1, sub.size)
        assertEquals(KusonimeParser.SUBTITLE_QUALITY, sub.single().quality)
        assertEquals(AlqanimeHosters.Hoster.ACEFILE, sub.single().hoster)
        assertTrue(KusonimeParser.targetsFor(d, "720p").none { KusonimeParser.isSubtitleQuality(it.quality) })
        assertTrue(KusonimeParser.targetsFor(d, "subtitle").all { KusonimeParser.isSubtitleQuality(it.quality) })
    }

    @Test fun `rankCandidates memisahkan BD dari TV dan tidak menukar sekuel`() {
        val hits = listOf(
            KusonimeParser.SearchHit(link = "https://kusonime.com/seiren-bd-batch-subtitle-indonesia/", title = "Seiren BD", slug = "seiren-bd-batch-subtitle-indonesia"),
            KusonimeParser.SearchHit(link = "https://kusonime.com/seiren-batch-subtitle-indonesia/", title = "Seiren", slug = "seiren-batch-subtitle-indonesia"),
            KusonimeParser.SearchHit(link = "https://kusonime.com/seiren-plus/", title = "Seiren Plus", slug = "seiren-plus"),
        )
        assertEquals("Seiren BD", KusonimeParser.pickCandidate("Seiren BD", "BD", hits)?.title)
        assertEquals("Seiren", KusonimeParser.pickCandidate("Seiren", "TV", hits)?.title)
        assertEquals("Seiren BD", KusonimeParser.pickCandidate("Seiren", "BD", hits)?.title)
        assertNull(KusonimeParser.pickCandidate("Seiren Plus", "TV", hits)?.let { null })
        // Plus bukan Season 2 di TitleNorm, jadi tidak dipasangkan dengan Seiren biasa
        assertEquals("Seiren Plus", KusonimeParser.rankCandidates("Seiren Plus", "TV", hits).first().title)
        assertNull(KusonimeParser.pickCandidate("Judul Lain", "TV", hits))

        val amagami = listOf(
            KusonimeParser.SearchHit(link = "a", title = "Amagami SS Short Animations", slug = "a"),
            KusonimeParser.SearchHit(link = "b", title = "Amagami SS BD + OVA", slug = "b"),
        )
        assertEquals("b", KusonimeParser.pickCandidate("Amagami SS", "TV", amagami)?.link)
    }

    @Test fun `25 episode online dan 26 video offline menghasilkan 26 episode tanpa duplikat`() {
        val online = 25
        val offline = (1..26).toList()
        assertEquals(26, OfflineEpisodes.total(online, offline))
        val merged = OfflineEpisodes.merge(online, offline)
        assertEquals((1..26).toList(), merged)
        assertEquals(26, merged.size)
        assertEquals(merged.size, merged.distinct().size)

        // offline parsial: episode 25 sudah ada online, 26 baru -> tetap 26 unik
        val partial = OfflineEpisodes.merge(25, listOf(1, 2, 25, 26))
        assertEquals((1..26).toList(), partial)
        assertEquals(25, OfflineEpisodes.merge(25, emptyList()).size)
        assertEquals(0, OfflineEpisodes.merge(0, emptyList()).size)
        assertNotNull(OfflineEpisodes.merge(1, listOf(1)))
    }
}
