package com.ninonime.desktop.ui.auth.scan

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.PcLoginCode
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic

/** Kotak putih berisi QR. Keadaan lain (memuat, sudah dipindai, membuka) menutupinya di tempat yang sama supaya kartunya tidak melompat. */
@Composable
fun QrTile(state: ScanState, side: Float) {
    val code = (state as? ScanState.Ready)?.code ?: (state as? ScanState.Seen)?.code
    val dim by animateFloatAsState(if (state is ScanState.Ready) 1f else .06f, tween(260))
    val paper by animateColorAsState(if (state is ScanState.Stopped) Nn.S2 else Color.White, tween(260))
    Box(Modifier.size(side.dp).clip(RoundedCornerShape(24.dp)).background(paper), contentAlignment = Alignment.Center) {
        Crossfade(code, Modifier.fillMaxSize().graphicsLayer { alpha = dim }, tween(300)) { c ->
            if (c != null) Box(Modifier.fillMaxSize().padding((side * .085f).dp), contentAlignment = Alignment.Center) {
                QrImage(PcLoginCode.qr(c), Modifier.fillMaxSize())
                Box(Modifier.size((side * .19f).dp).background(Color.White, RoundedCornerShape(12.dp)).padding(4.dp)) { Image(Art.icon, null, Modifier.fillMaxSize().clip(RoundedCornerShape(9.dp))) }
            }
        }
        AnimatedVisibility(state !is ScanState.Ready, enter = fadeIn(), exit = fadeOut()) {
            Column(Modifier.padding(18.dp), Arrangement.spacedBy(10.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
                when (state) {
                    is ScanState.Seen -> { Ic("check", size = 40.dp, tint = Color(0xFF12834E)); Note("Setujui di HP-mu") }
                    is ScanState.Stopped -> Ic("tv", size = 40.dp, tint = Nn.Mu)
                    else -> { CircularProgressIndicator(Modifier.size(30.dp), Nn.Red, 3.dp); if (state is ScanState.Opening) Note("Membuka akunmu") }
                }
            }
        }
    }
}

@Composable
private fun Note(text: String) = Text(text, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1018), textAlign = TextAlign.Center)
