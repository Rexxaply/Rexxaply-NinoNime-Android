import com.ninonime.app.data.source.drama.DramaGate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class DramaGateTest {
    @Test fun devAlwaysOpen() { assertTrue(DramaGate.open(dev = true, released = false)); assertFalse(DramaGate.teaser(dev = true, released = false)) }
    @Test fun globalBuildIsTeaserUntilReleased() { assertFalse(DramaGate.open(dev = false, released = false)); assertTrue(DramaGate.teaser(dev = false, released = false)) }
    @Test fun releasedOpensGlobal() { assertTrue(DramaGate.open(dev = false, released = true)); assertFalse(DramaGate.teaser(dev = false, released = true)) }
    @Test fun teaserIsInverseOfOpen() { for (d in listOf(true, false)) for (r in listOf(true, false)) assertTrue(DramaGate.open(d, r) != DramaGate.teaser(d, r)) }
}
