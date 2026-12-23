import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastPayload
import com.ninonime.app.data.cast.CastPc
import com.ninonime.app.data.cast.CastState
import com.ninonime.app.data.cast.CastSubtitle
import com.ninonime.app.data.cast.CastWatch
import kotlin.test.assertTrue
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.addJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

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

    @Test fun `daftar episode memakai label pendek`() {
        assertEquals("""{"cast_id":9,"now":2,"items":[{"code":1,"label":"1"},{"code":2,"label":"2"}]}""", CastPayload.episodes(9, 2, listOf(1, 2), "ANIME").toString())
        assertEquals("""{"cast_id":9,"now":2001,"items":[{"code":2001,"label":"S2 · E1","season":2,"no":1}]}""", CastPayload.episodes(9, 2001, listOf(2001), "DRAMA").toString())
        assertEquals("""{"cast_id":9,"now":1100,"items":[{"code":1100,"label":"1100"}]}""", CastPayload.episodes(9, 1100, listOf(1100), "ANIME").toString())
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

    @Test fun `tontonan ikut dikirim dan terbaca kembali`() {
        val w = CastWatch(7, "Judul", "https://a/c.jpg", "DRAMA", "drama", "slug", 2005, 16, "NinoNime 1", "720p")
        val o = CastPayload.build("Judul", "", emptyMap(), "UA", watch = w)
        assertEquals(w, CastWatch.parse(o["watch"] as JsonObject)); assertEquals(null, CastPayload.build("x", "https://a/v", emptyMap(), "UA")["watch"])
        assertEquals(null, CastWatch.parse(w.copy(category = "MATURE").json())); assertEquals(null, CastWatch.parse(w.copy(episode = 0).json()))
        val s = CastState.parse(buildJsonObject { put("state", "playing"); put("cast_id", 9); put("watch", w.json()); put("handoff", true) })
        assertEquals(w, s.watch); assertTrue(s.handoff); assertTrue(s.watch!!.session("pc", 9, "u", 5).same(s))
        assertEquals(null, CastState.parse(buildJsonObject { put("state", "playing") }).watch)
    }

    @Test fun `komputer milik akun`() {
        val fp = "ab".repeat(32); val l = buildJsonArray { addJsonObject { put("id", fp.take(16)); put("name", "PC\u0007 Ruang"); put("fp", fp); put("token", "cd".repeat(32)) }; addJsonObject { put("id", "0".repeat(16)); put("fp", fp); put("token", "cd".repeat(32)) } }
        val p = CastPc.fromAccount(l, "u1").single(); assertEquals("PC Ruang", p.name); assertTrue(p.desktop)
        val saved = p.copy(host = "192.168.1.5", port = 47821); assertEquals(listOf(saved), CastPc.parseList(CastPc.toJson(listOf(saved))))
        assertTrue(CastFound.parse("""{"id":"${"a".repeat(16)}","name":"x","port":1,"app":"desktop"}""", "h")!!.desktop); assertTrue(!CastFound.parse("""{"id":"${"a".repeat(16)}","name":"x","port":1}""", "h")!!.desktop)
    }
}
