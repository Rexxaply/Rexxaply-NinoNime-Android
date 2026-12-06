package com.ninonime.app.data

import kotlin.test.Test
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Lonceng notifikasi episode baru: hanya Anime dan Donghua. */
class NotifyAllowedTest {
    @Test fun animeDanDonghua_boleh() {
        assertTrue(notifyAllowed(ContentCategory.ANIME))
        assertTrue(notifyAllowed(ContentCategory.DONGHUA))
    }

    @Test fun drama_tidakBoleh() = assertFalse(notifyAllowed(ContentCategory.DRAMA))

    @Test fun mature_tidakBoleh() = assertFalse(notifyAllowed(ContentCategory.MATURE))

    @Test fun semuaKategori_hanyaDuaYangBoleh() {
        assertTrue(ContentCategory.values().filter { notifyAllowed(it) }.toSet() == setOf(ContentCategory.ANIME, ContentCategory.DONGHUA))
    }
}
