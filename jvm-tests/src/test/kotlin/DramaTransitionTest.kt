import com.ninonime.app.data.source.drama.DramaTransition
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DramaTransitionTest {
    @Test fun defaultFalse() { DramaTransition.consumeFromBanner(); assertFalse(DramaTransition.consumeFromBanner()) }
    @Test fun markThenConsumeOnce() {
        DramaTransition.consumeFromBanner()
        DramaTransition.markFromBanner()
        assertTrue(DramaTransition.consumeFromBanner())
        assertFalse(DramaTransition.consumeFromBanner(), "penanda harus langsung reset setelah dibaca")
    }
    @Test fun doubleMarkStillOneShot() {
        DramaTransition.consumeFromBanner()
        DramaTransition.markFromBanner(); DramaTransition.markFromBanner()
        assertTrue(DramaTransition.consumeFromBanner())
        assertFalse(DramaTransition.consumeFromBanner())
    }
}
