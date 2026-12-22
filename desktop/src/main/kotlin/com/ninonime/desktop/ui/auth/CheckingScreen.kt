package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.material3.Text
import com.ninonime.desktop.theme.Nn

/** Tampil sebentar sesudah masuk, sampai server menjawab apakah akun ini sudah punya keypass. */
@Composable
fun CheckingScreen() = AuthFrame("Membuka akunmu", "") {
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(20.dp), Nn.Red, 2.5.dp)
        Text("Mengambil favorit dan riwayatmu…", color = Nn.Mu)
    }
}
