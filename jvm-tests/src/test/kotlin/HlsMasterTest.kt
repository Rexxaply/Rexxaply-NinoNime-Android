import com.ninonime.app.data.source.drama.HlsMaster
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class HlsMasterTest {
    private val master = """
        #EXTM3U
        #EXT-X-STREAM-INF:BANDWIDTH=800000,RESOLUTION=854x480
        480/index.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=2500000,RESOLUTION=1920x1080
        1080/index.m3u8
        #EXT-X-STREAM-INF:BANDWIDTH=1400000,RESOLUTION=1280x720
        720/index.m3u8
    """.trimIndent()
    private val media = "#EXTM3U\n#EXT-X-TARGETDURATION:6\n#EXTINF:6.0,\nseg0.pict\n#EXT-X-ENDLIST"

    @Test fun detectsMasterAndHeights() {
        assertTrue(HlsMaster.isMaster(master))
        assertEquals(listOf(1080, 720, 480), HlsMaster.variantHeights(master))
        assertTrue(!HlsMaster.isMaster(media))
    }

    @Test fun extractsEscapedUrlsFromJson() {
        val json = """{"status":"success","fileUrl":"https:\/\/cdn.x\/v\/480.m3u8","master":"https://cdn.x/v/master.m3u8?t=1"}"""
        assertEquals(listOf("https://cdn.x/v/480.m3u8", "https://cdn.x/v/master.m3u8?t=1"), HlsMaster.m3u8Urls(json))
    }

    @Test fun masterCandidatesSameFolderThenParent() {
        val u = "https://stream.playcdn.de/playlist/60b9/2/480.m3u8?x=1"
        assertEquals(
            listOf(
                "https://stream.playcdn.de/playlist/60b9/2/master.m3u8?x=1", "https://stream.playcdn.de/playlist/60b9/2/index.m3u8?x=1",
                "https://stream.playcdn.de/playlist/60b9/2/playlist.m3u8?x=1",
                "https://stream.playcdn.de/playlist/60b9/master.m3u8?x=1", "https://stream.playcdn.de/playlist/60b9/index.m3u8?x=1",
                "https://stream.playcdn.de/playlist/60b9/playlist.m3u8?x=1",
            ),
            HlsMaster.masterCandidates(u),
        )
        assertEquals(emptyList(), HlsMaster.masterCandidates("480.m3u8"))
    }

    @Test fun siblingCandidatesPlaycdnPattern() {
        val c = HlsMaster.siblingCandidates("https://s.playcdn.de/playlist/h/2/480.m3u8?x=1")
        assertEquals(
            listOf(
                "https://s.playcdn.de/playlist/h/0/480.m3u8?x=1", "https://s.playcdn.de/playlist/h/1/480.m3u8?x=1",
                "https://s.playcdn.de/playlist/h/3/480.m3u8?x=1", "https://s.playcdn.de/playlist/h/4/480.m3u8?x=1",
                "https://s.playcdn.de/playlist/h/2/1080.m3u8?x=1", "https://s.playcdn.de/playlist/h/2/720.m3u8?x=1",
                "https://s.playcdn.de/playlist/h/2/360.m3u8?x=1",
            ),
            c,
        )
    }

    @Test fun mediaPlaylistSegmentAndKey() {
        assertTrue(HlsMaster.isMediaPlaylist(media))
        assertEquals("https://cdn.x/v/2/seg0.pict", HlsMaster.firstSegment(media, "https://cdn.x/v/2/480.m3u8?x=1"))
        assertTrue(!HlsMaster.isEncrypted(media))
        assertTrue(HlsMaster.isEncrypted("#EXTM3U\n#EXT-X-KEY:METHOD=AES-128,URI=\"k\"\n#EXTINF:6,\ns.ts"))
        assertTrue(!HlsMaster.isEncrypted("#EXTM3U\n#EXT-X-KEY:METHOD=NONE\n#EXTINF:6,\ns.ts"))
    }

    private fun hex(s: String) = s.chunked(2).map { it.toInt(16).toByte() }.toByteArray()

    @Test fun readsHeightFromH264Sps() {
        // SPS asli keluaran x264 (ffmpeg testsrc), diawali sampah bungkus/TS seperti segmen .pict
        val junk = "474011100042f02500"
        assertEquals(1080, HlsMaster.h264Height(hex(junk + "00000167640028acd940780227e5c044000003000400000300503c60c65800")))
        assertEquals(720, HlsMaster.h264Height(hex(junk + "0000016764001facd9405005bb011000000300100000030140f183196000")))
        assertEquals(480, HlsMaster.h264Height(hex(junk + "00000167640016acd940d83de6f011000003000100000300140f162d9600")))
        assertEquals(null, HlsMaster.h264Height(hex("474011100042f025000000016588")))
    }

    @Test fun heightFromFileName() {
        assertEquals(1080, HlsMaster.heightFromName("https://s/p/h/2/1080.m3u8?x=1"))
        assertEquals(720, HlsMaster.heightFromName("https://s/p/h/2/720p.m3u8"))
        assertEquals(null, HlsMaster.heightFromName("https://s/p/h/2/index.m3u8"))
    }

    @Test fun pickVariantsFallsBackToNameDedupesBySegmentAndSorts() {
        val p = listOf(
            HlsMaster.Probe("https://s/h/2/480.m3u8", "https://s/h/2/480/seg0.pict", null),
            HlsMaster.Probe("https://s/h/2/1080.m3u8", "https://s/h/2/1080/seg0.pict", null),
            HlsMaster.Probe("https://s/h/2/720.m3u8", "https://s/h/2/720/seg0.pict", null),
            HlsMaster.Probe("https://s/h/2/360.m3u8", "https://s/h/2/360/seg0.pict", null),
            HlsMaster.Probe("https://s/h/0/480.m3u8", "https://s/h/2/480/seg0.pict", null),   // segmen sama = duplikat
        )
        val r = HlsMaster.pickVariants(p)
        assertEquals(listOf(1080, 720, 480, 360), r.map { it.height })
        assertEquals("https://s/h/2/480.m3u8", r[2].url)
    }

    @Test fun pickVariantsPrefersSpsHeight() {
        // 480.m3u8 ternyata berisi 1080p (SPS) → satu entri 1080 (dari SPS), bukan dua
        val p = listOf(
            HlsMaster.Probe("https://s/h/2/480.m3u8", "https://s/h/a.pict", 1080),
            HlsMaster.Probe("https://s/h/2/1080.m3u8", "https://s/h/b.pict", null),
            HlsMaster.Probe("https://s/h/2/720.m3u8", "https://s/h/c.pict", 720),
        )
        assertEquals(listOf("https://s/h/2/480.m3u8" to 1080, "https://s/h/2/720.m3u8" to 720), HlsMaster.pickVariants(p).map { it.url to it.height })
    }
}
