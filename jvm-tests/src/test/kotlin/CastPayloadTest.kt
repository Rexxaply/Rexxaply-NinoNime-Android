import com.ninonime.app.data.cast.CastPayload
import com.ninonime.app.data.cast.CastSubtitle
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse

class CastPayloadTest {
    @Test fun `header sumber ikut terkirim, nama dirapikan`() {
        val h = CastPayload.headers(mapOf("referer" to "https://a/", "ORIGIN" to "https://a", "cookie" to "x=1", "X-Rank" to "5"), "UA HP")
        assertEquals(mapOf("Referer" to "https://a/", "Origin" to "https://a", "Cookie" to "x=1", "X-Rank" to "5", "User-Agent" to "UA HP"), h)
    }

    @Test fun `user agent sumber tidak ditimpa bawaan`() =
        assertEquals("UA sumber", CastPayload.headers(mapOf("user-agent" to "UA sumber"), "UA HP")["User-Agent"])

    @Test fun `header milik pemutar, nilai kosong, dan sisipan baris dibuang`() {
        val h = CastPayload.headers(mapOf("Host" to "x", "Range" to "bytes=0-", "Cookie" to " ", "Referer" to "https://a/\r\nX-Jahat: 1"), "UA")
        assertEquals(setOf("Referer", "User-Agent"), h.keys)
        assertFalse(h.getValue("Referer").any { it < ' ' })
    }

    /** Berkas yang sama dibaca uji Go (pc/cast): payload HP dan PC tidak boleh berbeda bentuk. */
    @Test fun `bentuk payload sama dengan contoh milik PC`() {
        val got = CastPayload.build(
            "Judul · Episode 3", "https://cdn.example:8443/v/master.m3u8?t=abc",
            mapOf("Referer" to "https://situs.example/nonton", "Origin" to "https://situs.example", "Cookie" to "sesi=1; b=2", "X-Rank" to "5"),
            "UA HP", 65_000, 1.5f, listOf(CastSubtitle("https://cdn.example/id.vtt", "Indonesia", "id", true)), hls = true,
        )
        val file = listOf("../pc/cast/testdata/payload.json", "pc/cast/testdata/payload.json").map(::File).first { it.exists() }
        assertEquals(Json.parseToJsonElement(file.readText()), Json.parseToJsonElement(got.toString()))
    }
}
