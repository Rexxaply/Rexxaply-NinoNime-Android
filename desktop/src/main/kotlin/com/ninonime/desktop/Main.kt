package com.ninonime.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Window
import androidx.compose.ui.window.application
import androidx.compose.ui.window.rememberWindowState
import com.ninonime.desktop.data.LocalRepository
import com.ninonime.desktop.data.MockRepository
import com.ninonime.desktop.nav.AppState
import java.awt.Dimension

fun main() = application {
    val state = remember { AppState() }
    val repo = remember { MockRepository() }   // Fase 1: data mock. Ganti implementasi MediaRepository di sini.
    Window(
        onCloseRequest = ::exitApplication,
        title = "NinoNime",
        state = rememberWindowState(size = DpSize(1360.dp, 840.dp)),
        onPreviewKeyEvent = state::onKey,
    ) {
        window.minimumSize = Dimension(960, 620)
        CompositionLocalProvider(LocalRepository provides repo) { App(state) }
    }
}
