package com.ninonime.desktop.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import com.ninonime.desktop.layout.AuthLayout
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.rememberPointerParallax
import com.ninonime.desktop.ui.common.trackPointer

val LocalAuthLayout = staticCompositionLocalOf { AuthLayout(1100f, 760f) }

/** Yang harus dilewati sebelum masuk. */
enum class Gate { RECONNECT, SIGN_IN, CHECKING, KEYPASS, NAME }

/** Panggung semua layar sebelum masuk: dinding sampul terus bergerak di belakang sementara kartunya berganti. */
@Composable
fun AuthStage(gate: Gate, onLogin: () -> Unit = {}) {
    LaunchedEffect(Unit) { AuthCovers.load() }
    AuthScene(AuthCovers.urls) {
        AnimatedContent(gate, transitionSpec = { (fadeIn(tween(320, 80)) + slideInVertically(tween(420)) { it / 24 }) togetherWith fadeOut(tween(140)) }) {
            when (it) { Gate.RECONNECT -> ReconnectScreen(onLogin); Gate.SIGN_IN -> AuthScreen(); Gate.CHECKING -> CheckingScreen(); Gate.KEYPASS -> KeypassScreen(); Gate.NAME -> RealNameScreen() }
        }
    }
}

@Composable
internal fun AuthScene(covers: List<String>, content: @Composable () -> Unit) {
    val m = LocalMetrics.current
    val layout = remember(m) { AuthLayout(m.width, m.height) }
    val pointer = rememberPointerParallax()
    Box(Modifier.fillMaxSize().trackPointer(pointer)) {
        AuthWall(covers, layout, pointer)
        CompositionLocalProvider(LocalAuthLayout provides layout, content = content)
    }
}
