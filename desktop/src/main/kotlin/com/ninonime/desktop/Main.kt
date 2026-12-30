package com.ninonime.desktop

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.window.LocalWindowExceptionHandlerFactory
import androidx.compose.ui.window.WindowExceptionHandler
import androidx.compose.ui.window.WindowExceptionHandlerFactory
import androidx.compose.ui.window.application
import com.ninonime.app.BuildConfig
import com.ninonime.desktop.music.ThemePlayer
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.platform.Crash
import com.ninonime.desktop.platform.Dirs
import com.ninonime.desktop.platform.Idle
import com.ninonime.desktop.platform.Relaunch
import com.ninonime.desktop.platform.SingleInstance
import com.ninonime.desktop.platform.Startup
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.shell.Background
import com.ninonime.desktop.shell.TrayIcon
import com.ninonime.desktop.update.Updates
import javax.swing.SwingUtilities
import kotlinx.coroutines.launch

@OptIn(ExperimentalComposeUiApi::class)
fun main(all: Array<String>) {
    val args = Startup.args(all)
    // dipanggil pemasang: menutup NinoNime yang sedang berjalan, termasuk yang tinggal ikon di dekat jam
    if ("--keluar" in args) { SingleInstance.ask(Dirs.data, SingleInstance.QUIT); return }
    Crash.install(BuildConfig.VERSION_NAME)
    val quiet = Startup.ARG in args
    val comics = "--ninokuu" in args      // pintasan Ninokuu di menu Mulai
    if (!SingleInstance.acquire(Dirs.data, when { quiet -> SingleInstance.PING; comics -> SingleInstance.COMICS; else -> SingleInstance.SHOW })) return
    Boot.start()
    WindowControl.visible = !quiet || !Background.on
    application {
        val nav = remember { Navigator().apply { if (comics) swap() } }
        val quit = remember {
            {
                val first = !Crash.closing
                Crash.closing = true
                // satu bagian yang gagal ditutup tidak boleh menggagalkan penyimpanan
                fun steps(vararg s: () -> Unit) = s.forEach { step -> runCatching { step() }.onFailure { Crash.note("tutup", it) } }
                if (first) {
                    steps({ Player.shutdown() }, { ThemePlayer.shutdown() }, { Reader.close() }, { Link.stop() }); WindowControl.visible = false
                    Boot.scope.launch {
                        runCatching { Fresh.finish() }
                        SwingUtilities.invokeLater { steps({ Boot.stop() }, { SingleInstance.release() }); exitApplication() }
                    }
                }
                Unit
            }
        }
        LaunchedEffect(Unit) { Updates.quit = { SwingUtilities.invokeLater { quit() } }; SingleInstance.onQuit = Updates.quit; SingleInstance.onComics = { SwingUtilities.invokeLater { WindowControl.show(); if (!nav.inComics) nav.swap() } }; Link.start() }
        LaunchedEffect(WindowControl.visible) { if (!WindowControl.visible) Idle.rest() }
        val onError = WindowExceptionHandlerFactory { window -> WindowExceptionHandler { e -> Crash.note("jendela ${BuildConfig.VERSION_NAME}", e); if (!Crash.closing) Relaunch.after(window) } }
        CompositionLocalProvider(LocalWindowExceptionHandlerFactory provides onError) {
            if (WindowControl.visible) MainWindow(nav) { if (Background.on) { if (!Player.floating) Player.close(); WindowControl.visible = false } else quit() }
            if (Reader.open && ReadWindow.on && !Crash.closing) ReadingWindow()
        }
        TrayIcon(nav, quit)
    }
}
