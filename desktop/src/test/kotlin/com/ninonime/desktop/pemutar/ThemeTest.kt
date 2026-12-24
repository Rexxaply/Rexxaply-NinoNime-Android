package com.ninonime.desktop.pemutar

import android.content.Context
import com.ninonime.app.data.Supa
import com.ninonime.desktop.music.ThemePlayer
import com.ninonime.desktop.music.ThemePlayer.Audio
import com.ninonime.desktop.music.ThemePlayer.Source
import com.ninonime.desktop.player.PlayerFiles
import com.ninonime.desktop.ui.common.Toasts
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.Assume.assumeTrue

/** Lagu di tab Soundtrack dengan mpv sungguhan: header, menggeser, jeda, dan pindah sumber. Lagu ujinya 45 detik. */
class ThemeTest {
    private fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)
    private val ua = mapOf("User-Agent" to "UA Lagu")

    @Test fun `lagu berbunyi, bisa digeser, dan berganti sumber`() {
        assumeTrue("butuh NINO_MPV", PlayerFiles.mpv != null)
        val d = Files.createTempDirectory("lagu").toFile(); Supa.init(Context(d, d))
        ThemePlayer.extraArgs = listOf("--ao=null", "--http-proxy=")
        VideoServer().use { s ->
            try {
                // tautan bertanda tangan: tanpa User-Agent yang sama ditolak 403
                ui { ThemePlayer.press("a", "Lagu A", listOf(Source { Audio("${s.base}/kunci.ogg", ua, id = "v1") })) }
                assertTrue(ThemePlayer.loading); assertEquals("a", ThemePlayer.key)
                waitFor("lagu berbunyi") { ThemePlayer.playing && ThemePlayer.posMs > 300 && ThemePlayer.durMs > 0 }
                assertTrue(ThemePlayer.durMs in 44_500..45_500, "panjangnya ${ThemePlayer.durMs}"); assertEquals("", ThemePlayer.note)
                assertTrue(s.seen.filter { it.first == "/kunci.ogg" }.all { it.second["user-agent"] == "UA Lagu" })
                waitFor("keras suaranya terukur", 10) { ThemePlayer.level > .2f }
                // digeser maju, mundur, lalu dijeda: posisinya mengikuti dan berhenti
                for (to in listOf(30_000L, 5_000L)) { ui { ThemePlayer.seek(to) }; Thread.sleep(900); assertTrue(ThemePlayer.playing && abs(ThemePlayer.posMs - to) < 2_500, "ke $to, jadinya ${ThemePlayer.posMs}") }
                ui { ThemePlayer.press("a", "Lagu A", emptyList()) }; Thread.sleep(400); val at = ThemePlayer.posMs
                assertTrue(!ThemePlayer.playing && !ThemePlayer.loading); Thread.sleep(700); assertEquals(at, ThemePlayer.posMs)
                ui { ThemePlayer.press("a", "Lagu A", emptyList()) }; waitFor("dilanjutkan", 10) { ThemePlayer.playing && ThemePlayer.posMs > at }
                ui { ThemePlayer.loud(35) }; assertEquals(35, ThemePlayer.volume)

                // ditolak: dicoba sekali lagi dengan tautan baru, lalu sumber berikutnya beserta keterangannya
                var asked = 0; var failed = 0
                ui { ThemePlayer.press("b", "Lagu B", listOf(Source { asked++; Audio("${s.base}/tolak.ogg", ua, id = "v2") { failed++ } }, Source { throw ThemePlayer.NoAudio("tidak ada") }, Source("Versi TV") { Audio("${s.base}/lagu.ogg") })) }
                waitFor("pindah ke sumber berikutnya") { ThemePlayer.key == "b" && ThemePlayer.playing && ThemePlayer.posMs > 300 }
                assertEquals(listOf(2, 2), listOf(asked, failed)); assertEquals("Versi TV", ThemePlayer.note)
                assertTrue(s.seen.last { it.first == "/lagu.ogg" }.second["user-agent"] != "UA Lagu", "header lagu sebelumnya terbawa")

                // tautan pengganti untuk rekaman yang sama melanjutkan dari posisi terakhir; sampai habis = berhenti sendiri
                ui { ThemePlayer.seek(43_500) }; waitFor("selesai sendiri", 15) { ThemePlayer.key == null }; assertTrue(!ThemePlayer.playing && ThemePlayer.level == 0f)
                ui { ThemePlayer.press("c", "Lagu C", listOf(Source { null }, Source { throw ThemePlayer.NoAudio("Lagu ini belum ada di YouTube maupun iTunes.") })) }
                waitFor("semua sumber habis", 10) { ThemePlayer.key == null }; waitFor("alasannya ditampilkan", 5) { Toasts.last == "Lagu ini belum ada di YouTube maupun iTunes." }
                // ditekan lagi selagi mencari = batal
                ui { ThemePlayer.press("d", "Lagu D", listOf(Source { kotlinx.coroutines.delay(60_000); null })) }; assertTrue(ThemePlayer.loading)
                ui { ThemePlayer.press("d", "Lagu D", emptyList()) }; assertNull(ThemePlayer.key); assertTrue(!ThemePlayer.loading)
            } finally { ui { ThemePlayer.stop() }; ThemePlayer.shutdown(); ThemePlayer.extraArgs = emptyList() }
        }
    }

    @Test fun `keras suara dipetakan ke tinggi batang`() {
        assertEquals(listOf(0f, 0f, 1f), listOf(ThemePlayer.loudness(null), ThemePlayer.loudness(-90.0), ThemePlayer.loudness(-6.0))); assertTrue(ThemePlayer.loudness(-20.0) in .4f.. .8f)
        assertEquals(0f, ThemePlayer.loudness(Double.NEGATIVE_INFINITY))
    }
}
