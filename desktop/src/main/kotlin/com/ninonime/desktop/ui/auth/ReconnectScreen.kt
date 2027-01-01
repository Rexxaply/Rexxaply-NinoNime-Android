package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Mascot
import com.ninonime.app.data.Supa
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.MascotLive
import kotlinx.coroutines.launch

/** Akunnya masih masuk, hanya servernya yang belum terjangkau (mis. internet baru menyala). Terbuka sendiri begitu tersambung. */
@Composable
fun ReconnectScreen(onLogin: () -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize(), Alignment.Center) {
        Column(Modifier.widthIn(max = 460.dp).padding(24.dp), Arrangement.spacedBy(12.dp), Alignment.CenterHorizontally) {
            MascotLive(Mascot.OFFLINE, 168.dp)
            CircularProgressIndicator(Modifier.size(26.dp), Nn.Red, 3.dp)
            Text("Menyambungkan ulang", Modifier.padding(top = 4.dp), fontSize = 22.sp, fontWeight = FontWeight.Bold)
            Text("Kamu masih masuk. NinoNime terbuka sendiri begitu sambungannya pulih.", fontSize = 15.sp, lineHeight = 23.sp, color = Nn.Soft, textAlign = TextAlign.Center)
            MainButton("Coba lagi", Modifier.padding(top = 8.dp), icon = "refresh", busy = busy) { busy = true; scope.launch { try { Supa.retryMain() } finally { busy = false } } }
            LinkText("Masuk dengan akun lain", onClick = onLogin)
        }
    }
}
