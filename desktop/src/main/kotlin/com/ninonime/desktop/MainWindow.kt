package com.ninonime.desktop

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.handleKey
import com.ninonime.desktop.platform.MIN_SIZE
import com.ninonime.desktop.platform.WindowChrome
import com.ninonime.desktop.platform.WindowMemory
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.NinoTheme
import java.awt.Dimension

/** Jendela utama: ukuran dan letaknya diingat, bisa dikecilkan sampai 420 × 420. */
@Composable
fun MainWindow(nav: Navigator, onClose: () -> Unit) {
    val state = WindowMemory.remember()
    Window(onCloseRequest = onClose, title = "NinoNime", state = state, icon = BitmapPainter(Art.icon), onPreviewKeyEvent = { nav.handleKey(it) { state.placement = if (state.placement == WindowPlacement.Fullscreen) WindowPlacement.Floating else WindowPlacement.Fullscreen } }) {
        LaunchedEffect(Unit) {
            window.minimumSize = Dimension(MIN_SIZE, MIN_SIZE)
            WindowChrome.dark(window)
        }
        DisposableEffect(Unit) { onDispose { WindowMemory.save(state) } }
        NinoTheme { App(nav) }
    }
}
