import com.ninonime.app.data.config.RemoteConfigRules
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RemoteConfigRulesTest {
    private fun repoFile(rel: String): File =
        listOf(File("..", rel), File(rel)).firstOrNull { it.exists() } ?: error("tidak ditemukan: $rel")

    @Test fun `simpan dan muat Remote Config menerima alqanime`() {
        assertTrue("alqanime" in RemoteConfigRules.SOURCE_KEYS)
        assertTrue("alqanime" in RemoteConfigRules.PANEL_KEYS)

        // Simpan: payload domains memuat alqanime yang dinormalkan
        val (payload, err) = RemoteConfigRules.domainsPayload(
            mapOf("alqanime" to "https://alqanime.net/", "nino4" to "https://www.mynimeku.com", "asing" to "https://x.y"),
        )
        assertNull(err)
        assertNotNull(payload)
        assertEquals("https://alqanime.net", payload!!["alqanime"]?.jsonPrimitive?.contentOrNull)
        assertEquals("https://www.mynimeku.com", payload["nino4"]?.jsonPrimitive?.contentOrNull)
        assertNull(payload["asing"])

        // Muat: baris app_config domains dikembalikan utuh untuk alqanime, kunci asing dibuang
        val rows = Json.parseToJsonElement(
            """[{"key":"domains","value":{"alqanime":"https://alqanime.net","nino4":"https://www.mynimeku.com","asing":"https://x.y"}}]""",
        )
        val parsed = RemoteConfigRules.parseDomains(rows)
        assertEquals("https://alqanime.net", parsed["alqanime"])
        assertEquals("https://www.mynimeku.com", parsed["nino4"])
        assertEquals(setOf("alqanime", "nino4"), parsed.keys)

        // validasi alamat tetap menolak http:// untuk alqanime
        val (bad, msg) = RemoteConfigRules.domainsPayload(mapOf("alqanime" to "http://alqanime.net"))
        assertNull(bad)
        assertTrue(msg.orEmpty().contains("alqanime"))
    }

    @Test fun `simpan dan muat Remote Config menerima kusonime`() {
        assertTrue("kusonime" in RemoteConfigRules.SOURCE_KEYS)
        assertTrue("kusonime" in RemoteConfigRules.PANEL_KEYS)

        val (payload, err) = RemoteConfigRules.domainsPayload(
            mapOf("kusonime" to "https://kusonime.com/", "alqanime" to "https://alqanime.net"),
        )
        assertNull(err)
        assertNotNull(payload)
        assertEquals("https://kusonime.com", payload!!["kusonime"]?.jsonPrimitive?.contentOrNull)
        assertEquals("https://alqanime.net", payload["alqanime"]?.jsonPrimitive?.contentOrNull)

        val rows = Json.parseToJsonElement("""[{"key":"domains","value":{"kusonime":"https://kusonime.com","asing":"https://x.y"}}]""")
        val parsed = RemoteConfigRules.parseDomains(rows)
        assertEquals("https://kusonime.com", parsed["kusonime"])
        assertEquals(setOf("kusonime"), parsed.keys)

        val (bad, msg) = RemoteConfigRules.domainsPayload(mapOf("kusonime" to "http://kusonime.com"))
        assertNull(bad)
        assertTrue(msg.orEmpty().contains("kusonime"))

        val sql = repoFile("supabase/remote_config.sql").readText()
        assertTrue(sql.contains("'kusonime_base_url'"))
        assertTrue(sql.contains("'https://kusonime.com'"))
    }

    @Test fun `whitelist SQL nn_config_set memuat semua kunci panel termasuk alqanime`() {
        val sql = repoFile("supabase/nn-remote-config-alqanime.sql").readText()
        val m = Regex("""k not in \(([^)]*)\)""").find(sql)
        assertNotNull(m, "whitelist nn_config_set tidak ditemukan di nn-remote-config-alqanime.sql")
        val keys = Regex("""'([a-z0-9_]+)'""").findAll(m.groupValues[1]).map { it.groupValues[1] }.toSet()
        assertEquals(RemoteConfigRules.PANEL_KEYS.toSet(), keys)
        assertTrue("alqanime" in keys)
        assertTrue("kusonime" in keys)
        assertTrue("nino4" in keys && "vip_series" in keys)
    }

    @Test fun `sakelar alqanime dan kusonime dibaca dari app_config`() {
        val rows = Json.parseToJsonElement(
            """[{"key":"alqanime_enabled","value":true},{"key":"kusonime_enabled","value":false},{"key":"asing_enabled","value":true}]""",
        )
        val parsed = RemoteConfigRules.parseToggles(rows)
        assertEquals(mapOf("alqanime_enabled" to true, "kusonime_enabled" to false), parsed)
        assertEquals(true, com.ninonime.app.data.config.RemoteUrl.toggle(" true "))
        assertEquals(false, com.ninonime.app.data.config.RemoteUrl.toggle("off"))
        assertNull(com.ninonime.app.data.config.RemoteUrl.toggle("mungkin"))

        val sql = repoFile("supabase/nn-remote-config-toggle.sql").readText()
        for (k in RemoteConfigRules.TOGGLE_KEYS) assertTrue(sql.contains("'$k'"), "SQL sakelar tidak memuat $k")
        // berkas ini mengganti fungsi yang sama: sumber yang tertinggal di sini membuat Simpan di panel ditolak server
        for (k in RemoteConfigRules.PANEL_KEYS) assertTrue(sql.contains("'$k'"), "SQL sakelar tidak memuat sumber $k")
    }

    @Test fun `tap2play masuk kunci drama panel, whitelist SQL, dan seed remote config`() {
        assertTrue("tap2play" in RemoteConfigRules.DRAMA_KEYS)
        assertTrue("tap2play" in RemoteConfigRules.PANEL_KEYS)

        // simpan domain tap2play dinormalkan; http:// ditolak
        val (payload, err) = RemoteConfigRules.domainsPayload(mapOf("tap2play" to "https://tap2play.st/"))
        assertNull(err)
        assertEquals("https://tap2play.st", payload!!["tap2play"]?.jsonPrimitive?.contentOrNull)
        val (bad, msg) = RemoteConfigRules.domainsPayload(mapOf("tap2play" to "http://tap2play.st"))
        assertNull(bad)
        assertTrue(msg.orEmpty().contains("tap2play"))

        // whitelist SQL sudah menyertakan tap2play (diperiksa penuh di uji whitelist di atas)
        val sql = repoFile("supabase/nn-remote-config-alqanime.sql").readText()
        assertTrue("'tap2play'" in sql)

        // seed app_remote_config memuat nilai bawaan Tap2Play
        val seed = repoFile("supabase/remote_config.sql").readText()
        assertTrue("'tap2play_base_url'" in seed)
        assertTrue("'https://tap2play.st'" in seed)
    }
}
