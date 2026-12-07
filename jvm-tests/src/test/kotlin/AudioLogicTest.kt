package com.ninonime.app.ui.player

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AudioLogicTest {
    private fun x(i: Int, l: String = "A$i") = AudioOpt(AudioLogic.extId(i), l, "", ext = i)
    private fun t(g: Int, k: Int) = AudioOpt(AudioLogic.intId(g, k), "T$g$k", "", group = g, track = k)

    @Test fun label_namaTrekDiutamakan() {
        assertEquals("Dub Indonesia", AudioLogic.label("  Dub Indonesia ", "en", 1))
    }

    @Test fun label_namaBahasaLaluNomor() {
        assertEquals("Jepang", AudioLogic.label(null, "ja", 1))
        assertEquals("Audio 3", AudioLogic.label("", "und", 3))
    }

    @Test fun merge_satuPilihanTidakDihitung() {
        assertTrue(AudioLogic.merge(listOf(t(0, 0)), listOf(x(0))).isEmpty())
        assertEquals(2, AudioLogic.merge(listOf(t(0, 0)), listOf(x(0), x(1))).size)
    }

    @Test fun merge_duaJenisDigabung() {
        val m = AudioLogic.merge(listOf(t(1, 0), t(1, 1)), listOf(x(0), x(1)))
        assertEquals(listOf("i:1:0", "i:1:1", "x:0", "x:1"), m.map { it.id })
    }

    @Test fun resolve_kosongDanBawaan() {
        assertEquals("", AudioLogic.resolve(emptyList(), "", null, 0))
        assertEquals("x:0", AudioLogic.resolve(listOf(x(0), x(1)), "", null, 0))
    }

    @Test fun resolve_pilihanSumberDanTrekTanam() {
        val o = listOf(x(0), x(1))
        assertEquals("x:1", AudioLogic.resolve(o, "x:1", null, 0))
        val m = listOf(t(1, 0), t(1, 1))
        assertEquals("i:1:1", AudioLogic.resolve(m, "i:1:1", "i:1:1", 0))
        assertEquals("i:1:0", AudioLogic.resolve(m, "", "i:1:0", 0))
    }

    @Test fun resolve_idUsangTidakDipakai() {
        assertEquals("x:0", AudioLogic.resolve(listOf(x(0), x(1)), "x:7", "i:9:9", 0))
    }
}
