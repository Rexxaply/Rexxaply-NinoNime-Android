import com.ninonime.app.data.clip.ClipMath
import com.ninonime.app.data.clip.ClipMath.Kind
import com.ninonime.app.data.clip.ClipMath.Target
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ClipMathTest {
    @Test fun hlsDetection() {
        assertEquals(Kind.HLS, ClipMath.kindOf("https://cdn.x/v/z1/abc/config-3.json?t=tok", hlsFlag = true))      // master Pentos tanpa .m3u8
        assertEquals(Kind.HLS, ClipMath.kindOf("https://a.b/x/index.M3U8?k=1", false))
        assertEquals(Kind.HLS, ClipMath.kindOf("https://a.b/play?u=master.m3u8", false))
        assertEquals(Kind.DASH, ClipMath.kindOf("https://a.b/x/manifest.mpd", false))
        assertEquals(Kind.OTHER, ClipMath.kindOf("https://a.b/x/ep1.mp4?t=1", false))
        assertEquals(Kind.OTHER, ClipMath.kindOf("https://cdn.x/v/z1/abc/config-3.json?t=tok", false))
        // KissKH memberi MP4 R2 bertanda tangan; HANYA tanda `.m3u8` yang boleh membuatnya dianggap HLS (bug DK: dulu selalu true)
        assertEquals(
            Kind.OTHER,
            ClipMath.kindOf("https://1aa.eu.r2.cloudflarestorage.com/hls03/6061/Blind.2021.Ep16.mp4?X-Amz-Expires=604800", false),
        )
        assertEquals(Kind.HLS, ClipMath.kindOf("https://1aa.eu.r2.cloudflarestorage.com/hls03/6061/master.m3u8", true))
    }

    @Test fun localUrls() {
        assertTrue(ClipMath.isLocal("file:///data/clip.mp4")); assertTrue(ClipMath.isLocal("content://media/1"))
        assertFalse(ClipMath.isLocal("https://a.b/c.mp4"))
    }

    @Test fun xAndMsMapping() {
        assertEquals(60_000L, ClipMath.xToMs(500f, 1000f, 0L, 120_000L))
        assertEquals(30_000L, ClipMath.xToMs(-20f, 1000f, 30_000L, 120_000L))           // dijepit ke tepi kiri
        assertEquals(150_000L, ClipMath.xToMs(5000f, 1000f, 30_000L, 120_000L))         // dijepit ke tepi kanan
        assertEquals(0.5f, ClipMath.msToFrac(90_000L, 30_000L, 120_000L))
        assertEquals(0f, ClipMath.msToFrac(10L, 30_000L, 120_000L))
        assertEquals(0L, ClipMath.xToMs(10f, 0f, 0L, 120_000L))                          // lebar nol tidak membagi nol
    }

    @Test fun pickHandle() {
        assertEquals(Target.START, ClipMath.pick(102f, 100f, 300f, 200f, 20f))
        assertEquals(Target.END, ClipMath.pick(295f, 100f, 300f, 200f, 20f))
        assertEquals(Target.PLAYHEAD, ClipMath.pick(200f, 100f, 300f, 200f, 20f))
        assertEquals(Target.PLAYHEAD, ClipMath.pick(500f, 100f, 300f, 200f, 20f))       // di luar pegangan: geser playhead
        assertEquals(Target.START, ClipMath.pick(100f, 100f, 300f, 100f, 20f))          // berimpit: pegangan didahulukan
    }

    @Test fun clampRange() {
        // awal: panjang minimal 3 dtk, maksimal 60 dtk, tak negatif
        assertEquals(17_000L, ClipMath.clampStart(19_000L, 20_000L, 3_000L, 60_000L))
        assertEquals(40_000L, ClipMath.clampStart(10_000L, 100_000L, 3_000L, 60_000L))
        assertEquals(0L, ClipMath.clampStart(-5_000L, 20_000L, 3_000L, 60_000L))
        // akhir: minimal 3 dtk, maksimal 60 dtk, tak lewat durasi
        assertEquals(13_000L, ClipMath.clampEnd(11_000L, 10_000L, 600_000L, 3_000L, 60_000L))
        assertEquals(70_000L, ClipMath.clampEnd(200_000L, 10_000L, 600_000L, 3_000L, 60_000L))
        assertEquals(50_000L, ClipMath.clampEnd(200_000L, 10_000L, 50_000L, 3_000L, 60_000L))
        assertEquals(15_000L, ClipMath.clampHead(99_000L, 5_000L, 15_000L))
        assertEquals(5_000L, ClipMath.clampHead(0L, 5_000L, 15_000L))
    }

    @Test fun clampRangeNinetySecondLimit() {
        // batas maksimal Clip 90 dtk (ClipExporter.MAX_MS)
        assertEquals(10_000L, ClipMath.clampStart(0L, 100_000L, 3_000L, 90_000L))
        assertEquals(100_000L, ClipMath.clampEnd(500_000L, 10_000L, 600_000L, 3_000L, 90_000L))
        assertEquals(60_000L, ClipMath.clampEnd(200_000L, 10_000L, 60_000L, 3_000L, 90_000L))
        assertEquals(0L, ClipMath.clampStart(-1L, 80_000L, 3_000L, 90_000L))
    }

    @Test fun bufferAndLabel() {
        assertEquals(0.5f, ClipMath.bufferFrac(50_000L, 100_000L, 0.2f))
        assertEquals(0.3f, ClipMath.bufferFrac(10_000L, 100_000L, 0.3f))                  // tak pernah di belakang progres
        assertEquals(0f, ClipMath.bufferFrac(10_000L, 0L, 0.3f))
        assertEquals(1f, ClipMath.bufferFrac(500_000L, 100_000L, 0f))
        assertEquals("0:00 / 0:08", ClipMath.relLabel(5_000L, 5_000L, 13_000L))
        assertEquals("0:03 / 0:15", ClipMath.relLabel(63_500L, 60_000L, 75_000L))
    }
}
