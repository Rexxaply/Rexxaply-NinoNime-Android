package com.ninonime.desktop.layar

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.ShopFrame
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.desktop.account.LastWatch
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.ProfileColors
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
import com.ninonime.desktop.ui.account.AccountContent
import com.ninonime.desktop.ui.account.DisplayPage
import com.ninonime.desktop.ui.account.LevelContent
import com.ninonime.desktop.ui.account.LooksContent
import com.ninonime.desktop.ui.account.ProfileContent
import com.ninonime.desktop.ui.account.ProfileDraft
import com.ninonime.desktop.ui.account.ProfilePage
import com.ninonime.desktop.ui.account.SecurityPage
import com.ninonime.desktop.ui.account.since
import com.ninonime.desktop.ui.link.PhoneContent
import com.ninonime.desktop.ui.link.PhoneEvents
import com.ninonime.desktop.ui.link.PhoneView
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Before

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
        for (w in listOf(1440, 420)) page("akun-$w", w, 900) { AccountContent({}, {}, {}, {}, {}) {} }.use { it.shoot(); it.scroll(9f).shoot("gulir") }
        page("akun-profil", 1300, 900, Route.Settings(SettingPage.PROFILE)) { ProfilePage() }.use { it.shoot() }
        val info = ProfileInfo("Suka anime balap dan manhwa. Tidak menerima spoiler.", "https://contoh/5005.png", "#6366F1", "#F2B33D", true, true, "2025-08-17", 12, LastWatch("Penjaga Menara Senja", "https://contoh/3.png", 7))
        val saved = ProfileDraft("Rexxa", "rexxa", info.bio, info.primary, info.accent, true)
        for (w in listOf(1300, 420)) page("profil-$w", w, 900, Route.Settings(SettingPage.PROFILE)) { ProfileContent(saved.copy(bio = saved.bio + " Halo!"), saved, info, false, {}, { _, _ -> }) {} }.use { it.shoot(); if (w == 420) it.scroll(9f).shoot("gulir") }
        page("akun-tampilan", 1300, 900, Route.Settings(SettingPage.DISPLAY)) { DisplayPage() }.use { it.shoot() }
        page("akun-aman", 1300, 900, Route.Settings(SettingPage.SECURITY)) { SecurityPage() }.use { it.shoot() }
        page("akun-level", 1300, 900, Route.Settings(SettingPage.LEVEL)) { LevelContent {} }.use { it.shoot(); it.scroll(9f).shoot("gulir") }
    }
    @Test fun dekorasi() {
        page("dekorasi-1440", 1440, 900, Route.Settings(SettingPage.LOOKS)) { LooksContent {} }.use { it.run(20).shoot(); it.click(770f, 78f).run(30).shoot("klasik"); it.scroll(8f).run(20).shoot("klasik-gulir") }
        page("dekorasi-420", 420, 860, Route.Settings(SettingPage.LOOKS)) { LooksContent {} }.use { it.run(16).shoot() }
    }
    @Test fun profil() {
        assertEquals("17 Agustus 2025", since("2025-08-17T01:02:03Z")); assertEquals(null, since(""))
        val a = ProfileDraft("a", "u", "", null, null, true); val typed = a.copy(name = "baru")
        assertEquals(ProfileDraft("baru", "u", "bio", "#E0242B", null, true), typed.follow(a, a.copy(bio = "bio", primary = "#E0242B")))
        assertEquals(null, ProfileColors.of(null, null)); assertEquals(null, ProfileColors.of("merah", null))
        val b = org.jetbrains.skia.Surface.makeRasterN32Premul(2400, 2400).use { it.makeImageSnapshot().encodeToData(org.jetbrains.skia.EncodedImageFormat.PNG)!!.bytes }
        org.jetbrains.skia.Image.makeFromEncoded(Profiles.wide(b)).use { assertEquals(960 to 540, it.width to it.height) }
    }
    @Test fun hubungkanHp() {
        val diam = object : PhoneEvents { override fun enable(on: Boolean) {}; override fun full(on: Boolean) {}; override fun quiet(on: Boolean) {}; override fun startup(on: Boolean) {}; override fun forget(p: LinkPhone) {} }
        for (w in listOf(1300, 420)) page("hp-$w", w, 900, Route.Phone) { PhoneContent(PhoneView("PC-REZA", Link.State.On, "482913", 214, emptyList(), false, true, true, false, true), diam) }.use { it.shoot() }
    }
}
