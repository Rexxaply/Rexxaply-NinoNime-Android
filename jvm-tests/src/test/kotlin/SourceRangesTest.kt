import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.SourceRanges
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SourceRangesTest {
    private fun hit(id: Int) = SourceRanges.of(id)

    @Test fun malAndDemoHaveNoRange() {
        assertNull(hit(1)); assertNull(hit(52991)); assertNull(hit(199_999_999))
    }
    @Test fun eachSourceRange() {
        assertEquals(SourceRanges.Hit("kisskh", ContentCategory.DRAMA), hit(200_000_000))
        assertEquals(SourceRanges.Hit("kisskh", ContentCategory.DRAMA), hit(399_999_999))
        assertEquals(SourceRanges.Hit("vip", ContentCategory.DRAMA), hit(400_000_000))
        assertEquals(SourceRanges.Hit("vip", ContentCategory.DRAMA), hit(599_999_999))
        assertEquals(SourceRanges.Hit("blurayufr", ContentCategory.DRAMA), hit(600_000_000))
        assertEquals(SourceRanges.Hit("blurayufr", ContentCategory.DRAMA), hit(799_999_999))
        assertEquals(SourceRanges.Hit("drama", ContentCategory.DRAMA), hit(800_000_000))
        assertEquals(SourceRanges.Hit("drama", ContentCategory.DRAMA), hit(999_999_999))
        assertEquals(SourceRanges.Hit("kuronime", ContentCategory.ANIME), hit(1_000_000_000))
        assertEquals(SourceRanges.Hit("kuronime", ContentCategory.ANIME), hit(1_199_999_999))
        assertEquals(SourceRanges.Hit("anichin", ContentCategory.DONGHUA), hit(1_200_000_000))
        assertEquals(SourceRanges.Hit("anichin", ContentCategory.DONGHUA), hit(1_399_999_999))
        assertEquals(SourceRanges.Hit("nekopoi", ContentCategory.MATURE), hit(1_400_000_000))
        assertEquals(SourceRanges.Hit("animasu", ContentCategory.ANIME), hit(1_600_000_000))
        assertEquals(SourceRanges.Hit("samehadaku", ContentCategory.ANIME), hit(1_800_000_000))
        assertEquals(SourceRanges.Hit("samehadaku", ContentCategory.ANIME), hit(1_999_999_999))
        assertEquals(SourceRanges.Hit("nino3", ContentCategory.ANIME), hit(2_000_000_000))
        assertEquals(SourceRanges.Hit("nino3", ContentCategory.ANIME), hit(2_049_999_999))
        assertEquals(SourceRanges.Hit("nino4", ContentCategory.ANIME), hit(2_050_000_000))
        assertEquals(SourceRanges.Hit("nino4", ContentCategory.ANIME), hit(2_099_999_999))
        assertEquals(SourceRanges.Hit("alqanime", ContentCategory.ANIME), hit(2_100_000_000))
        assertEquals(SourceRanges.Hit("alqanime", ContentCategory.ANIME), hit(2_139_999_999))
        assertEquals(SourceRanges.Hit("tap2play", ContentCategory.DRAMA), hit(2_140_000_000))
        assertEquals(SourceRanges.Hit("tap2play", ContentCategory.DRAMA), hit(2_146_999_999))
    }
    @Test fun aboveAllRangesIsUnknown() {
        assertNull(hit(2_147_000_000)); assertNull(hit(Int.MAX_VALUE))
    }
    @Test fun stableIdFormulaStaysInsideItsRange() {
        // stableId = offset + (crc % 200 juta): nilai terendah & tertinggi tetap di rentang sumbernya
        for (off in listOf(SourceRanges.KISSKH, SourceRanges.VIP, SourceRanges.BLURAYUFR, SourceRanges.DRAMA, SourceRanges.KURONIME, SourceRanges.ANICHIN, SourceRanges.NEKOPOI, SourceRanges.ANIMASU, SourceRanges.SAMEHADAKU)) {
            val lo = hit(off); val hi = hit(off + SourceRanges.SPAN - 1)
            assertEquals(lo, hi)
        }
        for (off in listOf(SourceRanges.NINO3, SourceRanges.NINO4)) {
            val lo = hit(off); val hi = hit(off + SourceRanges.NINO_SPAN - 1)
            assertEquals(lo, hi)
        }
        val alo = hit(SourceRanges.ALQANIME); val ahi = hit(SourceRanges.ALQANIME + SourceRanges.ALQANIME_SPAN - 1)
        assertEquals(alo, ahi)
        val tlo = hit(SourceRanges.TAP2PLAY); val thi = hit(SourceRanges.TAP2PLAY + SourceRanges.TAP2PLAY_SPAN - 1)
        assertEquals(tlo, thi)
    }
    @Test fun ninoSpansAndStableIdStayInOwnRange() {
        assertEquals(SourceRanges.NINO_SPAN, SourceRanges.spanOf("nino3"))
        assertEquals(SourceRanges.NINO_SPAN, SourceRanges.spanOf("nino4"))
        assertEquals(SourceRanges.ALQANIME_SPAN, SourceRanges.spanOf("alqanime"))
        assertEquals(SourceRanges.TAP2PLAY_SPAN, SourceRanges.spanOf("tap2play"))
        assertEquals(SourceRanges.SPAN, SourceRanges.spanOf("samehadaku"))
        // id hasil stableId dengan span sempit tidak pernah jatuh ke rentang nino lain atau di atas Int.MAX_VALUE
        for (slug in listOf("/series/frieren/", "/anime/frieren/", "/series/solo-leveling/", "")) {
            val a = com.ninonime.app.data.source.stableId(SourceRanges.NINO3, slug, SourceRanges.spanOf("nino3"))
            val b = com.ninonime.app.data.source.stableId(SourceRanges.NINO4, slug, SourceRanges.spanOf("nino4"))
            assertEquals("nino3", SourceRanges.of(a)!!.sourceId)
            assertEquals("nino4", SourceRanges.of(b)!!.sourceId)
            assertEquals(a, com.ninonime.app.data.source.stableId(SourceRanges.NINO3, slug, SourceRanges.spanOf("nino3")))
            val t = com.ninonime.app.data.source.stableId(SourceRanges.TAP2PLAY, slug, SourceRanges.spanOf("tap2play"))
            assertEquals("tap2play", SourceRanges.of(t)!!.sourceId)
        }
        // id lama (span 200 juta) tidak bergeser
        val crc = java.util.zip.CRC32().apply { update("abc".toByteArray(Charsets.UTF_8)) }.value
        assertEquals(1_800_000_000 + (crc % 200_000_000L).toInt(), com.ninonime.app.data.source.stableId(1_800_000_000, "abc"))
    }
    @Test fun searchQueries() {
        assertEquals(listOf("The Odyssey"), SourceRanges.searchQueries("  The   Odyssey "))
        assertEquals(listOf("Frieren (2023) Season 2", "Frieren Season 2"), SourceRanges.searchQueries("Frieren (2023) Season 2"))
        assertEquals(emptyList(), SourceRanges.searchQueries("   "))
        assertEquals(listOf("Solo Leveling Season 2 Arise", "Solo Leveling Season"), SourceRanges.searchQueries("Solo Leveling Season 2 Arise"))
    }
    @Test fun consistencyGuard() {
        assertEquals(true, SourceRanges.consistent(800_000_123, ContentCategory.DRAMA, "drama"))
        assertEquals(true, SourceRanges.consistent(2_140_000_123, ContentCategory.DRAMA, "tap2play"))
        assertEquals(true, SourceRanges.consistent(1_250_000_000, ContentCategory.DONGHUA, "anichin"))
        assertEquals(false, SourceRanges.consistent(800_000_123, ContentCategory.ANIME, "drama"))        // kategori salah
        assertEquals(false, SourceRanges.consistent(800_000_123, ContentCategory.DRAMA, "anichin"))      // sumber tak cocok dengan rentang id
        assertEquals(false, SourceRanges.consistent(1_450_000_000, ContentCategory.MATURE, "nekopoi"))   // 18+ tidak pernah lewat jalur ini
        assertEquals(false, SourceRanges.consistent(52991, ContentCategory.ANIME, "jikan"))              // id MAL tidak punya rentang
    }
    @Test fun startOfMatchesRanges() {
        for (src in listOf("kisskh", "vip", "blurayufr", "drama", "kuronime", "anichin", "animasu", "samehadaku", "nino3", "nino4", "alqanime", "tap2play")) {
            val start = SourceRanges.startOf(src)!!
            assertEquals(src, SourceRanges.of(start)!!.sourceId)
            assertEquals(src, SourceRanges.of(start + SourceRanges.spanOf(src) - 1)!!.sourceId)
        }
        assertNull(SourceRanges.startOf("jikan"))
    }
}
