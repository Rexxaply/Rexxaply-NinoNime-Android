package com.ninonime.desktop.layar

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import com.ninonime.app.data.Supa
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.ui.auth.AuthScene
import com.ninonime.desktop.ui.auth.KeypassScreen
import com.ninonime.desktop.ui.auth.LoginForm
import com.ninonime.desktop.ui.auth.LoginScreen
import com.ninonime.desktop.ui.auth.scan.ScanContent
import com.ninonime.desktop.ui.auth.scan.ScanState
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.detail.DetailContent
import com.ninonime.desktop.ui.detail.DetailData
import com.ninonime.desktop.ui.home.HomeContent
import com.ninonime.desktop.ui.search.SearchContent
import com.ninonime.desktop.ui.search.SearchKey
import com.ninonime.desktop.ui.search.SearchResult
import com.ninonime.app.data.ContentCategory
import org.junit.Before
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

/** Tiap halaman digambar di beberapa ukuran jendela; gagal bila ada halaman yang tidak bisa disusun. */
class ScreenTest {
    @Before fun siap() { ImageStore.fetch = Sample.images; val d = Files.createTempDirectory("nn").toFile(); Supa.init(Context(d, d)) }

    private fun screen(name: String, w: Int, h: Int, density: Float = 1f, tab: Tab? = Tab.HOME, body: @Composable () -> Unit) =
        Screen(name, w, h, density) { val nav = Navigator().apply { tab?.let(::open) }; CompositionLocalProvider(LocalNavigator provides nav) { if (tab == null) body() else ShellFrame(nav, body) } }.run()

    @Composable private fun home() = HomeContent(Sample.home, Sample.history, {}, {}, {})
    @Composable private fun infoPage(drama: Boolean = false) = DetailContent(
        if (drama) DetailData(Sample.drama, Sample.dramaEpisodes, emptyMap(), Sample.related, null, null) else DetailData(Sample.anime(0), Sample.episodes, mapOf(12 to "https://contoh/4.png"), Sample.related, null, Sample.history[0]),
        {}, {}, {},
    ) { GhostButton("Simpan", icon = "heart") {} }

    @Test fun beranda() {
        screen("beranda-1440", 1440, 900) { home() }.use { it.shoot(); it.point(1300f, 200f).shoot("kursor"); it.scroll(3f).shoot("gulir"); it.scroll(30f).shoot("bawah") }
        screen("beranda-420", 420, 760) { home() }.use { it.shoot(); it.scroll(12f).shoot("gulir") }
        screen("beranda-800", 800, 600) { home() }.use { it.shoot() }
        screen("beranda-2560", 2560, 1440) { home() }.use { it.shoot() }
        screen("beranda-skala150", 1280, 720, 1.5f) { home() }.use { it.shoot() }
    }

    @Test fun info() {
        screen("info-1440", 1440, 900) { infoPage() }.use { it.shoot(); it.scroll(6f).shoot("gulir") }
        screen("info-420", 420, 760) { infoPage() }.use { it.shoot() }
        screen("info-drama-1100", 1100, 800) { infoPage(true) }.use { it.scroll(4f).shoot() }
    }

    @Test fun cari() {
        fun hasil() = SearchResult(SearchKey(ContentCategory.ANIME, "", "")).apply { items = Sample.related }
        val all = listOf(ContentCategory.ANIME, ContentCategory.DONGHUA, ContentCategory.DRAMA)
        screen("cari-1440", 1440, 900, tab = Tab.SEARCH) { SearchContent(hasil(), all) {} }.use { it.shoot() }
        screen("cari-420", 420, 760, tab = Tab.SEARCH) { SearchContent(hasil(), all) {} }.use { it.shoot() }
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
}
