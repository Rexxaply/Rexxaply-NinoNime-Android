package com.ninonime.desktop.ui.account

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn

/** Keypass disamarkan sampai diminta tampil. */
@Composable
fun KeypassCard() {
    var shown by remember { mutableStateOf(false) }
    val code = Account.keypass
    if (code.isEmpty()) return
    Row(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("Keypass", fontSize = 13.5.sp, color = Nn.Mu)
            Text(if (shown) code else code.mapIndexed { i, c -> if (c == '-' || i >= code.length - 4) c else '•' }.joinToString(""), fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
        }
        IconBtn(if (shown) "eyeOff" else "eye", if (shown) "Sembunyikan keypass" else "Tampilkan keypass", tint = Nn.Mu) { shown = !shown }
    }
}
