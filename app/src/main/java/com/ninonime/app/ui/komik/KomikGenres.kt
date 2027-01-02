package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GenreArt
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.app.data.komik.KomikGenre
import com.ninonime.app.ui.common.GenreChip
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.CancellationException

/**
 * Halaman satu genre komik, terpisah dari tab Pencarian: dibuka dari chip di Info komik dan Genre Pilihan di Beranda. Punya keadaan sendiri per kunjungan
 * ([KomikVisits]), jadi kembali dari Info komik tetap di hasil dan posisi yang sama, dan filternya tidak pernah terbawa ke tab Pencarian.
 * [name] = tulisan di chipnya; id genrenya dicocokkan dengan daftar tiap sumber, juga saat sumbernya diganti di sini.
 */
@Composable
fun KomikGenreScreen(src: String, name: String, onBack: () -> Unit, onOpen: (src: String, id: String) -> Unit) {
    val visit = rememberSaveable { java.util.UUID.randomUUID().toString() }
    val asType = name.lowercase().takeIf { it in KomikFilters.TYPES }          // chip "Manhwa" dkk. = jenis komik, bukan genre
    val S = remember(visit) { KomikVisits.box(visit) { KomikSearchBox(src).apply { if (asType != null) { type = asType; baseType = asType } } } }
    var note by remember { mutableStateOf<String?>(null) }
    var retry by remember { mutableStateOf(false) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(S.src, tick) {
        note = null
        if (S.genreSrc == S.src) return@LaunchedEffect
        if (asType != null) { S.genreSrc = S.src; return@LaunchedEffect }
        val list = try { KomikApi.filters(S.src).genres } catch (e: CancellationException) { throw e } catch (e: Exception) { retry = true; note = "Genre belum bisa dimuat dari ${srcName(S.src)}."; return@LaunchedEffect }
        val g = GenreArt.find(list, name) { it.name }
        if (g == null) { retry = false; note = "Genre $name tidak ada di ${srcName(S.src)}. Coba sumber lain."; return@LaunchedEffect }
        S.syncSrc(); S.genres.clear(); S.genres.add(g.id); S.baseGenres = listOf(g.id); S.resetDraft(); S.genreSrc = S.src
    }
    Column(Modifier.fillMaxSize().background(Nn.Bg).statusBarsPadding()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            RoundBtn("back", "Kembali", 42.dp, onClick = onBack)
            Column(Modifier.weight(1f)) {
                Text(if (asType != null) "JENIS" else "GENRE", color = Nn.RedT, fontSize = 10.5.sp, fontWeight = FontWeight.ExtraBold, letterSpacing = 1.5.sp)
                Text(name, color = Nn.Tx, fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        if (S.genreSrc == S.src) KomikSearch(S, title = null, onOpen = onOpen)
        else Column(Modifier.padding(horizontal = 20.dp)) {
            SourceSegmented(S.src, Modifier.padding(top = 14.dp)) { S.src = it }
            val n = note
            if (n == null) KomikLoading() else KomikMessage(n, retry = if (retry) ({ tick++ }) else null, mascot = true)
        }
    }
}

/**
 * Genre Pilihan di Beranda Ninokuu: dua baris chip yang bisa digeser, sama dengan Beranda NinoNime. Diketuk → [KomikGenreScreen] di sumber [src].
 * Genre yang tidak dimiliki sumbernya tidak ditampilkan; daftarnya disimpan sehari oleh [KomikApi.filters].
 */
@Composable
internal fun KomikGenreSection(src: String, onGenre: (src: String, name: String) -> Unit) {
    var have by remember(src) { mutableStateOf<List<KomikGenre>?>(null) }
    LaunchedEffect(src) { runCatching { KomikApi.filters(src).genres }.onSuccess { have = it } }
    val shown = remember(have) { have?.let { l -> GenreArt.COMIC.filter { GenreArt.find(l, it) { g -> g.name } != null } }?.ifEmpty { null } ?: GenreArt.COMIC }
    Column(Modifier.fillMaxWidth().padding(top = 26.dp)) {
        SectionTitle("Genre Pilihan")
        Text("Jelajahi sesuai selera", color = Nn.Mu, fontSize = 12.sp, modifier = Modifier.padding(bottom = 12.dp))
        Column(Modifier.edgeToEdge(20.dp).horizontalScroll(rememberScrollState()).padding(horizontal = 20.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            for (row in 0..1) Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                shown.forEachIndexed { i, g -> if (i % 2 == row) GenreChip(g) { onGenre(src, g) } }
            }
        }
    }
}
