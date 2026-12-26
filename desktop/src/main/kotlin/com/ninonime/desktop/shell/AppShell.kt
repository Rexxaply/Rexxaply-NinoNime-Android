package com.ninonime.desktop.shell

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.input.pointer.isBackPressed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.InputKind
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.social.Authors
import com.ninonime.desktop.social.LocalAuthor
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.chat.ChatPanel
import com.ninonime.desktop.ui.download.PopHost
import com.ninonime.desktop.ui.player.FloatBar
import com.ninonime.desktop.ui.profile.ProfileWindow
import com.ninonime.desktop.ui.talk.PhotoHost

/** Kerangka: menu (samping atau bawah menurut lebar jendela), pencarian, dan halaman yang sedang dibuka. */
@Composable
fun AppShell(nav: Navigator) = CompositionLocalProvider(LocalNavigator provides nav) { ShellFrame(nav) { Pages(nav) } }

/** [page] setinggi jendela; pakai [PageRoom] supaya isinya tidak tertutup bilah atas. */
@Composable
internal fun ShellFrame(nav: Navigator, chat: @Composable (onClose: () -> Unit) -> Unit = { ChatPanel(it) }, page: @Composable () -> Unit) {
    val window = LocalMetrics.current
    val side = if (Talk.chat) chatWidth(window.width) else 0f
    // halaman di samping chat diukur seperti di jendela yang lebih sempit
    val m = remember(window, side) { if (side > 0f) Metrics.of(window.width - side, window.height) else window }
    val author = remember(nav) { { kind: String, id: Long, mine: Boolean -> Authors.open(kind, id, mine, nav) } }
    Box(Modifier.fillMaxSize().mouse(nav)) {
        CompositionLocalProvider(LocalAuthor provides author) {
            CompositionLocalProvider(LocalMetrics provides m) {
                Column((if (side > 0f) Modifier.width(m.width.dp).fillMaxHeight() else Modifier.fillMaxSize()).padding(start = m.sideNav.dp)) {
                    Box(Modifier.fillMaxWidth().weight(1f)) { page() }
                    if (m.compact) BottomNav()
                }
            }
            ChatDock(window, chat)
            // tombol jendelanya selalu di pojok kanan jendela, juga di atas panel chat
            Box(Modifier.fillMaxWidth().padding(start = m.sideNav.dp)) { TopBar() }
            CompositionLocalProvider(LocalMetrics provides m) {
                // di atas halaman, karena melebar menutupinya saat didekati
                if (!m.compact) SideNav(Modifier.align(Alignment.CenterStart))
                FloatBar(Modifier.align(Alignment.BottomStart).padding(start = (m.sideNav + m.pad).dp, bottom = (m.bottomNav + 18).dp))
                // di jendela sempit naik ke atas bilah video yang melayang
                PopHost(Modifier.align(Alignment.BottomEnd).padding(end = side.dp, bottom = (m.bottomNav + if (Player.open && Player.floating && m.width < 760f) 86 else 0).dp))
            }
        }
        ProfileWindow()
        PhotoHost()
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
