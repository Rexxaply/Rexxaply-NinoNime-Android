import com.ninonime.app.data.source.samehadaku.SameTv
import kotlin.test.Test
import kotlin.test.assertEquals

class SameTvTest {
    private val h = "65ea1aa4c1d371dd48d40fcb620e5c40"
    private val embed = "https://sametv.online/embed/$h/1796753347164"

    @Test fun mediaFromEmbed() {
        assertEquals(h, SameTv.hash(embed))
        assertEquals("https://sametv.online/api/v1/media/$h/original/1/file.mkv", SameTv.mediaUrl(h))
    }

    @Test fun otherHostsIgnored() {
        assertEquals(null, SameTv.hash("https://filedon.co/embed/abc"))
        assertEquals(null, SameTv.hash("https://sametv.online.example.com/embed/abc/1"))
        assertEquals(null, SameTv.hash("https://example.com/?u=$embed"))
    }

    @Test fun namesAndOrder() {
        assertEquals("NinoNime VIP HD", SameTv.name("VIP HD"))
        assertEquals("NinoNime VIP x265", SameTv.name("VIP X265"))
        assertEquals(-2, SameTv.rank("NinoNime VIP HD #2"))
        assertEquals(-1, SameTv.rank("NinoNime VIP x265"))
        assertEquals(null, SameTv.rank("NinoNime VIP"))
    }

    @Test fun builtInPlayerDoesNotStealLabel() {
        val m = linkedMapOf("https://sametv.online/embed/$h/1" to "player", "https://filedon.co/embed/a" to "Filedon", embed to "VIP x265")
        assertEquals(listOf("Filedon", "VIP x265"), SameTv.collapse(m).values.toList())
    }
}
