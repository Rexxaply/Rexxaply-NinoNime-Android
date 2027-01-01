import com.ninonime.app.data.ProfileLink
import com.ninonime.app.data.QrCode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class QrCodeTest {
    private val link = "https://ninokuu.id/ninonime/u/0a1b2c3d4e5f"

    @Test fun ukuranMengikutiPanjangnya() {
        for ((n, size) in listOf(7 to 21, 8 to 25, 14 to 25, 15 to 29, 24 to 29, 25 to 33, 34 to 33, 35 to 37, 44 to 37, 45 to 41, 58 to 41)) assertEquals(size, QrCode.of("a".repeat(n))?.size, "$n huruf")
        assertNull(QrCode.of("")); assertNull(QrCode.of("a".repeat(59)))
        assertEquals(37, QrCode.of(link)?.size)
    }

    /** Ketiga kotak besar dan garis titik di antaranya selalu utuh. */
    @Test fun polaTetapnyaUtuh() {
        val q = assertNotNull(QrCode.of(link)); val n = q.size
        for ((ox, oy) in listOf(0 to 0, n - 7 to 0, 0 to n - 7)) for (y in 0..6) for (x in 0..6) {
            val r = maxOf(kotlin.math.abs(x - 3), kotlin.math.abs(y - 3)); assertEquals(r != 2, q.dark(ox + x, oy + y), "$ox,$oy $x,$y")
        }
        for (i in 8 until n - 8) { assertEquals(i % 2 == 0, q.dark(i, 6)); assertEquals(i % 2 == 0, q.dark(6, i)) }
        assertTrue(q.dark(8, n - 8))
        // QR_KELUAR: tulis gambarnya supaya bisa dibaca pemindai sungguhan
        System.getenv("QR_KELUAR")?.let { dir -> for (t in listOf("NinoNime", "Halo dunia", "ninonime://u/0a1b2c3d4e", "https://ninokuu.id/u/12345678", link, "https://ninokuu.id/ninonime/u/ffffffffffff?dari=kartu-qr")) { val c = QrCode.of(t)!!; java.io.File(dir, "${c.size}-${t.hashCode()}.txt").writeText(t + "\n" + (0 until c.size).joinToString("\n") { y -> (0 until c.size).joinToString("") { x -> if (c.dark(x, y)) "1" else "0" } }) } }
    }

    @Test fun hanyaTautanProfilSendiri() {
        for (t in listOf(link, "$link/", " $link?x=1 ", "https://ninokuu.site/ninonime/u/0A1B2C3D4E5F", "ninonime://u/0a1b2c3d4e5f")) assertEquals("0a1b2c3d4e5f", ProfileLink.code(t), t)
        for (t in listOf("", "halo", "http://ninokuu.id/ninonime/u/0a1b2c3d4e5f", "https://jahat.com/ninonime/u/0a1b2c3d4e5f", "https://ninokuu.id.jahat.com/ninonime/u/0a1b2c3d4e5f", "https://ninokuu.id/ninonime/u/0a1b2c3d4e5", "https://ninokuu.id/ninonime/t/0a1b2c3d4e5f", "ninonime://login/0a1b2c3d4e5f")) assertNull(ProfileLink.code(t), t)
    }
}
