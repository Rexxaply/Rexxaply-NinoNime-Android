package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Account
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.data.ShopNews
import com.ninonime.app.data.Wallet
import com.ninonime.app.data.WatchHistory
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Profiles
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.nav.SettingPage
import com.ninonime.desktop.nav.Tab
import com.ninonime.desktop.platform.Browser
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.SettingGroup
import com.ninonime.desktop.ui.common.SettingRow
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.favorites.FavoritesView
import com.ninonime.desktop.update.Updates
import kotlinx.coroutines.launch

/** Akun: profil dan semua pengaturan, disusun seperti di HP. */
@Composable
fun AccountScreen() {
    val nav = LocalNavigator.current
    var ask by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { Looks.start(); runCatching { Account.refreshProfile() }; runCatching { Profiles.load() } }
    Box(Modifier.fillMaxSize()) {
        AccountContent({ nav.go(Route.Settings(it)) }, { nav.go(Route.Phone) }, { FavoritesView.tab = 1; nav.open(Tab.FAVORITES) }, { nav.comics(ComicTab.PAST) }, { nav.help = true }, { nav.profile = Navigator.ME }, { nav.go(Route.Leaders) }, { nav.go(Route.Recap()) }, { nav.go(Route.Roadmap) }) { ask = true }
        if (ask) Ask("Keluar dari akun?", "Kamu perlu masuk lagi untuk menonton di PC ini.", "Keluar", { ask = false }) { ask = false; Boot.scope.launch { Account.signOut() } }
    }
}

@Composable
internal fun AccountContent(onPage: (SettingPage) -> Unit, onPhone: () -> Unit, onWatched: () -> Unit, onRead: () -> Unit, onKeys: () -> Unit, onProfile: () -> Unit, onLeaders: () -> Unit, onRecap: () -> Unit = {}, onRoad: () -> Unit = {}, onOut: () -> Unit) = SettingsPage("Akun", width = 860) {
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    ProfileCard(onProfile)
    SettingGroup("Akun") {
        SettingRow("user", "Edit Profile", "Foto, banner, bio, musik, dan warna kartu", onClick = { onPage(SettingPage.PROFILE) })
        SettingRow("sparkle", "Dekorasi", "Avatar baru dan klasik, gaya nama, nameplate, efek profil. ${number(Wallet.coins.toLong())} koin", onClick = { onPage(SettingPage.LOOKS) }) { NewMark(ShopNews.hasNew) }
        SettingRow("lock", "Masuk dan keamanan", "Email, password, dan keypass", onClick = { onPage(SettingPage.SECURITY) })
        SettingRow("phone", "Hubungkan HP", "Pindahkan tontonan antara HP dan PC", onClick = onPhone)
    }
    SettingGroup("Tontonan dan bacaan") {
        SettingRow("star", "Level dan rank", "${lv.rank}, level ${lv.lv}", onClick = { onPage(SettingPage.LEVEL) }) { NewMark(Exp.daily?.claimed == false, "KLAIM") }
        SettingRow("trophy", "Top Leaderboard", "Peringkat EXP semua pengguna", onClick = onLeaders)
        SettingRow("cal", "Rekap bulanan", "Tontonanmu sebulan, dan bandingkan dengan teman", onClick = onRecap)
        SettingRow("down", "Unduhan", "Episode yang tersimpan di PC ini", onClick = { onPage(SettingPage.DOWNLOADS) })
        SettingRow("clock", "Riwayat tonton", "${WatchHistory.shown.size} judul", onClick = onWatched)
        SettingRow("read", "Riwayat baca", "Chapter terakhir tiap komik di Ninokuu", onClick = onRead)
    }
    SettingGroup("Aplikasi") {
        SettingRow("layers", "Tampilan dan player", "Animasi, putar otomatis, cara baca, dan gaya chat", onClick = { onPage(SettingPage.DISPLAY) })
        SettingRow("cloud", "Data dan penyimpanan", "Backup, restore, dan hapus cache", onClick = { onPage(SettingPage.DATA) })
        SettingRow("keyboard", "Shortcut", "Semua tombol keyboard yang bisa dipakai (F1)", onClick = onKeys)
    }
    SettingGroup("Bantuan") {
        SettingRow("gift", "Traktir NinoNime", "Dukung lewat Trakteer, dibuka di browser", onClick = { if (!Browser.open("https://trakteer.id/reza-rexxa/gift")) Toasts.show("Browser belum bisa dibuka.") })
        SettingRow("sparkle", "Peta jalan", "Fitur yang akan datang, dan dukung yang kamu mau", onClick = onRoad)
        SettingRow("info", "Tentang aplikasi", Updates.found?.let { "Versi ${it.version} siap di-install" } ?: "Versi ${BuildConfig.VERSION_NAME}", onClick = { onPage(SettingPage.ABOUT) }) { NewMark(Updates.found != null) }
        SettingRow("shield", "Kebijakan privasi", onClick = { onPage(SettingPage.PRIVACY) })
        SettingRow("doc", "Ketentuan pengguna", onClick = { onPage(SettingPage.TERMS) })
    }
    SettingGroup { SettingRow("out", "Keluar", tint = Nn.RedT, onClick = onOut) {} }
}

@Composable
private fun NewMark(shown: Boolean, text: String = "BARU") = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    if (shown) Text(text, Modifier.background(Nn.Red, CircleShape).padding(horizontal = 9.dp, vertical = 3.dp), fontSize = 10.5.sp, letterSpacing = .5.sp, fontWeight = FontWeight.Bold)
    Ic("chev", size = 17.dp, tint = Nn.Mu)
}
