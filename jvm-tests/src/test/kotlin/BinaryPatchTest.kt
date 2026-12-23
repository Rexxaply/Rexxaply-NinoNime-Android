import com.ninonime.app.data.BinaryPatch
import com.ninonime.app.data.UpdateFile
import java.io.ByteArrayOutputStream
import java.io.DataOutputStream
import java.io.File
import java.nio.file.Files
import java.util.zip.DeflaterOutputStream
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import org.junit.Assume.assumeTrue

class BinaryPatchTest {
    private val dir = Files.createTempDirectory("tambal").toFile()
    private val old = Random(3).nextBytes(200_000)
    private val oldFile = File(dir, "lama").apply { writeBytes(old) }

    /** Langkah: (letak di berkas lama, data yang dijumlahkan, data baru). */
    private fun patch(total: Long, vararg steps: Triple<Long, ByteArray, ByteArray>): File {
        val o = ByteArrayOutputStream(); o.write("NNT1".toByteArray())
        DataOutputStream(DeflaterOutputStream(o)).use { s -> s.writeLong(total); for ((at, add, copy) in steps) { s.writeLong(at); s.writeInt(add.size); s.writeInt(copy.size); s.write(add); s.write(copy) } }
        return File(dir, "tambalan").apply { writeBytes(o.toByteArray()) }
    }
    private fun make(p: File) = File(dir, "baru").also { BinaryPatch.apply(oldFile, p, it) }.readBytes()

    @Test fun rebuildsFromOldPieces() {
        val add = ByteArray(150_000); add[7] = 5; val fresh = Random(4).nextBytes(70_000)
        val want = old.copyOfRange(30_000, 180_000).also { it[7] = (it[7] + 5).toByte() } + fresh + old.copyOfRange(0, 10)
        assertContentEquals(want, make(patch(want.size.toLong(), Triple(30_000L, add, fresh), Triple(0L, ByteArray(10), ByteArray(0)))))
    }

    @Test fun damagedPatchIsRefused() {
        val good = patch(20, Triple(0L, ByteArray(20), ByteArray(0))).readBytes()
        for (b in listOf(good.copyOf(good.size / 2), ByteArray(30), "NNT1rusak".toByteArray(), ByteArray(0))) assertFailsWith<BinaryPatch.Broken> { make(File(dir, "x").apply { writeBytes(b) }) }
        assertFailsWith<BinaryPatch.Broken> { make(patch(20, Triple(199_990L, ByteArray(20), ByteArray(0)))) }        // di luar berkas lama
        assertFailsWith<BinaryPatch.Broken> { make(patch(20, Triple(0L, ByteArray(30), ByteArray(0)))) }              // lebih panjang dari yang diumumkan
        assertFailsWith<BinaryPatch.Broken> { make(patch(1L shl 40, Triple(0L, ByteArray(5), ByteArray(0)))) }
    }

    @Test fun wrongResultNeverBecomesAnUpdate() {
        val d = File(dir, "update"); val p = patch(20, Triple(0L, ByteArray(20), ByteArray(0)))
        assertFailsWith<BinaryPatch.Broken> { UpdateFile.build(d, "2.1", "0".repeat(64), {}) { BinaryPatch.apply(oldFile, p, it) } }; assertEquals(0, d.list()!!.size)
        val sha = UpdateFile.hash(File(dir, "s").apply { writeBytes(old.copyOf(20)) }) {}
        assertNull(UpdateFile.have(d, "2.1", sha) {}); File(d, "2.0.apk").writeBytes(old)
        assertContentEquals(old.copyOf(20), UpdateFile.build(d, "2.1", sha, {}) { BinaryPatch.apply(oldFile, p, it) }.readBytes())
        // berkas jadi itu langsung dikenali sebagai unduhan yang sudah selesai, dan versi lama tidak tertinggal
        assertEquals(listOf("2.1.apk"), d.list()!!.toList()); assertEquals("2.1.apk", UpdateFile.have(d, "2.1", sha) {}?.name); assertNull(UpdateFile.have(d, "2.1", "0".repeat(64)) {})
        assertEquals("2.1.apk", UpdateFile.save(d, "2.1", sha, 20, {}, {}) { error("tidak perlu mengunduh") }.name); assertFalse(File(d, "2.1.susun").exists())
    }

    /** Di CI: tambalan yang baru dibuat dicoba dengan APK sungguhan sebelum diterbitkan. */
    @Test fun realApk() {
        val env = System.getenv("TAMBAL").orEmpty(); assumeTrue("butuh TAMBAL", env.isNotEmpty())
        val (apk, before, made) = env.split(File.pathSeparator).map(::File)
        val patches = made.listFiles { f -> f.name.endsWith(".bin") }!!; val sha = UpdateFile.hash(apk) {}
        for (p in patches) { val f = UpdateFile.build(File(dir, "apk"), "uji", sha, {}) { BinaryPatch.apply(File(before, p.name.removePrefix("tambalan-").removeSuffix(".bin") + ".apk"), p, it) }; assertEquals(apk.length(), f.length()) }
        println("${patches.size} tambalan cocok")
    }
}
