package com.ninonime.desktop

import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.layout.RowPages
import com.ninonime.desktop.platform.fitWindow
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Janji utama tampilan PC: di ukuran jendela mana pun tidak ada sampul yang terpotong dan teks tidak menabrak sampul. */
class LayoutTest {
    private val sizes = buildList { for (w in 400..3840 step 7) for (h in intArrayOf(420, 600, 768, 900, 1080, 1440, 2160)) add(Metrics.of(w.toFloat(), h.toFloat())) }

    @Test fun `baris kartu selalu pas`() = sizes.forEach { m ->
        for (f in listOf(m.posters, m.wides, m.episodes)) {
            val used = f.count * f.width + (f.count - 1) * m.gap
            assertTrue(abs(used - (m.content - 2 * m.pad)) < .5f, "$m memakai $used")
            assertTrue(f.width >= 80, "$m kartu ${f.width}")
        }
    }

    @Test fun `sampul banner utuh di dalam jendela`() = sizes.forEach { m ->
        for (total in 1..6) {
            val l = HeroLayout(m, total)
            assertTrue(l.top + l.coverH < l.height, "$m tinggi")
            for (d in 0 until total) { val s = l.spot(d); if (s.visible) assertTrue(s.x >= 0 && s.x + l.coverW * s.scale <= m.content + .5f, "$m sampul $d") }
            assertTrue(l.textW >= 180, "$m teks ${l.textW}")
            if (!m.compact) assertTrue(m.pad + l.textW <= l.spot(0).x, "$m teks menabrak sampul")
        }
    }

    @Test fun `jendela tidak melebihi layar`() {
        assertEquals(1024 to 720, fitWindow(1360, 840, 1024, 720)); assertEquals(1360 to 840, fitWindow(1360, 840, 1920, 1032))
    }

    @Test fun `halaman terakhir tetap penuh`() {
        assertEquals(0, RowPages(5, 8, 3).first)
        assertEquals(4, RowPages(10, 6, 1).first)
        assertEquals(1, RowPages(10, 6, 9).page)
        assertEquals(0, RowPages(12, 6, 0).first); assertEquals(6, RowPages(12, 6, 1).first)
    }
}
