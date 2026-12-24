package com.ninonime.app.ui.screens

import androidx.activity.compose.BackHandler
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AnimeAsk
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.ui.common.WordChips
import com.ninonime.app.ui.komik.RoundBtn
import com.ninonime.app.ui.theme.Nn

/** Isi tab Cari sebelum dipinjam [AnimeFind]; dipasang lagi saat halamannya ditutup. */
private class Lent(val section: ContentCategory, val cat: ContentCategory, val query: String, val type: String, val status: String, val genres: List<String>)
private var lent: Lent? = null

/** Pencarian NinoNime yang dibuka dari halaman komik: kata kuncinya sudah terisi, dan Kembali menuju halaman komik itu lagi. */
@Composable
fun AnimeFind(ask: AnimeAsk, onBack: () -> Unit) {
    val s = SearchStore; val cat = ask.category
    // hanya sekali per kunjungan: kembali dari Info anime tidak menimpa kata kunci yang sudah diubah
    var ready by rememberSaveable { mutableStateOf(false) }
    fun leave() {
        lent?.let { l -> s.section = l.section; s.query[l.cat] = l.query; s.type[l.cat] = l.type; s.status[l.cat] = l.status; s.genres[l.cat] = l.genres }
        lent = null; onBack()
    }
    LaunchedEffect(Unit) {
        if (ready) return@LaunchedEffect
        if (lent == null) lent = Lent(s.section, cat, s.query[cat].orEmpty(), s.type[cat].orEmpty(), s.status[cat].orEmpty(), s.genres[cat].orEmpty())
        s.section = cat; s.type[cat] = ""; s.status[cat] = ""; s.genres[cat] = emptyList(); s.query[cat] = ask.words.first()
        ready = true
    }
    BackHandler(onBack = ::leave)
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            RoundBtn("back", "Kembali", 42.dp, onClick = ::leave)
            Text("Animenya belum ketemu persis. Coba pilih dari hasil ini, atau ganti kata kuncinya.", color = Nn.Soft, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f))
        }
        WordChips(ask.words, s.query[s.section].orEmpty()) { s.query[s.section] = it }
        if (ready) CariScreen()
    }
}
