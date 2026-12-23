package com.ninonime.desktop.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.InputKind
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.ui.player.FloatBar
import com.ninonime.desktop.ui.profile.ProfileWindow

/** Kerangka: menu (samping atau bawah menurut lebar jendela), pencarian, dan halaman yang sedang dibuka. */
@Composable
fun AppShell(nav: Navigator) = CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { Pages(nav) } }

/** [page] setinggi jendela; pakai [PageRoom] supaya isinya tidak tertutup bilah atas. */
@Composable
internal fun ShellFrame(nav: Navigator, page: @Composable () -> Unit) {
    val m = LocalMetrics.current
    Box(Modifier.fillMaxSize().mouse(nav)) {
        Column(Modifier.fillMaxSize().padding(start = m.sideNav.dp)) {
            Box(Modifier.fillMaxWidth().weight(1f)) { page(); TopBar() }
            if (m.compact) BottomNav()
        }
        // di atas halaman, karena melebar menutupinya saat didekati
        if (!m.compact) SideNav(Modifier.align(Alignment.CenterStart))
        FloatBar(Modifier.align(Alignment.BottomStart).padding(start = (m.sideNav + m.pad).dp, bottom = (m.bottomNav + 18).dp))
        ProfileWindow()
        ShortcutSheet()
    }
}

/** Memberi ruang untuk bilah atas, kecuali di halaman yang gambarnya memang sampai ke baliknya. */
@Composable
internal fun PageRoom(route: Route, page: @Composable () -> Unit) =
    Box(Modifier.fillMaxSize().padding(top = if (route.behindBar) 0.dp else LocalMetrics.current.topBar.dp)) { page() }

/** Tombol kembali di sisi tetikus, dan memadamkan garis fokus papan ketik begitu tetikus dipakai. */
private fun Modifier.mouse(nav: Navigator) = pointerInput(nav) {
    awaitPointerEventScope {
        while (true) {
            val e = awaitPointerEvent(PointerEventPass.Initial)
            Fresh.touch()
            if (e.type == PointerEventType.Press) { InputKind.keyboard = false; if (e.buttons.isBackPressed) nav.back() }
        }
    }
}
