import com.ninonime.app.data.komik.ShareMath
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ShareMathTest {
    @Test fun windowIsOneAboveCurrentOneBelow() {
        assertEquals(18..20, ShareMath.pageWindow(19, 37))
        assertEquals(1..2, ShareMath.pageWindow(1, 37))
        assertEquals(36..37, ShareMath.pageWindow(37, 37))
        assertEquals(1..1, ShareMath.pageWindow(1, 1))
        assertTrue(ShareMath.pageWindow(1, 0).isEmpty())
    }

    @Test fun stackWidthRespectsLimits() {
        assertEquals(1080, ShareMath.stackWidth(listOf(1200, 900), listOf(1800, 1350)))
        assertEquals(800, ShareMath.stackWidth(listOf(800, 700), listOf(1200, 1000)))               // tak diperbesar melewati lebar terbesar
        val w = ShareMath.stackWidth(listOf(1000, 1000, 1000), listOf(10000, 10000, 10000))        // terlalu tinggi → dikecilkan
        assertTrue(ShareMath.scaledHeights(listOf(1000, 1000, 1000), listOf(10000, 10000, 10000), w).sum() <= 12000)
    }

    @Test fun scaledHeightsKeepAspect() {
        assertEquals(listOf(1500, 750), ShareMath.scaledHeights(listOf(1000, 2000), listOf(1000, 1000), 1500))
        assertEquals(listOf(0 to 100, 100 to 250), ShareMath.spans(listOf(100, 150)))
    }

    @Test fun clampSpan() {
        assertEquals(10f to 60f, ShareMath.clampSpan(10f, 60f, 100f, 20f))
        assertEquals(0f to 20f, ShareMath.clampSpan(-5f, 3f, 100f, 20f))        // minimal 20
        assertEquals(80f to 100f, ShareMath.clampSpan(95f, 130f, 100f, 20f))    // dijepit di kanan, tetap minimal 20
    }

    @Test fun moveSpanKeepsHeight() {
        assertEquals(150f to 350f, ShareMath.moveSpan(100f, 300f, 50f, 1000f))
        assertEquals(60f to 260f, ShareMath.moveSpan(100f, 300f, -40f, 1000f))
        assertEquals(0f to 200f, ShareMath.moveSpan(100f, 300f, -250f, 1000f))      // mentok atas, tinggi tetap 200
        assertEquals(800f to 1000f, ShareMath.moveSpan(700f, 900f, 300f, 1000f))    // mentok bawah, tinggi tetap 200
        assertEquals(0f to 1000f, ShareMath.moveSpan(0f, 1000f, 50f, 1000f))        // penuh tidak bergeser
        assertEquals(0f to 0f, ShareMath.moveSpan(10f, 50f, 20f, 0f))
    }
}
