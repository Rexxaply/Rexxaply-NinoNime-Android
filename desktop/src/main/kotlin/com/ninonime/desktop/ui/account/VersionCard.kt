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
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.BuildConfig
import com.ninonime.desktop.platform.Crash
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.update.Updates

/** Versi yang terpasang, dan tombol untuk memeriksa versi baru tanpa menunggu pop-up. */
@Composable
fun VersionCard() {
    val next = Updates.found
    var log by remember { mutableStateOf(Crash.text()) }
    val clip = LocalClipboardManager.current
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
    Row(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(start = 18.dp, end = 10.dp, top = 12.dp, bottom = 12.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text("NinoNime PC ${BuildConfig.VERSION_NAME}", fontSize = 16.sp, fontWeight = FontWeight.Bold)
            Text(if (next != null) "Versi ${next.version} sudah siap" else "Versi baru diperiksa otomatis", fontSize = 13.5.sp, color = if (next != null) Nn.Gold else Nn.Mu)
        }
        if (Updates.available) LinkText(if (next != null) "Perbarui" else if (Updates.checking) "Memeriksa…" else "Periksa pembaruan", icon = "refresh", enabled = !Updates.checking) { Updates.checkNow() }
    }
    if (log.isNotEmpty()) LinkText("Salin catatan galat terakhir", icon = "copy") { clip.setText(AnnotatedString(log)); Crash.clear(); log = ""; Toasts.show("Catatan galat disalin. Tempel di chat untuk dilaporkan.") }
    }
}
