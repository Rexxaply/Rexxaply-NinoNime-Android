package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn

/** Kotak berjudul di atas halaman untuk memilih atau mengisi sesuatu. Klik di luar, tombol silang, dan Esc menutupnya. */
@Composable
internal fun Panel(title: String, onClose: () -> Unit, width: Dp = 480.dp, content: @Composable ColumnScope.() -> Unit) {
    val nav = LocalNavigator.current
    DisposableEffect(nav) { nav.over = onClose; onDispose { nav.over = null } }
    Box(Modifier.fillMaxSize().background(Color.Black.copy(alpha = .62f)).pointerInput(Unit) { detectTapGestures { onClose() } }.padding(20.dp), Alignment.Center) {
        Column(
            Modifier.widthIn(max = width).heightIn(max = 680.dp).background(Nn.S1, RoundedCornerShape(24.dp)).border(1.dp, Nn.Line, RoundedCornerShape(24.dp)).pointerInput(Unit) { detectTapGestures {} }.padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 24.dp),
            Arrangement.spacedBy(14.dp),
        ) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = 20.sp, lineHeight = 27.sp, fontWeight = FontWeight.Bold)
                IconBtn("x", "Tutup", tint = Nn.Mu, onClick = onClose)
            }
            content()
        }
    }
}
