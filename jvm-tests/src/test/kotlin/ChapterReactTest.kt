import com.ninonime.app.data.komik.ChapterReact
import com.ninonime.app.data.komik.ChapterReact.*
import com.ninonime.app.data.komik.ChapterSocialInfo
import com.ninonime.app.data.komik.ReactState
import com.ninonime.app.data.komik.shortCount
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject

class ChapterReactTest {
    private fun info(s: String) = ChapterSocialInfo.parse(Json.parseToJsonElement(s) as? JsonObject)
    private val some = ReactState(mapOf(LIKE to 3, LOVE to 1))

    @Test fun `ketuk memberi, ketuk lagi membatalkan`() {
        val a = some.tap(LOVE); assertEquals(LOVE, a.mine); assertEquals(2, a.count(LOVE))
        val b = a.tap(LOVE); assertNull(b.mine); assertEquals(1, b.count(LOVE)); assertEquals(3, b.count(LIKE))
    }

    @Test fun `ketuk yang lain memindahkan, jumlah keseluruhan tetap`() {
        val a = some.tap(LIKE).tap(SAD)
        assertEquals(SAD, a.mine); assertEquals(3, a.count(LIKE)); assertEquals(1, a.count(SAD)); assertEquals(5, a.counts.values.sum())
    }

    @Test fun `jumlah tidak pernah minus`() { assertEquals(0, ReactState(emptyMap(), ANGRY).tap(ANGRY).count(ANGRY)) }

    @Test fun `jawaban server`() {
        val a = info("""{"reactions":{"love":2,"sad":1,"wow":9},"mine":"love","comments":32}""")!!
        assertEquals(mapOf(LOVE to 2, SAD to 1), a.react.counts); assertEquals(LOVE, a.react.mine); assertEquals(32, a.comments)
        val b = info("""{"reactions":{},"mine":null,"comments":0}""")!!
        assertEquals(ReactState(), b.react); assertEquals(0, b.comments)
        assertNull(info("""{"error":"x"}""")); assertNull(ChapterSocialInfo.parse(null))
    }

    @Test fun `kunci sama dengan yang diterima server`() { assertEquals(listOf("like", "love", "laugh", "sad", "angry"), ChapterReact.entries.map { it.key }) }

    @Test fun `angka ringkas`() { assertEquals(listOf("0", "999", "1 rb", "1,2 rb", "12,3 rb", "2 jt"), listOf(0, 999, 1000, 1234, 12_345, 2_000_000).map(::shortCount)) }
}
