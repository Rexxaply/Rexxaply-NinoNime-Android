package com.ninonime.desktop.layar

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asSkiaBitmap
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.BannerInfo
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.MusicConfig
import com.ninonime.app.data.Supa
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.ProfileFeed
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.account.Upload
import com.ninonime.desktop.images.Clips
import com.ninonime.desktop.images.FrameRing
import com.ninonime.desktop.images.ImageFetch
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.images.Motion
import com.ninonime.desktop.images.VideoFacts
import com.ninonime.desktop.images.VideoTool
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.platform.Idle
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.ui.profile.ProfileView
import com.ninonime.desktop.ui.trim.Trim
import com.ninonime.desktop.ui.trim.TrimContent
import com.ninonime.desktop.ui.trim.TrimReady
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface
import org.junit.After
import org.junit.Assume.assumeTrue
import org.junit.Before

/** Foto GIF, banner GIF, banner video, dan halaman memangkasnya. */
class BannerTest {
    private val gif = javaClass.getResourceAsStream("/uji/gerak.gif")!!.readBytes()
    private val dir = Files.createTempDirectory("ban").toFile()
    private val real = Clips.fetch

    @Before fun siap() {
        Supa.init(android.content.Context(dir, dir)); Looks.equipped = Equipped()
        ImageStore.fetch = ImageFetch { url -> if (url.endsWith(".gif")) gif else if (Clips.owns(url)) Clips.still(url) else Sample.images.bytes(url) }
    }
    @After fun rapikan() { Looks.chooseMoving(true); Clips.fetch = real }

    private fun profile(name: String, p: ProfileInfo, avatar: String) = Screen(name, 1000, 760) {
        val nav = remember { Navigator() }
        CompositionLocalProvider(LocalNavigator provides nav) { Box(Modifier.fillMaxSize().padding(24.dp), Alignment.Center) { ProfileView(Sample.people[1].copy(avatar = avatar), p, remember { ProfileFeed() }, emptyList(), emptyList(), nav) } }
    }
    /** Berapa piksel yang berubah dalam beberapa saat. */
    private fun changed(s: Screen): Int { val a = s.pixels(); Thread.sleep(350); val b = s.run(4).pixels(); return a.indices.count { a[it] != b[it] } }

    @Test fun gif() {
        assertTrue(Upload.isGif(gif)); assertFalse(Upload.isGif(ByteArray(20)))
        val p = ProfileInfo("Foto dan bannernya GIF.", "https://stiker.ninokuu.site/g/u/uji.gif", null, null, true, true, "2025-08-17", 3)
        profile("profil-gif", p, "https://stiker.ninokuu.site/a/u/uji.gif").use { s -> assertTrue(changed(s.run(30)) > 3_000, "GIF tidak bergerak"); s.shoot() }
        Looks.chooseMoving(false)
        profile("profil-gif-diam", p, "https://stiker.ninokuu.site/a/u/uji.gif").use { s -> assertEquals(0, changed(s.run(30)), "masih bergerak padahal animasinya dimatikan"); s.shoot() }
    }

    /** Efek 450 x 880 terlihat utuh sampai garis bawahnya, juga di bawah isi kartu yang pendek. */
    @Test fun efek() {
        val art = Surface.makeRasterN32Premul(450, 880).use { s ->
            for ((x, y, w, h) in listOf(listOf(0f, 0f, 450f, 14f), listOf(0f, 866f, 450f, 14f), listOf(0f, 0f, 14f, 880f), listOf(436f, 0f, 14f, 880f))) s.canvas.drawRect(Rect.makeXYWH(x, y, w, h), Paint().apply { color = 0xFFFF2D6E.toInt() })
            s.makeImageSnapshot().encodeToData(EncodedImageFormat.PNG)!!.bytes
        }
        ImageStore.fetch = ImageFetch { url -> if ("efek" in url) art else Sample.images.bytes(url) }
        val fx = CosmeticItem("e1", "e1", "Uji", Cosmetics.EFFECT, "epic", "shop", "https://contoh/efek-gerak.webp", "https://contoh/efek-diam.webp", "https://contoh/efek-buka.webp", 1f, 100, null, false, false)
        for ((w, low) in listOf(1300 to 836, 420 to 0)) {
            fun shot(worn: Equipped) = Screen("efek-profil-$w", w, 900) {
                val nav = remember { Navigator() }
                CompositionLocalProvider(LocalNavigator provides nav) { Box(Modifier.fillMaxSize().padding(if (w < 640) 10.dp else 28.dp), Alignment.Center) { ProfileView(Sample.people[1].copy(worn = worn), ProfileInfo("Efeknya utuh.", "https://contoh/5004.png", null, null, true, true, "2025-08-17", 3), remember { ProfileFeed() }, emptyList(), emptyList(), nav) } }
            }
            val bare = shot(Equipped()).use { it.run(30).pixels() }
            shot(Equipped(effect = fx)).use { s -> val p = s.run(30).pixels(); s.shoot(); val last = p.indices.last { p[it] != bare[it] } / w; println("efek $w sampai baris $last"); assertTrue(last > low, "efeknya terpotong di baris $last") }
        }
    }

    /** Sepanjang apa pun diputar, gambarnya memakai beberapa tempat yang sama; dan berhenti selagi jendelanya tidak terlihat. */
    @Test fun hematMemori() = runBlocking {
        val seen = java.util.Collections.synchronizedList(mutableListOf<org.jetbrains.skia.Bitmap>())
        val play = launch(Dispatchers.Default) { Motion.play("https://contoh/hemat.gif", move = true, once = false) { seen += it.asSkiaBitmap() } }
        withTimeout(20_000) { while (seen.size < 24) delay(20) }
        assertTrue(seen.distinctBy { System.identityHashCode(it) }.size <= 4, "tiap gambar memesan memori baru")
        val rest = launch(Dispatchers.Default) { Idle.rest(60_000) }; delay(700); val n = seen.size; delay(900); assertEquals(n, seen.size, "masih mengurai gambar selagi dikecilkan")
        rest.cancelAndJoin(); delay(900); assertTrue(seen.size > n, "tidak berjalan lagi"); play.cancelAndJoin()
    }

    @Test fun video() {
        assumeTrue("butuh NINO_MPV", VideoTool.ready)
        val url = "${MusicConfig.PUBLIC_BASE}/b/uji-${System.nanoTime()}.mp4"; var times = 0
        Clips.fetch = { _, to -> times++; javaClass.getResourceAsStream("/contoh.mp4")!!.use { i -> to.outputStream().use { i.copyTo(it) } }; true }
        assertTrue(runBlocking { Clips.frames(url) }.size in 190..210)
        profile("profil-video", ProfileInfo("Bannernya video dari HP.", "https://contoh/5004.png", null, null, true, true, "2025-08-17", 3, video = url), "").use { s -> assertTrue(changed(s.run(30)) > 1_000, "video tidak bergerak"); s.shoot() }
        assertEquals(1, times, "video diunduh lebih dari sekali")
    }

    @Test fun pangkas() {
        val files = List(120) { i -> File(dir, "%04d.jpg".format(i)).apply { writeBytes(runBlocking { Sample.images.bytes("https://contoh/${5000 + i / 12}.png") }!!) } }
        for (w in listOf(1300, 420)) {
            val t = Trim(VideoFacts(BannerInfo(20_000, 1280, 720, 12_000_000), 0))
            Screen("pangkas-$w", w, 900) {
                val nav = remember { Navigator().apply { open(Tab.ACCOUNT); go(Route.Settings(SettingPage.PROFILE)) } }
                val ready = remember { TrimReady(t, files, 6, List(10) { FrameRing(200).decode(files[it * 12].readBytes()) }) }
                CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current) { TrimContent(ready, "", null, {}) {} } } }
            }.use { s ->
                s.run(24).shoot(); assertEquals(0f to 8_000f, t.start to t.end)
                if (w == 1300) {
                    val x = t.panX; s.drag(420f, 420f, 380f, 420f); assertTrue(t.panX < x, "kotaknya tidak bisa digeser"); s.shoot("geser")
                }
            }
        }
        val t = Trim(VideoFacts(BannerInfo(20_000, 1280, 720, 0), 0))
        t.tail(15_000f); assertEquals(7_000f to 15_000f, t.start to t.end); assertTrue(t.tail)
        t.head(12_000f); assertEquals(12_000f to 15_000f, t.start to t.end); t.slide(9_000f); assertEquals(17_000f to 20_000f, t.start to t.end)
        t.head(19_900f); assertEquals(19_000f to 20_000f, t.start to t.end)
    }
}
