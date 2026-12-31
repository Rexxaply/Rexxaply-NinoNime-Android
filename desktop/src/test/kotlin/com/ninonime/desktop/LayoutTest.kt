package com.ninonime.desktop

import com.ninonime.desktop.ui.detail.DetailPane
import com.ninonime.desktop.layout.AuthLayout
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.layout.RackLayout
import com.ninonime.desktop.layout.ShowcaseLayout
import com.ninonime.desktop.layout.StageLayout
import com.ninonime.desktop.platform.fitWindow
import com.ninonime.desktop.platform.readingSize
import com.ninonime.desktop.ui.common.settle
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Janji utama tampilan PC: di ukuran jendela mana pun tidak ada sampul yang terpotong dan teks tidak menabrak sampul. */
class LayoutTest {
    private val sizes = buildList { for (w in 400..3840 step 7) for (h in intArrayOf(420, 600, 768, 900, 1080, 1440, 2160)) add(Metrics.of(w.toFloat(), h.toFloat())) }

    @Test fun `baris kartu selalu pas`() = sizes.forEach { m ->
        for (f in listOf(m.posters, m.wides, m.episodes, m.tiles, m.updates, m.ranks, m.screens, m.tickets)) {
            val used = f.count * f.width + (f.count - 1) * m.gap
            assertTrue(abs(used - (m.content - 2 * m.pad)) < .5f, "$m memakai $used")
            assertTrue(f.width >= 80, "$m kartu ${f.width}")
        }
    }

    @Test fun `panel info selebar yang diminta`() = sizes.forEach { m ->
        val p = DetailPane.of(m); val left = if (DetailPane.wide(m)) m.pad + DetailPane.side(m) else 0f
        assertEquals(m.content - left, p.m.content, .1f); assertTrue(p.m.episodes.count >= 2 && p.m.episodes.width > 80f, "episode di ${m.width}")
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
        assertEquals(588 to 949, readingSize(0, 0, 1920, 1032)); assertEquals(320 to 700, readingSize(320, 700, 1920, 1032)); assertEquals(300 to 680, readingSize(200, 900, 1024, 680))
    }

    @Test fun `layar masuk muat dan dinding sampulnya menutup jendela`() = sizes.forEach { m ->
        val l = AuthLayout(m.width, m.height)
        assertTrue(l.card <= m.width - 32 && l.qr + 2 * l.pad <= l.card, "$m kartu"); assertTrue(l.qr >= 180, "$m qr ${l.qr}")
        // dinding miring 11 derajat dan digeser kursor sampai 22 dp
        val c = kotlin.math.cos(.192f); val s = kotlin.math.sin(.192f)
        assertTrue(l.columns * (l.poster + AuthLayout.GAP) >= m.width * c + m.height * s + 44 || m.height > m.width, "$m lebar dinding")
        assertTrue(l.height * 1.5f + l.width * .3f >= m.height * c + m.width * s + 28, "$m tinggi dinding")
    }

    @Test fun `etalase donghua tidak memotong sampul`() = sizes.forEach { m ->
        val l = ShowcaseLayout(m, 10)
        if (l.fits) { assertTrue(l.left >= 260, "$m kiri ${l.left}"); assertTrue(abs(l.left + l.columns * (l.thumbW + l.gap) - (m.content - 2 * m.pad)) < .5f, "$m"); assertTrue(l.shown <= 10) }
    }

    @Test fun `panggung anime menyisakan tempat untuk poster berikutnya`() = sizes.forEach { m ->
        val l = StageLayout(m)
        if (l.fits) { assertTrue(l.rest >= l.poster * StageLayout.SMALL * .4f, "$m sisa ${l.rest}"); assertTrue(l.panel >= 250) }
    }

    @Test fun `buku rak manga sejajar dengan kartu sorotan`() = sizes.forEach { m ->
        val l = RackLayout(m)
        assertTrue(l.panel >= 120, "$m bidang ${l.panel}"); assertTrue(l.cover < l.slot, "$m sampul ${l.cover}")
        if (l.beside) assertTrue(m.content - m.pad - l.feature >= l.slot * 1.8f, "$m"); assertTrue(l.feature <= m.content - 2 * m.pad + .5f, "$m")
    }

    @Test fun `baris yang digeser berhenti di tepi kartu`() {
        assertEquals(200f, settle(230f, 0f, 100f, 20))          // dilepas pelan: kartu terdekat
        assertEquals(400f, settle(230f, -600f, 100f, 20))       // disentil ke kiri: maju, terbawa kecepatannya
        assertEquals(100f, settle(230f, 400f, 100f, 20))        // disentil ke kanan: mundur
        assertEquals(400f, settle(30f, -400f, 400f, 20))        // sentilan pendek tetap berpindah satu kartu
        assertEquals(0f, settle(40f, 5000f, 100f, 20)); assertEquals(1900f, settle(1500f, -90000f, 100f, 20))
    }
}
