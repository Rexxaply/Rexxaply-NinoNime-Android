import com.ninonime.app.data.source.RegularBackup
import com.ninonime.app.data.source.TitleNorm
import kotlinx.coroutines.runBlocking
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegularBackupTest {
    private data class Card(val title: String, val type: String, val key: String)
    private data class Stream(val name: String, val embed: Boolean = false)

    @Test fun `matchKey membuang BD Sub Indo Batch Uncensored dan tanda baca`() {
        val nino4 = RegularBackup.matchKey("Kaifuku Jutsushi no Yarinaoshi BD", "BD")
        val nino5 = RegularBackup.matchKey("Kaifuku Jutsushi no Yarinaoshi Sub Indo BD Batch (Episode 01 – 12) Uncensored", "BD")
        assertEquals("kaifukujutsushinoyarinaoshi", nino4)
        assertEquals(nino4, nino5)
        assertEquals(
            RegularBackup.matchKey("Frieren: Beyond Journey's End", "TV"),
            RegularBackup.matchKey("[BD] Frieren Beyond Journeys End Sub Indo [Batch]", "TV"),
        )
        assertEquals(RegularBackup.matchKey("Bleach Blu-ray", "TV"), RegularBackup.matchKey("Bleach", "TV"))
        assertEquals(RegularBackup.matchKey("Bleach", "TV"), RegularBackup.matchKey("Bleach", "BD"))
        assertEquals(RegularBackup.matchKey("Kaifuku Jutsushi no Yarinaoshi Episode 12", "TV"), nino4)
    }

    @Test fun `matchKey mempertahankan musim dan penanda movie`() {
        assertEquals("overlord|s2", RegularBackup.matchKey("Overlord II"))
        assertNotEquals(RegularBackup.matchKey("Overlord"), RegularBackup.matchKey("Overlord Season 2"))
        assertNotEquals(RegularBackup.matchKey("Kimi no Na wa", "Movie"), RegularBackup.matchKey("Kimi no Na wa", "TV"))
        assertEquals(RegularBackup.matchKey("Kimi no Na wa", "Movie"), RegularBackup.matchKey("Kimi no Na wa BD Sub Indo", "movie"))
        assertEquals("", RegularBackup.matchKey("!!! ???"))
    }

    @Test fun `agregasi nino4 menemukan NinoNime 5 untuk judul BD`() = runBlocking<Unit> {
        val nino4 = Card("Kaifuku Jutsushi no Yarinaoshi BD", "BD", "/series/kaifuku-jutsushi-no-yarinaoshi-bd/")
        val alqResults = listOf(
            Card("Kaifuku Jutsushi no Yarinaoshi Sub Indo BD Batch (Episode 01 – 12) Uncensored", "BD", "/kaifuku-jutsushi-no-yarinaoshi-2/"),
        )
        val found = RegularBackup.pickMatch(nino4.title, nino4.type, alqResults, { it.title }, { it.type }) { true }
        assertEquals("/kaifuku-jutsushi-no-yarinaoshi-2/", found?.key)
        // judul yang sama juga dikenali lewat TitleNorm.pickMatch tanpa predicate
        val direct = TitleNorm.pickMatch(nino4.title, nino4.type, alqResults, { it.title }, { it.type })
        assertEquals("/kaifuku-jutsushi-no-yarinaoshi-2/", direct?.key)
    }

    @Test fun `hasil hentong ditolak dari cadangan reguler`() = runBlocking<Unit> {
        val hentong = Card("Kaifuku Jutsushi no Yarinaoshi BD", "BD", "/hentong-version/")
        val regular = Card("Kaifuku Jutsushi no Yarinaoshi Sub Indo BD Batch Uncensored", "BD", "/kaifuku-jutsushi-no-yarinaoshi-2/")
        val accept: suspend (Card) -> Boolean = { it.key != "/hentong-version/" }
        val found = RegularBackup.pickMatch(hentong.title, "BD", listOf(hentong, regular), { it.title }, { it.type }, accept)
        assertEquals(regular.key, found?.key)
        assertNull(RegularBackup.pickMatch(hentong.title, "BD", listOf(hentong), { it.title }, { it.type }, accept))
    }

    @Test fun `agregasi BD tidak menarik server TV dan menyertakan NinoNime 5`() = runBlocking<Unit> {
        val nino4 = Card("Another BD", "BD", "/series/another-bd/")
        val alq = Card("Another BD + OVA", "BD", "/another/")
        val tvServers = listOf(
            Card("Another", "TV", "/samehadaku/another/"),
            Card("Another", "TV", "/kuronime/another/"),
            Card("Another", "TV", "/animeindo/another/"),
        )
        val candidates = tvServers + alq
        // judul/tipe BD hanya memasangkan entri BD (NinoNime 5), bukan versi TV; judul + OVA tetap dianggap seri yang sama
        assertEquals("/another/", RegularBackup.pickMatch(nino4.title, nino4.type, candidates, { it.title }, { it.type }) { true }?.key)
        assertTrue(RegularBackup.bdCompatible("Another BD", "BD", "Another BD + OVA", "BD"))
        assertFalse(RegularBackup.bdCompatible("Another BD", "BD", "Another", "TV"))
        // Kaifuku BD: hanya entri BD NinoNime 5; TV saja tidak cukup
        val kaifukuAlq = Card("Kaifuku Jutsushi no Yarinaoshi BD Uncensored", "BD", "/kaifuku-jutsushi-no-yarinaoshi-2/")
        val kaifukuTv = Card("Kaifuku Jutsushi no Yarinaoshi", "TV", "/samehadaku/kaifuku/")
        assertEquals("/kaifuku-jutsushi-no-yarinaoshi-2/", RegularBackup.pickMatch("Kaifuku Jutsushi no Yarinaoshi BD", "BD", listOf(kaifukuTv, kaifukuAlq), { it.title }, { it.type }) { true }?.key)
        assertNull(RegularBackup.pickMatch("Kaifuku Jutsushi no Yarinaoshi BD", "BD", listOf(kaifukuTv), { it.title }, { it.type }) { true })
        // target TV tetap seperti sebelumnya: entri TV didahulukan dan kandidat BD tetap kompatibel
        assertEquals("/samehadaku/another/", RegularBackup.pickMatch("Another", "TV", candidates, { it.title }, { it.type }) { true }?.key)
        assertTrue(RegularBackup.bdCompatible("Another", "TV", "Another BD", "BD"))
    }

    @Test fun `judul dipotong cocok lintas server tanpa menyeberang musim atau movie`() = runBlocking<Unit> {
        val short = "Tsuihou sareta Cheat Fuyo Majutsushi"
        val full = "Tsuihou sareta Cheat Fuyo Majutsushi wa Kimama na Second Life wo Ouka suru BD Sub Indo (Episode 01 - 12)"
        val c = listOf(Card(full, "BD", "/full/"))
        val found = RegularBackup.pickCut(short, "TV", c, { it.title }, { it.type }) { true }
        assertEquals("/full/", found?.key)
        assertEquals("/full/", RegularBackup.pickMatch(short, "TV", c, { it.title }, { it.type }) { true }?.key)
        assertNull(RegularBackup.pickMatch("$short Season 2", "TV", c, { it.title }, { it.type }) { true })
        assertNull(RegularBackup.pickCut(short, "Movie", c, { it.title }, { it.type }) { true })
    }

    @Test fun `pilih episode menormalkan nomor`() {
        val eps = listOf("Episode 1", "Episode 2", "Episode 12.5")
        fun noOf(e: String) = e.substringAfter("Episode ")
        assertEquals("Episode 2", RegularBackup.pickEpisode("02", eps, ::noOf))
        assertEquals("Episode 12.5", RegularBackup.pickEpisode("12.50", eps, ::noOf))
        assertNull(RegularBackup.pickEpisode("3", eps, ::noOf))
    }

    @Test fun `urutan stream VIP di depan untuk Samehadaku`() {
        val primary = listOf(Stream("Samehadaku"))
        val backups = listOf(Stream("Kuronime"), Stream("NinoNime VIP"), Stream("NinoNime 5"))
        val same = RegularBackup.orderStreams(true, primary, backups, { it.name }, "NinoNime VIP")
        assertEquals(listOf("NinoNime VIP", "Samehadaku", "Kuronime", "NinoNime 5"), same.map { it.name })
        val other = RegularBackup.orderStreams(false, listOf(Stream("NinoNime 4")), backups, { it.name }, "NinoNime VIP")
        assertEquals(listOf("NinoNime 4", "Kuronime", "NinoNime VIP", "NinoNime 5"), other.map { it.name })
    }
}
