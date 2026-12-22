import com.ninonime.app.data.komik.KomikGate
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class KomikGateTest {
    @Test fun devAlwaysOpen() { assertTrue(KomikGate.open(dev = true, released = false)) }
    @Test fun globalClosedUntilReleased() { assertFalse(KomikGate.open(dev = false, released = false)); assertTrue(KomikGate.open(dev = false, released = true)) }
    @Test fun closedGateForcesWatch() {
        assertFalse(KomikGate.readActive(wantRead = true, open = false))
        assertTrue(KomikGate.readActive(wantRead = true, open = true))
        assertFalse(KomikGate.readActive(wantRead = false, open = true))
    }
    @Test fun komikRoutesBlockedWhenClosed() {
        assertFalse(KomikGate.routeAllowed("k-home", open = false))
        assertFalse(KomikGate.routeAllowed("k-detail/abc", open = false))
        assertTrue(KomikGate.routeAllowed("home", open = false))
        assertTrue(KomikGate.routeAllowed(null, open = false))
        assertTrue(KomikGate.routeAllowed("k-home", open = true))
    }
}
