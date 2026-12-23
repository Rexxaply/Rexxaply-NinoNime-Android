package com.ninonime.desktop.shell

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn

/** Lebar panel chat di samping halaman; 0 = jendelanya terlalu sempit, jadi panelnya menutupi halaman. */
internal fun chatWidth(window: Float): Float = if (window < 1100) 0f else (window * .26f).coerceIn(370f, 470f)

/** Chat di sisi kanan. Di jendela lebar halamannya menyempit supaya keduanya bisa dipakai bersamaan. */
@Composable
internal fun BoxScope.ChatDock(m: Metrics, body: @Composable (onClose: () -> Unit) -> Unit) {
    val side = chatWidth(m.width); val covers = side == 0f
    SideEffect { Talk.covering = covers }
    val close = { Talk.chat = false }
    AnimatedVisibility(Talk.chat && covers, Modifier.matchParentSize(), enter = fadeIn(), exit = fadeOut()) { Box(Modifier.fillMaxSize().padding(top = m.topBar.dp).background(Color.Black.copy(alpha = .6f)).pointerInput(Unit) { detectTapGestures { close() } }) }
    AnimatedVisibility(
        Talk.chat, Modifier.align(Alignment.CenterEnd), enter = slideInHorizontally(spring(dampingRatio = .9f, stiffness = 420f)) { it } + fadeIn(), exit = slideOutHorizontally(spring(dampingRatio = 1f, stiffness = 520f)) { it } + fadeOut(),
    ) {
        // bagian atasnya milik tombol jendela
        Box(Modifier.width((if (covers) minOf(m.width, 440f) else side).dp).fillMaxHeight().drawBehind { drawRect(Color(0xFF0E141F)); drawRect(Nn.Line, size = Size(1.dp.toPx(), size.height)) }.padding(top = m.topBar.dp)) { body(close) }
    }
}
