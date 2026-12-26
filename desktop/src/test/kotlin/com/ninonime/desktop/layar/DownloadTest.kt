package com.ninonime.desktop.layar

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Supa
import com.ninonime.app.data.download.BatchDownload
import com.ninonime.app.data.download.DownloadPop
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.ui.download.BatchChips
import com.ninonime.app.ui.download.BatchHead
import com.ninonime.app.ui.download.DlRow
import com.ninonime.app.ui.download.PopSize
import com.ninonime.app.ui.download.actsOf
import com.ninonime.app.ui.download.lineOf
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.UnduhanPage
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.download.PopWatch
import com.ninonime.desktop.ui.home.HomeContent
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.After
import org.junit.Before

/** Pop-up unduhan, halaman Unduhan, dan pilihan arsip batch. Tidak ada yang benar-benar diunduh. */
class DownloadTest {
    private val mb = 1048576L
    private val sample = Sample.related

    @Before fun siap() {
        ImageStore.fetch = Sample.images; val d = Files.createTempDirectory("nn").toFile(); Supa.init(android.content.Context(d, d)); bersih()
    }
    @After fun bersih() { Downloads.jobs.clear(); BatchDownload.jobs.clear(); DownloadPop.seen(emptySet()); DownloadPop.dismiss(); DownloadPop.seen(emptySet()) }

    private fun batch(i: Int, q: String, st: BatchDownload.St, done: Long, total: Long, speed: Long = 0, text: String = "") =
        sample[i].let { BatchDownload.Job("t$i$q", it.id, it.title, it.cover, "ANIME", "", "", q) }.apply { state = st; this.done = done; this.total = total; this.speed = speed; statusText = text }
    private fun episode(i: Int, ep: Int, st: Downloads.St, done: Long = 0, total: Long = 0, speed: Long = 0) =
        sample[i].let { Downloads.Job("t$i$ep", it.id, it.title, it.cover, "ANIME", "", "", ep, "", "Filedon", "720p", "", emptyMap()) }.apply { state = st; this.done = done; this.total = total; this.speed = speed }

    private fun app(name: String, w: Int, h: Int, nav: Navigator) = Screen(name, w, h) {
        PopWatch()
        CompositionLocalProvider(LocalNavigator provides nav) {
            ShellFrame(nav) { PageRoom(nav.current) { if (nav.current is Route.Settings) UnduhanPage() else HomeContent(Sample.home, Sample.history, {}, {}, {}, {}, {}) {} } }
        }
    }

    @Test fun popup() {
        val nav = Navigator()
        app("pop-1440", 1440, 900, nav).use { s ->
            s.run(6); assertNull(DownloadPop.anime())
            val j = batch(0, "720p", BatchDownload.St.RUNNING, 110 * mb, 262 * mb, (5.7 * mb).toLong()); BatchDownload.jobs.add(j)
            s.run(10).shoot("besar"); assertTrue(DownloadPop.state.expanded)
            Thread.sleep(5_000); s.run(12).shoot("mini"); assertFalse(DownloadPop.state.expanded)
            // klik kartu: halaman Unduhan terbuka dan kartunya hilang; pulang: muncul lagi sebagai mini
            s.click(1440f - 16f - 150f, 900f - 16f - 32f); assertEquals(Route.Settings(SettingPage.DOWNLOADS), nav.current)
            s.run(10).shoot("halaman")
            nav.back(); s.run(10).shoot("kembali"); assertFalse(DownloadPop.state.expanded); assertFalse(DownloadPop.state.dismissed)
            // digeser sedikit: kembali; digeser jauh: ditutup, dan tetap tertutup saat berpindah halaman atau antreannya ditambah
            s.drag(1250f, 850f, 1290f, 850f); assertFalse(DownloadPop.state.dismissed); assertEquals(Route.Home, nav.current)
            s.drag(1250f, 850f, 1420f, 850f); assertTrue(DownloadPop.state.dismissed)
            nav.go(Route.Settings(SettingPage.DOWNLOADS)); s.run(6); nav.back(); s.run(6)
            BatchDownload.jobs.add(batch(1, "480p", BatchDownload.St.QUEUED, 0, 0)); s.run(8).shoot("ditutup"); assertTrue(DownloadPop.state.dismissed)
            // antreannya habis, lalu unduhan baru: tampil lagi
            BatchDownload.jobs.clear(); s.run(6); BatchDownload.jobs.add(batch(2, "1080p", BatchDownload.St.QUEUED, 0, 0)); s.run(8); assertTrue(DownloadPop.state.expanded)
            // tombol silang di kartu besar
            s.click(1440f - 16f - 19f, 900f - 16f - PopSize.openH.value + 22f); assertTrue(DownloadPop.state.dismissed)
        }
    }

    @Test fun selesai() {
        app("pop-420", 420, 760, Navigator()).use { s ->
            s.run(4); val j = batch(0, "720p", BatchDownload.St.RUNNING, 262 * mb, 600 * mb, 0, "Mengekstrak arsip…"); BatchDownload.jobs.add(j)
            s.run(10).shoot("besar"); DownloadPop.collapse(); s.run(10).shoot("ekstrak")
            j.state = BatchDownload.St.DONE; s.run(8).shoot("selesai"); assertEquals("Selesai", DownloadPop.ending?.speedText)
            Thread.sleep(3_600); s.run(8); assertNull(DownloadPop.ending)
        }
    }

    @Test fun halaman() {
        Downloads.jobs.addAll(listOf(episode(0, 3, Downloads.St.RUNNING, 110 * mb, 262 * mb, (5.7 * mb).toLong()), episode(0, 4, Downloads.St.QUEUED), episode(1, 12, Downloads.St.PAUSED, 80 * mb, 190 * mb), episode(2, 1, Downloads.St.ERROR).apply { err = "Tautan unduhan kedaluwarsa" }))
        BatchDownload.jobs.addAll(listOf(
            batch(3, "1080p", BatchDownload.St.RUNNING, 900 * mb, 3200 * mb, 8 * mb, "Mengunduh arsip dari MediaFire…"), batch(4, "720p", BatchDownload.St.RUNNING, 300 * mb, 900 * mb, 0, "Mengekstrak arsip…"),
            batch(5, "480p", BatchDownload.St.DONE, 1, 1).apply { note = "12 episode ditambahkan" },
        ))
        for ((w, h) in listOf(1280 to 1500, 420 to 1700)) {
            val nav = Navigator().apply { go(Route.Settings(SettingPage.DOWNLOADS)) }
            app("unduhan-$w", w, h, nav).use { it.run().shoot() }
        }
        Downloads.jobs.clear(); BatchDownload.jobs.clear()
        app("unduhan-kosong", 1280, 700, Navigator().apply { go(Route.Settings(SettingPage.DOWNLOADS)) }).use { it.run().shoot() }
    }

    @Test fun arsipBatch() {
        val run = batch(0, "720p", BatchDownload.St.RUNNING, 110 * mb, 262 * mb, 5 * mb)
        var picked = ""
        for (w in listOf(400, 900)) Screen("arsip-$w", w, 420, 2f) {
            Column(Modifier.fillMaxWidth().padding(20.dp), Arrangement.spacedBy(12.dp)) {
                BatchHead("Arsip Batch", "Banyak episode dalam satu unduhan", false, { Ic("download", null, 18.dp, Nn.Gold) })
                BatchChips(listOf("1080p" to "NinoNime 5", "720p" to "NinoNime 5", "480p" to "Kusonime", "Subtitle (Softsub)" to "Kusonime", "360p" to "Kusonime"), { if (it == "720p") run else null }, { it == "1080p" }, { Ic("download", null, 17.dp, it) }) { q, _ -> picked = q }
                DlRow("Batch 720p", "", lineOf(run), actsOf(run))
            }
        }.use {
            it.run(6).shoot()
            picked = ""; it.click(60f, 95f); assertEquals("", picked, "yang sudah diunduh terkunci")
            it.click(if (w == 400) 60f else 500f, if (w == 400) 160f else 95f); assertEquals("480p", picked)
        }
    }
}
