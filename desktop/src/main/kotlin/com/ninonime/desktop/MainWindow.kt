package com.ninonime.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.handleKey
import com.ninonime.desktop.platform.MIN_SIZE
import com.ninonime.desktop.platform.WindowChrome
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.platform.WindowMemory
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.NinoTheme
import java.awt.Dimension

/** Jendela utama: ukuran dan letaknya diingat, bisa dikecilkan sampai 420 × 420. */
@Composable
fun MainWindow(nav: Navigator, onClose: () -> Unit) {
    val state = WindowMemory.remember()
    // keadaan sebelum layar penuh (biasa atau dimaksimalkan), dipulihkan saat keluar
    var before by remember { mutableStateOf(state.placement) }
    Window(onClose, state, title = "NinoNime", icon = BitmapPainter(Art.icon), alwaysOnTop = WindowControl.pinned && !WindowControl.full, onPreviewKeyEvent = nav::handleKey) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(MIN_SIZE, MIN_SIZE)
            WindowChrome.dark(window)
        }
        LaunchedEffect(WindowControl.full) {
            if (WindowControl.full) { if (state.placement != WindowPlacement.Fullscreen) before = state.placement; state.placement = WindowPlacement.Fullscreen }
            else if (state.placement == WindowPlacement.Fullscreen) state.placement = before
        }
        DisposableEffect(Unit) { onDispose { WindowMemory.save(state) } }
        NinoTheme { App(nav) }
    }
}
