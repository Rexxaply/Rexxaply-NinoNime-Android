package com.ninonime.app.data.source.drama

import kotlin.test.Test
import kotlin.test.assertEquals

/** Label bahasa Audio/Dub & Subtitle/CC MovieBox: tidak boleh ada kode mentah atau kata "dub"/"sub" di UI. */
class MovieBoxLangTest {
    @Test fun kodeIso3HurufJadiNamaBahasa() {
        assertEquals("Ukraina", formatLangLabel("ukr"))
        assertEquals("Inggris", formatLangLabel("eng"))
        assertEquals("Indonesia", formatLangLabel("ind"))
    }

    @Test fun akhiranDubDibuang() {
        assertEquals("India", formatLangLabel("Hindi dub"))
        assertEquals("Spanyol (Latin)", formatLangLabel("esla dub"))
        assertEquals("Portugis (Brasil)", formatLangLabel("ptbr dub"))
    }

    @Test fun originalSelaluOriginal() {
        assertEquals("Original", formatLangLabel("Original Audio"))
        assertEquals("Original", formatLangLabel("Indonesian", isOriginal = true))
    }

    @Test fun kodeGabunganDanRegional() {
        assertEquals("Indonesia", formatLangLabel("in_id"))
        assertEquals("Inggris", formatLangLabel("en-gb"))
        assertEquals("Mandarin (Tradisional)", formatLangLabel("zh_tw"))
        assertEquals("Spanyol (Latin)", formatLangLabel("es-419"))
    }

    @Test fun labelSubtitleMemakaiNamaYangSama() {
        assertEquals("Arab", formatLangLabel("Arabic sub"))
        assertEquals("Mandarin", formatLangLabel("Chinese subtitle"))
    }

    @Test fun kodeTakDikenalTidakTampilMentah() {
        assertEquals("Kazakh", formatLangLabel("kaz"))
        assertEquals("Kurdish", formatLangLabel("Kurdish"))
    }
}
