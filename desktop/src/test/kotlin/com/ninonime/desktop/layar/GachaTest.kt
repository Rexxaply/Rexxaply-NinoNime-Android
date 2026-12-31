package com.ninonime.desktop.layar

import com.ninonime.app.data.Anime
import com.ninonime.app.data.GachaDraw
import com.ninonime.app.data.GachaLogic
import com.ninonime.app.ui.common.GachaState
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.gacha.GachaKit
import com.ninonime.desktop.ui.gacha.GachaPanel
import org.junit.Before
import kotlin.test.Test
import kotlin.test.assertEquals

/** Gacha di beberapa lebar jendela: menunggu, memilih genre, mengocok, sampai kartunya terbuka. */
class GachaTest {
    @Before fun siap() { ImageStore.fetch = Sample.images }

    private val list = Sample.home.hot.orEmpty().filter { it.cover.isNotBlank() }
    private val hit = list.first().copy(score = 8.4, year = 2026, type = "TV", genres = listOf("Action", "Fantasy"), synopsis = "Seorang pemuda dari desa kecil menemukan pedang tua yang bisa berbicara. ".repeat(6))
    private var asked = emptyList<String>()

    private fun screen(name: String, w: Int, h: Int, state: GachaState<Anime>) = Screen(name, w, h) {
        GachaPanel(state, GachaKit<Anime>(
            "Gacha Anime", "Bingung mau nonton apa? Acak kartunya, nanti dipilihkan satu.", "Tonton", "play", "Genre anime", { "${it.id}" }, { GachaDraw.face(it) }, { list },
            { _, want -> asked = want; hit }, { GachaLogic.watchGenres() }, { a, m -> Cover(a.cover, a.title, 220f, m) }, {}, {},
        ), Nn.RedT)
    }.run()

    @Test fun menungguDanTerbuka() {
        for ((w, h) in listOf(1440 to 460, 1920 to 560, 1024 to 440, 420 to 760)) {
            screen("gacha-$w", w, h, GachaState()).use { it.shoot() }
            val s = GachaState<Anime>().apply { pick = hit; phase = GachaState.Phase.SHOW; genres = listOf("action" to "Action", "fantasy" to "Fantasy") }
            screen("gacha-$w-hasil", w, h, s).use { it.shoot() }
        }
    }

    /** Lewat klik sungguhan: kartu tengah ditekan, dikocok, lalu terbuka dengan genre yang dipilih. */
    @Test fun mengacak() {
        val s = GachaState<Anime>().apply { genres = listOf("action" to "Action") }
        screen("gacha-acak", 1440, 460, s).use {
            it.click(330f, 240f); assertEquals(GachaState.Phase.SPIN, s.phase); it.run(20).shoot("kocok"); it.run(30).shoot("kocok2")
            for (i in 1..6) if (s.phase == GachaState.Phase.SPIN) it.run(100)
            assertEquals(GachaState.Phase.SHOW, s.phase); assertEquals(hit.id, s.pick?.id); assertEquals(listOf("action"), asked); it.run(20).shoot("terbuka")
        }
    }

    @Test fun memilihGenre() {
        val s = GachaState<Anime>()
        screen("gacha-genre", 1440, 900, s).use { it.click(690f, 231f).shoot() }
    }
}
