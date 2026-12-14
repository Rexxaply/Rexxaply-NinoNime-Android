import com.ninonime.app.data.config.DomainProbe
import com.ninonime.app.data.config.ProbeStatus
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class DomainProbeTest {
    private val okHtml = "<html><head><title>NinoNime Source</title></head><body><main>Daftar film dan drama terbaru hari ini.</main></body></html>"

    @Test fun sameHostReturnsOkIgnoringWww() {
        val r1 = DomainProbe.evaluate("https://z3.idlixku.com", "https://z3.idlixku.com/", 200, okHtml, 120)
        assertEquals(ProbeStatus.OK, r1.status)
        assertNull(r1.detectedUrl)

        val r2 = DomainProbe.evaluate("https://idlixku.com", "https://www.idlixku.com/", 200, okHtml, 150)
        assertEquals(ProbeStatus.OK, r2.status)
    }

    @Test fun httpRedirectToNewHostReturnsMoved() {
        val r = DomainProbe.evaluate("https://z3.idlixku.com", "https://z4.idlixku.com/home", 200, okHtml, 240)
        assertEquals(ProbeStatus.MOVED, r.status)
        assertEquals("https://z4.idlixku.com", r.detectedUrl)
    }

    @Test fun canonicalAndOgUrlDifferencesStayOk() {
        val htmlAnimasu = """
            <html><head>
            <link rel="canonical" href="https://v1.animasu.work/" />
            <meta property="og:url" content="https://v1.animasu.work/" />
            <title>Animasu</title>
            </head><body><main>Daftar anime sub indo terbaru hari ini.</main></body></html>
        """.trimIndent()
        val r1 = DomainProbe.evaluate("https://v21.animasu.love", "https://v21.animasu.love/", 200, htmlAnimasu, 180)
        assertEquals(ProbeStatus.OK, r1.status)
        assertNull(r1.detectedUrl)

        val htmlLk21 = """
            <html><head>
            <link rel="canonical" href="https://tv.lk21official.dev/" />
            <title>LK21</title>
            </head><body><main>Nonton film terbaru sub indo gratis.</main></body></html>
        """.trimIndent()
        val r2 = DomainProbe.evaluate("https://tv1.lk21official.dev", "https://tv1.lk21official.dev/", 200, htmlLk21, 140)
        assertEquals(ProbeStatus.OK, r2.status)
        assertNull(r2.detectedUrl)
    }

    @Test fun activeMetaRefreshAndJsRedirectReturnMoved() {
        val htmlRefresh = """
            <html><head>
            <meta http-equiv="refresh" content="0;url=https://z5.idlixku.com/">
            </head><body>Redirecting...</body></html>
        """.trimIndent()
        val r1 = DomainProbe.evaluate("https://z3.idlixku.com", "https://z3.idlixku.com/", 200, htmlRefresh, 110)
        assertEquals(ProbeStatus.MOVED, r1.status)
        assertEquals("https://z5.idlixku.com", r1.detectedUrl)

        val htmlJs = """
            <html><body><script>window.location.replace("https://z6.idlixku.com/latest");</script></body></html>
        """.trimIndent()
        val r2 = DomainProbe.evaluate("https://z3.idlixku.com", "https://z3.idlixku.com/", 200, htmlJs, 95)
        assertEquals(ProbeStatus.MOVED, r2.status)
        assertEquals("https://z6.idlixku.com", r2.detectedUrl)
    }

    @Test fun softRedirectVerificationRejects404AndPingPong() {
        // Target 404 → jangan tampilkan MOVED
        val r404 = DomainProbe.verifySoftRedirectTarget("https://v21.animasu.love", "https://v1.animasu.work", "https://v1.animasu.work/", 404, "404 Not Found", 200)
        assertEquals(ProbeStatus.OK, r404.status)
        assertNull(r404.detectedUrl)

        // Target redirect balik ke configuredUrl (ping-pong) → jangan tampilkan MOVED
        val rPingPong = DomainProbe.verifySoftRedirectTarget("https://tv1.lk21official.dev", "https://tv.lk21official.dev", "https://tv1.lk21official.dev/", 200, okHtml, 210)
        assertEquals(ProbeStatus.OK, rPingPong.status)
        assertNull(rPingPong.detectedUrl)

        // Target baru sehat dan tidak balik → MOVED valid
        val rValid = DomainProbe.verifySoftRedirectTarget("https://z3.idlixku.com", "https://z4.idlixku.com", "https://z4.idlixku.com/", 200, okHtml, 220)
        assertEquals(ProbeStatus.MOVED, rValid.status)
        assertEquals("https://z4.idlixku.com", rValid.detectedUrl)
    }

    @Test fun blockPageOrCloudflareOrEmptyIsNotMoved() {
        val rIsp = DomainProbe.evaluate("https://z3.idlixku.com", "https://internetpositif.uzone.id/blocked", 200, okHtml, 200)
        assertEquals(ProbeStatus.BLOCKED, rIsp.status)
        assertNull(rIsp.detectedUrl)

        val cfHtml = "<html><head><title>Just a moment...</title></head><body>Checking your browser before accessing.</body></html>"
        val rCf = DomainProbe.evaluate("https://z3.idlixku.com", "https://z3.idlixku.com/", 200, cfHtml, 210)
        assertEquals(ProbeStatus.BLOCKED, rCf.status)

        val r403 = DomainProbe.evaluate("https://z3.idlixku.com", "https://z3.idlixku.com/", 403, cfHtml, 100)
        assertEquals(ProbeStatus.BLOCKED, r403.status)

        val rEmpty = DomainProbe.evaluate("https://z3.idlixku.com", "https://z4.idlixku.com/", 200, "", 90)
        assertEquals(ProbeStatus.ERROR, rEmpty.status)
        assertNull(rEmpty.detectedUrl)
    }
}
