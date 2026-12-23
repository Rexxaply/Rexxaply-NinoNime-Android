package com.ninonime.desktop

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.WindowPlacement
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.readWindowKey
import com.ninonime.desktop.platform.FullFrame
import com.ninonime.desktop.platform.MIN_READ
import com.ninonime.desktop.platform.WindowChrome
import com.ninonime.desktop.platform.WindowFocus
import com.ninonime.desktop.platform.WindowMemory
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.NinoTheme
import com.ninonime.desktop.ui.reader.ReadingScreen
import com.ninonime.desktop.ui.reader.carry
import java.awt.Dimension
import kotlinx.coroutines.delay

/** Jendela tanpa bilah judul yang isinya hanya komik. Digeser dari mana saja di halamannya, dan diubah ukurannya dari tepinya. */
@Composable
fun ReadingWindow() {
    val state = WindowMemory.reading()
    Window(Reader::close, state, title = Reader.info?.title?.ifBlank { null } ?: "Ninokuu", icon = BitmapPainter(Art.comics), undecorated = true, alwaysOnTop = ReadWindow.pinned && !ReadWindow.full, onPreviewKeyEvent = ::readWindowKey) {
        LaunchedEffect(Unit) { window.minimumSize = Dimension(MIN_READ, MIN_READ); WindowChrome.round(window) }
        LaunchedEffect(ReadWindow.raise) { state.isMinimized = false; window.isAlwaysOnTop = true; WindowFocus.claim(window); delay(120); window.isAlwaysOnTop = ReadWindow.pinned && !ReadWindow.full }
        val full = remember { FullFrame(window, rounded = true) }
        LaunchedEffect(ReadWindow.full) { if (!full.set(ReadWindow.full)) state.placement = if (ReadWindow.full) WindowPlacement.Fullscreen else WindowPlacement.Floating }
        DisposableEffect(Unit) { onDispose { if (!full.on) WindowMemory.saveReading(state) } }
        SyncOnFocus(window)
        NinoTheme {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                CompositionLocalProvider(LocalMetrics provides Metrics.of(maxWidth.value, maxHeight.value)) { ReadingScreen(Modifier.carry(window, !ReadWindow.locked && !ReadWindow.full)) }
            }
        }
    }
}
