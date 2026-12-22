import com.ninonime.app.data.PcLoginCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class PcLoginCodeTest {
    @Test fun `kode dari QR dan ketikan`() {
        assertEquals("ABCD2345", PcLoginCode.parse(PcLoginCode.qr("ABCD2345")))
        assertEquals("ABCD2345", PcLoginCode.parse(" abcd-2345 "))
        assertEquals("ABCD-2345", PcLoginCode.pretty("ABCD2345"))
    }
    @Test fun `kode lain ditolak`() { for (t in listOf("", "ABCD234", "ABCD0145", "https://contoh.com/ABCD2345", "ninonime://u/ABCD2345")) assertNull(PcLoginCode.parse(t), t) }
}
