package com.ninonime.desktop.ui.search

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.LocalRepository
import com.ninonime.desktop.nav.AppState
import com.ninonime.desktop.theme.NinoColors
import com.ninonime.desktop.ui.browse.PosterGrid
import com.ninonime.desktop.ui.common.EmptyView
import com.ninonime.desktop.ui.common.LoadView
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.rememberLoad
import kotlinx.coroutines.delay

/** Pencarian memakai kolom cari di top bar (state.query). Debounce 250 ms supaya tidak memanggil repository tiap ketukan. */
@Composable
fun SearchScreen(state: AppState) {
    val repo = LocalRepository.current
    val q = state.query.trim()
    val load by rememberLoad(q) { delay(250); repo.search(q) }
    Column(Modifier.fillMaxSize().padding(start = 24.dp, end = 24.dp, top = 8.dp)) {
        SectionTitle(if (q.isEmpty()) "Pencarian" else "Hasil untuk \"$q\"", Modifier.padding(bottom = 12.dp))
        if (q.isEmpty()) EmptyView("Ketik judul di kolom atas", "Tekan Ctrl+K dari mana saja untuk mulai mencari.")
        else LoadView(load, "Tidak ada hasil", "Coba kata kunci atau genre lain.") { PosterGrid(it) { t -> state.open(t.id) } }
    }
}
