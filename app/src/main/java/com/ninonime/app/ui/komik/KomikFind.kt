package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.MangaAsk
import com.ninonime.app.ui.common.WordChips
import com.ninonime.app.ui.theme.Nn

/** Pencarian Ninokuu yang dibuka dari halaman anime: kata kuncinya sudah terisi, dan Kembali menuju halaman anime itu lagi. */
@Composable
fun KomikFind(ask: MangaAsk, onBack: () -> Unit, onOpen: (src: String, id: String) -> Unit) {
    // hanya sekali per kunjungan: kembali dari detail komik tidak menimpa kata kunci yang sudah diubah
    // pencarian ini punya keadaan sendiri: tab Pencarian dan sumber di Beranda Ninokuu tidak berubah
    val visit = rememberSaveable { java.util.UUID.randomUUID().toString() }
    val S = remember(visit) { KomikVisits.box(visit) { KomikSearchBox(ask.source(KomikHomeState.src)).apply { q = ask.words.first(); applied = q } } }
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            RoundBtn("back", "Kembali", 42.dp, onClick = onBack)
            Text(
                if (ask.near.isEmpty()) "Komik ini belum ditemukan. Coba kata kunci atau sumber lain." else "Judul yang persis sama tidak ada. Mungkin salah satu dari ini?",
                color = Nn.Soft, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f),
            )
        }
        WordChips(ask.words, S.q) { S.q = it; S.applied = it }
        KomikSearch(S, onOpen = onOpen)
    }
}
