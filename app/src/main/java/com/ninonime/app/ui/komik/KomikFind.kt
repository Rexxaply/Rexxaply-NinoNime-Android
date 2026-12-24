package com.ninonime.app.ui.komik

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.background
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn

/** Pencarian Ninokuu yang dibuka dari halaman anime: judulnya sudah terisi, dan Kembali menuju halaman anime itu lagi. */
@Composable
fun KomikFind(title: String, onBack: () -> Unit, onOpen: (src: String, id: String) -> Unit) {
    // hanya sekali per kunjungan: kembali dari detail komik tidak menimpa kata kunci yang sudah diubah
    var ready by rememberSaveable(title) { mutableStateOf(false) }
    LaunchedEffect(title) {
        if (ready) return@LaunchedEffect
        val q = com.ninonime.app.data.komik.KomikBackup.titleQ(title).ifBlank { title }
        KomikSearchState.type = ""; KomikSearchState.status = ""; KomikSearchState.genres.clear(); KomikSearchState.resetDraft()
        KomikCache.searchQ = q; KomikCache.searchApplied = q
        ready = true
    }
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            RoundBtn("back", "Kembali", 42.dp, onClick = onBack)
            Text("Tidak ada judul yang persis sama. Coba pilih dari hasil ini, atau ganti sumbernya.", color = Nn.Soft, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        }
        if (ready) KomikSearch(onOpen)
    }
}
