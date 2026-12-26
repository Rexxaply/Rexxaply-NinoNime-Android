import com.ninonime.app.data.source.alqanime.AlqanimeHosters
import com.ninonime.app.data.source.alqanime.AlqanimeParser
import com.ninonime.app.data.source.alqanime.AlqanimeParser.TargetKind
import com.ninonime.app.data.source.samehadaku.MediaFire
import org.jsoup.Jsoup
import java.util.Base64
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class AlqanimeParserTest {
    private fun doc(html: String, base: String = "https://alqanime.net/") = Jsoup.parse(html, base)

    private val cardsHtml = """
        <html><head><link rel="next" href="https://alqanime.net/page/2/" /></head><body>
        <article class="bs" itemscope="itemscope" itemtype="http://schema.org/CreativeWork">
          <div class="bsx"><a href="https://alqanime.net/demons-crest/" itemprop="url" title="Demons&#8217; Crest Episode (09) Sub Indo">
            <div class="limit"><div class="typez ONA">ONA</div><div class="bt"><span class="epx">Ongoing</span></div>
              <img src="https://alqanime.net/wp-content/uploads/2026/11/Demons-Crest-200x300.jpg" /></div>
            <div class="tt"><span class="ntitle">Demons' Crest</span><div class="numscore">7.80</div>
              <h2 itemprop="headline">Demons&#8217; Crest Episode (09) Sub Indo</h2></div>
          </a></div>
        </article>
        <article class="bs styleegg">
          <div class="bsx"><a href="https://alqanime.net/grotesqqque/" itemprop="url">
            <div class="limit"><div class="status Completed">Completed</div>
              <div class="egghead"><div class="eggtitle">Grotesqqque</div>
                <div class="eggmeta"><div class="eggtype Movie">Movie</div><div class="eggepisode">Eps 03</div></div>
              </div>
              <img data-src="https://alqanime.net/wp-content/uploads/2026/12/Grotesqqque-200x300.jpg" src="data:image/gif;base64,R0lGOD" /></div>
            <div class="tt"><h2 itemprop="headline">Grotesqqque Sub Indo Batch (Episode 01 – 03)</h2></div>
          </a></div>
        </article>
        <article class="bs styletere">
          <div class="bsx"><a href="/koori-no-jouheki-2nd-season/" itemprop="url">
            <div class="limit"><div class="status Completed">Completed</div><div class="typez BD">BD</div>
              <img src="https://alqanime.net/wp-content/uploads/2026/10/Koori.jpg" /></div>
            <div class="tt"><span class="ntitle">Koori no Jouheki 2nd Season BD</span>
              <span class="epsx">Movie</span><div class="numscore">8.55</div>
              <h2 itemprop="headline">Koori no Jouheki 2nd Season Sub Indo BD Batch (Episode 01 – 13)</h2></div>
          </a></div>
        </article>
        </body></html>
    """.trimIndent()

    @Test fun `kartu bs styleegg styletere dan BD terbaca`() {
        val d = doc(cardsHtml)
        assertTrue(AlqanimeParser.hasNext(d))
        val cards = AlqanimeParser.parseCards(d, "https://alqanime.net/")
        assertEquals(3, cards.size)

        val a = cards[0]
        assertEquals("/demons-crest/", a.path)
        assertEquals("Demons\u2019 Crest", a.title)
        assertEquals("https://alqanime.net/wp-content/uploads/2026/11/Demons-Crest-200x300.jpg", a.cover)
        assertEquals("ONA", a.type)
        assertEquals("Currently Airing", a.status)
        assertEquals(7.8, a.score)

        val b = cards[1]
        assertEquals("/grotesqqque/", b.path)
        assertEquals("Grotesqqque", b.title)
        assertEquals("https://alqanime.net/wp-content/uploads/2026/12/Grotesqqque-200x300.jpg", b.cover)
        assertEquals("Movie", b.type)
        assertEquals("Finished Airing", b.status)
        assertEquals(3, b.eps)

        val c = cards[2]
        assertEquals("/koori-no-jouheki-2nd-season/", c.path)
        assertEquals("Koori no Jouheki 2nd Season BD", c.title)
        assertEquals("BD", c.type)
        assertEquals(8.55, c.score)
        assertNull(c.eps)
        assertFalse(AlqanimeParser.hasNext(doc("<html><body><article class=\"bs\"></article></body></html>")))
        assertTrue(AlqanimeParser.hasNext(doc("""<html><body><a class="next page-numbers" href="/page/2/">Next</a></body></html>""")))
    }

    private val detailHtml = """
        <html><head>
          <meta property="og:image" content="https://alqanime.net/wp-content/uploads/2026/10/Koori-no-Jouheki-2nd-Season.jpg" />
          <meta itemprop="ratingValue" content="8.55" />
        </head><body>
        <h1 class="entry-title">Koori no Jouheki 2nd Season Sub Indo Batch (Episode 01 – 13)</h1>
        <span class="alter">The Ice Wall, Koori no Jouheki Season 2</span>
        <div class="info-content"><div class="spe">
          <span><b>Status:</b> Completed</span>
          <span><b>Studio:</b> <a href="/studio/studio-kai/">Studio KAI</a></span>
          <span><b>Dirilis:</b> 2026</span>
          <span><b>Durasi:</b> 23 min. per ep.</span>
          <span><b>Musim:</b> <a href="/season/fall-2026/">Fall 2026</a></span>
          <span><b>Tipe:</b> <a href="/category/tv/">TV</a></span>
          <span><b>Episode:</b> 13</span>
          <span><b>Subtitle:</b> Indonesia</span>
        </div></div>
        <div class="genxed"><a href="/genre/action/">Action</a><a href="/genre/drama/">Drama</a><a href="/genre/action/">Action</a></div>
        <div class="entry-content" itemprop="description"><p>Paragraf pertama sinopsis.</p><p>Paragraf kedua.</p></div>
        <div class="soraddl dlone"><div class="sorattl collapsible"><h3>Batch</h3></div><div class="content"><table>
          <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
            <a href="https://www.mediafire.com/file/2bjmy5m7aqa8qpp/Alqanime_RampIce_S2_360p.zip/file">MediaFire</a>
          </div></td></tr>
        </table></div></div>
        <div class="soraddl dlone"><div class="sorattl collapsible"><h3>Episode 01</h3></div><div class="content"><table>
          <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
            <a href="https://acefile.co/f/1/foo-mp4">AceFile</a>
            <a href="https://www.mediafire.com/file/aaa111/Alqanime_RampIce_S2_01_360p.mp4/file">MediaFire</a>
            <a href="https://pixeldrain.com/u/abc">PixelDrain</a>
            <a href="https://gofile.io/d/xyz">GoFile</a>
          </div></td></tr>
          <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
            <a href="https://www.mediafire.com/file/bbb222/Alqanime_RampIce_S2_01_720p.mp4/file">MediaFire</a>
          </div></td></tr>
          <tr><td class="reso"><div class="res">1080p</div></td><td><div class="slink">
            <a href="https://www.mediafire.com/file/ccc333/Alqanime_RampIce_S2_01_1080p.zip/file">MediaFire</a>
          </div></td></tr>
        </table></div></div>
        <div class="soraddl dlone"><div class="sorattl collapsible"><h3>Episode 02</h3></div><div class="content"><table>
          <tr><td class="reso"><div class="res">480p</div></td><td><div class="slink">
            <a href="https://ouo.io/AbC123">MediaFire</a>
            <a href="https://www.mediafire.com/file/ddd444/Alqanime_RampIce_S2_02_480p.mp4/file">MediaFire</a>
          </div></td></tr>
        </table></div></div>
        <div class="soraddl dlone"><div class="sorattl collapsible"><h3>Per Episode</h3></div><div class="content"><table>
          <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
            <a href="https://gofile.io/d/only">GoFile</a>
          </div></td></tr>
        </table></div></div>
        </body></html>
    """.trimIndent()

    @Test fun `detail membaca metadata dan episode MediaFire tanpa Batch atau arsip`() {
        val d = AlqanimeParser.parseDetail(doc(detailHtml), "https://alqanime.net/", "/koori-no-jouheki-2nd-season/")
        assertEquals("/koori-no-jouheki-2nd-season/", d.path)
        assertEquals("Koori no Jouheki 2nd Season", d.title)
        assertEquals("The Ice Wall, Koori no Jouheki Season 2", d.alt)
        assertEquals("https://alqanime.net/wp-content/uploads/2026/10/Koori-no-Jouheki-2nd-Season.jpg", d.cover)
        assertEquals("Paragraf pertama sinopsis.\n\nParagraf kedua.", d.synopsis)
        assertEquals(listOf("Action", "Drama"), d.genres)
        assertEquals("Finished Airing", d.status)
        assertFalse(d.airing)
        assertEquals("TV", d.type)
        assertEquals(2026, d.year)
        assertEquals("fall", d.season)
        assertEquals("23 min. per ep.", d.duration)
        assertEquals(listOf("Studio KAI"), d.studios)
        assertEquals(8.55, d.score)
        assertEquals(13, d.episodeCount)

        // Batch (termasuk zip MediaFire) diabaikan; Episode 01 & 02 membawa semua hoster + rentang Per Episode (GoFile 720p)
        assertEquals(listOf("1", "2"), d.episodes.map { it.noText })
        assertEquals(listOf(1, 2), d.episodes.map { it.number })

        val ep1 = d.episodes[0]
        assertEquals(listOf("360p", "360p", "360p", "360p", "720p", "720p"), ep1.targets.map { it.quality })
        assertEquals(AlqanimeHosters.Hoster.ACEFILE, ep1.targets[0].hoster)
        assertEquals("https://acefile.co/player/1", ep1.targets[0].url)
        assertEquals(
            "https://www.mediafire.com/file/aaa111/Alqanime_RampIce_S2_01_360p.mp4/file",
            ep1.targets[1].url,
        )
        assertEquals("https://pixeldrain.com/api/file/abc", ep1.targets[2].url)
        assertEquals(AlqanimeHosters.Hoster.PIXELDRAIN, ep1.targets[2].hoster)
        assertTrue(ep1.targets[2].direct)
        assertEquals(TargetKind.FOLDER, ep1.targets[3].kind)
        assertEquals(AlqanimeHosters.Hoster.GOFILE, ep1.targets[3].hoster)
        assertEquals("https://www.mediafire.com/file/bbb222/Alqanime_RampIce_S2_01_720p.mp4/file", ep1.targets[4].url)
        assertFalse(ep1.targets.any { it.url.contains(".zip") })

        val ep2 = d.episodes[1]
        assertEquals(3, ep2.targets.size)
        val ouo = ep2.targets.first { it.kind == TargetKind.OPAQUE }
        assertEquals("480p", ouo.quality)
        assertEquals("https://ouo.io/AbC123", ouo.url)
        assertNotNull(ep2.targets.firstOrNull { it.kind == TargetKind.FILE })
        assertEquals(TargetKind.FOLDER, ep2.targets[2].kind)
        assertEquals("only", ep2.targets[2].folderKey)
        assertEquals("720p", ep2.targets[2].quality)
    }

    @Test fun `per episode folder per kualitas menghasilkan semua episode`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Sin: Nanatsu no Taizai Zange-roku Specials Sub Indo BD Batch (Episode 01 – 07) Uncensored</h1>
            <div class="info-content"><div class="spe">
              <span><b>Status:</b> Completed</span>
              <span><b>Tipe:</b> <a href="/category/bd/">BD</a></span>
              <span><b>Episode:</b> 7</span>
            </div></div>
            <div class="soraddl"><div class="sorattl"><h3>Batch</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://acefile.co/f/1/x-zip">AceFile</a>
                <a href="https://www.mediafire.com/file/2bjmy/Alqanime_BD_360p.zip/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Per Episode</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/folder/8egkpzmonbvod/Alqanime_SinNnT_ZanRokSP_BD_360p">MediaFire</a>
                <a href="https://gofile.io/d/abc">GoFile</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">480p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/folder/pyzseym4vzjnq/Alqanime_SinNnT_ZanRokSP_BD_480p">MediaFire</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://ouo.io/Folder720">MediaFire</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">1080p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/folder/rmhma2x27a6dc/Alqanime_SinNnT_ZanRokSP_BD_1080p">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/sin-specials/")
        assertEquals(7, d.episodeCount)
        assertEquals(listOf("1", "2", "3", "4", "5", "6", "7"), d.episodes.map { it.noText })
        for (ep in d.episodes) {
            assertEquals(listOf("360p", "360p", "480p", "720p", "1080p"), ep.targets.map { it.quality })
            assertEquals("8egkpzmonbvod", ep.targets[0].folderKey)
            assertEquals(TargetKind.FOLDER, ep.targets[0].kind)
            assertEquals(AlqanimeHosters.Hoster.MEDIAFIRE, ep.targets[0].hoster)
            assertEquals(TargetKind.FOLDER, ep.targets[1].kind)
            assertEquals(AlqanimeHosters.Hoster.GOFILE, ep.targets[1].hoster)
            assertEquals("abc", ep.targets[1].folderKey)
            assertEquals("pyzseym4vzjnq", ep.targets[2].folderKey)
            assertEquals(TargetKind.OPAQUE, ep.targets[3].kind)
            assertEquals("https://ouo.io/Folder720", ep.targets[3].url)
            assertEquals("rmhma2x27a6dc", ep.targets[4].folderKey)
            assertTrue(ep.range)
        }
    }

    @Test fun `judul plus OVA menghasilkan episode OVA dari tautan per episode`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Another Sub Indo BD Batch (Episode 01 – 12) + OVA</h1>
            <div class="info-content"><div class="spe">
              <span><b>Status:</b> Completed</span>
              <span><b>Tipe:</b> <a href="/category/bd/">BD</a></span>
              <span><b>Episode:</b> 12</span>
            </div></div>
            <div class="soraddl"><div class="sorattl"><h3>Batch — (Episode 01 - 12) + OVA</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/aaa/Another_BD_360p.zip/file">MediaFire</a>
                <a href="https://pixeldrain.com/u/1VC642hL">PixelDrain</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Per Episode</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://gofile.io/d/OD5arg">GoFile</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">480p</div></td><td><div class="slink">
                <a href="https://gofile.io/d/k6Ivsi">GoFile</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://gofile.io/d/ujLYK8">GoFile</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/another/")
        assertEquals("Another BD + OVA", d.title)
        assertEquals("BD", d.type)
        assertEquals((1..12).map { it.toString() } + "OVA", d.episodes.map { it.noText })
        val ova = d.episodes.last()
        assertEquals(13, ova.number)
        assertTrue(ova.special)
        assertEquals("OVA", ova.label)
        assertEquals(listOf("360p", "480p", "720p"), ova.targets.map { it.quality })
        assertTrue(ova.targets.all { it.kind == TargetKind.FOLDER && it.hoster == AlqanimeHosters.Hoster.GOFILE })
        assertEquals("Another BD + OVA", AlqanimeParser.cleanTitle("Another Sub Indo BD Batch (Episode 01 – 12) + OVA"))
    }

    @Test fun `per episode tanpa jumlah episode memakai rentang judul`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Judul Uji Sub Indo BD Batch (Episode 01 – 03)</h1>
            <div class="soraddl"><div class="sorattl"><h3>Per Episode</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/folder/abc123key/Judul_720p">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/judul/")
        assertEquals(listOf("1", "2", "3"), d.episodes.map { it.noText })
    }

    @Test fun `per episode gofile saja tidak punya episode bisa diputar`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Shikkakumon no Saikyou Kenja Sub Indo BD Batch (Episode 01 – 12)</h1>
            <div class="info-content"><div class="spe">
              <span><b>Status:</b> Completed</span><span><b>Episode:</b> 12</span>
            </div></div>
            <div class="soraddl"><div class="sorattl"><h3>Batch</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://acefile.co/f/1/skkmn-zip">AceFile</a>
                <a href="https://1024terabox.com/s/abc">TeraBox</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Per Episode</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://gofile.io/d/abc">GoFile</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/shikkakumon/")
        assertEquals(12, d.episodeCount)
        assertEquals((1..12).map { it.toString() }, d.episodes.map { it.noText })
        for (ep in d.episodes) {
            assertEquals(1, ep.targets.size)
            val t = ep.targets[0]
            assertEquals(TargetKind.FOLDER, t.kind)
            assertEquals(AlqanimeHosters.Hoster.GOFILE, t.hoster)
            assertEquals("abc", t.folderKey)
            assertEquals("720p", t.quality)
            assertTrue(ep.range)
        }
    }

    @Test fun `per episode file MediaFire dikelompokkan menurut nomor episode`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Judul Per Episode File Sub Indo Batch (Episode 01 – 02)</h1>
            <div class="info-content"><div class="spe"><span><b>Episode:</b> 2</span></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Per Episode</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/k1/Alqanime_Judul_BD_01(11)_360p.mp4/file">MediaFire</a>
                <a href="https://www.mediafire.com/file/k2/Alqanime_Judul_BD_02(12)_360p.mp4/file">MediaFire</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/k3/Alqanime_Judul_BD_01(11)_720p.mp4/file">MediaFire</a>
                <a href="https://www.mediafire.com/file/k4/Alqanime_Judul_BD_02(12)_720p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/judul/")
        assertEquals(listOf("1", "2"), d.episodes.map { it.noText })
        assertEquals(listOf("360p", "720p"), d.episodes[0].targets.map { it.quality })
        assertEquals(listOf("360p", "720p"), d.episodes[1].targets.map { it.quality })
        assertTrue(d.episodes.all { ep -> ep.targets.all { it.kind == TargetKind.FILE } })
    }

    @Test fun `json folder MediaFire sukses dan chunk berikutnya`() {
        val json = """
            {"response":{"action":"folder\/get_content","result":"Success","folder_content":{
              "chunk_size":"100","content_type":"files","chunk_number":"1","folderkey":"yu96j8lj6ts0h",
              "more_chunks":"no",
              "files":[
                {"quickkey":"2tmg9lgfj2b1p2s","filename":"Yu Yu Hakusho (2023) EP 01 [1080p] [DigitalDrive].mp4",
                 "mimetype":"video\/mp4","size":"1050822069",
                 "links":{"normal_download":"https:\/\/download123.mediafire.com\/abc\/Yu Yu Hakusho EP 01.mp4"}},
                {"quickkey":"zzz999","filename":"Yu Yu Hakusho (2023) EP 02 [720p].mp4","mimetype":"video\/mp4","size":"500"}
              ]}}}
        """.trimIndent()
        val page = AlqanimeParser.parseFolderJson(json)
        assertTrue(page.ok)
        assertFalse(page.more)
        assertEquals(1, page.chunk)
        assertEquals(2, page.files.size)
        val first = page.files[0]
        assertEquals("2tmg9lgfj2b1p2s", first.key)
        assertEquals("Yu Yu Hakusho (2023) EP 01 [1080p] [DigitalDrive].mp4", first.name)
        assertEquals("https://download123.mediafire.com/abc/Yu Yu Hakusho EP 01.mp4", first.url)
        assertEquals("video/mp4", first.mime)
        assertEquals(1050822069L, first.size)
        // tanpa links.normal_download: URL halaman file disusun dari quickkey + filename ter-encode
        assertEquals("https://www.mediafire.com/file/zzz999/Yu%20Yu%20Hakusho%20%282023%29%20EP%2002%20%5B720p%5D.mp4/file", page.files[1].url)

        val more = AlqanimeParser.parseFolderJson(
            """{"response":{"result":"Success","folder_content":{"more_chunks":"yes","chunk_number":"2","files":[]}}}""",
        )
        assertTrue(more.ok)
        assertTrue(more.more)
        assertEquals(2, more.chunk)
    }

    @Test fun `json folder MediaFire rusak atau error`() {
        assertFalse(AlqanimeParser.parseFolderJson("bukan json").ok)
        assertFalse(AlqanimeParser.parseFolderJson("""{"response":{"result":"Error","message":"Folder not found","error":999}}""").ok)
        val empty = AlqanimeParser.parseFolderJson("""{"response":{"result":"Success"}}""")
        assertTrue(empty.ok)
        assertTrue(empty.files.isEmpty())
        assertFalse(empty.more)
        // BOM di depan JSON (sering muncul saat balasan disimpan) tetap terbaca
        val bom = AlqanimeParser.parseFolderJson("\uFEFF  {\"response\":{\"result\":\"Success\",\"folder_content\":{\"files\":[]}}}")
        assertTrue(bom.ok)
    }

    @Test fun `map folder memetakan file ke episode dan kualitas`() {
        val files = listOf(
            AlqanimeParser.FolderFile("k1", "Alqanime_SinNnT_ZanRokSP_BD_01(13)_360p.mp4", "https://www.mediafire.com/file/k1/a/file"),
            AlqanimeParser.FolderFile("k2", "Alqanime_SinNnT_ZanRokSP_BD_02(14)_720p.mp4", "https://www.mediafire.com/file/k2/b/file"),
            AlqanimeParser.FolderFile("k3", "Yu Yu Hakusho (2023) EP 01 [1080p] [DigitalDrive].mp4", "https://www.mediafire.com/file/k3/c/file"),
            AlqanimeParser.FolderFile("k4", "Alqanime_RampIce_S2_13_360p.mp4", "https://www.mediafire.com/file/k4/d/file"),
            AlqanimeParser.FolderFile("k5", "Alqanime_TanMoshii_S2_07_480p.mp4", "https://www.mediafire.com/file/k5/e/file"),
        )
        val mapped = AlqanimeParser.mapFolderFiles(files, "360p")
        assertEquals(listOf(1, 2, 1, 13, 7), mapped.map { it.episode })
        assertEquals(listOf("360p", "720p", "1080p", "360p", "480p"), mapped.map { it.quality })

        // kualitas dari nama file didahulukan; fallback baris dipakai bila nama file tak menyebut resolusi
        val fallback = AlqanimeParser.mapFolderFiles(
            listOf(
                AlqanimeParser.FolderFile("k6", "Alqanime_Judul_BD_03.mp4", "u6"),
                AlqanimeParser.FolderFile("k7", "Alqanime_Judul_BD_04_720p.mp4", "u7"),
            ),
            "480p",
        )
        assertEquals(listOf(3, 4), fallback.map { it.episode })
        assertEquals(listOf("480p", "720p"), fallback.map { it.quality })
    }

    @Test fun `nomor episode diekstrak dari nama file MediaFire`() {
        assertEquals(13, AlqanimeParser.extractEpisode("Alqanime_RampIce_S2_13_360p.mp4"))
        assertEquals(1, AlqanimeParser.extractEpisode("Alqanime_SinNnT_ZanRokSP_BD_01(13)_360p.mp4"))
        assertEquals(1, AlqanimeParser.extractEpisode("Yu Yu Hakusho (2023) EP 01 [1080p] [DigitalDrive].mp4"))
        assertEquals(12, AlqanimeParser.extractEpisode("Alqanime_TanMoshii_S2E12_480p.mp4"))
        assertEquals(5, AlqanimeParser.extractEpisode("Judul - 05 [720p].mp4"))
        assertEquals(7, AlqanimeParser.extractEpisode("Alqanime_Show_BD_07_1080p.mkv"))
        assertEquals(1, AlqanimeParser.extractEpisode("Alqanime_KJnY_BD_01_1080p.mp4"))
        assertEquals(12, AlqanimeParser.extractEpisode("Alqanime_KJnY_BD_12_1080p.mp4"))
        assertNull(AlqanimeParser.extractEpisode("Cuplikan 2023.mp4"))
    }

    @Test fun `Kaifuku BD ouo folder MediaFire memetakan episode 01 sampai 12`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Kaifuku Jutsushi no Yarinaoshi Sub Indo BD Batch (Episode 01 – 12) Uncensored</h1>
            <div class="info-content"><div class="spe">
              <span><b>Status:</b> Completed</span>
              <span><b>Tipe:</b> <a href="/category/bd/">BD</a></span>
              <span><b>Episode:</b> 12</span>
            </div></div>
            <div class="soraddl"><div class="sorattl"><h3>Batch</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">1080p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/arc/Alqanime_KJnY_BD_1080p.zip/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Per Episode</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://ouo.io/KJnY720">MediaFire</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">1080p</div></td><td><div class="slink">
                <a href="https://ouo.io/KJnY1080">MediaFire</a>
                <a href="https://www.mediafire.com/folder/c4zpds1z13r94/Alqanime_KJnY_BD_1080p">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/kaifuku-jutsushi-no-yarinaoshi-2/")
        assertEquals((1..12).map { it.toString() }, d.episodes.map { it.noText })
        val ep1 = d.episodes.first()
        assertEquals("1", ep1.noText)
        val ouo720 = ep1.targets.first { it.quality == "720p" }
        assertEquals(TargetKind.OPAQUE, ouo720.kind)
        assertEquals("https://ouo.io/KJnY720", ouo720.url)
        val folder1080 = ep1.targets.first { it.kind == TargetKind.FOLDER }
        assertEquals("c4zpds1z13r94", folder1080.folderKey)
        assertTrue(folder1080.url.contains("Alqanime_KJnY_BD_1080p"))
        // Tujuan ouo.io berupa folder MediaFire: klasifikasi ulang menghasilkan target folder yang sama
        val afterOuo = AlqanimeParser.classifyLink("https://www.mediafire.com/folder/c4zpds1z13r94/Alqanime_KJnY_BD_1080p", "1080p")
        assertNotNull(afterOuo)
        assertEquals(TargetKind.FOLDER, afterOuo!!.kind)
        assertEquals("c4zpds1z13r94", afterOuo.folderKey)
        assertEquals(AlqanimeHosters.Hoster.MEDIAFIRE, afterOuo.hoster)

        // Balasan folder/get_content.php: file 01..12 dengan pola nama Alqanime_KJnY_BD_NN_1080p.mp4
        val json = buildString {
            append("""{"response":{"action":"folder/get_content","result":"Success","folder_content":{""")
            append(""""chunk_size":"100","content_type":"files","chunk_number":"1","folderkey":"c4zpds1z13r94","more_chunks":"no","files":[""")
            for (n in 1..12) {
                if (n > 1) append(',')
                val name = "Alqanime_KJnY_BD_${n.toString().padStart(2, '0')}_1080p.mp4"
                val key = "k$n"
                val normal = if (n == 1) "https://www.mediafire.com/file/$key/$name/file" else ""
                append("""{"quickkey":"$key","filename":"$name","mimetype":"video/mp4","size":"$n","links":{"normal_download":"$normal"}}""")
            }
            append("]}}}")
        }
        val page = AlqanimeParser.parseFolderJson(json)
        assertTrue(page.ok)
        assertEquals(12, page.files.size)
        assertEquals("Alqanime_KJnY_BD_01_1080p.mp4", page.files.first().name)
        assertEquals("Alqanime_KJnY_BD_12_1080p.mp4", page.files.last().name)
        assertEquals("https://www.mediafire.com/file/k1/Alqanime_KJnY_BD_01_1080p.mp4/file", page.files.first().url)
        assertTrue(page.files.last().url.contains("Alqanime_KJnY_BD_12_1080p.mp4"))
        val mapped = AlqanimeParser.mapFolderFiles(page.files, "1080p")
        assertEquals((1..12).toList(), mapped.map { it.episode })
        assertEquals(List(12) { "1080p" }, mapped.map { it.quality })
        assertEquals(
            (1..12).map { "Alqanime_KJnY_BD_${it.toString().padStart(2, '0')}_1080p.mp4" },
            mapped.map { it.file.name },
        )
        // detail tanpa "BD" di judul tapi folder memuat BD tetap dikenali sebagai rilis BD
        assertTrue(AlqanimeParser.detailIsBd(d))
    }

    @Test fun `tautan MediaFire folder file langsung ouo dan arsip`() {
        val file = AlqanimeParser.classifyMf("https://www.mediafire.com/file/aaa111/Alqanime_RampIce_S2_13_360p.mp4/file", "720p")
        assertNotNull(file)
        assertEquals(TargetKind.FILE, file!!.kind)
        assertFalse(file.direct)
        assertEquals("720p", file.quality)
        assertEquals("https://www.mediafire.com/file/aaa111/Alqanime_RampIce_S2_13_360p.mp4/file", file.url)
        assertEquals("Alqanime_RampIce_S2_13_360p.mp4", AlqanimeParser.fileNameFromUrl(file.url))

        val folder = AlqanimeParser.classifyMf("https://www.mediafire.com/folder/8egkpzmonbvod/Alqanime_SinNnT_ZanRokSP_BD_360p", "360p")
        assertNotNull(folder)
        assertEquals(TargetKind.FOLDER, folder!!.kind)
        assertEquals("8egkpzmonbvod", folder.folderKey)
        assertEquals("8egkpzmonbvod", AlqanimeParser.folderKey("https://www.mediafire.com/folder/8egkpzmonbvod"))
        assertEquals("abc123", AlqanimeParser.folderKey("https://www.mediafire.com/?folderkey=abc123"))

        val direct = AlqanimeParser.classifyMf(
            "https://download2263.mediafire.com/path/Alqanime_RampIce_S2_13_360p.mp4", "360p",
        )
        assertNotNull(direct)
        assertEquals(TargetKind.FILE, direct!!.kind)
        assertTrue(direct.direct)

        val ouo = AlqanimeParser.classifyMf("https://ouo.io/AbC123", "720p")
        assertNotNull(ouo)
        assertEquals(TargetKind.OPAQUE, ouo!!.kind)
        assertEquals("720p", ouo.quality)

        assertNull(AlqanimeParser.classifyMf("https://www.mediafire.com/file/2bjmy/Alqanime_BD_360p.zip/file"))
        assertNull(AlqanimeParser.classifyMf("https://download123.mediafire.com/x/arsip.rar"))
        assertNull(AlqanimeParser.classifyMf("https://gofile.io/d/abc"))
        assertNull(AlqanimeParser.classifyMf("https://pixeldrain.com/u/abc"))
        assertNull(AlqanimeParser.classifyMf("https://acefile.co/f/1/x-zip"))
    }

    @Test fun `kualitas dan judul dinormalisasi`() {
        assertEquals("1080p", AlqanimeParser.normalizeQuality("FULLHD"))
        assertEquals("1080p", AlqanimeParser.normalizeQuality("Full HD"))
        assertEquals("1080p", AlqanimeParser.normalizeQuality("1080P"))
        assertEquals("720p", AlqanimeParser.normalizeQuality("MP4HD"))
        assertEquals("720p", AlqanimeParser.normalizeQuality("HD"))
        assertEquals("720p", AlqanimeParser.normalizeQuality("720p"))
        assertEquals("2160p", AlqanimeParser.normalizeQuality("4K"))
        assertEquals("1080p", AlqanimeParser.qualityOfName("Yu Yu Hakusho (2023) EP 01 [1080p].mp4"))
        assertEquals("", AlqanimeParser.qualityOfName("Alqanime_Show_BD_03.mp4"))
        assertEquals(1080, AlqanimeParser.heightOf("1080p"))
        assertEquals(2160, AlqanimeParser.heightOf("4K"))
        assertEquals(0, AlqanimeParser.heightOf("Direct"))

        assertEquals("Koori no Jouheki 2nd Season", AlqanimeParser.cleanTitle("Koori no Jouheki 2nd Season Sub Indo Batch (Episode 01 – 13)"))
        assertEquals("Shikkakumon no Saikyou Kenja BD", AlqanimeParser.cleanTitle("Shikkakumon no Saikyou Kenja Sub Indo BD Batch (Episode 01 – 12)"))
        assertEquals("Demons' Crest", AlqanimeParser.cleanTitle("Demons' Crest Episode (09) Sub Indo"))
        assertEquals("Judul", AlqanimeParser.cleanTitle("Judul Eps 09"))
        assertEquals("1", AlqanimeParser.normalizeEpisodeNo("01"))
        assertEquals("12.5", AlqanimeParser.normalizeEpisodeNo("12.50"))
        assertEquals("12", AlqanimeParser.normalizeEpisodeNo("0012"))
        assertNull(AlqanimeParser.normalizeEpisodeNo("abc"))
    }

    @Test fun `alamat file langsung dari halaman MediaFire`() {
        val direct = "https://download2263.mediafire.com/saddm/Alqanime_RampIce_S2_13_360p.mp4"
        val plain = """<html><body><a class="input popsok" href="$direct" id="downloadButton">Download</a></body></html>"""
        assertEquals(direct, AlqanimeParser.directFromHtml(plain))
        val kaifuku = "https://download2272.mediafire.com/abc/Alqanime_KJnY_BD_01_1080p.mp4"
        assertEquals(
            kaifuku,
            AlqanimeParser.directFromHtml("""<html><body><a href="$kaifuku" id="downloadButton">Download</a></body></html>"""),
        )

        val encoded = Base64.getEncoder().encodeToString(direct.toByteArray(Charsets.UTF_8))
        val scrambled = """<html><body><a id="downloadButton" data-scrambled-url="$encoded" href="#">Download</a></body></html>"""
        assertEquals(direct, AlqanimeParser.directFromHtml(scrambled))

        val raw = """<html><script>var url = "$direct";</script></html>"""
        assertEquals(direct, AlqanimeParser.directFromHtml(raw))

        assertNull(AlqanimeParser.directFromHtml("<html><body>Tidak ada tombol</body></html>"))
        assertTrue(MediaFire.accepts("Alqanime_RampIce_S2_13_360p.mp4"))
        assertTrue(MediaFire.accepts("Alqanime_RampIce_S2_13_360p.mkv"))
        assertFalse(MediaFire.accepts("Alqanime_RampIce_S2_13_360p.zip"))
    }

    @Test fun `episode satuan terbalik dan penanda END diurutkan naik`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Judul Uji Sub Indo</h1>
            <div class="soraddl"><div class="sorattl"><h3>Episode 12 [END]</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/e12/Judul_12_720p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Episode 11</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/e11/Judul_11_720p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Episode 01</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/e01/Judul_01_360p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Episode 02</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">360p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/e02/Judul_02_360p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/judul/")
        assertEquals(listOf(1, 2, 11, 12), d.episodes.map { it.number })
        assertEquals(listOf("1", "2", "11", "12"), d.episodes.map { it.noText })
        val last = d.episodes.last()
        assertEquals("Episode 12 [END]", last.label)
        assertEquals("Episode 12 [END]", last.heading)
        assertTrue(last.end)
        assertTrue(d.episodes.dropLast(1).none { it.end })
        assertTrue(d.episodes.dropLast(1).all { it.label.isEmpty() })
    }

    @Test fun `blok movie spesial dan ova jadi episode terpisah`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Judul Spesial Sub Indo</h1>
            <div class="soraddl"><div class="sorattl"><h3>Episode 01</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/s01/Judul_01_720p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Episode 02</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/s02/Judul_02_720p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Movie</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">1080p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/smv/Judul_Movie_1080p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Spesial</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/ssp/Judul_Spesial_720p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>OVA [END]</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">480p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/sov/Judul_OVA_480p.mp4/file">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/judul/")
        assertEquals(listOf(1, 2, 3, 4, 5), d.episodes.map { it.number })
        assertEquals(listOf("1", "2", "3", "4", "5"), d.episodes.map { it.noText })
        val specials = d.episodes.filter { it.special }
        assertEquals(listOf("Movie", "Spesial", "OVA [END]"), specials.map { it.label })
        assertEquals(listOf(false, false, true), specials.map { it.end })
        assertTrue(specials.all { it.heading == it.label })
        assertTrue(d.episodes.take(2).none { it.special })
    }

    @Test fun `ouo dibiarkan OPAQUE supaya diselesaikan saat diputar`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Judul OuO Sub Indo (Episode 01 – 02)</h1>
            <div class="info-content"><div class="spe"><span><b>Episode:</b> 2</span></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Episode 01</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://ouo.io/EpSatu">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            <div class="soraddl"><div class="sorattl"><h3>Episode 02</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">480p</div></td><td><div class="slink">
                <a href="https://ouo.press/EpDua">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/judul/")
        assertEquals(listOf("1", "2"), d.episodes.map { it.noText })
        val t1 = d.episodes[0].targets.single()
        assertEquals(TargetKind.OPAQUE, t1.kind)
        assertEquals("720p", t1.quality)
        assertEquals("https://ouo.io/EpSatu", t1.url)
        assertNull(t1.hoster)
        val t2 = d.episodes[1].targets.single()
        assertEquals(TargetKind.OPAQUE, t2.kind)
        assertEquals("480p", t2.quality)
        assertEquals("https://ouo.press/EpDua", t2.url)
    }

    @Test fun `classifyLink mengenali hoster mengabaikan arsip dan yang tak dikenal`() {
        fun check(url: String, kind: TargetKind, hoster: AlqanimeHosters.Hoster?, quality: String = "720p", expectedQuality: String = quality) {
            val t = AlqanimeParser.classifyLink(url, quality)
            assertNotNull(t, "harus dikenali: $url")
            assertEquals(kind, t!!.kind, url)
            assertEquals(hoster, t.hoster, url)
            assertEquals(expectedQuality, t.quality, url)
        }

        check("https://www.mediafire.com/file/abc/Judul_01_720p.mp4/file", TargetKind.FILE, AlqanimeHosters.Hoster.MEDIAFIRE)
        check("https://www.mediafire.com/folder/abc123/Judul", TargetKind.FOLDER, AlqanimeHosters.Hoster.MEDIAFIRE, "720P", "720p")
        val mfDirect = AlqanimeParser.classifyLink("https://download123.mediafire.com/x/Judul_01_720p.mp4", "720p")
        assertNotNull(mfDirect)
        assertTrue(mfDirect!!.direct)
        assertEquals(AlqanimeHosters.Hoster.MEDIAFIRE, mfDirect.hoster)

        val px = AlqanimeParser.classifyLink("https://pixeldrain.com/u/abc", "720p")
        assertNotNull(px)
        assertEquals(TargetKind.FILE, px!!.kind)
        assertEquals(AlqanimeHosters.Hoster.PIXELDRAIN, px.hoster)
        assertTrue(px.direct)
        assertEquals("abc", px.id)
        assertEquals("https://pixeldrain.com/api/file/abc", px.url)

        val pxList = AlqanimeParser.classifyLink("https://pixeldrain.com/l/list42", "1080p")
        assertNotNull(pxList)
        assertEquals(TargetKind.FOLDER, pxList!!.kind)
        assertEquals(AlqanimeHosters.Hoster.PIXELDRAIN, pxList.hoster)
        assertEquals("list42", pxList.folderKey)

        val gf = AlqanimeParser.classifyLink("https://gofile.io/d/xyz", "480p")
        assertNotNull(gf)
        assertEquals(TargetKind.FOLDER, gf!!.kind)
        assertEquals(AlqanimeHosters.Hoster.GOFILE, gf.hoster)
        assertEquals("xyz", gf.folderKey)
        assertEquals("https://gofile.io/d/xyz", gf.url)

        val ace = AlqanimeParser.classifyLink("https://acefile.co/f/9/slug-mp4", "720p")
        assertNotNull(ace)
        assertEquals(TargetKind.FILE, ace!!.kind)
        assertEquals(AlqanimeHosters.Hoster.ACEFILE, ace.hoster)
        assertEquals("https://acefile.co/player/9", ace.url)
        assertFalse(ace.direct)

        val kr = AlqanimeParser.classifyLink("https://krakenfiles.com/view/kk123abc/file.html", "360p")
        assertNotNull(kr)
        assertEquals(TargetKind.FILE, kr!!.kind)
        assertEquals(AlqanimeHosters.Hoster.KRAKENFILES, kr.hoster)
        assertEquals("https://krakenfiles.com/embed-video/kk123abc", kr.url)

        val ouo = AlqanimeParser.classifyLink("https://ouo.io/AbC", "720p")
        assertNotNull(ouo)
        assertEquals(TargetKind.OPAQUE, ouo!!.kind)
        assertNull(ouo.hoster)
        val ouoPress = AlqanimeParser.classifyLink("https://ouo.press/XyZ", "720p")
        assertNotNull(ouoPress)
        assertEquals(TargetKind.OPAQUE, ouoPress!!.kind)
        assertEquals("https://ouo.press/XyZ", ouoPress.url)

        // Arsip, hoster yang diabaikan, dan host tak dikenal → null
        for (u in listOf(
            "https://www.mediafire.com/file/2bjmy/Alqanime_BD_360p.zip/file",
            "https://pixeldrain.com/u/abc.zip",
            "https://acefile.co/f/1/skkmn-zip",
            "https://1024terabox.com/s/abc",
            "https://www.terabox.com/s/abc",
            "https://mega.nz/file/abc",
            "https://www.archivd.com/drive/s/abc",
            "https://reshare.id/file/abc",
            "https://contoh.com/video",
            "bukan tautan",
        )) {
            assertNull(AlqanimeParser.classifyLink(u, "720p"), "harus diabaikan: $u")
        }
    }

    @Test fun `blok Batch dipisah ke Detail batch tanpa mengotori episode`() {
        val d = AlqanimeParser.parseDetail(doc(detailHtml), "https://alqanime.net/", "/koori-no-jouheki-2nd-season/")
        assertEquals(1, d.batch.size)
        val b = d.batch[0]
        assertEquals("360p", b.quality)
        assertEquals(TargetKind.FILE, b.kind)
        assertEquals(AlqanimeHosters.Hoster.MEDIAFIRE, b.hoster)
        assertEquals("2bjmy5m7aqa8qpp", b.id)
        assertTrue(b.url.endsWith("Alqanime_RampIce_S2_360p.zip/file"))
        assertTrue(d.episodes.none { ep -> ep.targets.any { it.url.contains(".zip", true) } })
    }

    @Test fun `blok Batch multi resolusi hoster ouo dedupe dan folder`() {
        val html = """
            <html><body>
            <h1 class="entry-title">Judul Uji Sub Indo BD Batch (Episode 01 - 12)</h1>
            <div class="soraddl"><div class="sorattl"><h3>Batch</h3></div><div class="content"><table>
              <tr><td class="reso"><div class="res">1080p</div></td><td><div class="slink">
                <a href="https://www.mediafire.com/file/abc123/Judul_BD_1080p.zip/file">MediaFire</a>
                <a href="https://pixeldrain.com/u/px1080">PixelDrain</a>
                <a href="https://ouo.io/BatchOuO">MediaFire</a>
                <a href="https://www.mediafire.com/file/abc123/Judul_BD_1080p.zip/file">MediaFire</a>
                <a href="https://contoh.com/asing">Asing</a>
              </div></td></tr>
              <tr><td class="reso"><div class="res">720p</div></td><td><div class="slink">
                <a href="https://gofile.io/d/gf720">GoFile</a>
                <a href="https://acefile.co/f/77/Judul_720p_rar">AceFile</a>
                <a href="https://krakenfiles.com/view/kk720/file.html">Krakenfiles</a>
                <a href="https://www.mediafire.com/folder/fold720/Judul_720p">MediaFire</a>
              </div></td></tr>
            </table></div></div>
            </body></html>
        """.trimIndent()
        val d = AlqanimeParser.parseDetail(doc(html), "https://alqanime.net/", "/judul-uji/")
        assertEquals(7, d.batch.size)
        val top = d.batch.filter { it.quality == "1080p" }
        assertEquals(listOf(AlqanimeHosters.Hoster.MEDIAFIRE, AlqanimeHosters.Hoster.PIXELDRAIN, null), top.map { it.hoster })
        val mf = top[0]
        assertEquals(TargetKind.FILE, mf.kind)
        assertEquals("abc123", mf.id)
        assertTrue(mf.url.endsWith(".zip/file"))
        val px = top[1]
        assertEquals(TargetKind.FILE, px.kind)
        assertTrue(px.direct)
        assertEquals("https://pixeldrain.com/api/file/px1080", px.url)
        val ouo = top[2]
        assertEquals(TargetKind.OPAQUE, ouo.kind)
        assertEquals("https://ouo.io/BatchOuO", ouo.url)

        val low = d.batch.filter { it.quality == "720p" }
        assertEquals(
            listOf(AlqanimeHosters.Hoster.GOFILE, AlqanimeHosters.Hoster.ACEFILE, AlqanimeHosters.Hoster.KRAKENFILES, AlqanimeHosters.Hoster.MEDIAFIRE),
            low.map { it.hoster },
        )
        assertEquals(TargetKind.FOLDER, low[0].kind)
        assertEquals("gf720", low[0].folderKey)
        assertEquals("https://acefile.co/player/77", low[1].url)
        assertEquals("https://krakenfiles.com/embed-video/kk720", low[2].url)
        assertEquals(TargetKind.FOLDER, low[3].kind)
        assertEquals("fold720", low[3].folderKey)
        // semua tautan batch tetap membawa resolusi barisnya
        assertTrue(d.batch.all { it.quality == "1080p" || it.quality == "720p" })
    }
}
