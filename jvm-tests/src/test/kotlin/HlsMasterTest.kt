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

    @Test fun masterCandidatesKeepQueryAndSkipSelf() {
        assertEquals(
            listOf("https://cdn.x/v/master.m3u8?t=9", "https://cdn.x/v/playlist.m3u8?t=9"),
            HlsMaster.masterCandidates("https://cdn.x/v/index.m3u8?t=9"),
        )
        assertEquals(emptyList(), HlsMaster.masterCandidates("480.m3u8"))
    }
}
