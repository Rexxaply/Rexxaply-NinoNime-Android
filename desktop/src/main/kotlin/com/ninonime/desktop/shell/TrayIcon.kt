package com.ninonime.desktop.shell

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.painter.BitmapPainter
import androidx.compose.ui.window.ApplicationScope
import androidx.compose.ui.window.Notification
import androidx.compose.ui.window.Tray
import androidx.compose.ui.window.isTraySupported
import androidx.compose.ui.window.rememberTrayState
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.theme.Art
import kotlinx.coroutines.awaitCancellation

/** Menutup jendela tidak mematikan aplikasinya, supaya HP tetap bisa tersambung. Bisa dimatikan di halaman Hubungkan HP. */
object Background {
    private fun prefs() = Boot.context.getSharedPreferences("jendela", 0)
    var on: Boolean
        get() = isTraySupported && prefs().getBoolean("diam", true)
        set(v) { prefs().edit().putBoolean("diam", v).apply() }
    /** Diberitahukan sekali saja bahwa aplikasinya masih berjalan. */
    fun firstTime(): Boolean = !prefs().getBoolean("diam_tahu", false).also { if (!it) prefs().edit().putBoolean("diam_tahu", true).apply() }
}

@Composable
fun ApplicationScope.TrayIcon(nav: Navigator, onQuit: () -> Unit) {
    // tanpa jendela pun aplikasinya harus tetap hidup
    LaunchedEffect(Unit) { awaitCancellation() }
    if (!isTraySupported) return
    val state = rememberTrayState()
    val hidden = !WindowControl.visible
    LaunchedEffect(hidden) { if (hidden && !Player.floating && Background.firstTime()) state.sendNotification(Notification("NinoNime tetap berjalan", "HP di WiFi yang sama masih bisa memutar video di sini. Keluar lewat ikon ini.")) }
    Tray(remember { BitmapPainter(Art.icon) }, state, "NinoNime", onAction = WindowControl::show) {
        Item("Buka NinoNime", onClick = WindowControl::show)
        Item("Buka Ninokuu", onClick = { WindowControl.show(); if (!nav.inComics) nav.swap() })
        Item("Hubungkan HP", onClick = { WindowControl.show(); nav.go(Route.Phone) })
        if (Player.open) Item("Hentikan video", onClick = { Player.close() })
        Separator()
        Item("Keluar", onClick = onQuit)
    }
}
