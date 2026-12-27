import com.ninonime.app.data.ComicAsk
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.NotifLink
import com.ninonime.app.data.NotifLogic
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.komik.KomikRoute
import com.ninonime.app.data.source.SourceRanges
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

/** Tujuan notifikasi: bentuk datanya meniru baris sungguhan di server. */
class NotifLinkTest {
    private val sources = setOf("komiku", "kiryuu", "shinigami", "westmanga", "bacakomik")
    private val uuid = "dfb6bb8a-e703-4038-adbc-c5a330e4f27a"
    private fun lib(src: String, id: String, title: String, notify: Boolean = true) = KomikLibItem(src, id, title, "", notify, "", "2026-12-01")
    private fun extras(vararg p: Pair<String, String>): NotifLink? = p.toMap().let { m -> NotifLogic.link { m[it] } }
    private fun row(s: String) = NotifLogic.link(NotifLogic.parse(Json.parseToJsonElement(s) as JsonObject)!!)
    private fun find(ask: ComicAsk, vararg l: KomikLibItem) = NotifLogic.comicOf(ask, sources, l.toList())

    // ---- pop-up HP
    @Test fun popupOpensAnimeAndDonghua() {
        assertEquals(NotifLink.Title(1_983_281_018, "One Piece"), extras("push_kind" to "episode", "push_anime" to "1983281018", "push_title" to "One Piece"))
        assertEquals(NotifLink.Title(1_220_953_576, "Renegade Immortal"), extras("push_kind" to "episode", "push_anime" to "1220953576", "push_title" to "Renegade Immortal"))
        assertEquals(NotifLink.Title(52_991, "Frieren"), extras("push_kind" to "episode", "push_anime" to "52991", "push_title" to "Frieren"))
    }

    @Test fun replyTitleIsNotAnAnimeTitle() = assertEquals(NotifLink.Title(1_899_904_350, ""), extras("push_kind" to "info", "push_anime" to "1899904350", "push_title" to "Rani membalas komentarmu"))

    @Test fun popupOpensComic() {
        assertEquals(NotifLink.Comic(ComicAsk("ninokuu", "mato-seihei-no-slave", "", "Mato Seihei", "Chapter 9.1 sudah rilis")),
            extras("push_kind" to "ninokuu", "push_source" to "ninokuu", "push_comic" to "mato-seihei-no-slave", "push_title" to "Mato Seihei", "push_body" to "Chapter 9.1 sudah rilis"))
        // push server belum membawa id komik: judul dan isinya tetap dibawa untuk dicocokkan
        assertEquals(NotifLink.Comic(ComicAsk(title = "Solo", body = "Chapter 3 sudah rilis")), extras("push_kind" to "ninokuu", "push_anime" to "0", "push_title" to "Solo", "push_body" to "Chapter 3 sudah rilis"))
    }

    @Test fun rawFcmExtrasFromTheSystemTray() {
        assertEquals(NotifLink.Title(1_983_281_018, "One Piece"), extras("kind" to "episode", "anime_id" to "1983281018", "title" to "One Piece", "body" to "Episode 500 sudah tayang"))
        assertEquals(NotifLink.Comic(ComicAsk("komiku", "https://komiku.org/manga/a/", "", "A", "B")), extras("kind" to "ninokuu", "source" to "komiku", "comic_id" to "https://komiku.org/manga/a/", "title" to "A", "body" to "B"))
    }

    @Test fun strangeExtrasAreIgnored() {
        assertNull(extras()); assertNull(extras("push_kind" to "update", "push_anime" to "0")); assertNull(extras("push_kind" to "unduhan"))
        for (id in listOf("0", "-5", "abc", "99999999999999", "2147483648", "", "1.5")) assertNull(extras("push_kind" to "episode", "push_anime" to id, "push_title" to "x"), id)
        assertNull(extras("push_kind" to "episode", "push_anime" to "${SourceRanges.NEKOPOI + 7}", "push_title" to "x"))      // 18+ tidak pernah dibuka dari notifikasi
    }

    @Test fun categoryFollowsTheId() {
        assertEquals(ContentCategory.ANIME, NotifLogic.titleCategory(21)); assertEquals(ContentCategory.ANIME, NotifLogic.titleCategory(2_029_741_237))
        assertEquals(ContentCategory.DONGHUA, NotifLogic.titleCategory(1_396_374_885)); assertEquals(ContentCategory.DRAMA, NotifLogic.titleCategory(898_870_479))
        for (id in listOf(0, -1, SourceRanges.NEKOPOI + 1)) assertNull(NotifLogic.titleCategory(id))
    }

    // ---- kotak lonceng
    @Test fun bellRows() {
        assertEquals(NotifLink.Title(1_396_374_885, "Perfect World", "https://x/c.jpg"), row("""{"id":1,"title":"Perfect World","body":"Episode 45 sudah tayang","anime_id":1396374885,"episode":45,"cover":"https://x/c.jpg"}"""))
        assertEquals(NotifLink.Title(1_899_904_350, ""), row("""{"id":2,"title":"Rani membalas komentarmu","body":"hai","anime_id":1899904350}"""))
        assertEquals(NotifLink.Comic(ComicAsk("ninokuu", uuid, "", "Solo", "Chapter 29 sudah rilis")), row("""{"id":-3,"title":"Solo","body":"Chapter 29 sudah rilis","kind":"ninokuu","source":"ninokuu","comic_id":"$uuid","chapter":"29"}"""))
        assertNull(row("""{"id":-4,"title":"Pengumuman","body":"Halo","kind":"ninokuu","source":"ninokuu"}""")); assertNull(row("""{"id":5,"title":"a","kind":"chat","ref_id":5}""")); assertNull(row("""{"id":6,"title":"Koin","kind":"topup"}"""))
    }

    // ---- sumber komik
    @Test fun sourceFromTheShapeOfTheId() {
        assertEquals("shinigami" to uuid, find(ComicAsk("ninokuu", uuid)))
        assertEquals("komiku" to "https://komiku.org/manga/you-get-dumb/", find(ComicAsk("ninokuu", "https://komiku.org/manga/you-get-dumb/")))
        assertNull(find(ComicAsk("ninokuu", "https://situs-lain.com/manga/a/"))); assertNull(find(ComicAsk("ninokuu", "a\nb")))
    }

    @Test fun plainSlugNeedsTheShelf() {
        val slug = "mato-seihei-no-slave"
        assertNull(find(ComicAsk("ninokuu", slug)))      // WestManga, Kiryuu, dan BacaKomik bentuk idnya sama
        assertEquals("kiryuu" to slug, find(ComicAsk("ninokuu", slug), lib("westmanga", "lain", "X"), lib("kiryuu", slug, "Mato")))
        assertEquals("westmanga" to slug, find(ComicAsk("ninokuu", slug), lib("kiryuu", slug, "Mato", notify = false), lib("westmanga", slug, "Mato")))
        assertEquals("bacakomik" to slug, find(ComicAsk("bacakomik", slug)))      // sumbernya disebut: langsung
        assertNull(find(ComicAsk("ninokuu", slug), lib("doujin", slug, "Mato")))
    }

    @Test fun titleOnlyWhenItIsCertain() {
        val ask = ComicAsk(title = "Solo Leveling", body = "Chapter 3 sudah rilis")
        assertEquals("kiryuu" to "solo", find(ask, lib("kiryuu", "solo", "Solo  Leveling"), lib("kiryuu", "x", "Solo Max")))
        assertEquals("kiryuu" to "solo", find(ask.copy(title = "Ninokuu · Solo Leveling"), lib("kiryuu", "solo", "Solo Leveling")))
        assertEquals("kiryuu" to "solo", find(ask, lib("kiryuu", "solo", "Solo Leveling"), lib("komiku", "k", "Solo Leveling", notify = false)))      // hanya yang loncengnya menyala
        assertNull(find(ask, lib("kiryuu", "solo", "Solo Leveling"), lib("komiku", "k", "Solo Leveling"))); assertNull(find(ask)); assertNull(find(ComicAsk()))
    }

    @Test fun linkOfNinokuu() {
        assertEquals("komiku" to "one-piece", find(ComicAsk(link = "#/detail/komiku/one-piece")))
        assertEquals("komiku" to "https://komiku.org/manga/a+b", find(ComicAsk(link = "https://ninokuu.id/#/detail/komiku/https%3A%2F%2Fkomiku.org%2Fmanga%2Fa+b")))
        assertNull(find(ComicAsk(link = "#/detail/asing/x"))); assertNull(find(ComicAsk(link = "#/chat"))); assertNull(find(ComicAsk(link = "#/detail/komiku/%zz")))
    }

    /** Id komik (alamat lengkap, uuid, slug) selamat lewat rute aplikasinya. */
    @Test fun idsSurviveTheRoute() {
        for (id in listOf(uuid, "https://komiku.org/manga/you-get-dumb-when-youre-in-love/", "last-boss-é-%20")) assertEquals("komiku" to id, KomikRoute.dec(KomikRoute.enc("komiku", id)))
    }
}
