import com.ninonime.app.data.BotTrigger
import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class BotTriggerTest {
    @Test fun triggers() {
        assertTrue(BotTrigger.matches("@NinoBot rekomendasi dong"))
        assertTrue(BotTrigger.matches("halo @ninobot, apa kabar?"))
        assertTrue(BotTrigger.matches("/tanya siapa mc solo leveling"))
        assertTrue(BotTrigger.matches("/REK anime isekai"))
        assertTrue(BotTrigger.matches("(/rek)"))
    }
    @Test fun nonTriggers() {
        assertFalse(BotTrigger.matches("email@ninobot.com bukan pemicu"))
        assertFalse(BotTrigger.matches("/rekomendasi"))
        assertFalse(BotTrigger.matches("@ninobotx"))
        assertFalse(BotTrigger.matches("path/tanya"))
        assertFalse(BotTrigger.matches("halo semua"))
    }
    @Test fun slashSuggestions() {
        assertTrue(BotTrigger.slashQuery("/") == "")
        assertTrue(BotTrigger.slashQuery("halo /ta") == "ta")
        assertTrue(BotTrigger.slashQuery("/TAN") == "TAN")
        assertTrue(BotTrigger.slashQuery("path/tanya") == null)
        assertTrue(BotTrigger.slashQuery("/tanya apa") == null)
        assertTrue(BotTrigger.slashQuery("") == null)
        assertTrue(BotTrigger.suggest("").map { it.name } == listOf("/tanya", "/rek", "/rek riwayatku"))
        assertTrue(BotTrigger.suggest("re").map { it.name } == listOf("/rek", "/rek riwayatku"))
        assertTrue(BotTrigger.suggest("TA").map { it.name } == listOf("/tanya"))
        assertTrue(BotTrigger.suggest("x").isEmpty())
    }
}
