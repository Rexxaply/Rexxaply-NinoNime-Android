import com.ninonime.app.data.cast.CastErrors
import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastPc
import com.ninonime.app.data.cast.CastSession
import com.ninonime.app.data.cast.CastProof
import com.ninonime.app.data.cast.CastState
import com.ninonime.app.data.cast.CastTrack
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class CastModelsTest {
    /** Berkas yang sama diuji di pc/cast: HP dan PC harus menghitung bukti yang identik, kalau tidak pemasangan selalu gagal. */
    @Test fun `bukti kode sama dengan PC`() {
        val file = listOf("../pc/cast/testdata/pasang.json", "pc/cast/testdata/pasang.json").map(::File).first { it.exists() }
        val o = Json.parseToJsonElement(file.readText()) as JsonObject
        fun s(k: String) = (o[k] as JsonPrimitive).content
        val key = CastProof.key(s("kode"), s("sidik_jari"), s("nonce"))
        assertEquals(s("bukti_hp"), CastProof.proof(key, "hp"))
        assertEquals(s("bukti_pc"), CastProof.proof(key, "pc|" + s("token")))
    }

    @Test fun `jawaban pencarian yang aneh diabaikan`() {
        val ok = CastFound.parse("""{"v":1,"name":"LAPTOP\n","id":"0123456789abcdef","port":47821}""", "192.168.1.5")
        assertEquals(CastFound("0123456789abcdef", "LAPTOP", "192.168.1.5", 47821), ok)
        for (bad in listOf("", "x", "[]", """{"name":"A","id":"zz","port":1}""", """{"id":"0123456789abcdef","port":0}""", """{"id":"0123456789abcdef","port":"a"}"""))
            assertNull(CastFound.parse(bad, "h"), bad)
    }

    @Test fun `PC tersimpan bisa dibaca lagi, data rusak dibuang`() {
        val pc = CastPc("0123456789abcdef", "LAPTOP", "192.168.1.5", 47821, "a".repeat(64), "t")
        assertEquals(listOf(pc), CastPc.parseList(CastPc.toJson(listOf(pc))))
        assertTrue(CastPc.parseList(CastPc.toJson(listOf(pc.copy(token = ""), pc.copy(fp = "x")))).isEmpty())
        assertTrue(CastPc.parseList(null).isEmpty()); assertTrue(CastPc.parseList("{rusak").isEmpty())
    }

    @Test fun `keadaan PC`() {
        val s = CastState.parse(Json.parseToJsonElement("""{"state":"error","cast_id":3,"pos_ms":1000,"dur_ms":0,"volume":150,"error":"Server video menolak PC (HTTP 403).","http":403}""") as JsonObject)
        assertEquals(CastState("error", 3, 1000, 0, 100, "Server video menolak PC (HTTP 403).", 403), s)
    }

    @Test fun `sesi cast tersimpan dikenali lagi hanya untuk pemutaran yang sama`() {
        val c = CastSession("0123456789abcdef", 1_797_935_742, "akun", -42, "Judul \"A\"", "https://x/c.jpg", "DRAMA", "vip", "/k", 1005, 24, "NinoNime 1", "1080p", at = 1_000)
        assertEquals(c, CastSession.parse(c.json().toString()))
        for (bad in listOf(null, "", "{rusak", "[]", "{}", c.copy(pcId = "").json().toString(), c.copy(castId = 0).json().toString(), c.copy(episode = 0).json().toString()))
            assertNull(CastSession.parse(bad), bad)
        val s = CastState("playing", c.castId, 5, 10, 100, "", 0)
        assertTrue(c.same(s)); assertEquals(false, c.same(s.copy(castId = c.castId + 1)))
        for (st in listOf("playing", "paused", "buffering", "loading")) assertTrue(s.copy(state = st).live, st)
        for (st in listOf("idle", "ended", "closed", "error", "")) assertEquals(false, s.copy(state = st).live, st)
        assertTrue(c.fresh(1_000)); assertTrue(c.fresh(3_600_000)); assertEquals(false, c.fresh(13 * 3_600_000L)); assertEquals(false, c.fresh(0))
    }

    @Test fun `galat sebelum terkirim dibedakan dari yang sesudahnya`() {
        assertTrue(CastErrors.beforeSend(java.net.ConnectException("Failed to connect to /192.168.1.5:47821")))
        assertTrue(CastErrors.beforeSend(java.net.SocketTimeoutException("failed to connect to /192.168.1.5 (port 47821) after 4000ms")))
        assertTrue(CastErrors.beforeSend(java.net.SocketException("Binding socket to network 103 failed: EPERM (Operation not permitted)")))
        // perintah putar yang sudah terkirim tidak boleh diulang diam-diam
        assertEquals(false, CastErrors.beforeSend(java.net.SocketTimeoutException("timeout")))
        assertEquals(false, CastErrors.beforeSend(java.net.SocketException("Connection reset")))
        assertTrue(CastErrors.text(java.net.ConnectException("x"), "192.168.1.5:47821").contains("firewall"))
        assertTrue(CastErrors.text(javax.net.ssl.SSLHandshakeException("sertifikat PC berubah"), "h").contains("sertifikat PC berubah"))
    }

    @Test fun `kendali dari PC baru terbaca, PC lama dikenali`() {
        val s = CastState.parse(Json.parseToJsonElement("""{"state":"playing","cast_id":3,"volume":40,"muted":true,"fullscreen":false,"locked":true,"ask":8,"pinned":false,
            "subs":[{"id":1,"label":"Indonesia","selected":true},{"id":0,"label":"rusak"}],"audios":[{"id":2,"label":"Jepang","selected":true}]}""") as JsonObject)
        assertEquals(listOf(CastTrack(1, "Indonesia", true)), s.subs)
        assertEquals("Jepang", s.audios.single().label)
        assertEquals(listOf<Any?>(true, false, true, 8, false), listOf(s.muted, s.full, s.locked, s.ask, s.pinned))
        assertEquals(null, CastState.parse(Json.parseToJsonElement("""{"state":"playing"}""") as JsonObject).full)
    }
}
