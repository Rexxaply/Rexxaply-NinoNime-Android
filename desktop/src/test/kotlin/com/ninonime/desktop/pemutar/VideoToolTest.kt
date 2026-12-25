package com.ninonime.desktop.pemutar

import com.ninonime.app.data.ApiError
import com.ninonime.app.data.BannerRules
import com.ninonime.desktop.images.BannerCut
import com.ninonime.desktop.images.VideoTool
import com.ninonime.desktop.player.MpvRun
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue

/** Mengolah video banner dengan mpv sungguhan; di Windows memakai mpv yang ikut dipasang. */
class VideoToolTest {
    private val dir = Files.createTempDirectory("pangkas uji").toFile()        // ada spasinya, seperti nama pengguna Windows
    private fun video() = File(dir, "video.mp4").also { f -> javaClass.getResourceAsStream("/contoh.mp4")!!.use { i -> f.outputStream().use { i.copyTo(it) } } }

    @Test fun `video dipotong jadi banner sesuai aturan HP`() = runBlocking {
        assumeTrue("butuh NINO_MPV", VideoTool.ready)
        val v = VideoTool.probe(video()); assertEquals(listOf(960, 540, 0), listOf(v.info.w, v.info.h, v.turn)); assertTrue(v.info.durMs in 399_000..401_000, "${v.info.durMs}")
        val out = BannerCut.make(video(), v, 100_000, 105_000, 1f, .5f, File(dir, "jadi.mp4"))
        assertTrue(out.length() in 10_000..BannerRules.MAX_BYTES, "${out.length()}")
        val r = VideoTool.probe(out); assertEquals(listOf(674, 538), listOf(r.info.w, r.info.h)); assertTrue(r.info.durMs in 4_800..5_200, "${r.info.durMs}")
        // hasilnya diurai lagi untuk diputar
        val frames = File(dir, "gambar"); assertTrue(VideoTool.frames(out, frames, 24, 720, 0, 8.6))
        val files = frames.listFiles()!!.sortedBy { it.name }; assertTrue(files.size in 115..125, "${files.size}")
        org.jetbrains.skia.Image.makeFromEncoded(files[30].readBytes()).use { assertEquals(720, it.width) }
    }

    @Test fun `metadata video asal tidak ikut ke banner`() = runBlocking {
        assumeTrue("butuh NINO_MPV", VideoTool.ready)
        val tagged = File(dir, "bertanda.mp4")
        assertTrue(MpvRun.run(60, listOf("--no-audio", "--length=2", "--o=${tagged.path}", "--of=mp4", "--ovc=libx264", "--oset-metadata=title=LOKASI-RUMAH"), video()))
        fun has(f: File) = String(f.readBytes(), Charsets.ISO_8859_1).contains("LOKASI-RUMAH")
        assertTrue(has(tagged), "contohnya tidak bertanda")
        assertFalse(has(BannerCut.make(tagged, VideoTool.probe(tagged), 0, 1_500, .5f, .5f, File(dir, "bersih.mp4"))))
    }

    @Test fun `berkas selain video ditolak`() = runBlocking<Unit> {
        assumeTrue("butuh NINO_MPV", VideoTool.ready)
        val list = File(dir, "palsu.mp4").apply { writeText("#EXTM3U\n#EXTINF:5,\n${video().toURI()}\n") }
        assertFailsWith<ApiError> { VideoTool.probe(list) }
    }
}
