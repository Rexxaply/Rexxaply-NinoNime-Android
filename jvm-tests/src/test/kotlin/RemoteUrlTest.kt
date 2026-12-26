import com.ninonime.app.data.config.RemoteUrl
import kotlinx.serialization.json.Json
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteUrlTest {
    @Test fun normalizeAcceptsHttpsAndTrimsSlash() {
        assertEquals("https://z3.idlixku.com", RemoteUrl.normalize(" https://z3.idlixku.com/ "))
        assertEquals("https://a.b/api/v1", RemoteUrl.normalize("https://a.b/api/v1//"))
        assertEquals("https://a.b", RemoteUrl.normalize("https://a.b:443/"))
        assertEquals("https://z3.idlixku.com/x", RemoteUrl.normalize("https://Z3.IdlixKu.com/x"))
    }

    @Test fun normalizeRejectsUnsafeOrMalformed() {
        for (bad in listOf("", "   ", "http://a.b", "ftp://a.b", "//a.b", "a.b", "https://", "https://localhost", "https://a b.c",
            "https://-a.b", "https://a..b", "https://user@a.b", "https://a.b?x=1", "https://a.b#f", "javascript:alert(1)",
            // L-3: IP literal & port selain 443
            "https://127.0.0.1", "https://192.168.1.1", "https://10.0.0.1/api", "https://8.8.8.8", "https://[::1]", "https://[2001:db8::1]:443",
            "https://a.b:8443", "https://a.b:80", "https://a.b:", "https://a.b:443x", "https://a.b\\@c.d", "https://good.com\\.evil.com")) {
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

    @Test fun parseRawKeepsFlagsAndTrimsValues() {
        val el = Json.parseToJsonElement("""[{"key":"alqanime_enabled","value":" false "},{"key":"alqanime_base_url","value":"https://a.b/"},
            {"key":"kosong","value":null},{"key":"","value":"x"}]""")
        assertEquals(mapOf("alqanime_enabled" to "false", "alqanime_base_url" to "https://a.b/", "kosong" to ""), RemoteUrl.parseRaw(el))
        assertEquals(emptyMap(), RemoteUrl.parseRaw(Json.parseToJsonElement("""{"a":1}""")))
    }

    @Test fun isOnReadsBooleanFlags() {
        for (v in listOf("true", "TRUE", " 1 ", "on", "yes", "aktif", "enabled")) assertEquals(true, RemoteUrl.isOn(v, false), v)
        for (v in listOf("false", "0", "off", "no", "nonaktif", "disabled", "mati")) assertEquals(false, RemoteUrl.isOn(v, true), v)
        assertEquals(true, RemoteUrl.isOn("", true))
        assertEquals(false, RemoteUrl.isOn("entah", false))
        assertEquals(true, RemoteUrl.isOn(null, true))
    }

    @Test fun pickFallsBackWhenMissingOrInvalid() {
        val m = mapOf("a" to "https://dari.server")
        assertEquals("https://dari.server", RemoteUrl.pick(m, "a", "https://bawaan.id"))
        assertEquals("https://bawaan.id", RemoteUrl.pick(m, "b", "https://bawaan.id/"))
        assertEquals("https://bawaan.id", RemoteUrl.pick(mapOf("a" to "http://salah"), "a", "https://bawaan.id"))
        assertEquals("bukan-url", RemoteUrl.pick(emptyMap(), "a", "bukan-url/"))
    }

    @Test fun alqanimeBaseUrlAndSwitch() {
        val rows = Json.parseToJsonElement(
            """[{"key":"alqanime_base_url","value":"https://baru.alqanime.net/"},{"key":"alqanime_enabled","value":" false "}]""",
        )
        val kv = RemoteUrl.parseKv(rows)
        assertEquals("https://baru.alqanime.net", RemoteUrl.pick(kv, "alqanime_base_url", "https://alqanime.net"))
        assertEquals("https://alqanime.net", RemoteUrl.pick(emptyMap(), "alqanime_base_url", "https://alqanime.net/"))
        assertEquals("https://alqanime.net", RemoteUrl.pick(mapOf("alqanime_base_url" to "http://salah"), "alqanime_base_url", "https://alqanime.net"))
        val raw = RemoteUrl.parseRaw(rows)
        assertFalse(RemoteUrl.isOn(raw["alqanime_enabled"], true))
        assertFalse(RemoteUrl.isOn(raw["alqanime_enabled"], false))
        assertTrue(RemoteUrl.isOn(raw["alqanime_enabled_hilang"], true))
        assertTrue(RemoteUrl.isOn(RemoteUrl.parseRaw(Json.parseToJsonElement("""[{"key":"alqanime_enabled","value":"true"}]"""))["alqanime_enabled"], false))
    }
}
