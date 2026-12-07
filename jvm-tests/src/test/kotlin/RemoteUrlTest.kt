import com.ninonime.app.data.config.RemoteUrl
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class RemoteUrlTest {
    @Test fun normalizeAcceptsHttpsAndTrimsSlash() {
        assertEquals("https://z3.idlixku.com", RemoteUrl.normalize(" https://z3.idlixku.com/ "))
        assertEquals("https://a.b/api/v1", RemoteUrl.normalize("https://a.b/api/v1//"))
        assertEquals("https://a.b:8443", RemoteUrl.normalize("https://a.b:8443"))
    }

    @Test fun normalizeRejectsUnsafeOrMalformed() {
        for (bad in listOf("", "   ", "http://a.b", "ftp://a.b", "//a.b", "a.b", "https://", "https://localhost", "https://a b.c",
            "https://-a.b", "https://a..b", "https://user@a.b", "https://a.b?x=1", "https://a.b#f", "javascript:alert(1)")) {
            assertNull(RemoteUrl.normalize(bad), "harus ditolak: '$bad'")
        }
    }

    @Test fun hostStripsSchemeAndPath() {
        assertEquals("ads.example.com", RemoteUrl.host("https://Ads.Example.com/x"))
        assertNull(RemoteUrl.host("bukan host"))
    }

    @Test fun parseKvKeepsOnlyValidRows() {
        val el = Json.parseToJsonElement("""[{"key":"idlix_base_url","value":"https://x.y/"},{"key":"bad","value":"http://x.y"},
            {"key":"","value":"https://q.w"},{"value":"https://q.w"},{"key":"k","value":null}]""")
        assertEquals(mapOf("idlix_base_url" to "https://x.y"), RemoteUrl.parseKv(el))
        assertEquals(emptyMap(), RemoteUrl.parseKv(Json.parseToJsonElement("""{"a":1}""")))
    }

    @Test fun pickFallsBackWhenMissingOrInvalid() {
        val m = mapOf("a" to "https://dari.server")
        assertEquals("https://dari.server", RemoteUrl.pick(m, "a", "https://bawaan.id"))
        assertEquals("https://bawaan.id", RemoteUrl.pick(m, "b", "https://bawaan.id/"))
        assertEquals("https://bawaan.id", RemoteUrl.pick(mapOf("a" to "http://salah"), "a", "https://bawaan.id"))
        assertEquals("bukan-url", RemoteUrl.pick(emptyMap(), "a", "bukan-url/"))
    }
}
