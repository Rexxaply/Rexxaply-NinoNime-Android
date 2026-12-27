import com.ninonime.app.data.SettingsRules
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikLast
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Pengaturan dan posisi baca yang sama di HP dan PC. */
class SettingsSyncTest {
    private val R = SettingsRules
    /** Satu perangkat: nilai sekarang dan nilai yang terakhir disepakati. */
    private class Device(var now: Map<String, String> = emptyMap(), var base: Map<String, String>? = null)
    private var account = emptyMap<String, String>()
    private fun sync(d: Device) { val m = R.merge(d.now, d.base, account); account = account + m.push; d.now = d.now + m.apply; d.base = d.now }

    @Test fun bolakBalikAntarPerangkat() {
        val hp = Device(mapOf("player_autonext" to "false", "nk_set_mode" to "slide")); val pc = Device(mapOf("player_autonext" to "true"))
        sync(hp); sync(pc)
        assertEquals("false", pc.now["player_autonext"]); assertEquals("slide", pc.now["nk_set_mode"])      // PC yang baru masuk mengikuti akun
        pc.now = pc.now + ("nk_set_mode" to "scroll"); assertTrue(R.changed(pc.now, pc.base)); sync(pc); assertFalse(R.changed(pc.now, pc.base)); sync(hp)
        assertEquals("scroll", hp.now["nk_set_mode"])
        hp.now = hp.now + ("player_speed" to "1.5"); pc.now = pc.now + ("nk_read_dir" to "rtl"); sync(hp); sync(pc); sync(hp)      // diubah bersamaan di dua tempat
        assertEquals(hp.now, pc.now); assertEquals("1.5", pc.now["player_speed"]); assertEquals("rtl", hp.now["nk_read_dir"])
        sync(hp); sync(pc); assertEquals(hp.now, account)
    }
    @Test fun serverBawaanAnimeDanDramaTerpisah() {
        val hp = Device(mapOf("player_server" to "NinoNime VIP", "player_server_drama" to "NinoNime 1")); val pc = Device(); sync(hp); sync(pc)
        assertEquals("NinoNime VIP", pc.now["player_server"]); assertEquals("NinoNime 1", pc.now["player_server_drama"])
    }
    @Test fun nilaiAsingDitolak() {
        account = mapOf("player_speed" to "99", "nk_set_mode" to "<x>", "session" to "curi", "player_autonext" to "true")
        val d = Device(); sync(d); assertEquals(mapOf("player_autonext" to "true"), d.now)
    }
    @Test fun kecepatanSamaBentuknyaDiHpDanPc() {
        assertEquals("1.1", R.text("player_speed", 1.1f)); assertEquals("1.1", R.text("player_speed", 1.1f.toDouble())); assertEquals("1.0", R.text("player_speed", 1L)); assertEquals("true", R.text("player_autonext", true))
    }

    private fun c(id: String, ch: String) = KomikChapter(id, ch, "", "", "")
    private val all = listOf(c("d", "12"), c("c2", "11"), c("c1", "11"), c("b", "10"), c("a", ""))
    @Test fun chapterTerakhirMengikutiAkun() {
        assertEquals("d", KomikLast.chapter(all, "12", "b")?.id)          // diteruskan di PC sampai 12, HP masih mencatat 10
        assertEquals("c1", KomikLast.chapter(all, "11", "c1")?.id)        // nomor sama, versi yang dibuka di sini dipertahankan
        assertEquals("b", KomikLast.chapter(all, "", "b")?.id); assertEquals("a", KomikLast.chapter(all, "-", "a")?.id)
        assertEquals("b", KomikLast.chapter(all, "99", "b")?.id); assertEquals(null, KomikLast.chapter(all, "99", null))
        assertEquals(listOf("c2", "c1", "b"), KomikLast.read(all, setOf("10", "11", "-")))
    }
}
