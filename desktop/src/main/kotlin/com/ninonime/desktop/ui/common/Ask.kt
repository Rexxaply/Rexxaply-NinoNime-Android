package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn

/** Konfirmasi di atas halaman untuk tindakan yang tidak bisa dibatalkan. Klik di luar kotaknya = batal. */
@Composable
fun Ask(title: String, text: String, yes: String, onCancel: () -> Unit, onYes: () -> Unit) = Box(
    Modifier.fillMaxSize().background(Color.Black.copy(alpha = .62f)).pointerInput(Unit) { detectTapGestures { onCancel() } }.padding(20.dp), Alignment.Center,
) {
    Column(
        Modifier.widthIn(max = 440.dp).background(Nn.S1, RoundedCornerShape(24.dp)).border(1.dp, Nn.Line, RoundedCornerShape(24.dp)).pointerInput(Unit) { detectTapGestures {} }.padding(26.dp),
        Arrangement.spacedBy(12.dp),
    ) {
        Text(title, fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
        Text(text, fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft)
        Row(Modifier.align(Alignment.End).padding(top = 10.dp), Arrangement.spacedBy(10.dp)) { GhostButton("Batal", onClick = onCancel); MainButton(yes, icon = "trash", onClick = onYes) }
    }
}
