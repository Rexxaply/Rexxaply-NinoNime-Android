import com.ninonime.app.data.Mp4Metadata
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class Mp4MetadataTest {
    private val gps = "-02.2100+113.9200/"
    private fun t(s: String) = s.toByteArray(Charsets.ISO_8859_1)
    private fun box(type: String, vararg kids: ByteArray): ByteArray {
        val body = kids.fold(ByteArray(0)) { a, b -> a + b }
        return ByteArrayOutputStream().also { o -> DataOutputStream(o).run { writeInt(body.size + 8); write(t(type)); write(body) } }.toByteArray()
    }
    private fun box64(type: String, body: ByteArray) =
        ByteArrayOutputStream().also { o -> DataOutputStream(o).run { writeInt(1); write(t(type)); writeLong(body.size + 16L); write(body) } }.toByteArray()
    private fun ByteArray.has(s: String) = String(this, Charsets.ISO_8859_1).contains(s)
    private fun run(b: ByteArray): Pair<Boolean, ByteArray> {
        val f = File.createTempFile("mp4", ".mp4")
        try { f.writeBytes(b); val ok = Mp4Metadata.strip(f); return ok to f.readBytes() } finally { f.delete() }
    }
    private val ftyp = box("ftyp", t("isom"))
    private val frames = box("mdat", t("udta BINGKAI-VIDEO meta"))

    @Test fun lokasiHilangIsiUtuh() {
        val src = ftyp + box("moov", box("mvhd", t("HEAD")), box("trak", box("tkhd", t("JALUR")), box("udta", t(gps))),
            box("udta", box("\u00a9xyz", t(gps + "x".repeat(9000)))), box("meta", t(gps))) + box64("uuid", t(gps)) + frames
        val (ok, out) = run(src)
        assertTrue(ok); assertEquals(src.size, out.size); assertFalse(out.has(gps)); assertFalse(out.has("\u00a9xyz"))
        assertTrue(out.has("HEAD") && out.has("JALUR"))
        assertTrue(out.takeLast(frames.size).toByteArray().contentEquals(frames))
    }

    @Test fun tanpaMetadataTidakBerubah() { val src = ftyp + box("moov", box("mvhd", t("HEAD"))) + frames; val (ok, out) = run(src); assertTrue(ok); assertTrue(out.contentEquals(src)) }

    @Test fun susunanRusakDitolak() {
        assertFalse(run(ByteArray(0)).first)
        assertFalse(run(ftyp + frames).first)
        assertFalse(run(ftyp + box("moov", byteArrayOf(0, 0, 0, 100), t("udta$gps"))).first)
        assertFalse(run(ftyp + byteArrayOf(0, 0, 0, 1) + t("moov") + ByteArray(8) { -1 }).first)
        assertFalse(Mp4Metadata.strip(File("/tidak/ada.mp4")))
    }

    @Test fun ekorRusakSesudahMoovDiterima() { val (ok, out) = run(ftyp + box("moov", box("udta", t(gps))) + byteArrayOf(0, 0, 0, 99) + t("AAAA")); assertTrue(ok); assertFalse(out.has(gps)) }
}
