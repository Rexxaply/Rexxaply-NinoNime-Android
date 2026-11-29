package com.ninonime.app

import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.dp
import androidx.compose.ui.platform.LocalContext
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.ninonime.app.ui.nav.BottomBar
import com.ninonime.app.ui.nav.Tab
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.auth.AuthScreen
import com.ninonime.app.ui.auth.GateScreen
import com.ninonime.app.ui.screens.AdminScreen
import com.ninonime.app.ui.screens.AkunScreen
import com.ninonime.app.ui.screens.HomeScreen
import com.ninonime.app.ui.screens.PlaceholderScreen
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.LaunchedEffect
import com.ninonime.app.ui.theme.NinoNimeTheme
import com.ninonime.app.ui.theme.Nn

class MainActivity : ComponentActivity() {
    override fun onStart() { super.onStart(); com.ninonime.app.data.Updater.onForeground() }
    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        Supa.init(applicationContext)
        com.ninonime.app.data.AnimeApi.init(applicationContext)
        com.ninonime.app.data.HomeStore.init(applicationContext)
        Account.loadCached()
        // isi aplikasi digambar sampai ke balik bilah status & navigasi; bilah sistem transparan dengan ikon terang
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Nn.Bg.copy(alpha = 0f).toArgb()),
            navigationBarStyle = SystemBarStyle.dark(Nn.Bg.copy(alpha = 0f).toArgb()),
        )
        setContent { NinoNimeTheme { App(); com.ninonime.app.ui.common.UpdatePrompt() } }
    }
}

@Composable
fun App() {
    val session = Supa.session
    // akses dicek ulang ke server tiap aplikasi dibuka / akun berganti (keypass bisa dicabut admin)
    LaunchedEffect(session?.userId) {
        if (session != null) { Account.loadCached(); Account.afterSignIn() } else Account.clear()
    }
    // belum masuk → halaman masuk/daftar murni (tanpa bilah bawah)
    if (session == null) { AuthScreen(); return }
    val nav = rememberNavController()
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route
    val tab = Tab.entries.firstOrNull { it.route == route }

    // Tombol kembali (aturan sama dengan versi web): halaman dalam → mundur ke asalnya (diurus NavHost),
    // tab lain → Beranda, Beranda → tekan sekali lagi untuk keluar.
    val ctx = LocalContext.current
    val armed = remember { mutableLongStateOf(0L) }
    BackHandler(enabled = tab != null && tab != Tab.Home) { goTab(nav, Tab.Home) }
    BackHandler(enabled = tab == Tab.Home) {
        val now = System.currentTimeMillis()
        if (now - armed.longValue < 2000) (ctx as? ComponentActivity)?.finish()
        else { armed.longValue = now; Toast.makeText(ctx, "Tekan kembali sekali lagi untuk keluar", Toast.LENGTH_SHORT).show() }
    }

    Box(Modifier.fillMaxSize().background(Nn.Bg)) {
        NavHost(
            nav, startDestination = Tab.Home.route, modifier = Modifier.fillMaxSize(),
            enterTransition = { fadeIn() }, exitTransition = { fadeOut() },
        ) {
            for (t in Tab.entries) composable(t.route) {
                when {
                    t == Tab.Akun -> AkunScreen(onKeypass = { goTab(nav, Tab.Home) }, onAdmin = { nav.navigate("admin") })                                  // Akun selalu bisa dibuka (keluar, lihat keypass)
                    Account.access == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp)
                    }
                    Account.access == false -> GateScreen()                       // belum punya keypass
                    t == Tab.Home -> HomeScreen()
                    else -> PlaceholderScreen(t)
                }
            }
            composable("admin") { AdminScreen(onBack = { nav.popBackStack() }) }
        }
        // halaman dalam (Panel developer) tanpa bilah bawah, seperti versi web
        if (route != "admin") BottomBar(current = tab, onSelect = { goTab(nav, it) }, modifier = Modifier.align(Alignment.BottomCenter))
    }
}

/** Pindah tab tanpa menumpuk riwayat (seperti aplikasi Android pada umumnya); posisi tiap tab diingat. */
private fun goTab(nav: androidx.navigation.NavHostController, t: Tab) {
    nav.navigate(t.route) {
        popUpTo(nav.graph.findStartDestination().id) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}
