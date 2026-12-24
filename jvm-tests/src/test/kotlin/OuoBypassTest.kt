import com.ninonime.app.data.source.nekopoi.OuoBypass
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OuoBypassTest {
    private data class Call(
        val method: String,
        val url: String,
        val fields: Map<String, String>,
        val cookie: String,
    )

    private class FakeNet(
        private val handler: (Call) -> OuoBypass.Response,
    ) : OuoBypass.Net {
        val calls = mutableListOf<Call>()
        override suspend fun request(
            method: String,
            url: String,
            fields: Map<String, String>,
            headers: Map<String, String>,
            cookie: String,
        ): OuoBypass.Response {
            val c = Call(method, url, fields, cookie)
            calls += c
            return handler(c)
        }
    }

    private fun captchaPage(action: String = "/go/abc123") =
        """<html><body><form id="form-captcha" action="$action">
           <input type="hidden" name="_token" value="csrf1">
           <input type="hidden" name="x-token" value="">
           <input type="hidden" name="v-token" value="vm">
           </form></body></html>"""

    private fun goPage(action: String = "/xreallcygo/abc123") =
        """<html><body><form id="form-go" action="$action">
           <input type="hidden" name="_token" value="csrf2">
           <input type="hidden" name="x-token" value="">
           </form></body></html>"""

    @Test fun `alur form captcha dan form go menghasilkan tujuan pixeldrain`() = runBlocking {
        val net = FakeNet { c ->
            when {
                c.method == "GET" && c.url == "https://ouo.io/abc123" ->
                    OuoBypass.Response(200, captchaPage(), setCookies = listOf("sid=1; Path=/"))
                c.method == "POST" && c.url == "https://ouo.io/go/abc123" ->
                    OuoBypass.Response(200, goPage())
                c.method == "POST" && c.url == "https://ouo.io/xreallcygo/abc123" ->
                    OuoBypass.Response(302, "", location = "https://pixeldrain.com/u/AbC123")
                else -> error("tak terduga ${c.method} ${c.url}")
            }
        }
        assertEquals("https://pixeldrain.com/u/AbC123", OuoBypass.resolve("https://ouo.io/abc123", net, 0))
        assertEquals(3, net.calls.size)
        assertEquals(mapOf("_token" to "csrf1", "x-token" to "", "v-token" to "vm"), net.calls[1].fields)
        assertEquals(mapOf("_token" to "csrf2", "x-token" to ""), net.calls[2].fields)
        assertTrue(net.calls[1].cookie.contains("sid=1"))
        assertTrue(net.calls[2].cookie.contains("sid=1"))
    }

    @Test fun `tujuan lewat meta refresh dibaca`() = runBlocking {
        val net = FakeNet { c ->
            when {
                c.method == "GET" -> OuoBypass.Response(200, captchaPage())
                c.url.endsWith("/go/abc123") -> OuoBypass.Response(200, goPage())
                else -> OuoBypass.Response(
                    200,
                    """<html><head><meta http-equiv="refresh" content="0; url=https://pixeldrain.com/u/XyZ987"></head></html>""",
                )
            }
        }
        assertEquals("https://pixeldrain.com/u/XyZ987", OuoBypass.resolve("https://ouo.io/abc123", net, 0))
    }

    @Test fun `tujuan lewat title redirect dibaca`() = runBlocking {
        val net = FakeNet { c ->
            when {
                c.method == "GET" -> OuoBypass.Response(200, captchaPage())
                c.url.endsWith("/go/abc123") -> OuoBypass.Response(200, goPage())
                else -> OuoBypass.Response(
                    200,
                    """<html><head><title>Redirecting to https://pixeldrain.com/u/Q1w2E3</title></head></html>""",
                )
            }
        }
        assertEquals("https://pixeldrain.com/u/Q1w2E3", OuoBypass.resolve("https://ouo.io/abc123", net, 0))
    }

    @Test fun `hop mirror ouo press diikuti`() = runBlocking {
        val net = FakeNet { c ->
            when {
                c.method == "GET" && c.url == "https://ouo.io/abc123" ->
                    OuoBypass.Response(200, captchaPage())
                c.method == "POST" && c.url == "https://ouo.io/go/abc123" ->
                    OuoBypass.Response(200, goPage())
                c.method == "POST" && c.url == "https://ouo.io/xreallcygo/abc123" ->
                    OuoBypass.Response(302, "", location = "https://ouo.press/def456")
                c.method == "GET" && c.url == "https://ouo.press/def456" ->
                    OuoBypass.Response(200, captchaPage("/go/def456"))
                c.method == "POST" && c.url == "https://ouo.press/go/def456" ->
                    OuoBypass.Response(200, goPage("/xreallcygo/def456"))
                c.method == "POST" && c.url == "https://ouo.press/xreallcygo/def456" ->
                    OuoBypass.Response(302, "", location = "https://pixeldrain.com/u/Final1")
                else -> error("tak terduga ${c.method} ${c.url}")
            }
        }
        assertEquals("https://pixeldrain.com/u/Final1", OuoBypass.resolve("https://ouo.io/abc123", net, 0))
        assertTrue(net.calls.any { it.url == "https://ouo.press/def456" })
    }

    @Test fun `cloudflare challenge dilaporkan dengan tahap dan status`() = runBlocking {
        val net = FakeNet { OuoBypass.Response(403, "<html><title>Just a moment...</title></html>") }
        val e = assertFailsWith<OuoBypass.Failure> { OuoBypass.resolve("https://ouo.io/abc123", net, 0) }
        assertEquals("cloudflare", e.stage)
        assertEquals(403, e.status)
    }

    @Test fun `HTTP gagal saat GET dilaporkan`() = runBlocking {
        val net = FakeNet { OuoBypass.Response(404, "not found") }
        val e = assertFailsWith<OuoBypass.Failure> { OuoBypass.resolve("https://ouo.io/abc123", net, 0) }
        assertEquals("http", e.stage)
        assertEquals(404, e.status)
    }

    @Test fun `POST form go dicoba ulang sekali setelah 403 biasa`() = runBlocking {
        var goAttempts = 0
        val net = FakeNet { c ->
            when {
                c.method == "GET" -> OuoBypass.Response(200, captchaPage())
                c.url.endsWith("/go/abc123") -> OuoBypass.Response(200, goPage())
                else -> {
                    goAttempts++
                    if (goAttempts == 1) OuoBypass.Response(403, "forbidden")
                    else OuoBypass.Response(302, "", location = "https://pixeldrain.com/u/Retry1")
                }
            }
        }
        assertEquals("https://pixeldrain.com/u/Retry1", OuoBypass.resolve("https://ouo.io/abc123", net, 0))
        assertEquals(2, goAttempts)
    }

    @Test fun `tujuan bukan pixeldrain tetap dikembalikan apa adanya`() = runBlocking {
        val net = FakeNet { c ->
            when {
                c.method == "GET" -> OuoBypass.Response(200, captchaPage())
                c.url.endsWith("/go/abc123") -> OuoBypass.Response(200, goPage())
                else -> OuoBypass.Response(302, "", location = "https://example.com/file")
            }
        }
        assertEquals("https://example.com/file", OuoBypass.resolve("https://ouo.io/abc123", net, 0))
    }

    @Test fun `parse tautan ouo io dan ouo press`() {
        assertEquals(OuoBypass.Endpoint("ouo.io", "o01A93"), OuoBypass.parse("https://ouo.io/o01A93"))
        assertEquals(OuoBypass.Endpoint("ouo.press", "o01A93"), OuoBypass.parse("https://ouo.press/o01A93"))
        assertEquals(OuoBypass.Endpoint("ouo.io", "abc123"), OuoBypass.parse("https://www.ouo.io/abc123?x=1"))
        assertNull(OuoBypass.parse("https://pixeldrain.com/u/abc123"))
        assertNull(OuoBypass.parse("ouo.io/abc123"))
        assertNull(OuoBypass.parse("https://ouo.io/"))
        assertNotNull(OuoBypass.parse("http://ouo.io/fbc/abc123"))
    }

    @Test fun `looksLikeCloudflare hanya untuk 403 atau 503 bergaya challenge`() {
        assertTrue(OuoBypass.looksLikeCloudflare(OuoBypass.Response(403, "Just a moment...")))
        assertTrue(OuoBypass.looksLikeCloudflare(OuoBypass.Response(503, "cf_chl_opt")))
        assertTrue(OuoBypass.looksLikeCloudflare(OuoBypass.Response(403, "challenge-platform")))
        assertTrue(!OuoBypass.looksLikeCloudflare(OuoBypass.Response(403, "forbidden")))
        assertTrue(!OuoBypass.looksLikeCloudflare(OuoBypass.Response(200, "Just a moment")))
    }
}
