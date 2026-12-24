package com.ninonime.app.ui.komik

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.MangaAsk
import com.ninonime.app.ui.theme.Nn

/** Pencarian Ninokuu yang dibuka dari halaman anime: kata kuncinya sudah terisi, dan Kembali menuju halaman anime itu lagi. */
@Composable
fun KomikFind(ask: MangaAsk, onBack: () -> Unit, onOpen: (src: String, id: String) -> Unit) {
    // hanya sekali per kunjungan: kembali dari detail komik tidak menimpa kata kunci yang sudah diubah
    var ready by rememberSaveable { mutableStateOf(false) }
    // sumber yang dipilihkan di sini hanya untuk pencarian ini; Beranda Ninokuu kembali ke sumber semula
    var home by rememberSaveable { mutableStateOf("") }
    var lent by rememberSaveable { mutableStateOf("") }
    fun search(q: String) { KomikCache.searchQ = q; KomikCache.searchApplied = q }
    fun leave() { if (home.isNotEmpty() && KomikSearchState.src == lent) KomikSearchState.src = home; onBack() }
    LaunchedEffect(Unit) {
        if (ready) return@LaunchedEffect
        val S = KomikSearchState
        S.type = ""; S.status = ""; S.genres.clear(); S.resetDraft()
        val src = ask.source(S.src); if (src != S.src) { home = S.src; lent = src; S.src = src }
        search(ask.words.first())
        ready = true
    }
    BackHandler(onBack = ::leave)
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
            RoundBtn("back", "Kembali", 42.dp, onClick = ::leave)
            Text(
                if (ask.near.isEmpty()) "Komik ini belum ditemukan. Coba kata kunci atau sumber lain." else "Tidak ada judul yang persis sama. Coba pilih dari hasil ini, atau ganti kata kuncinya.",
                color = Nn.Soft, fontSize = 12.5.sp, lineHeight = 17.sp, modifier = Modifier.weight(1f),
            )
        }
        if (ask.words.size > 1) Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
            ask.words.forEach { w ->
                val on = KomikCache.searchQ.trim() == w
                Text(
                    w, color = if (on) Nn.Tx else Nn.Mu, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                    modifier = Modifier.clip(CircleShape).background(if (on) Nn.S2 else Nn.S1).border(1.dp, if (on) Nn.Gold.copy(alpha = .5f) else Nn.Line, CircleShape).clickable { search(w) }.padding(horizontal = 13.dp, vertical = 8.dp),
                )
            }
        }
        if (ready) KomikSearch(onOpen)
    }
}
