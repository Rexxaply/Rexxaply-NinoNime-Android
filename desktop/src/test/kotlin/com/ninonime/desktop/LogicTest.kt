package com.ninonime.desktop

import com.ninonime.app.data.ThemeKind
import com.ninonime.app.data.ThemeSong
import com.ninonime.desktop.music.LiveDeck
import com.ninonime.desktop.platform.Startup
import com.ninonime.desktop.ui.detail.InfoTab
import com.ninonime.app.data.komik.readingRow
import android.content.Context
import com.ninonime.app.data.AirState
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeAsk
import com.ninonime.desktop.ui.search.SearchQuery
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.EpRow
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLatest
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.app.data.MangaAsk
import com.ninonime.desktop.komik.ComicQuery
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.ShelfLogic
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.player.ServerGroups
import com.ninonime.desktop.player.ServerQuality
import com.ninonime.desktop.ui.auth.AuthForm
import com.ninonime.desktop.ui.browse.BrowseKey
import com.ninonime.desktop.ui.detail.EpisodeList
import com.ninonime.desktop.ui.favorites.Collection
import com.ninonime.desktop.ui.favorites.SavedFilter
import com.ninonime.desktop.ui.favorites.SavedRow
import com.ninonime.desktop.ui.favorites.SavedSort
import com.ninonime.desktop.ui.home.HomeModel
import com.ninonime.desktop.ui.home.marathon
import com.ninonime.desktop.ui.komik.chapterName
import com.ninonime.desktop.ui.komik.scoreOf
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

    @Test fun `tautan dari browser tidak bisa membawa perintah`() {
        assertEquals(0, Startup.args(arrayOf(Startup.LINK, "ninonime://masuk")).size)
        assertEquals(0, Startup.args(arrayOf(Startup.LINK, "ninonime://x", "--keluar")).size)
        assertEquals(listOf("--ninokuu"), Startup.args(arrayOf("--ninokuu")).toList()); assertEquals(0, Startup.args(emptyArray()).size)
    }

    @Test fun `email diperiksa`() {
        assertTrue(AuthForm.validEmail("nama@email.com")); assertFalse(AuthForm.validEmail("nama@email")); assertFalse(AuthForm.validEmail("a..b@email.com"))
    }

    @Test fun `menu samping hanya menandai satu tempat`() {
        val n = Navigator()
        assertEquals(Route.Home, n.place)
        n.go(Route.Leaders); assertEquals(Route.Leaders, n.place)
        n.open(Tab.SEARCH); n.go(Route.Discuss); assertEquals(Route.Discuss, n.place)
        n.go(Route.Thread(7)); assertEquals(Route.Discuss, n.place)
        n.back(); n.back(); assertEquals(Route.Search, n.place)
        n.open(Tab.ACCOUNT); n.go(Route.Settings(SettingPage.LEVEL)); assertEquals(Route.Account, n.place)
        n.comics(ComicTab.FIND); assertEquals(Route.Comics, n.place)
        n.go(Route.Leaders); assertEquals(Route.Leaders, n.place)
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

    @Test fun `ninokuu dan ninonime mengingat halamannya masing-masing`() {
        val n = Navigator()
        n.open(Tab.SCHEDULE); n.open(a(3)); n.swap(); assertTrue(n.inComics); assertEquals(Route.Comics, n.current)
        n.comic("komiku", "x"); n.comic("komiku", "x"); assertEquals(3, n.stack.size)
        n.swap(); assertFalse(n.inComics); assertEquals(3, (n.current as Route.Detail).anime.id)
        n.swap(); assertEquals(Route.Comic("komiku", "x"), n.current)
        repeat(30) { n.comic("komiku", "$it") }; assertTrue(n.inComics); assertTrue(n.stack.size <= 12)
        n.search(); assertEquals(Route.Comics, n.current); assertEquals(ComicTab.FIND, Comics.tab); Comics.tab = ComicTab.HOME
        n.back(); assertEquals(Route.Home, n.current)
    }
    @Test fun `mencari manga dari halaman anime pulang ke anime itu`() {
        val nav = Navigator(); val a = Anime(7, "Uji")
        Comics.seek(MangaAsk(listOf("x"), emptyList())); Comics.settle(back = true)          // sumber tersimpan hanya dibaca sekali, di awal
        Comics.query = ComicQuery("westmanga", q = "lama", type = "manhwa")
        nav.open(a); nav.findComic(MangaAsk(listOf("Uji Manga", "Uji Manga Panjang"), listOf("bacakomik", "komiku")))
        assertEquals(ComicQuery("bacakomik", "Uji Manga"), Comics.query); assertEquals(2, Comics.hints.size)
        nav.comic("komiku", "x"); nav.back(); assertEquals("bacakomik", Comics.query.src); nav.back(); assertEquals(Route.Detail(a), nav.current); assertFalse(nav.inComics)
        // sumber dan saringan milik pemakainya sendiri tidak ikut berubah
        assertEquals(ComicQuery("westmanga", q = "lama", type = "manhwa"), Comics.query); assertTrue(Comics.hints.isEmpty()); Comics.query = ComicQuery("komiku")
        nav.comic("komiku", "x"); nav.back(); assertEquals(Route.Detail(a), nav.current)
    }

    @Test fun `anime dan komiknya bolak-balik tanpa menumpuk halaman`() {
        val nav = Navigator(); val a = Anime(7, "Uji")
        // dari Ninokuu: animenya ditumpuk, lalu Kembali pulang ke komiknya
        nav.comics(ComicTab.HOME); nav.comic("komiku", "x"); val comic = nav.current; nav.watch(a)
        assertEquals(Route.Detail(a, fromComic = true), nav.current); assertTrue(nav.inComics); val n = nav.backToComic
        nav.back(); assertEquals(comic, nav.current); assertEquals(n + 1, nav.backToComic)
        // dari Info anime: komiknya tahu animenya tepat di bawah
        nav.open(Tab.HOME); nav.open(a); nav.read("komiku", "x", "Uji", ""); assertTrue((nav.current as Route.Comic).fromAnime)
        nav.back(); assertEquals(Route.Detail(a), nav.current); assertEquals(n + 1, nav.backToComic)
        // komik lain yang dibuka dari komik tidak mengaku dibuka dari anime
        nav.read("komiku", "x", "Uji", ""); nav.comic("komiku", "y"); assertFalse((nav.current as Route.Comic).fromAnime)
    }

    @Test fun `mencari anime dari halaman komik pulang ke komik itu`() {
        val nav = Navigator(); SearchQuery.text = "lama"; SearchQuery.category = ContentCategory.DRAMA; SearchQuery.type = "Movie"
        nav.comics(ComicTab.HOME); nav.comic("komiku", "x"); val comic = nav.current
        nav.findAnime(AnimeAsk(listOf("Martial Peak", "Wu Lian Dianfeng"), ContentCategory.DONGHUA))
        assertEquals(Route.Search, nav.current); assertEquals("Martial Peak", SearchQuery.text); assertEquals(ContentCategory.DONGHUA, SearchQuery.category); assertEquals(2, SearchQuery.hints.size)
        nav.search(); assertEquals(Route.Search, nav.current); assertTrue(nav.inComics)
        nav.back(); assertEquals(comic, nav.current)
        assertEquals("lama", SearchQuery.text); assertEquals(ContentCategory.DRAMA, SearchQuery.category); assertEquals("Movie", SearchQuery.type); assertTrue(SearchQuery.hints.isEmpty())
        SearchQuery.text = ""; SearchQuery.type = ""; SearchQuery.category = ContentCategory.ANIME; Comics.tab = ComicTab.HOME
    }

    @Test fun `baris lanjut baca tanpa 18+ dan tanpa kembar`() {
        fun h(src: String, id: String) = KomikHistItem(src, id, id, "", "1", 1, "2026-12-24T00:00:00Z")
        assertEquals(listOf("a", "b"), readingRow(listOf(h("komiku", "a"), h("doujindesu", "x"), h("komiku", "a"), h("kiryuu", "b"), h("", "c"))).map { it.id })
        assertEquals(12, readingRow(List(30) { h("komiku", "$it") }).size)
    }

    @Test fun `tab info mengikuti jenis judulnya`() {
        assertEquals("https://www.youtube.com/results?search_query=Everlasting+krage", LiveDeck.searchUrl(ThemeSong(ThemeKind.ED, 2, "Everlasting", "krage", "")))
        assertEquals(listOf("", "Versi TV", "Cuplikan 30 dtk"), LiveDeck.sources(ThemeSong(ThemeKind.ED, 2, "a", "b", "")).map { it.note })
        assertEquals(InfoTab.entries.toList(), InfoTab.of(ContentCategory.ANIME, false))
        assertEquals(listOf(InfoTab.EPISODE, InfoTab.COMMENTS), InfoTab.of(ContentCategory.DRAMA, false)); assertEquals(listOf(InfoTab.COMMENTS), InfoTab.of(ContentCategory.DRAMA, true))
    }

    @Test fun `chapter baru di koleksi komik`() {
        assertEquals(3, ShelfLogic.unread("15", "12")); assertEquals(1, ShelfLogic.unread("12.5", "12")); assertEquals(0, ShelfLogic.unread("10", "12")); assertEquals(0, ShelfLogic.unread("Tamat", "12")); assertEquals(0, ShelfLogic.unread("3", null))
        fun k(id: String, title: String, shelf: String, at: String) = KomikLibItem("komiku", id, title, "", false, shelf, at)
        val lib = listOf(k("1", "Bulan", "Favoritku", "2026-01-01"), k("2", "Awan", "", "2026-03-01"), k("3", "Cakra", "Favoritku", "2026-02-01"))
        val latest = mapOf("komiku|1" to KomikLatest("20", "2026-12-01", "manga"), "komiku|3" to KomikLatest("5", "2026-12-20", "manhwa"))
        val hist = listOf(KomikHistItem("komiku", "1", "Bulan", "", "18", 3, "2026-12-02"))
        fun ids(shelf: String?, sort: String, q: String = "") = ShelfLogic.rows(lib, hist, latest, shelf, sort, q).joinToString("") { it.item.id }
        assertEquals("312", ids(null, "update")); assertEquals("231", ids(null, "added")); assertEquals("213", ids(null, "az")); assertEquals("31", ids("Favoritku", "update")); assertEquals("2", ids(null, "az", "aw"))
        // zona waktu berbeda: yang rilis lebih akhir tetap di depan, walau tulisannya lebih kecil
        val zones = mapOf("komiku|1" to KomikLatest("1", "2026-12-20T03:00:00Z", ""), "komiku|3" to KomikLatest("1", "2026-12-20T09:00:00+07:00", ""))
        assertEquals("132", ShelfLogic.rows(lib, hist, zones, null, "update", "").joinToString("") { it.item.id })
        assertEquals(2, ShelfLogic.rows(lib, hist, latest, null, "az", "bulan").single().unread); assertEquals(listOf("Favoritku"), ShelfLogic.shelves(lib))
        assertEquals("8,3", scoreOf("83")); assertEquals("7,8", scoreOf("7.8")); assertEquals("", scoreOf("0")); assertEquals("Chapter 12", chapterName("12")); assertEquals("Prolog", chapterName("Prolog"))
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

    @Test fun `episode desimal dan OVA memakai tulisannya sendiri`() {
        fun e(n: Int, t: String) = EpInfo(n, "", "", false, noText = t)
        val l = EpisodeList(a(7).copy(eps = 0), listOf(e(1, "1"), e(2, "2"), e(3, "1.5"), e(4, "OVA")))
        assertEquals(listOf("Episode 1", "Episode 2", "Episode 1.5", "OVA"), (1..4).map(l::label)); assertEquals(listOf("1", "2", "1.5", "OVA"), (1..4).map(l::cell))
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

    @Test fun `berkas pengaturan yang rusak dipulihkan dari cadangannya`() {
        val dir = Files.createTempDirectory("nn").toFile()
        val c = Context(dir, dir); val e = c.getSharedPreferences("uji", 0)
        e.edit().putString("session", "lama").apply(); e.edit().putString("session", "baru").apply()
        val f = dir.walk().first { it.isFile && it.name.startsWith("uji") && !it.name.endsWith(".bak") }
        assertEquals("baru", Context(dir, dir).getSharedPreferences("uji", 0).getString("session", null))      // langsung tertulis, tanpa menunggu flush
        f.writeText("rusak"); assertEquals("lama", Context(dir, dir).getSharedPreferences("uji", 0).getString("session", null))
    }

    @Test fun `server digabung dan resolusinya dipisah`() {
        val list = listOf(VideoStream("NinoNime 1", "1080p", "https://a/1"), VideoStream("NinoNime 1", "720p", "https://a/2"), VideoStream("NinoNime 1 #2", "480p", "https://a/3"), VideoStream("Blogger", "360p", "https://a/4"), VideoStream("Lain", "720p", "https://a/5", variants = listOf(VideoVariant("480p", 480, "https://a/6"), VideoVariant("720p", 720, "https://a/5"))))
        val g = ServerGroups.of(list, setOf(3))
        assertEquals(listOf("NinoNime 1", "Blogger", "Lain"), g.map { it.name }); assertEquals("1080p, 720p, 480p", g[0].summary); assertEquals(listOf(false, true, false), g.map { it.failed })
        val now = ServerGroups.playing(g[0], 1, -1); assertEquals("720p", now?.label); assertEquals(g[0], ServerGroups.current(g, 2))
        assertEquals(ServerQuality("720p", 720, 4, 1), ServerGroups.pick(g[2], now)); assertEquals("360p", ServerGroups.pick(g[1], now).label)
        assertEquals("480p", ServerGroups.pick(g[2], g[0].qualities.last()).label)
    }

    @Test fun `koleksi dibagi menurut keadaan tayangnya`() {
        fun row(id: Int, title: String, air: AirState?, ageH: Long?, score: Double) = SavedRow(SavedItem(id, title, "", false, id.toLong()), a(id).copy(title = title, score = score), EpSummary(listOf(EpRow(3, ageH)), false), air)
        val rows = listOf(row(1, "Cakra", AirState.ONGOING, 90, 7.0), row(2, "Bara", AirState.TAMAT, null, 9.0), row(3, "Angin", AirState.DITUNDA, 5, 8.0), row(4, "Dian", null, null, 6.0))
        val all = Collection.groups(rows, SavedFilter.ALL, SavedSort.NEW, "")
        assertEquals(listOf("Ongoing", "Tamat", "Lainnya"), all.map { it.title }); assertEquals(listOf(3, 1), all[0].rows.map { it.saved.id })
        assertEquals(listOf(1), Collection.groups(rows, SavedFilter.ONGOING, SavedSort.TITLE, "cak").single().rows.map { it.saved.id })
        assertTrue(rows[2].isNew); assertFalse(rows[0].isNew)
    }
}
