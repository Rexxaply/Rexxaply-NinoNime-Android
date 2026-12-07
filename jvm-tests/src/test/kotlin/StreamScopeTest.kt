import com.ninonime.app.data.source.drama.StreamScope
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class StreamScopeTest {
    @Test fun pentosHosts() {
        assertTrue(StreamScope.isPentosHost("e2e.majorplay.net"))
        assertTrue(StreamScope.isPentosHost("g3.wiseacademia.asia"))
        assertTrue(StreamScope.isPentosHost("Z4.StudyCourses.site"))
        assertFalse(StreamScope.isPentosHost("wiseacademia.asia"))
        assertFalse(StreamScope.isPentosHost("x9.wiseacademia.asia"))
        assertFalse(StreamScope.isPentosHost("g3.evil.com"))
        assertFalse(StreamScope.isPentosHost("g3.wiseacademia.asia.evil.com"))
        assertFalse(StreamScope.isPentosHost(null))
    }

    @Test fun prefixMustBeUnderV() {
        assertEquals("/v/zone/abc/", StreamScope.prefixOf("/v/zone/abc/config-1.json"))
        assertNull(StreamScope.prefixOf("/x.m3u8"))          // awalan "/" (dulu cocok dengan semua permintaan)
        assertNull(StreamScope.prefixOf("/v/x.m3u8"))        // "/v/" saja terlalu luas
        assertNull(StreamScope.prefixOf("/hls/v/a/b.m3u8"))
        assertNull(StreamScope.prefixOf("/v/a/../b/c.json"))
    }

    @Test fun coversNeedsHostAndPath() {
        val host = "g1.wiseacademia.asia"; val prefix = "/v/zone/abc/"
        // host sama / subdomain lain di domain dasar yang sama / CDN Pentos lain → tetap tertandatangani (segmen lintas CDN)
        assertTrue(StreamScope.covers(host, prefix, host, "/v/zone/abc/720/seg1.ts"))
        assertTrue(StreamScope.covers(host, prefix, "g5.wiseacademia.asia", "/v/zone/abc/init.mp4"))
        assertTrue(StreamScope.covers(host, prefix, "z4.studycourses.site", "/v/zone/abc/seg2.ts"))
        // jalur lain atau host di luar keluarga Pentos → tidak
        assertFalse(StreamScope.covers(host, prefix, host, "/v/zone/other/seg.ts"))
        assertFalse(StreamScope.covers(host, prefix, "evil.com", "/v/zone/abc/seg.ts"))
        assertFalse(StreamScope.covers(host, prefix, "cdn.animesource.xyz", "/v/zone/abc/seg.ts"))
        // sesi penyerang di host non-Pentos tidak menyentuh CDN Pentos maupun host lain
        assertFalse(StreamScope.covers("evil.com", "/v/a/", "g1.wiseacademia.asia", "/v/a/seg.ts"))
        assertTrue(StreamScope.covers("cdn.evil.com", "/v/a/", "evil.com", "/v/a/seg.ts"))   // domain dasarnya sendiri saja
        assertFalse(StreamScope.covers("", "/v/a/", "", "/v/a/seg.ts"))
    }

    @Test fun redeemOnlyRelativeOrTrustedHosts() {
        assertEquals("/api/watch/session/redeem", StreamScope.safeRedeem("/api/watch/session/redeem"))
        assertEquals("watch/session/redeem", StreamScope.safeRedeem("watch/session/redeem"))
        assertEquals("https://e2e.majorplay.net/api/play", StreamScope.safeRedeem("https://e2e.majorplay.net/api/play"))
        assertEquals("https://z3.idlixku.com/api/r", StreamScope.safeRedeem("https://z3.idlixku.com/api/r"))
        assertEquals("https://new.mirror.tld/api/r", StreamScope.safeRedeem("https://new.mirror.tld/api/r", listOf("new.mirror.tld")))
        for (bad in listOf("https://evil.com/r", "http://e2e.majorplay.net/api/play", "//evil.com/r", "javascript:alert(1)",
            "https://e2e.majorplay.net@evil.com/r", "https://e2e.majorplay.net:8443/r", "/api/../../x", "https://idlix.com.evil.com/r",
            "file:///etc/passwd", "", null)) {
            assertNull(StreamScope.safeRedeem(bad), "harus ditolak: $bad")
        }
    }
}
