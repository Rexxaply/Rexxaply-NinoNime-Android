package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn

/** Tab Mode Baca yang isinya menyusul (Koleksi & Riwayat di Tahap 2: sinkron dengan web Ninokuu). */
@Composable
fun KomikSoonPane(title: String, note: String) {
    Column(Modifier.fillMaxSize().statusBarsPadding().padding(horizontal = 20.dp)) {
        KomikHeader(title)
        Text(note, color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 24.dp))
    }
}
