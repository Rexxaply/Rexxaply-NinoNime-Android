package com.ninonime.app.data

import kotlin.test.Test
import kotlin.test.assertEquals

class EpLabelTest {
    @Test fun dramaCodesNeverLeakRaw() {
        assertEquals("S1 · E1", EpCode.ep("DRAMA", 1001))
        assertEquals("S1 · E2", EpCode.label("DRAMA", 1002))
        assertEquals("S2 · E1", EpCode.eps("DRAMA", 2001))
        assertEquals("Ep 6", EpCode.ep("DRAMA", 6))               // film / tanpa season
    }
    @Test fun animeKeepsPlainNumbers() {
        assertEquals("Ep 6", EpCode.ep("ANIME", 6))
        assertEquals("Episode 1180", EpCode.label("ANIME", 1180)) // One Piece: bukan S1 · E180
        assertEquals("Episode 1001", EpCode.labelAuto("ANIME", 1001))
    }
    @Test fun autoWhenCategoryUnknown() {
        assertEquals("S1 · E1", EpCode.labelAuto(null, 1001))
        assertEquals("S2 · E1", EpCode.labelAuto("", 2001))
        assertEquals("Episode 6", EpCode.labelAuto(null, 6))
        assertEquals("S1 · E2", EpCode.labelAuto("DRAMA", 1002))
    }
    @Test fun fileTag() {
        assertEquals("S1E01", EpCode.fileTag("DRAMA", 1001))
        assertEquals("Eps6", EpCode.fileTag("ANIME", 6))
        assertEquals("Eps5", EpCode.fileTag("DRAMA", 5))
    }
}
