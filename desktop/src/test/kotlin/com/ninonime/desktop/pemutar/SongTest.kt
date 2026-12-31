package com.ninonime.desktop.pemutar

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Spectrum
import com.ninonime.desktop.account.Songs
import com.ninonime.desktop.music.SongFiles
import com.ninonime.desktop.music.SongPlayer
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Surface
import org.junit.Assume.assumeTrue

/** Musik Profil dengan mpv sungguhan. Lagu ujinya 45 detik: 20 detik nada 220 Hz, lalu nada 3000 Hz. */
class SongTest {
    private val dir = Files.createTempDirectory("lagu uji").toFile()
    private fun song() = File(dir, "lagu.ogg").also { f -> javaClass.getResourceAsStream("/uji/lagu.ogg")!!.use { i -> f.outputStream().use { i.copyTo(it) } } }
    private fun top(b: ByteArray, second: Int): Int {
        val at = second * SongFiles.RATE * SongFiles.FRAME
        val v = Spectrum(SongFiles.RATE).of { i -> ((b[at + i * 4].toInt() and 255) or (b[at + i * 4 + 1].toInt() shl 8)) / 32768f }
        return v.indices.maxByOrNull { v[it] }!!
    }

    @Test fun `potongan 30 detik diambil dari titik yang dipilih`() = runBlocking {
        assumeTrue("butuh NINO_MPV", SongFiles.ready)
        val f = song(); assertTrue(SongFiles.length(f) in 44_900..45_100)
        val b = SongFiles.clip(f, 10_000); assertEquals(30.0, b.size / (SongFiles.RATE * 4.0), .1)
        assertTrue(top(b, 2) < 10 && top(b, 15) > 15, "${top(b, 2)} ${top(b, 15)}")
        assertEquals("audio/ogg", Songs.check(f).mime)
    }

    @Test fun `alamat asing dan berkas palsu ditolak`() = runBlocking<Unit> {
        assertTrue(SongFiles.allowed("https://audio-ssl.itunes.apple.com/itunes-assets/a/b.m4a")); for (d in listOf("id", "site")) assertTrue(SongFiles.allowed("https://musik.ninokuu.$d/m/u/a.mp3"))
        for (bad in listOf("http://audio-ssl.itunes.apple.com/a", "https://contoh.com/a.mp3", "file:///a.mp3", "https://musik.ninokuu.id.jahat.com/m/u/a.mp3", "https://musik.ninokuu.id/b/u/a.mp4", "https://audio-ssl.itunes.apple.com.jahat.id/a")) { assertFalse(SongFiles.allowed(bad), bad); assertFailsWith<ApiError> { SongFiles.file(bad) } }
        assertFailsWith<ApiError> { Songs.check(File(dir, "a.txt").apply { writeText("a") }) }
        assumeTrue("butuh NINO_MPV", SongFiles.ready)
        val list = File(dir, "palsu.mp3").apply { writeText("#EXTM3U\n#EXTINF:5,\n${song().toURI()}\n") }
        assertFailsWith<ApiError> { Songs.check(list) }; assertFailsWith<ApiError> { SongFiles.clip(list, 0) }
    }

    /** PC tanpa perangkat suara: gagal dengan pesan, bukan menggantung. Dengan perangkat suara: berbunyi, bisa dijeda dan dilanjutkan. */
    @Test fun `pemutar berbunyi atau gagal dengan rapi`() = runBlocking(Dispatchers.Default) {
        val p = SongPlayer(this); var why: String? = null
        p.play("a", onFail = { why = it }) { ByteArray(SongFiles.RATE * 4 * 2) }
        // membuka perangkat suara di mesin uji kadang lama, jadi ditunggu sampai berbunyi atau gagal
        for (i in 1..100) { if (why != null || p.bands() != null) break; delay(60) }
        if (why == null) { assertTrue(p.playing, "tidak berbunyi"); assertTrue(p.bands() != null); p.pause(); assertFalse(p.playing); assertEquals("a", p.id); p.toggle(); assertTrue(p.playing) } else println("tanpa perangkat suara: $why")
        p.stop(); assertNull(p.id); assertFalse(p.playing)
    }

    @Test fun `foto single jadi persegi kecil`() {
        val b = Surface.makeRasterN32Premul(1600, 900).use { it.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes }
        val out = Songs.square(b); assertTrue(out.size <= 140_000); Image.makeFromEncoded(out).use { assertEquals(480 to 480, it.width to it.height) }
        assertFailsWith<ApiError> { Songs.square(ByteArray(40)) }
    }
}
