import com.ninonime.app.data.ThemeMode
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ThemeModeTest {
    @Test fun defaultIsDark() { assertEquals(ThemeMode.DARK, ThemeMode.DEFAULT); assertEquals(ThemeMode.DARK, ThemeMode.fromKey(null)) }
    @Test fun unknownKeyFallsBackToDark() { assertEquals(ThemeMode.DARK, ThemeMode.fromKey("")); assertEquals(ThemeMode.DARK, ThemeMode.fromKey("sepia")) }
    @Test fun keysRoundTrip() { ThemeMode.entries.forEach { assertEquals(it, ThemeMode.fromKey(it.key)) } }
    @Test fun keysUnique() { assertEquals(ThemeMode.entries.size, ThemeMode.entries.map { it.key }.toSet().size) }
    @Test fun resolveDarkLight() {
        assertTrue(ThemeMode.isDark(ThemeMode.DARK, systemDark = false))
        assertFalse(ThemeMode.isDark(ThemeMode.LIGHT, systemDark = true))
    }
    @Test fun systemFollowsPhone() {
        assertTrue(ThemeMode.isDark(ThemeMode.SYSTEM, systemDark = true))
        assertFalse(ThemeMode.isDark(ThemeMode.SYSTEM, systemDark = false))
    }
    @Test fun toggleFlipsCurrentLook() {
        assertEquals(ThemeMode.LIGHT, ThemeMode.toggled(currentlyDark = true))
        assertEquals(ThemeMode.DARK, ThemeMode.toggled(currentlyDark = false))
    }
}
