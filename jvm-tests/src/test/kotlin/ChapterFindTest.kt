import com.ninonime.app.data.komik.ChapterFind
import com.ninonime.app.data.komik.KomikChapter
import kotlin.test.Test
import kotlin.test.assertEquals

class ChapterFindTest {
    private fun all(vararg ch: String) = ch.map { KomikChapter("id$it", it.substringBefore('|'), it.substringAfter('|', ""), "", "") }
    private fun run(q: String, vararg ch: String) = ChapterFind.filter(all(*ch), q).map { it.ch }

    @Test fun angkaBerartiNomorChapter() {
        assertEquals(listOf("1"), run("1", "21", "12", "11", "10", "1.5", "1"))
        assertEquals(listOf("12"), run("chapter 12", "121", "112", "12")); assertEquals(listOf("12"), run("Ch.12", "120", "12"))
        assertEquals(listOf("01"), run("1", "10", "01")); assertEquals(listOf("1.5"), run("1,5", "15", "1.5", "1"))
    }
    @Test fun pecahanMunculBilaNomorUtuhnyaTidakAda() {
        assertEquals(listOf("12.2", "12.1"), run("12", "13", "12.2", "12.1", "112")); assertEquals(listOf("1.5"), run("1.", "15", "1.5", "1", "11.5"))
        assertEquals(emptyList(), run("9", "19", "90"))
    }
    @Test fun judulDicariSemuaKatanya() {
        assertEquals(listOf("3"), run("gerbang utara", "3|Gerbang di Utara", "4|Gerbang selatan")); assertEquals(3, run("  ", "1", "2", "3").size)
    }
}
