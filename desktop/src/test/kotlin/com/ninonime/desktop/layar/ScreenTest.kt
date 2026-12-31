package com.ninonime.desktop.layar

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.ninonime.desktop.ui.comment.DiscussRow
import com.ninonime.desktop.ui.leader.LeaderContent
import com.ninonime.desktop.ui.leader.LeaderCard
import com.ninonime.desktop.nav.Route
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderPeriod
import com.ninonime.app.data.Supa
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.player.ServerGroup
import com.ninonime.desktop.player.ServerGroups
import com.ninonime.desktop.player.ServerQuality
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.ui.auth.AuthScene
import com.ninonime.desktop.ui.auth.KeypassScreen
import com.ninonime.desktop.ui.auth.LoginForm
import com.ninonime.desktop.ui.auth.LoginScreen
import com.ninonime.desktop.ui.auth.scan.ScanContent
import com.ninonime.desktop.ui.auth.scan.ScanState
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.app.data.Load
import com.ninonime.desktop.ui.detail.DetailMore
import com.ninonime.desktop.ui.detail.InfoTab
import com.ninonime.desktop.ui.detail.Piece
import com.ninonime.desktop.ui.favorites.FavoritesView
import com.ninonime.desktop.ui.favorites.SavedRow
import com.ninonime.desktop.ui.home.HomeContent
import com.ninonime.desktop.ui.search.SearchContent
import com.ninonime.desktop.ui.search.SearchKey
import com.ninonime.desktop.ui.search.SearchResult
import com.ninonime.app.data.ContentCategory
import androidx.compose.runtime.remember
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeAsk
import com.ninonime.desktop.ui.search.SearchQuery
import com.ninonime.app.data.AnimePage
import com.ninonime.desktop.ui.browse.BrowseContent
import com.ninonime.desktop.ui.browse.BrowseKey
import com.ninonime.desktop.ui.browse.BrowseList
import com.ninonime.desktop.ui.drama.DramaContent
import com.ninonime.desktop.ui.favorites.FavoritesContent
import com.ninonime.desktop.ui.home.AnimeStage
import com.ninonime.desktop.ui.home.PosterRow
import com.ninonime.desktop.ui.schedule.ScheduleContent
import com.ninonime.desktop.ui.schedule.ScheduleData
import kotlin.test.assertFalse
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.ui.update.UpdateCard
import com.ninonime.desktop.update.Release
import com.ninonime.desktop.update.UpdateStep
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.ui.detail.EpisodeList
import com.ninonime.desktop.ui.player.PlayerContent
import com.ninonime.desktop.ui.player.PlayerEvents
import com.ninonime.desktop.ui.player.PlayerView
import kotlin.test.assertTrue
import org.junit.Before
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tiap halaman digambar di beberapa ukuran jendela; gagal bila ada halaman yang tidak bisa disusun. */
class ScreenTest {
    @Before fun siap() { ImageStore.fetch = Sample.images; val d = Files.createTempDirectory("nn").toFile(); Supa.init(Context(d, d)) }

    private fun screen(name: String, w: Int, h: Int, density: Float = 1f, tab: Tab? = Tab.HOME, body: @Composable () -> Unit) =
        Screen(name, w, h, density) { val nav = Navigator().apply { tab?.let(::open) }; CompositionLocalProvider(LocalNavigator provides nav) { if (tab == null) body() else ShellFrame(nav) { PageRoom(nav.current, body) } } }.run()

    @Composable private fun home() = HomeContent(Sample.home, Sample.history, {}, {}, {}, {}, { DiscussRow(TalkSample.talks, {}) {} }) { LeaderCard(Sample.board, Sample.worn, 0, {}, {}) {} }
    private fun infoPage(name: String, w: Int, h: Int, tab: InfoTab? = null, drama: Boolean = false, more: DetailMore = Sample.more, deck: SampleDeck = SampleDeck(), short: Boolean = false) =
        screen(name, w, h, tab = null) { InfoSample(tab, drama, more, deck, short) }

    @Test fun beranda() {
        screen("beranda-1440", 1440, 900) { home() }.use { it.shoot(); it.point(30f, 300f).shoot("menu"); it.point(900f, 500f); it.scroll(14f).shoot("1"); it.scroll(14f); for (i in 2..6) it.scroll(16f).shoot("$i") }
        screen("beranda-1900", 1900, 1000) { home() }.use { it.shoot(); it.scroll(16f).shoot("gulir") }
        screen("beranda-420", 420, 760) { home() }.use { it.shoot(); it.scroll(9f).shoot("gulir"); it.scroll(16f).shoot("bawah") }
        screen("beranda-800", 800, 600) { home() }.use { it.shoot() }
    }

    /** Digenggam lalu digeser: isinya berpindah, dan melepasnya tidak dianggap klik. */
    @Test fun geser() {
        var opened = 0
        Screen("geser", 1200, 320) { CompositionLocalProvider(LocalNavigator provides Navigator()) { PosterRow("Uji", Sample.related) { opened++ } } }.run(26).use {
            val before = it.pixels(); it.drag(900f, 150f, 300f, 150f); assertEquals(0, opened); assertFalse(before.contentEquals(it.pixels())); it.shoot()
            it.click(300f, 150f); assertEquals(1, opened)
        }
    }

    /** Panggung Anime: digeser berganti poster depan tanpa membuka Info, klik poster dan tombolnya membuka yang benar. */
    @Test fun panggungAnime() {
        val opened = mutableListOf<Int>(); val played = mutableListOf<Int>()
        Screen("panggung", 1360, 900) { CompositionLocalProvider(LocalNavigator provides Navigator()) { AnimeStage(Sample.related, { played += it.id }) { opened += it.id } } }.run(20).use {
            it.shoot(); it.drag(900f, 200f, 800f, 200f); assertEquals(emptyList(), opened); it.shoot("geser")
            it.click(150f, 200f); assertEquals(listOf(Sample.related[1].id), opened)
            it.click(340f, 325f); assertEquals(listOf(Sample.related[1].id), played)
        }
    }

    @Test fun lihatSemua() {
        fun daftar(items: List<Anime>) = BrowseList { AnimePage(emptyList(), false) }.apply { this.items = items }
        fun buka(name: String, w: Int, h: Int, kind: String) = screen(name, w, h, tab = null) {
            val nav = LocalNavigator.current; remember { nav.browse(kind) }
            ShellFrame(nav) { PageRoom(nav.current) { if (kind == "drama") DramaContent(Sample.dramaPage, {}, {}, { _, _ -> }) {} else BrowseContent(BrowseKey(kind), remember { daftar(Sample.related) }, {}, {}, {}) {} } }
        }
        buka("semua-drama", 1440, 900, "drama").use { it.shoot(); it.scroll(9f).shoot("gulir"); for (i in 1..3) it.scroll(18f).shoot("$i") }
        buka("semua-drama-900", 900, 700, "drama").use { it.shoot() }; buka("semua-drama-420", 420, 760, "drama").use { it.shoot() }
        for (k in listOf("movie", "end", "anime", "season", "donghua", "hot", DramaShelf.LATEST_SERIES.kind)) buka("semua-$k", 1300, 860, k).use { it.shoot() }
        buka("semua-movie-420", 420, 760, "movie").use { it.shoot() }
    }

    @Test fun peringkat() {
        for (w in listOf(1900, 1440, 900, 420)) screen("peringkat-$w", w, if (w == 900) 640 else 900, tab = null) {
            val nav = LocalNavigator.current; remember { nav.go(Route.Leaders) }
            ShellFrame(nav) { PageRoom(nav.current) { LeaderContent(Sample.board, Sample.worn, LeaderPeriod.All, {}) {} } }
        }.use { it.shoot(); if (w > 1000) it.point(w * .3f, 400f).shoot("dekat"); it.scroll(9f).shoot("gulir") }
        screen("peringkat-kosong", 1440, 760, tab = null) { ShellFrame(LocalNavigator.current) { PageRoom(Route.Leaders) { LeaderContent(LeaderBoard(emptyList(), null), emptyMap(), LeaderPeriod.Day, {}) {} } } }.use { it.shoot() }
        // berganti periode: selama yang baru dimuat kartunya meredup tanpa berubah tinggi
        Screen("peringkat-ganti", 1440, 380) { CompositionLocalProvider(LocalNavigator provides Navigator()) { LeaderCard(Sample.board, Sample.worn, 1, {}, {}, waiting = true) {} } }.use { it.run(20).shoot() }
        for (w in listOf(1440, 420)) Screen("peringkat-kartu-$w", w, if (w > 640) 380 else 640) { CompositionLocalProvider(LocalNavigator provides Navigator()) { LeaderCard(Sample.board, Sample.worn, 1, {}, {}) {} } }.run(24).use { it.shoot() }
    }

    @Test fun jadwalDanFavorit() {
        val now = System.currentTimeMillis()
        fun jadwal(name: String, w: Int, h: Int) = screen(name, w, h, tab = Tab.SCHEDULE) { ScheduleContent(ScheduleData(3, "all", Sample.week(now), now, false), {}, {}, {}) {} }
        jadwal("jadwal-1440", 1440, 900).use { it.shoot() }; jadwal("jadwal-420", 420, 760).use { it.shoot() }
        fun favorit(name: String, w: Int, h: Int, tab: Int, rows: List<SavedRow> = Sample.saved) = screen(name, w, h, tab = Tab.FAVORITES) { remember { FavoritesView.tab = tab }; FavoritesContent(rows, false, Sample.history, {}, {}, {}, {}) {} }
        favorit("favorit-1440", 1440, 900, 0).use { it.shoot(); it.scroll(9f).shoot("gulir") }; favorit("favorit-420", 420, 760, 0).use { it.shoot() }; favorit("favorit-kosong", 1100, 760, 0, emptyList()).use { it.shoot() }
        favorit("riwayat-1440", 1440, 900, 1).use { it.shoot() }; favorit("riwayat-420", 420, 760, 1).use { it.shoot() }
        screen("pintasan", 1300, 800) { val nav = LocalNavigator.current; remember { nav.help = true }; home() }.use { it.shoot() }
    }

    @Test fun info() {
        infoPage("info-1440", 1440, 900).use { it.shoot(); it.scroll(6f).shoot("gulir") }
        infoPage("info-1900", 1900, 1000).use { it.shoot() }
        for (t in InfoTab.entries) for (w in listOf(1440, 900, 420)) infoPage("info-${t.name.lowercase()}-$w", w, 800, t).use { it.shoot() }
        infoPage("info-420", 420, 760).use { it.shoot(); it.scroll(9f).shoot("gulir") }
        infoPage("info-drama-1100", 1100, 800, drama = true).use { it.scroll(4f).shoot() }
        // gagal memuat: hanya tabnya yang memberi tahu, halamannya tetap utuh
        infoPage("info-galat", 1200, 800, InfoTab.SEASON, more = DetailMore(relations = Piece(Load.ERROR, error = "Network: timeout"))).use { it.shoot() }
    }

    /** Bagian piksel yang berubah, 0..1; sorotan kursor saja hanya mengubah sedikit. */
    private fun changed(a: IntArray, b: IntArray) = a.indices.count { a[it] != b[it] } / a.size.toDouble()

    /** Roda tetikus menggerakkan halaman di mana pun kursornya, juga bergantian antara kolom info dan sisi kanannya. */
    @Test fun gulirInfo() {
        val hero = .7f to .2f; val kanan = .7f to .8f; val kotak = .13f to .85f; val sela = .2f to .3f
        infoPage("info-gulir", 1440, 900).use { s ->
            for ((i, at) in listOf(kanan, kotak, kanan, hero, sela, kotak, kanan).withIndex()) { val before = s.pixels(); s.scroll(if (i < 4) 2f else -2f, at.first, at.second); assertTrue(changed(before, s.pixels()) > .02, "guliran ke-$i di $at tidak merespons") }
            s.scroll(60f).shoot("ujung"); val end = s.pixels(); s.scroll(9f); assertTrue(changed(end, s.pixels()) < .02, "sudah mentok tetapi masih bergerak")
            s.scroll(-90f, kotak.first, kotak.second).shoot("kembali")
        }
        // isinya pendek: kolom info yang lebih panjang tetap terbaca habis walau kursornya di sisi kanan
        infoPage("info-pendek", 1900, 760, short = true).use { s -> s.shoot(); val before = s.pixels(); s.scroll(8f, kanan.first, kanan.second).shoot("bawah"); assertTrue(changed(before, s.pixels()) > .02, "kolom infonya tidak bergulir"); s.scroll(-20f, hero.first, hero.second); assertTrue(changed(before, s.pixels()) < .02, "tidak kembali ke atas") }
    }

    @Test fun laguInfo() {
        for (w in listOf(1440, 1900, 900, 420)) infoPage("info-lagu-$w", w, 860, InfoTab.SONGS, deck = SampleDeck(SampleDeck.songs[3])).use { it.shoot() }
        infoPage("info-lagu-memuat", 1440, 860, InfoTab.SONGS, deck = SampleDeck(SampleDeck.songs[1]).apply { loading = true; note = "Versi TV" }).use { it.shoot() }
        // memilih lagu lain, lalu pindah tab: lagunya berhenti
        val deck = SampleDeck(); infoPage("info-lagu-pilih", 1440, 860, InfoTab.SONGS, deck = deck).use { s -> s.shoot(); assertEquals(null, deck.key); for (y in 380..640 step 20) if (deck.key == null) s.click(600f, y.toFloat()); assertTrue(deck.playing, "lagu tidak terpilih"); s.shoot("dipilih"); s.click(430f, 73f); assertEquals(null, deck.key, "lagunya tidak berhenti saat tabnya ditinggalkan") }
    }

    @Test fun cari() {
        fun hasil() = SearchResult(SearchKey(ContentCategory.ANIME, "", "")).apply { items = Sample.related }
        val all = listOf(ContentCategory.ANIME, ContentCategory.DONGHUA, ContentCategory.DRAMA)
        screen("cari-1440", 1440, 900, tab = Tab.SEARCH) { SearchContent(hasil(), all) {} }.use { it.shoot() }
        screen("cari-420", 420, 760, tab = Tab.SEARCH) { SearchContent(hasil(), all) {} }.use { it.shoot() }
        for (w in listOf(1440, 420)) screen("cari-komik-$w", w, 760, tab = Tab.SEARCH) {
            androidx.compose.runtime.LaunchedEffect(Unit) { SearchQuery.seek(AnimeAsk(listOf("Tensei Goblin", "Tensei Goblin Dakedo Shitsumon Aru", "So What's Wrong"), ContentCategory.ANIME)) }
            SearchContent(remember { hasil() }, all) {}
        }.use { it.shoot() }
        SearchQuery.settle()
    }

    @Composable private fun login(state: ScanState) = AuthScene(List(30) { "https://contoh/$it.png" }) { LoginScreen({ LoginForm("", {}, {}, {}) }) { ScanContent(state) {} } }
    private fun masuk(name: String, w: Int, h: Int, state: ScanState = ScanState.Ready("ABCD2345"), density: Float = 1f) = screen(name, w, h, density, tab = null) { login(state) }

    @Test fun masuk() {
        masuk("masuk-1360", 1360, 840).use { it.shoot(); assertEquals("ninonime://masuk-pc/ABCD2345", it.readQr()) }
        masuk("masuk-1024", 1024, 700, ScanState.Seen("ABCD2345")).use { it.shoot() }
        masuk("masuk-420", 420, 760).use { it.shoot(); it.click(295f, 259f).shoot("hp"); assertEquals("ninonime://masuk-pc/ABCD2345", it.readQr()) }
        masuk("masuk-2560", 2560, 1440, ScanState.Stopped("Kode sudah lewat waktu", "Buat kode baru kalau HP-mu sudah siap.")).use { it.shoot() }
        screen("keypass-1000", 1000, 700, tab = null) { AuthScene(List(30) { "https://contoh/$it.png" }) { KeypassScreen() } }.use { it.shoot() }
    }

    @Test fun pembaruan() {
        val r = Release("2.1.20", listOf("Baru: Pembaruan otomatis, versi baru muncul sendiri dan terpasang sekali klik tanpa browser", "Baru: Halaman Jadwal dan Favorit, isinya sama dengan di HP", "Perbaikan: Baris sampul lebih mulus saat digeser"), Release.Setup(58_306_760, "0".repeat(64)))
        val steps = listOf("tawar" to UpdateStep.Offer, "unduh" to UpdateStep.Downloading(.46f), "pasang" to UpdateStep.Installing, "gagal" to UpdateStep.Failed("Unduhannya terputus. Periksa koneksi internetmu, lalu coba lagi."))
        for ((name, step) in steps) for (w in listOf(1100, 420)) {
            if (w == 420 && name != "tawar") continue
            screen("pembaruan-$name-$w", w, 720) { home(); Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .66f)).padding(20.dp), Alignment.Center) { UpdateCard(r, "2.1.19", step, {}, {}) } }.use { it.shoot() }
        }
        // catatan sepanjang apa pun, tombol Update tetap di dalam layar
        val long = r.copy(notes = List(8) { "Baru: Catatan nomor $it yang sengaja ditulis panjang sekali supaya memakan beberapa baris di dalam pop-up versi baru" })
        var pressed = 0
        screen("pembaruan-panjang", 1024, 712) { home(); Box(Modifier.fillMaxSize().padding(20.dp), Alignment.Center) { UpdateCard(long, "2.1.19", UpdateStep.Offer, { pressed++ }, {}) } }.use { s -> s.shoot(); for (y in 600..680 step 20) s.click(340f, y.toFloat()) }
        assertTrue(pressed > 0, "tombol Update terdorong keluar layar")
    }

    @Test fun menonton() {
        val streams = listOf(VideoStream("PixelDrain", "720p", "https://a/1", variants = listOf(VideoVariant("1080p", 1080, "https://a/0"), VideoVariant("720p", 720, "https://a/1"), VideoVariant("480p", 480, "https://a/2")))) +
            listOf(1080, 720, 480, 360).mapIndexed { i, q -> VideoStream(if (i == 0) "Filedon" else "Filedon #${i + 1}", "${q}p", "https://b/$q") } + VideoStream("Blogger", "360p", "https://a/4")
        val servers = ServerGroups.of(streams, setOf(5)); assertEquals(3, servers.size)
        fun lihat(name: String, w: Int, h: Int, phase: Phase, drama: Boolean = false, panel: Boolean = true) = screen(name, w, h, tab = null) {
            val a = if (drama) Sample.drama else Sample.anime(0); val eps = EpisodeList(a, if (drama) Sample.dramaEpisodes else Sample.episodes)
            PlayerContent(PlayerView(a, eps, if (drama) emptyMap() else mapOf(4 to "https://contoh/4.png", 5 to "https://contoh/14.png", 6 to "https://contoh/24.png"), if (drama) 2003 else 5, phase, servers, servers[1], servers[1].qualities[1], 2, { .4f }, true, if (drama) 2004 else 6), panel, Diam) { m -> Box(m.background(Color(0xFF223355))) }
        }
        lihat("tonton-siap-1280", 1280, 760, Phase.Preparing("Menyiapkan NinoNime 2…")).use { it.shoot(); it.click(1085f, 135f).shoot("server"); it.click(1155f, 135f).shoot("resolusi"); it.click(1225f, 135f).shoot("komentar") }
        lihat("tonton-putar-1600", 1600, 900, Phase.Playing).use { it.shoot() }
        lihat("tonton-drama-1100", 1100, 700, Phase.Failed("Semua server episode ini gagal diputar. Coba lagi, atau pilih server lain."), drama = true).use { it.shoot() }
        lihat("tonton-selesai-420", 420, 760, Phase.Finished).use { it.shoot() }
    }

    private object Diam : PlayerEvents { override fun back() {}; override fun episode(n: Int) {}; override fun server(g: ServerGroup) {}; override fun quality(q: ServerQuality) {}; override fun auto(on: Boolean) {}; override fun retry() {}; override fun replay() {} }
}
