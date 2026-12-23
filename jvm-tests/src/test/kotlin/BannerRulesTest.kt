import com.ninonime.app.data.BannerInfo
import com.ninonime.app.data.BannerRules as B
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class BannerRulesTest {
    @Test fun outputIsFiveByFourAndEven() {
        assertEquals(listOf(1350, 1080, 1080, 864), B.geometry(BannerInfo(20_000, 1920, 1080, 0)).toList())
        assertEquals(listOf(1080, 864, 1080, 864), B.geometry(BannerInfo(20_000, 1080, 1920, 0)).toList())      // video tegak
        for (w in 200..2000 step 137) for (h in 200..2000 step 119) { val g = B.geometry(BannerInfo(5_000, w, h, 0)); assertTrue(g[0] <= w && g[1] <= h && g[2] % 2 == 0 && g[3] % 2 == 0 && g[2] <= 1080) }
    }

    @Test fun estimateStaysUnderTheLimit() {
        for (mb in listOf(1L, 10L, 30L)) for (ms in listOf(1_000L, 4_000L, 8_000L)) assertTrue(B.estimateBytes(BannerInfo(ms, 1920, 1080, mb * 1_000_000), ms) <= B.MAX_BYTES)
        assertTrue(B.lower(10_000_000, 20_000_000) in 6_000_000..7_000_000)
    }

    @Test fun rangeKeepsTheOtherEnd() {
        assertEquals(5_000f to 13_000f, B.range(0f, 8_000f, 5_000f, 14_000f, 20_000f))     // ujung kiri yang digeser menarik ujung kanan
        assertEquals(1_000f to 9_000f, B.range(0f, 8_000f, 0f, 9_000f, 20_000f))
        assertEquals(7_000f to 8_000f, B.range(0f, 8_000f, 7_900f, 8_000f, 20_000f))
        assertEquals(0f to 600f, B.range(0f, 600f, 0f, 300f, 600f))                          // video lebih pendek dari 1 detik dipakai utuh
    }
}
