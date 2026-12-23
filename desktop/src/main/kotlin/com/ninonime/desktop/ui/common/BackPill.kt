package com.ninonime.desktop.ui.common

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn

/** "Kembali" di dalam halaman yang ditumpuk (Info, Lihat semua). Halaman utama tidak memerlukannya. */
@Composable
fun BackPill(modifier: Modifier = Modifier) {
    val nav = LocalNavigator.current
    val src = remember { MutableInteractionSource() }
    Row(
        modifier.height(40.dp).press(src, RoundedCornerShape(20.dp)) { nav.back() }.background(if (src.hovered()) Nn.S2 else Nn.Bg.copy(alpha = .6f)).padding(horizontal = 18.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) { Text("Kembali", fontSize = 13.5.sp, fontWeight = FontWeight.Bold) }
}
