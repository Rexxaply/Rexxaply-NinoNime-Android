import com.ninonime.app.data.source.tap2play.Tap2PlayParser
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** Pengurai murni Tap2Play: potongan HTML/JSON meniru struktur situs yang nyata (2026-12). */
class Tap2PlayParserTest {
    // ------------------------------------------------------------------------------------------------ kunci

    @Test fun `kunci judul dan episode berawalan tp`() {
        assertEquals("tp|movie|1003596", Tap2PlayParser.keyOf(true, "1003596"))
        assertEquals("tp|tv|1396", Tap2PlayParser.keyOf(false, "1396"))
        assertEquals("tp|tv|1396|2|5", Tap2PlayParser.epKeyOf("1396", 2, 5))

        val m = Tap2PlayParser.parseKey("tp|movie|1003596")
        assertNotNull(m); assertEquals(true, m.movie); assertEquals("1003596", m.id); assertEquals(0, m.season)
        val e = Tap2PlayParser.parseKey("tp|tv|1396|1|1")
        assertNotNull(e); assertEquals(false, e.movie); assertEquals("1396", e.id); assertEquals(1, e.season); assertEquals(1, e.no)
        assertNull(Tap2PlayParser.parseKey("movie/1003596"))
        assertNull(Tap2PlayParser.parseKey("tp|tv|abc"))
        assertNull(Tap2PlayParser.parseKey("tp|album|5"))
    }

    // ------------------------------------------------------------------------------------------------ kartu katalog

    private val kartu = """<div class="grid">
      <a href="/movie/1003596" class="card"><button class="watchlist-btn" aria-label="Add Avengers: Doomsday to watchlist" data-id="movie-1003596"></button>
        <div class="card-img"><img src="https://image.tmdb.org/t/p/w342/abc.jpg" alt="Watch Avengers: Doomsday (2026) online free in HD" loading="lazy"><span class="card-badge badge-hd">HD</span></div>
        <div class="card-info"><h3 class="text-white truncate">Avengers: Doomsday</h3>
          <div class="flex items-center gap-2 mt-1 text-xs flex-wrap"><span class="text-zinc-500">2026</span><span style="color:#a29bfe">Movie</span></div>
        </div></a>
      <a href="/tv/1396" class="card" title="Breaking Bad">
        <div class="card-img"><img src="https://image.tmdb.org/t/p/w342/bb.jpg" loading="lazy"></div>
        <div class="card-info"><h3 class="text-white truncate">Breaking Bad</h3>
          <div class="flex items-center gap-2 mt-1 text-xs flex-wrap"><span class="text-zinc-500">2008</span><span style="color:#85c1e9">TV</span></div>
        </div></a>
      <a href="/person/17419" class="card"><div class="card-info"><h3>Bukan judul</h3></div></a>
    </div>"""

    @Test fun `kartu katalog terbaca lengkap`() {
        val cards = Tap2PlayParser.cards(kartu, "https://tap2play.st")
        assertEquals(2, cards.size)
        val movie = cards.first { it.key == "tp|movie|1003596" }
        assertEquals("Avengers: Doomsday", movie.title)
        assertEquals(2026, movie.year)
        assertEquals(true, movie.movie)
        assertEquals("https://image.tmdb.org/t/p/w342/abc.jpg", movie.cover)
        val tv = cards.first { it.key == "tp|tv|1396" }
        assertEquals("Breaking Bad", tv.title)
        assertEquals(2008, tv.year)
        assertEquals(false, tv.movie)
    }

    @Test fun `top10 beranda terbaca dari rank dan title`() {
        val html = """<div><div class="top10-card"><span class="top10-rank">1</span>
          <a href="/movie/1003596" class="card" title="Avengers: Doomsday">
            <div class="card-img"><img src="https://image.tmdb.org/t/p/w342/x.jpg" alt="Avengers: Doomsday poster"></div>
          </a></div></div>"""
        val cards = Tap2PlayParser.top10(html, "https://tap2play.st")
        assertEquals(1, cards.size)
        assertEquals("tp|movie|1003596", cards[0].key)
        assertEquals("Avengers: Doomsday", cards[0].title)
    }

    @Test fun `paginasi Page N of M dan tautan Next`() {
        assertTrue(Tap2PlayParser.nextPage("<p>Page 1 of 500</p><a href=\"/movies?page=2\">Next</a>"))
        assertFalse(Tap2PlayParser.nextPage("<p>Page 500 of 500</p>"))
        assertFalse(Tap2PlayParser.nextPage("<div>tanpa paginasi</div>"))
        assertTrue(Tap2PlayParser.nextPage("<a href=\"/x?page=3\">Next</a>"))
    }

    // ------------------------------------------------------------------------------------------------ pencarian JSON

    @Test fun `pencarian JSON api dipetakan jadi kartu`() {
        val json = """{"results":[
          {"id":1396,"media_type":"tv","title":"Breaking Bad","release_date":null,"first_air_date":"2008-01-20","poster_path":"/gg.jpg","vote_average":9.0},
          {"id":1003596,"media_type":"movie","title":"Avengers: Doomsday","release_date":"2026-12-16","poster_path":"/aa.jpg","vote_average":6.6},
          {"id":7,"media_type":"movie","title":""}
        ]}"""
        val cards = Tap2PlayParser.search(json)
        assertEquals(2, cards.size)
        assertEquals("tp|tv|1396", cards[0].key)
        assertEquals(2008, cards[0].year)
        assertEquals("https://image.tmdb.org/t/p/w342/gg.jpg", cards[0].cover)
        assertEquals("tp|movie|1003596", cards[1].key)
        assertEquals(2026, cards[1].year)
        assertEquals(6.6, cards[1].score)
        assertTrue(Tap2PlayParser.search("bukan json").isEmpty())
        assertTrue(Tap2PlayParser.search("""{"results":[]}""").isEmpty())
    }

    // ------------------------------------------------------------------------------------------------ detail

    private val detailFilm = """<html><head><meta property="og:image" content="https://image.tmdb.org/t/p/w500/aa.jpg"></head><body>
      <h1 class="text-2xl font-bold text-white mb-3">Avengers: Doomsday</h1>
      <script type="application/ld+json">{"@context":"https://schema.org","@type":"Movie","name":"Avengers: Doomsday","description":"Hero lama dan baru bertemu.","datePublished":"2026-12-16","image":"https://image.tmdb.org/t/p/w500/aa.jpg","aggregateRating":{"@type":"AggregateRating","ratingValue":6.6,"bestRating":10},"genre":["Science Fiction","Action","Adventure"],"duration":"PT152M","contentRating":"PG-13"}</script>
      <p><span class="text-zinc-500">Released:</span> <span class="text-white">2026-12-16</span></p>
      <p><span class="text-zinc-500">Duration:</span> <span class="text-white">2h 32m</span></p>
      <p><span class="text-zinc-500">Genre:</span> <span class="text-white">Science Fiction , Action , Adventure</span></p>
      <p><span class="text-zinc-500">Country:</span> <span class="text-white">United States</span></p>
      <p class="text-zinc-400 mb-4 line-clamp-3">Beloved heroes dari tiga alam semesta bertemu.</p>
      <span style="color:#e67e22">IMDB: 6.6</span>
    </body></html>"""

    @Test fun `detail film dari JSON-LD dan blok info`() {
        val d = Tap2PlayParser.detail(detailFilm, "https://tap2play.st", "tp|movie|1003596")
        assertNotNull(d)
        assertEquals("Avengers: Doomsday", d.title)
        assertEquals(true, d.movie)
        assertEquals(2026, d.year)
        assertEquals(6.6, d.score)
        assertEquals(listOf("Science Fiction", "Action", "Adventure"), d.genres)
        assertEquals("PG-13", d.contentRating)
        assertEquals("United States", d.countries.firstOrNull())
        assertTrue(d.synopsis.contains("tiga alam semesta"))
        assertEquals("https://image.tmdb.org/t/p/w500/aa.jpg", d.cover)
        assertEquals("https://image.tmdb.org/t/p/w1280/aa.jpg", d.backdrop)
        assertTrue(d.seasons.isEmpty())   // film tanpa season
    }

    private val detailTv = """<html><body>
      <h1>Breaking Bad</h1>
      <script type="application/ld+json">{"@context":"https://schema.org","@graph":[{"@type":"WebSite","name":"Tap2Play"},{"@type":"TVSeries","@id":"https://tap2play.st/watch/tv/1396","name":"Breaking Bad","datePublished":"2008-01-20","numberOfSeasons":5,"numberOfEpisodes":62,"aggregateRating":{"ratingValue":9},"genre":["Drama","Crime"],"contentRating":"TV-MA"}]}</script>
      <a href="/watch/tv/1396/1/1" class="card"><h3>Season 1</h3><p>7 Episodes</p></a>
      <a href="/watch/tv/1396/2/1" class="card"><h3>Season 2</h3><p>13 Episodes</p></a>
      <a href="/watch/tv/1396/3/1" class="card"><h3>Season 3</h3><p>13 Episodes</p></a>
    </body></html>"""

    @Test fun `detail seri menemukan TVSeries di dalam graph dan daftar season`() {
        val d = Tap2PlayParser.detail(detailTv, "https://tap2play.st", "tp|tv|1396")
        assertNotNull(d)
        assertEquals("Breaking Bad", d.title)
        assertEquals(false, d.movie)
        assertEquals(2008, d.year)
        assertEquals(9.0, d.score)
        assertEquals(listOf("Drama", "Crime"), d.genres)
        assertEquals("TV-MA", d.contentRating)
        assertEquals(listOf(1, 2, 3), d.seasons)
    }

    // ------------------------------------------------------------------------------------------------ halaman tonton

    // kutipan dalam srcdoc memakai kutip tunggal supaya atribut srcdoc="…" luar tidak terpotong (di situs asli: &quot;)
    private val srcdoc = """&lt;!doctype html&gt;&lt;html&gt;&lt;body&gt;
      &lt;form method='get' action='/api/go' target='_self'&gt;&lt;input type='hidden' name='t' value='tv'&gt;&lt;input type='hidden' name='id' value='1396'&gt;&lt;input type='hidden' name='x' value='keepfast'&gt;&lt;input type='hidden' name='bd' value='/tsRy63Mu5cu8etL1X7ZLyf7UP1M.jpg'&gt;&lt;input type='hidden' name='s' value='1'&gt;&lt;input type='hidden' name='e' value='1'&gt;&lt;/form&gt;
      &lt;div class='cap'&gt;&lt;b&gt;Breaking Bad · S1E1&lt;/b&gt;&lt;span id='pf-srv'&gt;KeepFast (NO ADS)&lt;/span&gt;&lt;/div&gt;
    &lt;/body&gt;&lt;/html&gt;"""

    private val watchTv = """<html><head><title>Watch Breaking Bad - S1E1 | Online HD | Tap2Play</title></head><body>
      <h1>Breaking Bad <span class="text-violet font-semibold">S1 E1</span></h1>
      <iframe id="playerFrame" data-pf="1" data-bd="/tsRy63Mu5cu8etL1X7ZLyf7UP1M.jpg" srcdoc="$srcdoc"></iframe>
      <script>var SRV_MAP={"keepfast":"https://keepfast.st/embed/tv/1396/1/1","vip":"https://vip.example/embed/tv/1396/1/1","embedbandit":"https://eb.example/embed/tv/1396/1/1"};var SRV_DEF="keepfast";</script>
      <select onchange="window.location.href='/watch/tv/1396/'+this.value+'/1'">
        <option value="1" selected>Season 1 (7 eps)</option><option value="2">Season 2 (13 eps)</option>
      </select>
      <a href="/watch/tv/1396/1/1" class="episode-btn active"><span class="ep-num">1</span>
        <p class="text-sm font-medium text-white truncate">Cat&#039;s in the Bag...</p>
        <p class="text-xs text-zinc-500 mt-1">Jan 20, 2008 · <span style="color:#facc15">★ 8.5</span></p></a>
      <a href="/watch/tv/1396/1/2" class="episode-btn"><span class="ep-num">2</span>
        <p class="text-sm font-medium text-white truncate">Gray Matter</p>
        <p class="text-xs text-zinc-500 mt-1">Feb 10, 2008 · <span style="color:#facc15">★ 8.2</span></p></a>
    </body></html>"""

    @Test fun `halaman tonton seri - form, peta server, season, dan episode`() {
        val w = Tap2PlayParser.watch(watchTv, "https://tap2play.st", "tp|tv|1396|1|1")
        assertNotNull(w)
        assertEquals("Breaking Bad", w.title)
        assertEquals(false, w.movie)
        val f = w.form
        assertNotNull(f)
        assertEquals("tv", f.kind); assertEquals("1396", f.id); assertEquals("keepfast", f.server)
        assertEquals("/tsRy63Mu5cu8etL1X7ZLyf7UP1M.jpg", f.bd); assertEquals(1, f.season); assertEquals(1, f.no)
        assertEquals(3, w.srvMap.size)
        assertEquals("https://keepfast.st/embed/tv/1396/1/1", w.srvMap[w.srvDef])
        assertEquals("keepfast", w.srvDef)
        assertEquals(listOf(1 to 7, 2 to 13), w.seasons)
        assertEquals(2, w.episodes.size)
        val ep1 = w.episodes[0]
        assertEquals(1, ep1.season); assertEquals(1, ep1.no)
        assertEquals("Cat's in the Bag...", ep1.title)
        assertEquals("2008-01-20", ep1.aired)
        assertEquals(8.5, ep1.score)
        assertEquals(8.2, w.episodes[1].score)
        assertEquals("2008-02-10", w.episodes[1].aired)
    }

    @Test fun `halaman tonton film tanpa season dan episode`() {
        val filmDoc = """&lt;!doctype html&gt;&lt;html&gt;&lt;body&gt;
      &lt;form method='get' action='/api/go'&gt;&lt;input type='hidden' name='t' value='movie'&gt;&lt;input type='hidden' name='id' value='1003596'&gt;&lt;input type='hidden' name='x' value='keepfast'&gt;&lt;input type='hidden' name='bd' value='/x.jpg'&gt;&lt;/form&gt;
    &lt;/body&gt;&lt;/html&gt;"""
        val html = """<html><head><title>Watch Avengers: Doomsday | Online HD | Tap2Play</title></head><body>
          <h1>Avengers: Doomsday</h1>
          <iframe id="playerFrame" srcdoc="$filmDoc" data-bd="/x.jpg"></iframe>
          <script>var SRV_MAP={"keepfast":"https://keepfast.st/embed/movie/1003596"};var SRV_DEF="keepfast";</script>
        </body></html>"""
        val w = Tap2PlayParser.watch(html, "https://tap2play.st", "tp|movie|1003596")
        assertNotNull(w)
        assertEquals(true, w.movie)
        assertEquals(0, w.seasons.size)
        assertEquals(0, w.episodes.size)
        assertEquals("movie", w.form?.kind)
    }

    @Test fun `halaman Quick check bukan halaman tonton`() {
        assertTrue(Tap2PlayParser.isQuickCheck("<html><head><title>Quick check</title></head><body></body></html>"))
        assertFalse(Tap2PlayParser.isQuickCheck(watchTv))
        assertNull(Tap2PlayParser.watch("<html><head><title>Quick check</title></head></html>", "https://tap2play.st", "tp|tv|1396|1|1"))
    }

    // ------------------------------------------------------------------------------------------------ KeepFast → Stella → edge

    @Test fun `peta server dan SRV_DEF dibaca dengan pemindai kurung`() {
        val (map, def) = Tap2PlayParser.srvMapOf(watchTv)
        assertEquals(setOf("keepfast", "vip", "embedbandit"), map.keys)
        assertEquals("keepfast", def)
        val (kosong, _) = Tap2PlayParser.srvMapOf("<div>tanpa peta</div>")
        assertTrue(kosong.isEmpty())
    }

    @Test fun `data-api iframe KeepFast terbaca dan entitas html beres`() {
        val api = Tap2PlayParser.keepfastApi("""<body><iframe id="pf" title="Player" data-api="https://data.keepfast.st/embed/src?type=tv&amp;id=1396&amp;s=1&amp;e=1"></iframe></body>""")
        assertEquals("https://data.keepfast.st/embed/src?type=tv&id=1396&s=1&e=1", api)
    }

    @Test fun `__LSV urai varian, berkas, subtitle, dan bahasa`() {
        val html = """<script>window.__LSV=[
          [{"m":"magnet:?xt=urn:btih:1BEAAf0iJ2Hw1BEAA","q":"720p","label":"720p","n":true},{"m":"magnet:?xt=urn:btih:1BEAAf0iJ2Hw1BEAA","q":"1080p","label":"1080p"}],
          {"1BEAAf0iJ2Hw1BEAA":{"r":[720,1080],"s":0,"b":"1c8feb7910028910","d":8942,"l":false,"lo":0,"eo":"","k":"208e4744de12f3c4487f","x":[]}},
          [{"f":"8C47F3B3:7e63db9192d7","n":"breaking.bad.s01e01.720p"}],
          [],[],[],[],[],[],[],[],[],
          {"en":"English","id":"Indonesian"}
        ];</script>"""
        val lsv = Tap2PlayParser.lsv(html)
        assertNotNull(lsv)
        assertEquals(2, lsv.variants.size)
        assertEquals("magnet:?xt=urn:btih:1BEAAf0iJ2Hw1BEAA", lsv.variants[0].m)
        assertEquals("720p", lsv.variants[0].label)
        assertEquals(1, lsv.files.size)
        val file = lsv.files["1BEAAf0iJ2Hw1BEAA"]
        assertNotNull(file)
        assertEquals(listOf(720, 1080), file.r)
        assertEquals("1c8feb7910028910", file.b)
        assertEquals("208e4744de12f3c4487f", file.k)
        assertEquals(1, lsv.subs.size)
        assertEquals("breaking.bad.s01e01.720p", lsv.subs[0].name)
        assertEquals("Indonesian", lsv.langs["id"])
        assertNull(Tap2PlayParser.lsv("<div>kosong</div>"))
    }

    @Test fun `hash magnet dan alamat edge tersusun`() {
        val v = Tap2PlayParser.LsvVar("magnet:?xt=urn:btih:1BEAAf0iJ2Hw1BEAA&dn=x", "720p", "720p")
        assertEquals("1BEAAf0iJ2Hw1BEAA", Tap2PlayParser.variantHash(v))
        val url = Tap2PlayParser.edgeUrl("https://stellardraftnexus.com/", "1BEAAf0iJ2Hw1BEAA",
            Tap2PlayParser.LsvFile(emptyList(), "b", "208e4744de12f3c4487f"))
        assertEquals("https://stellardraftnexus.com/lightserv/edge?h=1BEAAf0iJ2Hw1BEAA&p=208e4744de12f3c4487f", url)
        assertNull(Tap2PlayParser.edgeUrl("", "abc", null))
        assertNull(Tap2PlayParser.edgeUrl("https://x.st", "", null))
    }

    @Test fun `balasan edge keepfast dan subfind`() {
        val edge = Tap2PlayParser.edge("""{"u":["https:\/\/blog2.handmadecare.space\/t2\/h\/master.m3u8?c=ID&n=439.194","https:\/\/nl2.handmadecare.space\/t2\/h\/master.m3u8"]}""")
        assertEquals(2, edge.size)
        assertEquals("https://blog2.handmadecare.space/t2/h/master.m3u8?c=ID&n=439.194", edge[0])

        val kf = Tap2PlayParser.kf("""{"src":"https://stellardraftnexus.com/embed/p/abc","meta":{"title":"Breaking Bad"}}""")
        assertEquals("https://stellardraftnexus.com/embed/p/abc", kf.src)
        assertEquals("", kf.error)
        assertEquals("busy", Tap2PlayParser.kf("""{"error":"busy"}""").error)

        val subs = Tap2PlayParser.subfind("""{"l":[{"f":"8C47F3B3BB7D:7e63db9192d7","n":"breaking.bad.s01e01.720p.brrip.x264-visionx","p":100,"hi":false,"d":105,"i":0}],"s":"st"}""")
        assertEquals(1, subs.size)
        assertEquals("breaking.bad.s01e01.720p.brrip.x264-visionx", subs[0].name)
        assertTrue(Tap2PlayParser.subfind("""{"l":[]}""").isEmpty())
    }

    @Test fun `alamat media langsung terekstrak`() {
        val html = """{"src":"https://cdn.example/v/master.m3u8?t=1","alt":"https://cdn.example/v/video.mp4"}"""
        val urls = Tap2PlayParser.mediaUrls(html)
        assertEquals(2, urls.size)
        assertTrue(urls.any { it.endsWith(".m3u8?t=1") })
        assertTrue(urls.any { it.endsWith(".mp4") })
    }

    // ------------------------------------------------------------------------------------------------ Direct: Vip & VidAPI

    @Test fun `urutan server direct vip keepfast vidapi`() {
        val order = Tap2PlayParser.directServers(mapOf("vidapiru" to "u", "keepfast" to "u", "vip" to "u", "vidlux" to "u"))
        assertEquals(listOf("vip", "keepfast", "vidapiru"), order)
        assertTrue(Tap2PlayParser.directServers(emptyMap()).isEmpty())
        assertEquals(listOf("vip", "keepfast"), Tap2PlayParser.directServers(mapOf("keepfast" to "u", "vip" to "u")))
    }

    @Test fun `data-api embed vip dan vidapi terbaca`() {
        val vip = Tap2PlayParser.embedDataApi(
            """<body><script src="/a.js" data-layer="embed"></script><iframe id="player_iframe" data-api="/vs_src.php?type=movie&amp;id=1003596&amp;autoplay=1&amp;ds_lang=en" src="/x"></iframe></body>""",
        )
        assertEquals("/vs_src.php?type=movie&id=1003596&autoplay=1&ds_lang=en", vip)
        val va = Tap2PlayParser.embedDataApi(
            """<iframe id="pf" data-api="/embed/va_src.php?path=%2Fembed%2Fmovie%2F1003596" referrerpolicy="origin"></iframe>""",
        )
        assertEquals("/embed/va_src.php?path=%2Fembed%2Fmovie%2F1003596", va)
    }

    @Test fun `window CFG playerUrl terbaca`() {
        val cfg = Tap2PlayParser.vsCfg("""<script>window.CFG = {"metaApi":"https://a/api","playerUrl":"\/pv\/p\/x.html"};</script>""")
        assertEquals("/pv/p/x.html", cfg)
        assertNull(Tap2PlayParser.vsCfg("<div>kosong</div>"))
    }

    @Test fun `window CONFIG vip film dan seri terbaca`() {
        val film = Tap2PlayParser.vsConfig(
            """<script>window.CONFIG = {"mediaType":"movie","api":"https://data.vidsrc.sh/api.php?type=movie\u0026tmdb=1003596\u0026stream_urls","metaApi":"https://data.vidsrc.sh/api.php?type=movie","apiToken":"tok.abc"};</script>""",
        )
        assertNotNull(film)
        assertEquals("https://data.vidsrc.sh/api.php?type=movie&tmdb=1003596&stream_urls", film.api)
        assertEquals("", film.streamBase)
        assertEquals("tok.abc", film.apiToken)
        val tv = Tap2PlayParser.vsConfig(
            """<script>window.CONFIG = {"mediaType":"tv","streamBase":"https://data.vidsrc.sh/api.php?type=tv\u0026tmdb=1396","season":1,"episode":1,"apiToken":"tok.tv"};</script>""",
        )
        assertNotNull(tv)
        assertEquals("", tv.api)
        assertEquals("https://data.vidsrc.sh/api.php?type=tv&tmdb=1396", tv.streamBase)
        assertNull(Tap2PlayParser.vsConfig("""<script>window.CONFIG = {"api":"https://a/api"};</script>"""))
    }

    @Test fun `const CONFIG vidapi terbaca`() {
        val va = Tap2PlayParser.vaConfig(
            """<script>const CONFIG = {"mediaType":"tv","mediaId":"1396","idType":"tmdb","season":1,"episode":2,"streamDataApiUrl":"https://streamdata.vaplayer.ru/api.php","apiToken":"tok.va"};</script>""",
        )
        assertNotNull(va)
        assertEquals("https://streamdata.vaplayer.ru/api.php", va.apiUrl)
        assertEquals("tok.va", va.apiToken)
        assertEquals("1396", va.id)
        assertFalse(va.movie)
        assertEquals(1, va.season)
        assertEquals(2, va.no)
        val film = Tap2PlayParser.vaConfig(
            """<script>const CONFIG = {"mediaType":"movie","mediaId":"1003596","season":null,"episode":null,"streamDataApiUrl":"https://s/api.php","apiToken":"t"};</script>""",
        )
        assertNotNull(film)
        assertTrue(film.movie)
        assertEquals(0, film.season)
        assertNull(Tap2PlayParser.vaConfig("""<script>const CONFIG = {"apiToken":"t"};</script>"""))
    }

    @Test fun `balasan stream_urls cast_urls dan gen_token`() {
        val r = Tap2PlayParser.streamResp(
            """{"data":{"cast_urls":["https:\/\/play-a.example\/plac\/ABC123\/master.m3u8","\/rel\/x"],"other":1},"gen_token":"g3n"}""",
        )
        assertEquals(listOf("https://play-a.example/plac/ABC123/master.m3u8"), r.casts)
        assertEquals("g3n", r.genToken)
        val kosong = Tap2PlayParser.streamResp("""{"data":null,"gen_token":false}""")
        assertTrue(kosong.casts.isEmpty())
        assertEquals("", kosong.genToken)
    }

    @Test fun `master pli dari playlist plac dengan token`() {
        assertEquals(
            "https://play-a.example/pli/ABC123/master.m3u8?token=tok",
            Tap2PlayParser.pliMaster("https://play-a.example/plac/ABC123/master.m3u8", "tok"),
        )
        assertNull(Tap2PlayParser.pliMaster("https://play-a.example/plac/ABC123/master.m3u8", ""))
        assertNull(Tap2PlayParser.pliMaster("https://play-a.example/v/video.mp4", "tok"))
        assertNull(Tap2PlayParser.pliMaster("https://play-a.example/plac//master.m3u8", "tok"))
    }

    // ------------------------------------------------------------------------------------------------ genre & negara

    @Test fun `kartu genre dan negara terbaca`() {
        val html = """<div>
          <a href="/genre/action?type=movie" class="genre-card"><h3>Action</h3><span>2,431</span></a>
          <a href="/genre/crime?type=tv" class="genre-card"><h3>Crime</h3><span>812</span></a>
          <a href="/country/jp?type=tv" class="network-card"><h3>Japan</h3><span>1,204</span></a>
          <a href="/country/kr?type=tv" class="network-card"><h3>South Korea</h3><span>3,044</span></a>
        </div>"""
        val genres = Tap2PlayParser.genreTags(html, "https://tap2play.st")
        assertEquals(listOf("action" to "Action", "crime" to "Crime"), genres.map { it.slug to it.name })
        assertEquals("movie", genres[0].type)
        val countries = Tap2PlayParser.countryTags(html, "https://tap2play.st")
        assertEquals(listOf("JP" to "Japan", "KR" to "South Korea"), countries.map { it.slug to it.name })
    }

    @Test fun `server web cadangan paling banyak tiga dan mulai dari vip keepfast`() {
        val map = listOf("111moviesnet", "embedbandit", "keepfast", "vidfast", "vidnest", "vip").associateWith { "u" }
        assertEquals(listOf("vip", "keepfast", "vidfast"), Tap2PlayParser.embedServers(map, "vidfast"))
        assertEquals(listOf("vip", "keepfast", "111moviesnet"), Tap2PlayParser.embedServers(map, "keepfast"))
        assertEquals(listOf("vidnest", "embedbandit"), Tap2PlayParser.embedServers(mapOf("embedbandit" to "u", "vidnest" to "u"), "vidnest"))
        assertTrue(Tap2PlayParser.embedServers(emptyMap(), "vip").isEmpty())
    }

    @Test fun `varian keepfast 1080p dicoba sebelum 720p`() {
        fun v(q: String, label: String = q) = Tap2PlayParser.LsvVar("m", q, label)
        val order = Tap2PlayParser.byResolution(listOf(v("720p"), v("", ""), v("4K"), v("480p"), v("", "1080p")))
        assertEquals(listOf("1080p", "720p", "480p", "4K", ""), order.map { it.label })
    }
}
