import com.ninonime.app.data.EpisodeImages
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Gambar kartu episode: urutan, cadangan, dan ketajamannya. */
class EpisodeImagesTest {
    private val place = 588      // kartu 196 dp di layar 3x
    private val thumb = "https://situs/wp-content/uploads/eps-12-300x169.jpg"; private val thumbHd = "https://situs/wp-content/uploads/eps-12.jpg"
    private val wide = "https://gambar/w1280/latar.jpg"
    private val cover = "https://cdn.myanimelist.net/images/anime/1/2.jpg"; private val coverHd = "https://cdn.myanimelist.net/images/anime/1/2l.jpg"

    /** Jalannya EpisodeArt: [sizes] = lebar gambar yang bisa dimuat; alamat yang tidak ada di sana gagal. Hasilnya alamat yang akhirnya tampil. */
    private fun shown(sizes: Map<String, Int>, thumb: String = this.thumb, backdrop: String = wide): String? {
        for (u in EpisodeImages.wide(thumb, backdrop)) { val got = EpisodeImages.tries(u).firstOrNull { it in sizes } ?: continue; if (EpisodeImages.sharp(sizes.getValue(got), place)) return got }
        return EpisodeImages.tries(cover).firstOrNull { it in sizes }
    }

    @Test fun episodeStillComesFirstInItsBigVersion() {
        assertEquals(thumbHd, shown(mapOf(thumbHd to 1280, thumb to 300, wide to 1280, coverHd to 425)))
        assertEquals(thumb, shown(mapOf(thumb to 300, wide to 1280, coverHd to 425)))      // versi besarnya tidak ada
    }

    @Test fun smallOrMissingStillFallsBack() {
        assertEquals(wide, shown(mapOf(thumbHd to 150, wide to 1280, coverHd to 425)))      // terlalu kecil: tidak dibesarkan paksa
        assertEquals(wide, shown(mapOf(wide to 1280, coverHd to 425)))                       // gagal dimuat
        assertEquals(coverHd, shown(mapOf(thumbHd to 150, coverHd to 425))); assertEquals(coverHd, shown(mapOf(coverHd to 425, cover to 225), thumb = "", backdrop = ""))
        assertEquals(cover, shown(mapOf(cover to 225), thumb = " ", backdrop = "")); assertEquals(null, shown(emptyMap()))
    }

    @Test fun listsHaveNoBlanksOrTwins() {
        assertEquals(listOf(thumb, wide), EpisodeImages.wide(thumb, wide)); assertEquals(listOf(wide), EpisodeImages.wide(wide, wide)); assertEquals(emptyList(), EpisodeImages.wide("", " "))
        assertEquals(listOf(coverHd, cover), EpisodeImages.tries(cover)); assertEquals(listOf(wide), EpisodeImages.tries(wide)); assertEquals(listOf("file:/a.jpg"), EpisodeImages.tries("file:/a.jpg"))
    }

    @Test fun sharpMeansAtLeastHalfThePlace() {
        assertTrue(EpisodeImages.sharp(294, place)); assertFalse(EpisodeImages.sharp(293, place)); assertFalse(EpisodeImages.sharp(16, place))
        assertTrue(EpisodeImages.sharp(0, place)); assertTrue(EpisodeImages.sharp(100, 0))      // belum diketahui
    }

    @Test fun numberOnlyWhenThePictureIsNotTheEpisode() {
        assertFalse(EpisodeImages.numbered(thumb, thumb)); assertTrue(EpisodeImages.numbered(wide, thumb)); assertTrue(EpisodeImages.numbered(null, thumb)); assertTrue(EpisodeImages.numbered(null, ""))
    }
}
