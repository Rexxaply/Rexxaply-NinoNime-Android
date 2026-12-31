import com.ninonime.app.data.komik.KiryuuParser
import com.ninonime.app.data.komik.KomikError
import com.ninonime.app.data.komik.KomikImg
import com.ninonime.app.data.komik.obj
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

/** `v8.kiryuu.to`, 29 Desember 2026: JSON-nya potongan balasan asli; HTML-nya disusun dari struktur halaman aslinya. */
class KiryuuParserTest {
    private val site = KiryuuParser.SITE
    private val up = "https://v8.kiryuu.to/wp-content/uploads/2021"

    private fun tax(k: String, n: String) = """{"term_id":1,"name":"$n","slug":"x","taxonomy":"$k"}"""
    private val clover = """{"id":7969,"slug":"black-clover","title":{"rendered":"Black Clover"},"content":{"rendered":"<p>Asta &#8220;semanggi hitam&#8221;!<\/p>\n"},
        "metadata":{"meta":{"alternative_title":"Kara Yonca, Noir Clover","score":"8.5","thumbnail":"$up/03/black-clover-797101-R3SVFNes.jpg"},
        "tax":[${tax("genre", "Action")},${tax("genre", "Shounen")},${tax("type", "Manga")},${tax("status", "Ongoing")},${tax("series-author", "TABATA Yuuki")},${tax("artist", "TABATA Yuuki")}]},
        "_embedded":{"wp:featuredmedia":[{"source_url":"$up/03/black-clover-797101-R3SVFNes.jpg","media_details":{"filesize":969028,"sizes":{
        "medium":{"source_url":"$up/03/black-clover-797101-R3SVFNes-191x300.jpg"},"large":{"source_url":"$up/03/black-clover-797101-R3SVFNes-652x1024.jpg"}}}}]}}"""
    private val solo = """{"id":278284,"slug":"solo-leveling","title":{"rendered":"Solo Leveling &#8211; Ragnarok"},"metadata":{"meta":{"alternative_title":"","score":"9"},"tax":[${tax("type", "Manhwa")},${tax("status", "On Hiatus")}]},
        "_embedded":{"wp:featuredmedia":[{"source_url":"$up/06/08-374020-cbiyLkVi.png","media_details":{"filesize":1971475,"sizes":{"medium":{"source_url":"$up/06/08-374020-cbiyLkVi-222x300.png"}}}}]}}"""
    private val novel = """{"id":1,"slug":"sebuah-novel","title":{"rendered":"Novel"},"metadata":{"meta":{},"tax":[${tax("type", "Novel")}]}}"""

    private fun card(s: String) = """<div><div><a href="$site/manga/$s/"><img src="a.jpg" alt="$s"></a><div><a href="$site/manga/$s/">$s</a><span>Chapter 9</span></div></div></div>"""

    @Test fun latestChapterAndGenresComeWithTheList() {
        fun live(s: String, title: String, ch: String) = """<div><div><a href="$site/manga/$s/"><img src="a.jpg"></a></div><div><a href="$site/manga/$s/">$title</a><div><div><span>$ch</span><time>1 jam</time></div></div></div></div>"""
        val html = "<div>" + live("solo-leveling", "Solo", "Chapter 52.1") + live("black-clover", "Black Clover Chapter 2", "Chapter 392") + live("tanpa", "Tanpa Nomor", "Baru") + "</div><button>1</button>"
        val latest = KiryuuParser.latest(html)
        assertEquals(mapOf("solo-leveling" to "52.1", "black-clover" to "392"), latest)
        assertEquals("9", KiryuuParser.latest(card("a"))["a"])
        val l = KiryuuParser.list(KiryuuParser.array("[$clover,$solo]"), listOf("solo-leveling", "black-clover"), false, latest).items
        assertEquals(listOf("52.1", "392"), l.map { it.chapter })
        assertEquals(listOf("Action", "Shounen"), l[1].genres)
    }

    @Test fun catalogKeepsTheSiteOrder() {
        val html = card("solo-leveling") + card("black-clover") + card("sebuah-novel") + card("hilang") +
            """<a href="$site/manga/black-clover/chapter-392.756898/">Chapter 392</a><button>1</button><button><svg></svg></button>"""
        val (slugs, next) = KiryuuParser.cards(html)
        assertEquals(listOf("solo-leveling", "black-clover", "sebuah-novel", "hilang"), slugs); assertTrue(next)
        assertFalse(KiryuuParser.cards(card("a") + "<button>1</button>").second)
        assertEquals(emptyList(), KiryuuParser.cards("<div>No results</div>").first)
        val l = KiryuuParser.list(KiryuuParser.array("[$novel,$clover,$solo]"), slugs, next)
        assertEquals(listOf("solo-leveling", "black-clover"), l.items.map { it.id }); assertTrue(l.hasNext)
        val (s, c) = l.items
        assertEquals("Solo Leveling – Ragnarok", s.title); assertEquals("manhwa", s.type); assertEquals("9", s.score); assertEquals("8.5", c.score)
        assertEquals("$up/06/08-374020-cbiyLkVi-222x300.png", s.cover, "aslinya hampir 2 MB dan tidak punya ukuran sedang")
        assertEquals("$up/03/black-clover-797101-R3SVFNes-652x1024.jpg", c.cover); assertEquals("Kara Yonca, Noir Clover", c.alt)
    }

    private fun ch(path: String, name: String, at: String = "2026-05-01T03:36:41+00:00") =
        """<div><a href="$site/manga/black-clover/$path/"><div><img alt="Chapter 392" src="t.jpg"><div><span>$name</span><time datetime="$at">7 months ago</time></div></div></a><button>Download</button></div>"""

    @Test fun chaptersKeepAStableId() {
        val l = KiryuuParser.chapters(ch("chapter-392.756898", "Chapter 392") + ch("chapter-5.1.854991", "Chapter 5.1 - Sumpah") + ch("chapter-5.1.854000", "Chapter 5.1") + ch("chapter-10-end.123", "Chapter 10 END"), "black-clover", site)
        assertEquals(listOf("392", "5.1", "5.1", "10"), l.map { it.ch })
        assertEquals("https://kiryuu.net/manga/black-clover/chapter/392", l[0].id, "sama dengan yang tersimpan sejak kiryuu.net")
        assertEquals("$site/manga/black-clover/chapter-392.756898/", l[0].url); assertEquals("2026-05-01T03:36:41+00:00", l[0].at)
        assertEquals("", l[0].title); assertEquals("Chapter 5.1 - Sumpah", l[1].title)
        assertEquals(4, l.map { it.id }.toSet().size, "nomor yang diunggah dua kali tidak boleh kembar")
        // halaman baca ditemukan lagi dari id yang memuat nomor kirimannya; selain itu lewat daftar chapter
        assertEquals("/manga/black-clover/chapter-5.1.854000/", KiryuuParser.chapterPath(l[2].id)); assertEquals("/manga/black-clover/chapter-10-end.123/", KiryuuParser.chapterPath(l[3].id))
        assertNull(KiryuuParser.chapterPath(l[0].id)); l.forEach { assertEquals(it.id, KiryuuParser.canon(it.id)) }
    }

    /** Martial Peak: 3.872 chapter, daftar lengkapnya 17 MB. Bagian atasnya bertanggal, sisanya dari daftar pilihan chapter. */
    @Test fun longListsAreCompletedFromTheLightOne() {
        fun li(p: String, n: String) = """<li><a data-active="0" href="$site/manga/black-clover/$p/" class="x"> $n </a></li>"""
        val head = ch("chapter-3.33", "Chapter 3") + ch("chapter-2.22", "Chapter 2") + """<div><a href="$site/manga/black-clover/chapter-1.11/"><span>Chap"""
        val l = KiryuuParser.chapters(head, "black-clover", site, li("chapter-3.33", "Chapter 3") + li("chapter-2.20", "Chapter 2") + li("chapter-2.22", "Chapter 2") + li("chapter-1.11", "Chapter 1"))
        assertEquals(listOf("3", "2", "2", "1"), l.map { it.ch }); assertEquals(4, l.map { it.id }.toSet().size)
        assertEquals("https://kiryuu.net/manga/black-clover/chapter/2", l[1].id, "yang bertanggal tetap memakai id utamanya"); assertEquals("$site/manga/black-clover/chapter-2.22/", l[1].url)
        assertTrue(l[1].at.isNotEmpty()); assertEquals("", l[3].at); assertEquals("", l[3].title); assertEquals("33", KiryuuParser.post(l[0].url))
        assertEquals(2, KiryuuParser.chapters(head, "black-clover", site).size)
    }

    @Test fun oldChapterIdsAreStillRecognised() {
        val id = "https://kiryuu.net/manga/black-clover/chapter/392"
        for (old in listOf("https://v7.kiryuu.to/manga/black-clover/chapter-392.756898/", "https://kiryuu.net/manga/black-clover/chapter/392", "https://kiryuu.io/manga/black-clover/chapter/392")) assertEquals(id, KiryuuParser.canon(old))
        assertEquals("https://kiryuu.net/manga/goblin-slayer/chapter/1", KiryuuParser.canon("https://kiryuu.net/manga/goblin-slayergoblin-slayer/chapter/1"))
        assertEquals("https://komiku.org/x-chapter-1/", KiryuuParser.canon("https://komiku.org/x-chapter-1/"))
        assertEquals("black-clover", KiryuuParser.chapterSlug(id))
        assertFailsWith<KomikError> { KiryuuParser.chapterSlug("https://kiryuu.net/ao-ashi-chapter-1/") }
    }

    @Test fun detail() {
        val o = KiryuuParser.array("[$clover]")[0].obj()!!
        val d = KiryuuParser.detail("7969", o, emptyList(), site)
        assertEquals("7969", d.id, "koleksi lama memakai nomor, jangan diganti slug"); assertEquals("Asta “semanggi hitam”!", d.desc)
        assertEquals("TABATA Yuuki", d.author); assertEquals("ongoing", d.status); assertEquals("manga", d.type); assertEquals(listOf("Action", "Shounen"), d.tags)
        assertEquals("hiatus", KiryuuParser.detail("solo-leveling", KiryuuParser.array("[$solo]")[0].obj()!!, emptyList(), site).status)
    }

    @Test fun renamedSeriesAreMatchedExactly() {
        val a = KiryuuParser.array("""[$clover,{"id":569031,"slug":"legendary-hero-is-an-academy-honors-student","title":{"rendered":"Legendary Hero"}}]""")
        assertEquals("569031", KiryuuParser.match("the-legendary-hero-is-an-academy-honors-student", a)?.get("id").toString())
        assertEquals("7969", KiryuuParser.match("noir-clover", a)?.get("id").toString(), "judul lainnya"); assertNull(KiryuuParser.match("isekai-ntr", a))
    }

    @Test fun pagesSkipAdsAndLogos() {
        fun img(n: Int) = """<img src="https://cdn.kiryuu.io/ycdn/imgsc/b/black-clover/392/$n.jpg" alt="Black Clover Chapter 392 - Page $n">"""
        val ads = """<a href="https://iklan.example"><img src="https://iklan.example/b.gif"></a><img src="$site/logo.png" alt="Kiryuu ID">"""
        val want = listOf(1, 2, 11).map { "https://cdn.kiryuu.io/ycdn/imgsc/b/black-clover/392/$it.jpg" }
        assertEquals(want, KiryuuParser.pages(ads + "<section data-image-data=\"1\">" + img(1) + img(2) + img(11) + "</section>"))
        assertEquals(want, KiryuuParser.pages(ads + "<div>" + img(1) + img(2) + img(11) + "</div>"))
        // chapter lama: tanpa teks alt, dan wadahnya bersarang di section lain (Mato Seihei no Slave Ch. 1)
        val old = listOf(1, 2).map { "https://cdn.kiryuu.io/kuma/mato-seihei-no-slave/chapter-01/$it.jpg" }
        assertEquals(old, KiryuuParser.pages("<section class='mx-auto'>$ads<section class='w-full' data-image-data='1' style='--c: url($site/d.svg),auto;'>" + old.joinToString("") { "<img src='$it'>" } + "</section>$ads</section>"))
        assertFailsWith<KomikError> { KiryuuParser.pages(ads) }
    }

    /** Favorit lama dari situs sebelumnya masih memuat alamat cermin: pembaca, unduhan, dan bagikan semuanya lewat [KomikImg.direct]. */
    @Test fun blockedMirrorIsReplacedByItsOrigin() {
        val edge = "https://112.edgerelay.cc/komikdesu/images/baca/hatsu/01a0b430/01a2b3da/0001-ed80.jpg"
        val stor = "https://direct-stor.berkasdrive.com/komikcast_info/gambar_komik/hatsu/01a0b430/01a2b3da/0001-ed80.jpg"
        assertEquals(stor, KomikImg.direct(edge)); assertEquals(stor, KomikImg.direct(stor))
        assertEquals("https://edgerelay.cc.contoh.com/komikdesu/images/baca/a.jpg", KomikImg.direct("https://edgerelay.cc.contoh.com/komikdesu/images/baca/a.jpg"))
        assertTrue(KomikImg.prefersNoRef(edge), "penyimpanannya menolak permintaan ber-Referer Kiryuu")
        KomikImg.rememberProxy(edge, "https://x.supabase.co/functions/v1/ninokuu-api?img=a&sig=b")
        assertNull(KomikImg.proxyFor(edge), "server juga ditolak cermin itu")
        val other = "https://img.mangaku.top/upload5/a/1/1.webp"
        KomikImg.rememberProxy(other, "https://x.supabase.co/functions/v1/ninokuu-api?img=c&sig=d")
        assertEquals("https://x.supabase.co/functions/v1/ninokuu-api?img=c&sig=d", KomikImg.proxyFor(other))
        assertFalse(KomikImg.prefersNoRef(other))
    }

    @Test fun addresses() {
        assertEquals("black-clover", KiryuuParser.slug("https://kiryuu.net/manga/black-clover")); assertEquals("black-clover", KiryuuParser.slug("black-clover"))
        assertEquals("7969", KiryuuParser.slug("7969")); assertEquals("44554455", KiryuuParser.slug("44554455"), "nomor kiriman, bukan slug ganda")
        assertEquals("batsu-harem", KiryuuParser.slug("batsu-harembatsu-harem"))
        assertFailsWith<KomikError> { KiryuuParser.slug("../admin") }
        // portal dan situs yang sudah tutup tidak pernah dipakai, walau masih tersimpan di Panel developer
        for (x in listOf("https://kiryuu.io", "https://kiryuu.net/", "https://www.kiryuu.io", "")) assertEquals(site, KiryuuParser.site(x))
        assertEquals("https://v9.kiryuu.to", KiryuuParser.site("https://v9.kiryuu.to/"))
    }

    @Test fun challengePageIsAnError() {
        assertTrue(assertFailsWith<KomikError> { KiryuuParser.array("<html><title>Just a moment...</title></html>") }.blocked)
        assertTrue(assertFailsWith<KomikError> { KiryuuParser.nonce("<div></div>") }.blocked)
        assertEquals("ab12", KiryuuParser.nonce("""<input type="hidden" name="search_nonce" value="ab12">"""))
    }

    @Test fun filters() {
        val f = KiryuuParser.filters(KiryuuParser.array("""[{"name":"Fantasy","slug":"fantasy","count":5122},{"name":"Boys&#039; Love","slug":"boys-love","count":3},{"name":"Kosong","slug":"kosong","count":0}]"""))
        assertEquals(listOf("boys-love", "fantasy"), f.genres.map { it.id }); assertEquals("Boys' Love", f.genres[0].name)
    }
}
