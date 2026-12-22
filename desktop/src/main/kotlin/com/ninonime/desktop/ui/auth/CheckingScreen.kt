package com.ninonime.desktop.ui.auth

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn

/** Tampil sebentar sesudah masuk, sampai server menjawab apakah akun ini sudah punya keypass. */
@Composable
fun CheckingScreen() = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(20.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
    Image(Art.logo, "NinoNime", Modifier.height(48.dp))
    CircularProgressIndicator(Modifier.size(26.dp), Nn.Red, 3.dp)
    Text("Memeriksa akunmu…", color = Nn.Mu)
}
