package com.ninonime.desktop.layar

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.AnimeList
import com.ninonime.app.data.AnimeLists
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.Scene
import com.ninonime.app.ui.common.ListEditor
import com.ninonime.app.ui.common.ListPicker
import com.ninonime.app.ui.common.SceneFind
import com.ninonime.app.ui.common.ScenePhoto
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.ui.common.Panel
import com.ninonime.desktop.ui.favorites.ListArt
import com.ninonime.desktop.ui.favorites.ListScreen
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

    /** Koleksi buatan sendiri: rak di Favorit, pembuatnya, isinya, dan pemilihnya di Info. */
    @Test fun koleksiBuatan() {
        fun cover(i: Int) = "https://contoh/${i + 40}.png"
        val lists = listOf(AnimeList(1, "Tonton saat hujan", 2, List(4, ::cover), (1..9).toSet()), AnimeList(2, "Isekai yang tidak membosankan", 4, listOf(cover(5), cover(6)), setOf(11, 12)), AnimeList(3, "Movie", 3, listOf(cover(7)), setOf(20)), AnimeList(4, "Nanti malam", 0, emptyList(), emptySet()))
        favorit("koleksi-kosong", 1440, 800, 0).use { AnimeLists.sample(emptyList(), emptyMap()); it.run(20).shoot() }
        AnimeLists.sample(lists, mapOf(1L to List(9) { SavedItem(1300 + it, Sample.related[it].title, cover(it), false, 0, sourceId = "contoh") }, 4L to emptyList()))
        for ((w, h) in listOf(1440 to 900, 420 to 800)) favorit("koleksi-rak-$w", w, h, 0).use { it.run(20).shoot() }
        fun halaman(name: String, w: Int, h: Int, id: Long) = Navigator().let { nav -> nav.go(Route.AnimeList(id)); Screen(name, w, h) { CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { ListScreen(id) } } } } }
        for ((w, h) in listOf(1440 to 900, 420 to 800)) halaman("koleksi-isi-$w", w, h, 1).use { it.run(20).shoot() }
        halaman("koleksi-nihil", 1100, 640, 4).use { it.run(20).shoot() }
        Screen("koleksi-pilih", 620, 600) { CompositionLocalProvider(LocalNavigator provides Navigator()) { Panel("Masukkan ke koleksi", {}) { ListPicker(Sample.related[0].copy(id = 11), ListArt, Modifier.fillMaxWidth()) } } }.use { it.run(20).shoot() }
        Screen("koleksi-baru", 620, 420) { CompositionLocalProvider(LocalNavigator provides Navigator()) { Panel("Ubah koleksi", {}) { ListEditor(lists[0]) {} } } }.use { it.run(20).shoot() }
        AnimeLists.forget()
    }

    @Test fun cariDariGambar() {
        fun adegan(i: Int, sure: Int, ep: String) = Scene(i, listOf(Sample.related[i].title), ep, 663.0 + i * 90, 665.0, sure, "https://contoh/${5000 + i}.png", false)
        val foto = ScenePhoto(ImageBitmap(960, 540), ByteArray(1))
        fun kotak(name: String, photo: ScenePhoto?, l: List<Scene>) = Screen(name, 640, 720) { CompositionLocalProvider(LocalNavigator provides Navigator()) { Panel("Cari dari gambar", {}, 560.dp) { SceneFind(photo, ListArt, Modifier.heightIn(max = 580.dp), onPaste = {}, onChoose = {}, onOpen = {}, onType = {}, find = { l }) } } }.use { it.run(20).shoot() }
        kotak("gambar-ajak", null, emptyList()); kotak("gambar-hasil", foto, listOf(adegan(1, 97, "5"), adegan(2, 84, ""), adegan(3, 71, "12"))); kotak("gambar-ragu", foto, listOf(adegan(4, 78, "1"))); kotak("gambar-nihil", foto, emptyList())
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
