package com.ninonime.app.ui.komik

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GenreArt
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikGenre
import com.ninonime.app.ui.common.GenreChip
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Genre Pilihan di Beranda Ninokuu: dua baris chip yang bisa digeser, sama dengan Beranda NinoNime. Diketuk → Pencarian komik dengan genre
 * itu aktif di sumber [src]. Genre yang tidak dimiliki sumbernya tidak ditampilkan; daftarnya disimpan sehari oleh [KomikApi.filters].
 */
@Composable
internal fun KomikGenreSection(src: String, onSearch: () -> Unit) {
    var have by remember(src) { mutableStateOf<List<KomikGenre>?>(null) }
    LaunchedEffect(src) { runCatching { KomikApi.filters(src).genres }.onSuccess { have = it } }
    val scope = rememberCoroutineScope()
    fun open(label: String) {
        scope.launch {
            val list = have ?: try { KomikApi.filters(src).genres } catch (e: CancellationException) { throw e } catch (e: Exception) { null }
            val g = list?.let { l -> GenreArt.find(l, label) { it.name } }
            if (g == null) { NnToast.show(if (list == null) "Genre belum bisa dibuka. Coba lagi." else "$label tidak ada di ${srcName(src)}."); return@launch }
            // sumber mungkin baru diganti di Beranda: buang dulu filter sumber lama, supaya genre ini tidak ikut terbuang saat Pencarian terbuka
            val s = KomikSearchState
            s.syncSrc(); s.type = ""; s.status = ""; s.genres.clear(); s.genres.add(g.id); s.resetDraft()
            KomikCache.searchQ = ""; KomikCache.searchApplied = ""
            onSearch()
        }
    }
    val shown = remember(have) { have?.let { l -> GenreArt.COMIC.filter { GenreArt.find(l, it) { g -> g.name } != null } }?.ifEmpty { null } ?: GenreArt.COMIC }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        SectionTitle("Genre Pilihan")
        Text("Jelajahi sesuai selera", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        Column(Modifier.edgeToEdge(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                shown.forEachIndexed { i, g -> if (i % 2 == row) GenreChip(g) { open(g) } }
            }
        }
    }
}
