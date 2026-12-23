package com.ninonime.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.handleKey
import com.ninonime.desktop.platform.FullFrame
import com.ninonime.desktop.platform.Idle
import com.ninonime.desktop.platform.MIN_SIZE
import com.ninonime.desktop.platform.NormalSize
import com.ninonime.desktop.platform.TitleBar
import com.ninonime.desktop.platform.WindowChrome
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.platform.WindowFocus
import com.ninonime.desktop.platform.WindowMemory
import com.ninonime.desktop.shell.LocalFrame
import com.ninonime.desktop.shell.WindowFrame
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.NinoTheme
import java.awt.Dimension
import java.awt.event.WindowAdapter
import java.awt.event.WindowEvent
import kotlinx.coroutines.delay

/** Jendela utama: ukuran dan letaknya diingat, bisa dikecilkan sampai 420 × 420. */
@Composable
fun MainWindow(nav: Navigator, onClose: () -> Unit) {
    val state = WindowMemory.remember()
    var frame by remember { mutableStateOf<WindowFrame?>(null) }
    val close by rememberUpdatedState(onClose)
    Window(onClose, state, title = "NinoNime", icon = BitmapPainter(Art.icon), alwaysOnTop = WindowControl.pinned && !WindowControl.full, onPreviewKeyEvent = nav::handleKey) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(MIN_SIZE, MIN_SIZE)
            WindowChrome.dark(window)
            if (TitleBar.hide(window)) frame = WindowFrame(window) { close() }
        }
        // Windows menahan jendela program yang bukan sedang dipakai; dijadikan paling atas sekejap supaya benar-benar muncul
        LaunchedEffect(WindowControl.raise) { if (WindowControl.raise > 0) { state.isMinimized = false; window.isAlwaysOnTop = true; WindowFocus.claim(window); delay(120); window.isAlwaysOnTop = WindowControl.pinned && !WindowControl.full } }
        val full = remember { FullFrame(window) }
        // keadaan sebelum layar penuh (biasa atau dimaksimalkan) dipulihkan saat keluar
        var before by remember { mutableStateOf(state.placement) }
        LaunchedEffect(WindowControl.full) {
            if (full.set(WindowControl.full)) return@LaunchedEffect
            if (WindowControl.full) { before = state.placement; state.placement = WindowPlacement.Fullscreen } else if (state.placement == WindowPlacement.Fullscreen) state.placement = before
        }
        LaunchedEffect(state.isMinimized) { if (state.isMinimized) Idle.rest() }
        val normal = remember { NormalSize(window) }
        // hanya sepulang dari maksimal; ukuran saat aplikasi baru dibuka tidak diutak-atik
        LaunchedEffect(Unit) {
            var old = state.placement
            snapshotFlow { state.placement }.collect { now -> if (now == WindowPlacement.Floating && old != now) { delay(90); if (!WindowControl.full && !full.on) normal.restore() }; old = now }
        }
        DisposableEffect(Unit) { onDispose { normal.stop(); if (full.on) WindowMemory.saveMax(full.maximized) else WindowMemory.save(state) } }
        SyncOnFocus(window)
        NinoTheme { CompositionLocalProvider(LocalFrame provides frame) { App(nav) } }
    }
}

/** Riwayat dan pengaturan diambil saat jendelanya dipakai, dan dikirim saat ditinggalkan. */
@Composable
internal fun SyncOnFocus(window: java.awt.Window) = DisposableEffect(window) {
    val focus = object : WindowAdapter() {
        override fun windowGainedFocus(e: WindowEvent) { WindowControl.focused = true; Fresh.pull() }
        override fun windowLostFocus(e: WindowEvent) { WindowControl.focused = false; Fresh.push() }
    }
    window.addWindowFocusListener(focus); onDispose { window.removeWindowFocusListener(focus) }
}
