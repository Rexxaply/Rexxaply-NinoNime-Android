import com.ninonime.app.data.GenreArt
import com.ninonime.app.data.source.GenreLogic
import java.io.File
import javax.xml.parsers.DocumentBuilderFactory
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

/** Ikon Genre Pilihan (Ninokuu dan Drama & Film): pencocokan nama, kelengkapan, dan kerapian gambarnya. */
class GenreArtTest {
    private fun repo(rel: String): File = listOf(File("..", rel), File(rel)).firstOrNull { it.exists() } ?: error("tidak ditemukan: $rel")
    private val files = repo("app/src/main/res/drawable").listFiles { f -> f.name.startsWith("ic_genre_") }!!.sortedBy { it.name }
    private val android = "http://schemas.android.com/apk/res/android"

    /** Genre dari halaman genre Tap2Play (Des 2026) dan nama yang dipakai sumber drama lain. */
    private val drama = listOf(
        "Action", "Adventure", "Animation", "Comedy", "Crime", "Documentary", "Drama", "Family", "Fantasy", "History", "Horror", "Music", "Mystery", "Romance",
        "Sci-Fi", "TV Movie", "Thriller", "War", "Western", "Action & Adventure", "Kids", "News", "Reality", "Sci-Fi & Fantasy", "Soap", "Talk", "War & Politics",
        "Science Fiction", "Biography", "Film-Noir", "Game-Show", "Musical", "Psychological", "Sport", "Supernatural",
    ) + GenreLogic.listFor("drama").map { it.second }

    @Test fun everyKnownGenreHasItsOwnIcon() {
        for (g in drama + GenreArt.COMIC) assertTrue(GenreArt.icon(g) != GenreArt.OTHER, "$g belum punya ikon")
        assertEquals(GenreArt.COMIC.size, GenreArt.COMIC.map(GenreArt::icon).toSet().size, "ada ikon kembar di Ninokuu")
        assertEquals(GenreArt.OTHER, GenreArt.icon("Box Office")); assertEquals(GenreArt.OTHER, GenreArt.icon(""))
    }

    @Test fun spellingDoesNotMatter() {
        assertEquals("scifi", GenreArt.icon("Sci-fi")); assertEquals("scifi", GenreArt.icon("SCIENCE FICTION")); assertEquals("scifi", GenreArt.icon("Sci-Fi & Fantasy"))
        assertEquals("action", GenreArt.icon("Action & Adventure")); assertEquals("war", GenreArt.icon("War & Politics")); assertEquals("show", GenreArt.icon("Game-Show"))
    }

    @Test fun comicListHasNoAdultGenre() { for (g in GenreArt.COMIC) assertFalse(GenreLogic.isAdult(g), g) }

    @Test fun findsTheSourcesOwnGenre() {
        val shinigami = listOf("martial-arts" to "Martial Arts", "school-life" to "School Life", "sports" to "Sports", "violence" to "Violence")
        assertEquals("martial-arts", GenreArt.find(shinigami, "Martial Arts") { it.second }?.first)
        assertEquals(null, GenreArt.find(shinigami, "Reincarnation") { it.second })
        val twins = listOf("martial-art" to "Martial Art", "school" to "School", "school-life" to "School Life", "sci-fi" to "Sci-fi")
        assertEquals("martial-art", GenreArt.find(twins, "Martial Arts") { it.second }?.first)
        assertEquals("school-life", GenreArt.find(twins, "School Life") { it.second }?.first)      // nama yang persis didahulukan
        assertEquals("sci-fi", GenreArt.find(twins, "Sci-Fi") { it.second }?.first)
    }

    /** Chip di Info komik memakai tulisan sumbernya, yang belum tentu sama dengan daftar filter sumber itu atau sumber lain. */
    @Test fun `chip info komik dicocokkan dua arah`() {
        val l = listOf("school-life" to "School Life", "martial-arts" to "Martial Arts", "sci-fi" to "Science Fiction", "slice-of-life" to "Slice of Life", "isekai" to "Isekai")
        for ((chip, id) in listOf("School" to "school-life", "Martial Art" to "martial-arts", "Sci-fi" to "sci-fi", "slice-of-life" to "slice-of-life", "ISEKAI" to "isekai")) assertEquals(id, GenreArt.find(l, chip) { it.second }?.first, chip)
        assertEquals(null, GenreArt.find(l, "Harem") { it.second }); assertEquals(null, GenreArt.find(l, "") { it.second })
    }

    @Test fun `halaman genre anime dari chip info`() {
        val g = com.ninonime.app.data.source.GenreLogic
        assertTrue(g.isTag(g.TAG) && g.isTag(g.TAG_DONGHUA)); for (k in listOf("genre", "anime", "donghua", "drama-genre", "season", "")) assertTrue(!g.isTag(k), k)
        assertEquals(listOf("update", "latest", "title", "popular"), listOf("upd", "new", "az", "pop").map(g::sortOf))
    }

    @Test fun drawablesAndCodeMatch() {
        val names = files.map { it.name.removePrefix("ic_genre_").removeSuffix(".xml") }.toSet()
        assertEquals(GenreArt.ICONS, names)
        val code = repo("app/src/main/java/com/ninonime/app/ui/common/GenreChip.kt").readText()
        for (k in names - GenreArt.OTHER) assertTrue("\"$k\" -> R.drawable.ic_genre_$k" in code, "$k belum dipasang")
    }

    @Test fun drawablesFollowOneStyle() {
        val f = DocumentBuilderFactory.newInstance().apply { isNamespaceAware = true }.newDocumentBuilder()
        for (x in files) {
            val v = f.parse(x).documentElement
            assertEquals("vector", v.tagName, x.name)
            assertEquals(listOf("24dp", "24dp", "24", "24"), listOf("width", "height", "viewportWidth", "viewportHeight").map { v.getAttributeNS(android, it) }, x.name)
            val kids = v.childNodes.let { n -> (0 until n.length).map(n::item).filterIsInstance<org.w3c.dom.Element>() }
            assertTrue(kids.size in 1..4, "${x.name}: ${kids.size} bagian")
            for (p in kids) {
                assertEquals("path", p.tagName, x.name)
                assertEquals(listOf("2", "round", "round", ""), listOf("strokeWidth", "strokeLineCap", "strokeLineJoin", "fillColor").map { p.getAttributeNS(android, it) }, x.name)
                assertNotNull(Regex("^M[-0-9., MmLlHhVvCcSsAaZz]+$").find(p.getAttributeNS(android, "pathData")), x.name)
            }
        }
    }
}
