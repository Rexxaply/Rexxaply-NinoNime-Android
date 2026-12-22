package com.ninonime.desktop.ui.auth

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Chip

/** Masuk dengan password dan dengan HP: berdampingan di jendela lega, dipilih lewat tombol di jendela sempit. */
@Composable
fun LoginScreen(form: @Composable () -> Unit, scan: @Composable () -> Unit) {
    val l = LocalAuthLayout.current
    var byPhone by rememberSaveable { mutableStateOf(false) }
    AuthCard(l.card) {
        if (l.wide) Row(Modifier.height(IntrinsicSize.Min), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f).padding(l.pad.dp)) { form() }
            Box(Modifier.width(1.dp).fillMaxHeight().padding(vertical = l.pad.dp).background(Nn.Line))
            Box(Modifier.width((l.qr + 2 * l.pad + 44).dp).padding(l.pad.dp), contentAlignment = Alignment.Center) { scan() }
        }
        else AuthColumn("Masuk ke NinoNime", "", Modifier.fillMaxWidth().padding(l.pad.dp).animateContentSize(tween(260))) {
            Row(Modifier.fillMaxWidth().background(Nn.Bg.copy(alpha = .6f), RoundedCornerShape(18.dp)).padding(4.dp), Arrangement.spacedBy(4.dp)) {
                Chip("Password", !byPhone, Modifier.weight(1f)) { byPhone = false }
                Chip("Pindai dari HP", byPhone, Modifier.weight(1f)) { byPhone = true }
            }
            AnimatedContent(byPhone, transitionSpec = { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(90)) }) { if (it) Box(Modifier.fillMaxWidth(), Alignment.Center) { scan() } else form() }
        }
    }
}
