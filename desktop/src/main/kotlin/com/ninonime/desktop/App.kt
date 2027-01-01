package com.ninonime.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.app.data.FinishParty
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.shell.AppShell
import com.ninonime.desktop.shell.FRAME_STRIP
import com.ninonime.desktop.shell.FrameStrip
import com.ninonime.desktop.shell.LocalFrame
import com.ninonime.desktop.shell.WindowButtons
import com.ninonime.desktop.shell.titleDrag
import com.ninonime.desktop.social.SocialPulse
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.auth.AuthStage
import com.ninonime.desktop.ui.auth.Gate
import com.ninonime.desktop.ui.common.ToastHost
import com.ninonime.desktop.ui.download.PopWatch
import com.ninonime.desktop.ui.party.ChimeWatch
import com.ninonime.desktop.ui.party.FinishHost
import com.ninonime.desktop.ui.player.PlayerScreen
import com.ninonime.desktop.ui.reader.ReaderScreen
import com.ninonime.desktop.ui.update.UpdateHost

/** Urutan gerbangnya sama dengan HP: masuk → keypass → nama asli → isi aplikasi. */
@Composable
fun App(nav: Navigator) = BoxWithConstraints(Modifier.fillMaxSize().background(Nn.Bg).titleDrag(Metrics.TITLE)) {
    val metrics = remember(maxWidth, maxHeight) { Metrics.of(maxWidth.value, maxHeight.value) }
    LaunchedEffect(Supa.session?.userId) { Link.onAccount(); Boot.onSession() }
    CompositionLocalProvider(LocalMetrics provides metrics) {
        Box(Modifier.fillMaxSize()) {
            // server utama sempat tidak terjangkau: sesinya masih ada, jadi jangan dilempar ke halaman masuk (sama dengan HP)
            var otherLogin by remember { mutableStateOf(false) }
            val gate = when {
                Supa.session == null && Supa.onBackup && Supa.hasMainSession && !otherLogin -> Gate.RECONNECT
                Supa.session == null -> Gate.SIGN_IN
                Account.access == null -> Gate.CHECKING
                Account.access == false -> Gate.KEYPASS
                Account.needName -> Gate.NAME
                else -> null
            }
            val holder = rememberSaveableStateHolder()
            when {
                gate != null -> AuthStage(gate) { otherLogin = true }
                // halaman di belakang video dilepas supaya tidak ikut menggambar; posisi gulirnya disimpan
                Player.open && !Player.floating -> Column(Modifier.fillMaxSize()) {
                    FrameStrip()
                    val used = if (LocalFrame.current == null || WindowControl.full) 0f else FRAME_STRIP.toFloat()
                    CompositionLocalProvider(LocalMetrics provides remember(metrics, used) { Metrics.of(metrics.width, metrics.height - used) }) { Box(Modifier.weight(1f)) { PlayerScreen() } }
                }
                Reader.open && !ReadWindow.on -> ReaderScreen()
                else -> holder.SaveableStateProvider("isi") { AppShell(nav) }
            }
            // pulang dari anime ke halaman komiknya: video yang masih melayang ditutup, sama dengan di HP
            LaunchedEffect(nav.backToComic) { if (nav.backToComic > 0 && Player.open) Player.close() }
            LaunchedEffect(gate) { if (gate != null) { Player.close(); Reader.close() } }
            if (gate == null) { SocialPulse(); PopWatch(); ChimeWatch() }
            if (gate == null) FinishHost { Player.close(); nav.open(it) }
            UpdateHost()
            if (gate != null || FinishParty.now != null) WindowButtons(Modifier.align(Alignment.TopEnd).padding(7.dp))
            ToastHost()
        }
    }
}
