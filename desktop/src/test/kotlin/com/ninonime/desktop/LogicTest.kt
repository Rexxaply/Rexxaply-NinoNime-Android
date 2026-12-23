package com.ninonime.desktop

import android.content.Context
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.ui.auth.AuthForm
import com.ninonime.desktop.ui.browse.BrowseKey
import com.ninonime.desktop.ui.detail.EpisodeList
import com.ninonime.desktop.ui.home.HomeModel
import com.ninonime.desktop.ui.home.marathon
import com.ninonime.desktop.ui.schedule.countdown
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class LogicTest {
    private fun a(id: Int, title: String = "Judul $id") = Anime(id, title, cover = "https://contoh/$id.jpg")

    @Test fun `keypass dirapikan saat diketik`() {
        assertEquals("NK-ABCD-EFGH-JKLM" to true, AuthForm.keypass("nkabcdefghjklm"))
        assertEquals("NK-AB" to false, AuthForm.keypass("NK-AB"))
        assertEquals("NK-ABCD-EFGH-JKLM", AuthForm.keypass(AuthForm.keypass("nk abcd efgh jklm").first).first)
    }

    @Test fun `email diperiksa`() {
        assertTrue(AuthForm.validEmail("nama@email.com")); assertFalse(AuthForm.validEmail("nama@email")); assertFalse(AuthForm.validEmail("a..b@email.com"))
    }

    @Test fun `navigasi kembali berurutan`() {
        val n = Navigator()
        assertFalse(n.back())
        n.open(Tab.SEARCH); n.open(a(1)); n.open(a(1)); n.open(a(2))
        assertEquals(3, n.stack.size); assertEquals(Tab.SEARCH, n.tab)
        n.back(); assertEquals(1, (n.current as Route.Detail).anime.id)
        n.back(); assertEquals(Route.Search, n.current)
        n.back(); assertEquals(Route.Home, n.current); assertFalse(n.canBack)
        repeat(40) { n.open(a(it + 1)) }
        assertTrue(n.stack.size <= 12); assertEquals(Route.Home, n.stack.first())
    }

    @Test fun `lihat semua ditumpuk dan pintasan kembali ke beranda`() {
        val n = Navigator()
        n.open(Tab.SCHEDULE); n.shortcut("drama"); n.browse("drama-kr"); n.browse("drama-kr"); n.open(a(3))
        assertEquals(4, n.stack.size); n.back(); n.back(); assertEquals(Route.Browse("drama"), n.current); n.back(); assertEquals(Route.Home, n.current); assertFalse(n.canBack)
    }

    @Test fun `saringan lihat semua`() {
        assertEquals("genre", BrowseKey("anime", genre = "Fantasy").request().kind); assertEquals(10, BrowseKey("anime", genre = "Fantasy").request().genre)
        assertEquals("pop", BrowseKey("hot").request().sort); assertEquals("donghua", BrowseKey("movie", cat = "donghua").request().cat)
        assertEquals("12 episode, ±5 jam", marathon(a(1).copy(eps = 12, type = "TV"))); assertEquals("Tamat", marathon(a(1)))
        assertEquals("25 menit lagi", countdown(25 * 60_000L)); assertEquals("3 jam lagi", countdown(3 * 3_600_000L + 5))
    }

    @Test fun `episode drama dikelompokkan per season`() {
        val d = a(5).copy(category = ContentCategory.DRAMA, type = "Series")
        val e = EpisodeList(d, listOf(1001, 1002, 2001, 2002, 2003).map { EpInfo(it, "", "", false) })
        assertTrue(e.seasons); assertEquals(listOf(2001, 2002, 2003), e.inSeason(2)); assertEquals(2, e.firstSeason(2002))
        assertEquals("Lanjutkan S2 · E2", e.playLabel(2002)); assertEquals("Tonton S1 · E1", e.playLabel(null))
        val film = EpisodeList(d.copy(type = "Movie"), listOf(EpInfo(1, "", "", false)))
        assertTrue(film.single); assertEquals("Putar film", film.playLabel(null))
    }

    @Test fun `episode anime panjang tidak dibaca sebagai season`() {
        val e = EpisodeList(a(6).copy(status = "Finished Airing", eps = 1180), emptyList())
        assertFalse(e.seasons); assertEquals(1180, e.all.size); assertEquals("Lanjutkan episode 1100", e.playLabel(1100))
    }

    @Test fun `banner mendahulukan judul di luar 10 besar`() {
        val hero = HomeModel.pickHero(listOf(a(1), a(2), a(3)), listOf(a(1)))
        assertEquals(listOf(2, 3, 1), hero.map { it.id })
        assertEquals(listOf(1, 2, 9, 3, 8), HomeModel.weave(listOf(a(1), a(2), a(3)), listOf(a(9), a(8))).map { it.id })
    }

    @Test fun `pengaturan tersimpan di berkas`() {
        val dir = Files.createTempDirectory("nn").toFile()
        Context(dir, dir).apply { getSharedPreferences("uji", 0).edit().putString("a", "é\n1").putLong("b", 7).putBoolean("c", true).apply(); flush() }
        val p = Context(dir, dir).getSharedPreferences("uji", 0)
        assertEquals("é\n1", p.getString("a", null)); assertEquals(7, p.getLong("b", 0)); assertTrue(p.getBoolean("c", false))
    }
}
