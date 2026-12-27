package com.ninonime.desktop.layar

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ColorPick
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.ShopFrame
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.desktop.account.LastWatch
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.ProfileInfo
import com.ninonime.desktop.account.Profiles
import com.ninonime.desktop.images.ImageStore
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.link.LinkPhone
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.shell.PageRoom
import com.ninonime.desktop.shell.ShellFrame
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.AccountContent
import com.ninonime.desktop.ui.account.ColorPicker
import com.ninonime.desktop.ui.account.ComicDomains
import com.ninonime.desktop.ui.account.DisplayPage
import com.ninonime.desktop.ui.account.LevelContent
import com.ninonime.desktop.ui.account.LooksContent
import com.ninonime.desktop.ui.account.ProfileContent
import com.ninonime.desktop.ui.account.ProfileDraft
import com.ninonime.desktop.ui.account.ProfilePage
import com.ninonime.desktop.ui.account.RemoteConfigAdmin
import com.ninonime.desktop.ui.account.SecurityPage
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.link.PhoneContent
import com.ninonime.desktop.ui.link.PhoneEvents
import com.ninonime.desktop.ui.link.PhoneView
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Before
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.account.ProfileFeed
import com.ninonime.desktop.account.Liked
import com.ninonime.desktop.ui.profile.ProfileView
import com.ninonime.desktop.ui.profile.since
import com.ninonime.app.data.komik.KomikHistItem
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.put
import kotlinx.serialization.json.add
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.ui.graphics.Color
import com.ninonime.desktop.ui.profile.StatCard
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp

/** Akun, semua halaman pengaturannya, dan Hubungkan HP. */
class AccountTest {
    @Before fun siap() {
        ImageStore.fetch = Sample.images; val d = Files.createTempDirectory("ak").toFile(); Supa.init(android.content.Context(d, d))
        Wallet.coins = 1250; Wallet.frame = "rank:8"; Wallet.dailyReady = true; Wallet.owned = setOf("sov_03")
        Wallet.shop = List(8) { ShopFrame("sov_%02d".format(it + 1), listOf("Hutan Zamrud", "Mawar Darah", "Kabut Ungu", "Bintang Malam", "Bara Naga", "Kirin Merah", "Sayap Fajar", "Badai Biru")[it], 200 + it * 50, it == 7) }
        fun item(id: Int, type: String, name: String, price: Int?) = CosmeticItem("$type$id", "$id", name, type, listOf("common", "rare", "epic", "legendary")[id % 4], "shop", "", "", null, 1.22f, price, null, id == 1, false)
        Looks.equipped = Equipped()
        Looks.catalog = List(6) { item(it, Cosmetics.FRAME, "Mahkota $it", 300 + it * 20) } + List(4) { item(it, Cosmetics.NAMEPLATE, "Senja $it", 150) } + List(4) { item(it, Cosmetics.EFFECT, "Kelopak $it", 500) }
        Looks.owned = setOf(Cosmetics.FRAME + "2")
    }

    private fun page(name: String, w: Int, h: Int, route: Route = Route.Account, body: @Composable () -> Unit) = Screen(name, w, h) {
        val nav = remember { Navigator().apply { open(Tab.ACCOUNT); if (route != Route.Account) go(route) } }
        CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { PageRoom(nav.current, body) } }
    }.run()

    @Test fun akun() {
        for (w in listOf(1440, 420)) page("akun-$w", w, 900) { AccountContent({}, {}, {}, {}, {}, {}, {}) {} }.use { it.shoot(); it.scroll(9f).shoot("gulir") }
        page("akun-profil", 1300, 900, Route.Settings(SettingPage.PROFILE)) { ProfilePage() }.use { it.shoot() }
        val info = ProfileInfo("Suka anime balap dan manhwa. Tidak menerima spoiler.", "https://contoh/5005.png", "#6366F1", "#F2B33D", true, true, "2025-08-17", 12, LastWatch("Penjaga Menara Senja", "https://contoh/3.png", 7))
        val saved = ProfileDraft("Rexxa", "rexxa", info.bio, info.primary, info.accent, true)
        for (w in listOf(1300, 420)) page("profil-$w", w, 900, Route.Settings(SettingPage.PROFILE)) { ProfileContent(saved.copy(bio = saved.bio + " Halo!"), saved, info, false, {}, { _, _ -> }, {}) {} }.use { it.shoot(); if (w == 420) it.scroll(9f).shoot("gulir") }
        page("akun-tampilan", 1300, 900, Route.Settings(SettingPage.DISPLAY)) { DisplayPage() }.use { it.shoot() }
        page("akun-aman", 1300, 900, Route.Settings(SettingPage.SECURITY)) { SecurityPage() }.use { it.shoot() }
        page("akun-level", 1300, 900, Route.Settings(SettingPage.LEVEL)) { LevelContent {} }.use { it.shoot(); it.scroll(9f).shoot("gulir") }
    }
    /** Panel admin: domain sumber termasuk Tap2Play, lalu domain komik dengan tombol Uji isi. */
    @Test fun panelAdmin() {
        for (w in listOf(1300, 420)) page("admin-domain-$w", w, 900, Route.Settings(SettingPage.DATA)) { SettingsPage("Data dan penyimpanan") { RemoteConfigAdmin(); ComicDomains() } }.use { it.shoot(); it.scroll(60f).shoot("komik") }
    }

    @Test fun dekorasi() {
        page("dekorasi-1440", 1440, 900, Route.Settings(SettingPage.LOOKS)) { LooksContent {} }.use { it.run(20).shoot(); it.click(770f, 78f).run(30).shoot("klasik"); it.scroll(8f).run(20).shoot("klasik-gulir") }
        // pratinjau dengan nameplate terpasang, lalu kartu stat di tiap nameplate contoh pada kartu profil terang dan gelap
        Looks.equipped = Sample.worn.getValue("u0"); page("dekorasi-plat", 1440, 900, Route.Settings(SettingPage.LOOKS)) { LooksContent {} }.use { it.run(24).shoot() }; Looks.equipped = Equipped()
        Screen("stat-plat", 640, 300) {
            Row(Modifier.fillMaxSize().background(Color(0xFFE9D5F5)).padding(16.dp), Arrangement.spacedBy(16.dp)) {
                for (exp in listOf(900_000L, 12_345_678L)) Column(Modifier.weight(1f), Arrangement.spacedBy(10.dp)) { for (u in listOf("u0", "u1", "u3")) StatCard(99, exp, 1234, Sample.worn.getValue(u).nameplate) }
            }
        }.run(24).use { it.shoot() }
        page("dekorasi-420", 420, 860, Route.Settings(SettingPage.LOOKS)) { LooksContent {} }.use { it.run(16).shoot() }
    }
    @Test fun profil() {
        assertEquals("17 Agustus 2025", since("2025-08-17T01:02:03Z")); assertEquals(null, since(""))
        val a = ProfileDraft("a", "u", "", null, null, true); val typed = a.copy(name = "baru")
        assertEquals(ProfileDraft("baru", "u", "bio", "#E0242B", null, true), typed.follow(a, a.copy(bio = "bio", primary = "#E0242B")))
        val feed = ProfileFeed.likes(buildJsonObject { put("ok", true); put("liked_list", buildJsonArray { add(buildJsonObject { put("anime_id", 7); put("title", "Kota Hujan"); put("eps", 3) }) }) })
        val seen = ProfileFeed.watches(buildJsonArray { for (k in listOf("DONGHUA", "MATURE")) add(buildJsonObject { put("anime_id", 9); put("title", "Kota Hujan"); put("category", k); put("episode", 4); put("pos_ms", 50); put("dur_ms", 100) }) })
        assertEquals(listOf("Kota Hujan" to 4), seen.map { it.title to it.episode }); assertEquals(.5f, seen[0].progress)
        assertEquals(listOf(Liked(7, "Kota Hujan", "", 3)), feed)
        val b = org.jetbrains.skia.Surface.makeRasterN32Premul(2400, 2400).use { it.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes }
        org.jetbrains.skia.Image.makeFromEncoded(Profiles.wide(b)).use { assertEquals(960 to 540, it.width to it.height) }
    }
    /** Warna otomatis dari banner, warna pilihan yang terang, bawaan, dan jendela sempit. */
    @Test fun jendelaProfil() {
        val base = ProfileInfo("Suka anime balap dan manhwa. Tidak menerima spoiler.", "https://contoh/5004.png", null, null, true, true, "2025-08-17", 12)
        val read = List(4) { KomikHistItem("komiku", "k$it", listOf("Pedang Tanpa Nama", "Kota Hujan", "Garis Finis", "Laut di Atas Awan")[it], "https://contoh/${it + 20}.png", "${it + 8}", 1, "") }
        for ((tag, w, p) in listOf(Triple("auto", 1300, base), Triple("terang", 1300, base.copy(banner = "https://contoh/5001.png", primary = "#FFD6E7", accent = "#A78BFA")), Triple("bawaan", 1000, base.copy(banner = "", bio = "")), Triple("sempit", 420, base)))
            Screen("jendela-profil-$tag", w, 900) { val nav = remember { Navigator() }; CompositionLocalProvider(LocalNavigator provides nav) { Box(Modifier.fillMaxSize().padding(if (w < 640) 10.dp else 28.dp), Alignment.Center) { ProfileView(if (tag == "terang") Sample.people[0] else Person.me(), p, remember { ProfileFeed() }, Sample.history, read, nav) } } }
                .use { it.run(24).shoot(); if (tag == "auto") it.click(676f, 147f).run(20).shoot("bacaan").click(497f, 119f).run(16).shoot("menu") }
    }

    @Test fun pemilihWarna() {
        var rgb = 0xF56D0B
        Screen("pemilih-warna", 560, 700) {
            var c by remember { mutableStateOf(rgb) }
            Box(Modifier.fillMaxSize().background(Nn.S1).padding(20.dp)) { ColorPicker(c, "https://contoh/5004.png") { c = it; rgb = it } }
        }.use { s ->
            s.shoot()
            // bidang warna 520 x 190 mulai di (20, 20): separuh pekat, separuh terang, ronanya tetap
            s.click(280f, 115f)
            val a = ColorPick.hsv(rgb); assertEquals(.5f, a.s, .02f); assertEquals(.5f, a.v, .02f); assertEquals(25f, a.h, 2f)
            // bilah rona tepat di bawahnya: sepertiga = hijau
            s.click(20f + 520f / 3, 236f)
            assertEquals(120f, ColorPick.hsv(rgb).h, 2f)
            // alat ambil warna, lalu tengah gambarnya
            val before = rgb
            s.click(89f, 282f).run(20).shoot("gambar").click(280f, 400f)
            assertTrue(rgb != before, "warna tidak terambil dari gambar")
        }
    }
    @Test fun hubungkanHp() {
        val diam = object : PhoneEvents { override fun enable(on: Boolean) {}; override fun full(on: Boolean) {}; override fun quiet(on: Boolean) {}; override fun startup(on: Boolean) {}; override fun forget(p: LinkPhone) {} }
        for (w in listOf(1300, 420)) page("hp-$w", w, 900, Route.Phone) { PhoneContent(PhoneView("PC-REZA", Link.State.On, "482913", 214, emptyList(), false, true, true, false, true), diam) }.use { it.shoot() }
        val akun = listOf(LinkPhone("HP dengan akunmu", "0".repeat(64), 1_798_000_000_000, "uid"))
        for (w in listOf(1300, 420)) page("hp-sambung-$w", w, 900, Route.Phone) { PhoneContent(PhoneView("PC-REZA", Link.State.On, "", 0, akun, false, true, true, false, true, "Reza", 1_798_100_000_000), diam) }.use { it.shoot() }
    }
}
