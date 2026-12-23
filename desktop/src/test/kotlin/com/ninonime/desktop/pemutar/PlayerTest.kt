package com.ninonime.desktop.pemutar

import android.content.Context
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layar.Sample
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.player.Servers
import com.ninonime.desktop.player.StreamSource
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PlayerTest {
    private fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)

    @Test fun `server dipilih dan digilir`() {
        val web = VideoStream("WEB", "", "https://a/embed", isEmbed = true); val good = VideoStream("PixelDrain", "720p", "https://a/v.mp4", variants = listOf(VideoVariant("1080p", 1080, "https://a/x.mp4"), VideoVariant("720p", 720, "https://a/v.mp4")))
        assertFalse(Servers.playable(web)); assertTrue(Servers.playable(good)); assertEquals(1, Servers.firstVariant(good)); assertEquals(-1, Servers.firstVariant(web))
        assertEquals(0, Servers.next(3, 2, setOf(2))); assertEquals(1, Servers.next(3, 2, setOf(2, 0))); assertNull(Servers.next(3, 2, setOf(0, 1, 2)))
        val m = Servers.media(good, 0, "x", 5); assertEquals("https://a/x.mp4", m.url); assertTrue(m.headers["User-Agent"]!!.isNotEmpty())
    }

    /** Alur lengkap dengan mpv sungguhan: server pertama ditolak lalu pindah sendiri, riwayat tersimpan, episode berikutnya, dan ditutup. */
    @Test fun `menonton dari awal sampai ditutup`() {
        assumeTrue("butuh NINO_MPV", File(System.getenv("NINO_MPV").orEmpty()).isFile)
        val d = Files.createTempDirectory("nn").toFile(); Boot.context = Context(d, d); Supa.init(Boot.context)
        val a = Sample.anime(0, 900_000).copy(type = "TV", eps = 12)
        // proxy pemutar menolak alamat lokal, jadi uji ini langsung ke servernya
        VideoServer().use { s ->
            Player.extraArgs = listOf("--vo=null", "--ao=null", "--http-proxy=")
            Player.source = object : StreamSource {
                override suspend fun streams(a: Anime, n: Int, info: EpInfo?) = listOf(VideoStream("Pertama", "720p", "${s.base}/tolak-$n.mp4"), VideoStream("WEB", "", "${s.base}/e", isEmbed = true), VideoStream("Kedua", "720p", "${s.base}/contoh.mp4"))
            }
            try {
                ui { Player.watch(a, 3); Player.attach(0) }
                waitFor("gambar pertama") { Player.phase is Phase.Playing && Player.durMs > 0 && Player.posMs > 500 }
                assertEquals(1, Player.server); assertEquals(setOf(0), Player.failed); assertEquals(1, Player.hidden); assertEquals(4, Player.nextEpisode); assertEquals(3, WatchHistory.entries.first().episode)
                ui { Player.key("l") }; waitFor("maju 10 detik") { Player.posMs > 9_000 }
                ui { Player.key("SPACE") }; waitFor("tersimpan saat dijeda") { WatchHistory.entries.first().let { it.posMs > 9_000 && it.durMs > 390_000 } }
                ui { Player.key("n") }; waitFor("episode berikutnya") { Player.episode == 4 && Player.phase is Phase.Playing }
                ui { Player.openEpisode(3) }; waitFor("dilanjutkan dari posisi terakhir") { Player.episode == 3 && Player.phase is Phase.Playing && Player.posMs > 9_000 }
                ui { Player.close() }; assertFalse(Player.open); assertEquals(3, WatchHistory.entries.first().episode)
            } finally { ui { Player.close() }; Player.extraArgs = emptyList() }
        }
    }
}
