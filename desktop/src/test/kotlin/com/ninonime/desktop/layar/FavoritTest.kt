package com.ninonime.desktop.layar

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Supa
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.source.ProgressiveSearch
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.ui.favorites.FavoritesContent
import com.ninonime.desktop.ui.favorites.FavoritesView
import com.ninonime.desktop.ui.search.SearchContent
import com.ninonime.desktop.ui.search.SearchKey
import com.ninonime.desktop.ui.search.SearchResult
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.consumeAsFlow
import org.junit.After
import org.junit.Before

/** Klik terpisah di Riwayat, tab Unduhan di Favorit, dan hasil pencarian yang datang bertahap. */
class FavoritTest {
    @Before fun siap() { ImageStore.fetch = Sample.images; val d = Files.createTempDirectory("nn").toFile(); Supa.init(android.content.Context(d, d)); bersih() }
    @After fun bersih() { Downloads.jobs.clear(); Downloads.items.clear(); BatchDownload.jobs.clear(); FavoritesView.tab = 0; FavoritesView.findDownloads = "" }

    private fun favorit(name: String, w: Int, h: Int, tab: Int, onOpen: (Anime) -> Unit = {}, onPlay: (Anime) -> Unit = {}): Screen {
        FavoritesView.tab = tab
        val nav = Navigator().apply { open(Tab.FAVORITES) }
        return Screen(name, w, h) {
            CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { FavoritesContent(Sample.saved, false, Sample.history, onOpen, onPlay, {}, {}) {} } } }
        }
    }

    @Test fun riwayatKlikTerpisah() {
        var opened = 0; var played = 0
        favorit("riwayat-klik", 1440, 900, 1, { opened++ }, { played++ }).use { s ->
            s.run(24).shoot()
            s.click(192f, 280f); assertEquals(1 to 0, played to opened, "sampul besar = putar")
            s.click(400f, 233f); assertEquals(1 to 1, played to opened, "judul besar = Info")
            s.click(155f, 521f); assertEquals(2 to 1, played to opened, "sampul baris = putar")
            s.click(320f, 505f); assertEquals(2 to 2, played to opened, "judul baris = Info")
            s.click(320f, 532f); assertEquals(2 to 2, played to opened, "keterangan di bawah judul bukan tombol")
            s.click(661f, 521f); assertEquals(3 to 2, played to opened, "tombol putar tetap memutar")
        }
    }

    @Test fun tabUnduhan() {
        val mb = 1048576L
        Sample.related.take(3).forEachIndexed { i, a -> for (e in 1..(3 - i)) Downloads.items.add(Downloads.Item(a.id, a.title, a.cover, "ANIME", "", "", e, "720p", "Filedon", "/tidak-ada/$i-$e.mp4", 190 * mb, 1_000L - i)) }
        for ((w, h) in listOf(1440 to 1000, 420 to 900)) favorit("favorit-unduhan-$w", w, h, 2).use { it.run(24).shoot() }
        FavoritesView.findDownloads = Sample.related[1].title.take(8); favorit("favorit-unduhan-cari", 1440, 700, 2).use { it.run(24).shoot() }
        FavoritesView.findDownloads = "zzz"; favorit("favorit-unduhan-nihil", 1440, 700, 2).use { it.run(24).shoot() }
    }

    /** Sumber tercepat tampil dulu; yang menyusul digabung tanpa mengosongkan daftar, dan tanda memuatnya hilang di akhir. */
    @Test fun cariBertahap() {
        val a = Sample.related; val steps = Channel<ProgressiveSearch.Step<Anime>>(Channel.UNLIMITED)
        val r = SearchResult(SearchKey(ContentCategory.ANIME, "uji", "")) { steps.consumeAsFlow() }
        Screen("cari-bertahap", 1300, 820) {
            CompositionLocalProvider(LocalNavigator provides Navigator()) { LaunchedEffect(r) { r.open() }; SearchContent(r, listOf(ContentCategory.ANIME)) {} }
        }.use { s ->
            s.run(8).shoot("menunggu"); assertEquals(null, r.items); assertTrue(r.loading)
            steps.trySend(ProgressiveSearch.Step(a.subList(2, 4), false, settled = false, complete = false)); s.run(20).shoot("cepat")
            assertEquals(2, r.items?.size); assertTrue(r.loading)
            steps.trySend(ProgressiveSearch.Step(a.take(6), true, settled = false, complete = false)); s.run(24).shoot("gabung")
            assertEquals(a.take(6).map { it.id }, r.items?.map { it.id })
            steps.trySend(ProgressiveSearch.Step(a.take(6), true, settled = true, complete = false)); steps.close(); s.run(24).shoot("beres")
            assertFalse(r.loading); assertFalse(r.failed)
        }
    }
}
