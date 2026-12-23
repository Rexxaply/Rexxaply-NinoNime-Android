package com.ninonime.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.ui.Modifier
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.shell.AppShell
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.auth.AuthStage
import com.ninonime.desktop.ui.auth.Gate
import com.ninonime.desktop.ui.common.ToastHost
import com.ninonime.desktop.ui.player.PlayerScreen
import com.ninonime.desktop.ui.update.UpdateHost

/** Urutan gerbangnya sama dengan HP: masuk → keypass → nama asli → isi aplikasi. */
@Composable
fun App(nav: Navigator) = BoxWithConstraints(Modifier.fillMaxSize().background(Nn.Bg)) {
    val metrics = remember(maxWidth, maxHeight) { Metrics.of(maxWidth.value, maxHeight.value) }
    LaunchedEffect(Supa.session?.userId) { Boot.onSession() }
    CompositionLocalProvider(LocalMetrics provides metrics) {
        Box(Modifier.fillMaxSize()) {
            val gate = when {
                Supa.session == null -> Gate.SIGN_IN
                Account.access == null -> Gate.CHECKING
                Account.access == false -> Gate.KEYPASS
                Account.needName -> Gate.NAME
                else -> null
            }
            val holder = rememberSaveableStateHolder()
            when {
                gate != null -> AuthStage(gate)
                // halaman di belakang video dilepas supaya tidak ikut menggambar; posisi gulirnya disimpan
                Player.open -> PlayerScreen()
                else -> holder.SaveableStateProvider("isi") { AppShell(nav) }
            }
            LaunchedEffect(gate) { if (gate != null) Player.close() }
            UpdateHost()
            ToastHost()
        }
    }
}
