import com.ninonime.app.ui.player.VideoRes
import com.ninonime.app.ui.player.VideoTrack
import kotlin.test.Test
import kotlin.test.assertEquals

class VideoResTest {
    @Test fun `film layar lebar 1080p tidak lagi ditulis 800p`() {
        assertEquals(1080, VideoRes.of(1920, 800))
        assertEquals(1080, VideoRes.of(1920, 1080))
        assertEquals(1080, VideoRes.of(1912, 796))
        assertEquals(1080, VideoRes.of(1440, 1080))      // 4:3
        assertEquals(1080, VideoRes.of(1080, 1920))      // tegak
    }

    @Test fun `resolusi lain`() {
        assertEquals(2160, VideoRes.of(3840, 1600))
        assertEquals(1440, VideoRes.of(2560, 1072))
        assertEquals(720, VideoRes.of(1280, 720))
        assertEquals(720, VideoRes.of(1280, 534))
        assertEquals(720, VideoRes.of(1600, 900))
        assertEquals(540, VideoRes.of(960, 540))
        assertEquals(480, VideoRes.of(854, 480))
        assertEquals(480, VideoRes.of(848, 352))
        assertEquals(480, VideoRes.of(640, 480))
        assertEquals(360, VideoRes.of(640, 360))
    }

    @Test fun `ukuran tidak lengkap`() {
        assertEquals(0, VideoRes.of(-1, -1))
        assertEquals(0, VideoRes.of(1920, 0))
        assertEquals(720, VideoRes.of(-1, 720))
    }

    @Test fun `pilihan resolusi memuat 1080p dari master layar lebar`() {
        val master = listOf(640 to 266, 1280 to 534, 1920 to 800)
        val tracks = master.mapIndexed { i, (w, h) -> VideoTrack(0, i, VideoRes.of(w, h), 1_000_000 * (i + 1)) }
        assertEquals(listOf(1080, 720, 360), VideoRes.choices(tracks).map { it.res })
        assertEquals(2, VideoRes.choices(tracks).first().track)
    }

    @Test fun `resolusi kembar memakai bitrate terbesar dan ukuran tak dikenal dibuang`() {
        val tracks = listOf(VideoTrack(0, 0, 1080, 2_000_000), VideoTrack(0, 1, 1080, 5_000_000), VideoTrack(0, 2, 0, 9_000_000))
        assertEquals(listOf(tracks[1]), VideoRes.choices(tracks))
    }

    @Test fun `layar kecil tidak menahan mode Otomatis di bawah 1080p`() {
        assertEquals(1920 to 1080, VideoRes.autoViewport(1280, 800))
        assertEquals(1920 to 1080, VideoRes.autoViewport(720, 1600))
        assertEquals(2400 to 1080, VideoRes.autoViewport(1080, 2400))
        assertEquals(2560 to 1600, VideoRes.autoViewport(2560, 1600))
    }
}
