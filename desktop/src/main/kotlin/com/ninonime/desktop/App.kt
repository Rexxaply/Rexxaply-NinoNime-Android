package com.ninonime.desktop

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.shell.AppShell
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.auth.AuthScreen
import com.ninonime.desktop.ui.auth.CheckingScreen
import com.ninonime.desktop.ui.auth.KeypassScreen
import com.ninonime.desktop.ui.auth.RealNameScreen
import com.ninonime.desktop.ui.common.ToastHost

/** Urutan gerbangnya sama dengan HP: masuk → keypass → nama asli → isi aplikasi. */
@Composable
fun App(nav: Navigator) = BoxWithConstraints(Modifier.fillMaxSize().background(Nn.Bg)) {
    val metrics = remember(maxWidth, maxHeight) { Metrics.of(maxWidth.value, maxHeight.value) }
    LaunchedEffect(Supa.session?.userId) { Boot.onSession() }
    CompositionLocalProvider(LocalMetrics provides metrics) {
        Box(Modifier.fillMaxSize()) {
            when {
                Supa.session == null -> AuthScreen()
                Account.access == null -> CheckingScreen()
                Account.access == false -> KeypassScreen()
                Account.needName -> RealNameScreen()
                else -> AppShell(nav)
            }
            ToastHost()
        }
    }
}
