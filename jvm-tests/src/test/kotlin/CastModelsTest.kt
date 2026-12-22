import com.ninonime.app.data.cast.CastErrors
import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastPc
import com.ninonime.app.data.cast.CastProof
import com.ninonime.app.data.cast.CastState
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
}
