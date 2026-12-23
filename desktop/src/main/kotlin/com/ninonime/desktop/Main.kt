package com.ninonime.desktop

import androidx.compose.runtime.remember
import androidx.compose.ui.window.application
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.player.Player

fun main() {
    Boot.start()
    application {
        val nav = remember { Navigator() }
        MainWindow(nav, onClose = { Player.shutdown(); Boot.stop(); exitApplication() })
    }
}
