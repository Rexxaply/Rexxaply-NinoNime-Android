package com.ninonime.desktop.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.MangaAsk
import com.ninonime.app.data.Supa
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.data.komik.KomikPageList
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.komik.ComicCovers
import com.ninonime.desktop.komik.ComicQuery
import com.ninonime.desktop.komik.ComicSearch
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.PageStore
import com.ninonime.desktop.komik.ReadMode
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.komik.AnimeButton
import com.ninonime.desktop.ui.komik.ComicCard
import com.ninonime.desktop.ui.komik.ComicContent
import com.ninonime.desktop.ui.komik.ComicPage
import com.ninonime.desktop.ui.komik.FindResults
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.shell.Pages
import com.ninonime.desktop.ui.komik.HomeFeed
import com.ninonime.desktop.ui.komik.HomeRows
import com.ninonime.desktop.ui.komik.PastList
import com.ninonime.desktop.ui.komik.ShelfGrid
import com.ninonime.desktop.ui.komik.SoonNote
import com.ninonime.desktop.ui.reader.ReaderScreen
import com.ninonime.desktop.ui.reader.ReadingScreen
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.Before

/** Layar Ninokuu di beberapa ukuran jendela. */
class ComicTest {
    @Before fun siap() {
        ImageStore.fetch = Sample.images; PageStore.fetch = ComicSample::page
        val d = Files.createTempDirectory("nk").toFile(); Supa.init(android.content.Context(d, d))
        ComicCovers.reset(File(d, "sampul.txt")); ComicCovers.ask = { "https://contoh/${it.drop(1).toInt() * 5 + 100}.png" }      // sampul tegak
    }

    private fun screen(name: String, w: Int, h: Int, tab: ComicTab, body: @Composable () -> Unit) = Screen(name, w, h) {
        val nav = remember { Navigator().apply { comics(tab) } }
        CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { ComicPage { body() } } } }
    }.run()

    private val feed = HomeFeed("kiryuu", ComicSample.list(ComicSample.pool), ComicSample.list(ComicSample.pool.shuffled(kotlin.random.Random(5))), "Fantasy" to ComicSample.list(ComicSample.pool.shuffled(kotlin.random.Random(6))), ComicSample.hist[0] to ComicSample.list(ComicSample.pool.shuffled(kotlin.random.Random(7))))
    @Composable private fun home() = HomeRows(ComicSample.hist, remember { ComicSample.list() }, remember { ComicSample.list(ComicSample.items.shuffled(kotlin.random.Random(3))) },
        remember { Comics.types.drop(1).map { (id, n) -> Triple(id, n, ComicSample.list(ComicSample.items.filter { it.type == id })) } }, {}, {}, feed) {}

    @Test fun beranda() {
        screen("komik-1440", 1440, 900, ComicTab.HOME) { home() }.use { it.shoot(); it.point(600f, 560f).shoot("sorot"); it.scroll(9f).shoot("gulir"); for (i in 1..3) it.scroll(16f).shoot("$i") }
        screen("komik-1920", 1920, 1000, ComicTab.HOME) { home() }.use { it.shoot(); it.scroll(22f).shoot("1"); it.scroll(14f).shoot("2") }
        screen("komik-420", 420, 760, ComicTab.HOME) { home() }.use { it.shoot(); for (i in 1..4) it.scroll(16f).shoot("$i") }
    }

    /** Lewat halaman yang sebenarnya: komik dari Beranda terbuka di halaman Info, dan Kembali pulang ke Beranda Ninokuu. */
    @Test fun bukaDanKembali() {
        Comics.clear()
        val src = Comics.query.src
        (listOf(ComicQuery(src, sort = "popular"), ComicQuery(src)) + listOf("manhwa", "manhua").map { ComicQuery(src, type = it) }).forEach { Comics.list(it).items = emptyList() }
        Comics.list(ComicQuery(src, type = "manga")).items = ComicSample.items.filter { it.type == "manga" }
        // rak tambahannya tidak meminta apa pun ke internet selama diuji
        Comics.filters[src] = com.ninonime.app.data.komik.KomikFilterData(emptyList(), emptyList(), 0)
        for (k in listOf("populer", "tamat")) Comics.extra("$src|$k") { KomikPageList(emptyList(), false) }.items = emptyList()
        val c = ComicSample.items[3]
        Comics.info(c.src, c.id, c.title, c.cover).detail = ComicSample.detail
        val nav = Navigator().apply { comics(ComicTab.HOME) }
        Screen("komik-buka", 1440, 900) { CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { Pages(nav) } } }.run(20).use {
            it.shoot()
            nav.comic(c.src, c.id, c.title, c.cover); assertTrue(nav.current is Route.Comic); it.run(10).shoot("info")
            nav.back(); assertEquals(Route.Comics, nav.current); it.run(10).shoot("pulang")
        }
        Comics.clear(); Comics.filters.remove(src)
    }

    @Test fun jelajahKoleksiRiwayat() {
        for (w in listOf(1440, 420)) {
            screen("komik-cari-$w", w, 860, ComicTab.FIND) { FindResults(ComicQuery("komiku", type = "manga", genres = listOf("isekai")), remember { ComicSample.list() }, ComicSample.filters) {} }.use { it.shoot() }
            screen("komik-cari-anime-$w", w, 860, ComicTab.FIND) {
                androidx.compose.runtime.LaunchedEffect(Unit) { Comics.seek(MangaAsk(listOf("Tensei Goblin", "Tensei Goblin Dakedo Shitsumon Aru", "What's Wrong with Getting"), listOf("bacakomik"))) }
                FindResults(Comics.query, remember { ComicSample.list() }, ComicSample.filters) {}
            }.use { it.shoot() }
            Comics.settle(back = true)
            screen("komik-koleksi-$w", w, 860, ComicTab.SHELF) { ShelfGrid(ComicSample.lib, ComicSample.hist, ComicSample.latest, true, null, {}) {} }.use { it.shoot() }
            screen("komik-riwayat-$w", w, 860, ComicTab.PAST) { PastList(ComicSample.hist, true, null, {}, {}) {} }.use { it.shoot() }
        }
    }

    private fun info() = Comics.info("komiku", "k0").apply { detail = ComicSample.detail; title = ComicSample.detail.title; cover = ComicSample.detail.cover; similar = ComicSample.items.drop(4) }

    @Test fun halamanKomik() {
        for (w in listOf(1440, 420)) Screen("komik-info-$w", w, 860) {
            val nav = remember { Navigator().apply { swap(); comic("komiku", "k0") } }
            CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { ComicContent(remember { info() }, {}, {}) { AnimeButton("Lanjut nonton · Season 2 ep 5", false) {}; GhostButton("Simpan", icon = "heart") {} } } } }
        }.run().use { it.shoot(); it.scroll(6f).shoot("gulir") }
        Screen("komik-info-segera", 1024, 700) {
            val nav = remember { Navigator().apply { swap(); comic("komiku", "k0") } }
            CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { ComicContent(remember { info() }, {}, {}) { SoonNote("Anime tayang 2027"); GhostButton("Simpan", icon = "heart") {} } } } }
        }.run().use { it.shoot() }
    }

    @Test fun membaca() {
        fun baca(name: String, w: Int, h: Int, mode: ReadMode) {
            Reader.info = info(); Reader.chapterId = "c40"; Reader.pages = List(9) { "https://contoh/${name.length * 100 + it}.jpg" }; Reader.mode = mode; Reader.bars = true
            Screen(name, w, h) { CompositionLocalProvider(LocalNavigator provides Navigator()) { ReaderScreen() } }.run().use {
                it.shoot(); if (mode == ReadMode.SCROLL) { it.scroll(30f).shoot("gulir"); assertTrue(Reader.page >= 1) } else { val p = Reader.page; Reader.turn(true); it.scroll(0f).shoot("balik"); assertEquals(p + if (mode == ReadMode.SPREAD) 2 else 1, Reader.page) }
                Reader.chapters = true; it.scroll(0f).shoot("daftar"); Reader.chapters = false
            }
            Reader.close()
        }
        Reader.info = info(); Reader.chapterId = "c40"; Reader.pages = List(9) { "https://contoh/${900 + it}.jpg" }; Reader.mode = ReadMode.SCROLL
        ReadWindow.toggle(); assertTrue(ReadWindow.on)
        for ((w, h) in listOf(560 to 900, 340 to 620)) Screen("jendela-baca-$w", w, h) { ReadingScreen() }.run(6).use {
            it.shoot(); Reader.chapters = true; it.scroll(0f).shoot("daftar"); Reader.chapters = false
            it.point(w / 2f, h / 2f); it.shoot("bersih"); ReadWindow.lock(); it.scroll(4f).shoot("kunci"); ReadWindow.escape(); assertTrue(ReadWindow.on); ReadWindow.lock(); Reader.bars = true
        }
        ReadWindow.escape(); assertFalse(ReadWindow.on); assertTrue(Reader.open); Reader.close()
        baca("baca-gulir-1440", 1440, 900, ReadMode.SCROLL); baca("baca-halaman-1280", 1280, 800, ReadMode.PAGE); baca("baca-dua-1600", 1600, 900, ReadMode.SPREAD); baca("baca-gulir-420", 420, 760, ReadMode.SCROLL)
    }

    @Test fun sampulMendatarDiganti() {
        val c = ComicSample.items.first { it.cover.substringAfterLast('/').substringBefore('.').toInt() % 5 == 4 }      // 640 x 480
        Screen("komik-sampul", 480, 420) { Row(Modifier.padding(20.dp), Arrangement.spacedBy(20.dp)) { ComicCard(c, 200f, Modifier.width(200.dp)) {}; ComicCard(c.copy(src = "kiryuu"), 200f, Modifier.width(200.dp)) {} } }.run().use { it.shoot() }
        assertTrue(ComicCovers.of(c.src, c.id) != null); assertEquals(null, ComicCovers.of("kiryuu", c.id))
        // diingat untuk pembukaan berikutnya
        val f = ComicCovers.file; ComicCovers.reset(f); ComicCovers.load(); assertTrue(ComicCovers.of(c.src, c.id) != null)
    }

    @Test fun pencarianMemeriksaHalamanLonggar() = runBlocking {
        fun page(vararg t: String, next: Boolean = true) = KomikPageList(t.mapIndexed { i, s -> KomikItem("shinigami", "$s$i", s, "", "manhwa", "", "") }, next)
        val pages = listOf(page("Sword King", "Iblis Senja"), page("Pedang Iblis", "Demon King"), page("Pedang Senja", "Pendekar Pedang Senja"), page("Senja Lain", next = false))
        val r = ComicSearch(ComicQuery("shinigami", "pedang senja")) { pages[it - 1] }.load()
        assertEquals(listOf("Pedang Senja", "Pendekar Pedang Senja"), r.items.map { it.title }); assertFalse(r.hasNext)
        assertTrue(ComicSearch(ComicQuery("shinigami", "naga api")) { pages[it - 1] }.load().items.isEmpty())
    }
}
