package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeApi
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.NnButton
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.delay

/** Ingatan layar Cari: pilihan section, serta kata & jenis TERPISAH per section (Anime dan Donghua tidak saling mengubah). */
internal object SearchStore {
    var section by mutableStateOf(ContentCategory.ANIME)
    val query = mutableStateMapOf<ContentCategory, String>()
    val type = mutableStateMapOf<ContentCategory, String>()
}

/** Pilihan jenis per section. Pasangan = (nilai ke API, label). Donghua memakai jenis yang ada di katalognya. */
private fun typesOf(c: ContentCategory) =
    if (c == ContentCategory.ANIME) listOf("" to "Semua", "TV" to "TV", "Movie" to "Movie", "OVA" to "OVA", "ONA" to "ONA", "Special" to "Special")
    else listOf("" to "Semua", "TV" to "TV", "Movie" to "Movie", "ONA" to "ONA")

private class SearchKey(val cat: ContentCategory, val q: String, val type: String) {
    override fun equals(other: Any?) = other is SearchKey && other.cat == cat && other.q == q && other.type == type
    override fun hashCode() = (cat.hashCode() * 31 + q.hashCode()) * 31 + type.hashCode()
}

/**
 * Pencarian dipisah per section (Anime | Donghua): tiap section punya kata, filter jenis, dan hasil sendiri.
 * Kata kosong = daftar terpopuler section itu. Ada loading, kosong, dan "Coba lagi" bila galat; halaman berikutnya dimuat otomatis di ujung daftar.
 */
@Composable
fun CariScreen() {
    val cat = SearchStore.section
    val query = SearchStore.query[cat].orEmpty()
    val type = SearchStore.type[cat].orEmpty()
    // kata dipakai mencari setelah jeda mengetik; ganti section/jenis langsung berlaku
    var applied by remember(cat) { mutableStateOf(query.trim()) }
    LaunchedEffect(query, cat) { if (query.trim() != applied) { delay(400); applied = query.trim() } }
    val key = SearchKey(cat, applied, type)

    var items by remember(key) { mutableStateOf<List<Anime>?>(null) }
    var page by remember(key) { mutableIntStateOf(1) }
    var hasNext by remember(key) { mutableStateOf(false) }
    var failed by remember(key) { mutableStateOf(false) }
    var more by remember(key) { mutableStateOf(false) }
    var reload by remember { mutableIntStateOf(0) }
    LaunchedEffect(key, reload) {
        failed = false
        runCatching { AnimeApi.searchIn(cat, applied, type, 1) }
            .onSuccess { items = it.items; hasNext = it.next; page = 1 }
            .onFailure { failed = true }
    }
    val open = LocalOpenAnime.current

    Column(Modifier.fillMaxSize().statusBarsPadding()) {
        Column(Modifier.padding(horizontal = 20.dp).padding(top = 18.dp)) {
            Text("Cari", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 28.sp, lineHeight = 32.sp))
            Row(
                Modifier.fillMaxWidth().padding(top = 12.dp).clip(RoundedCornerShape(16.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(16.dp)).padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for ((c, label) in listOf(ContentCategory.ANIME to "Anime", ContentCategory.DONGHUA to "Donghua")) {
                    val on = cat == c
                    Text(
                        label, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Mu, textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Nn.Red else Color.Transparent)
                            .clickable { SearchStore.section = c }.padding(vertical = 9.dp),
                    )
                }
            }
            NnField(
                "", query, { if (it.length <= 60) SearchStore.query[cat] = it }, Modifier.padding(top = 10.dp),
                placeholder = if (cat == ContentCategory.ANIME) "Cari judul anime" else "Cari judul donghua", leading = "search",
                keyboard = KeyboardOptions(imeAction = ImeAction.Search),
            )
            Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 8.dp).horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for ((v, label) in typesOf(cat)) {
                    val on = type == v
                    Text(
                        label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else Nn.Mu,
                        modifier = Modifier.clip(CircleShape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, CircleShape)
                            .clickable { SearchStore.type[cat] = v }.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
        val l = items
        when {
            failed && l == null -> Column(Modifier.fillMaxWidth().padding(28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Pencarian belum bisa dimuat.", color = Nn.RedT, fontSize = 13.sp, textAlign = TextAlign.Center)
                NnButton("Coba lagi", { reload++ }, primary = false)
            }
            l == null -> Box(Modifier.fillMaxWidth().padding(top = 50.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp))
            }
            l.isEmpty() -> Text(
                if (applied.isEmpty()) "Belum ada ${cat.label()} untuk jenis ini." else "Tidak ada ${cat.label()} untuk \"$applied\"" + if (type.isNotEmpty()) " ($type)." else ".",
                color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp),
            )
            else -> LazyColumn(
                Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 130.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (applied.isEmpty()) item(key = "pop") { Text("Terpopuler", fontSize = 12.sp, color = Nn.Mu, modifier = Modifier.padding(start = 4.dp)) }
                items(l, key = { it.id }) { a -> CatCard(a, Modifier, from = "cari") { open(a, "cari") } }
                if (hasNext) item(key = "more") {
                    // ujung daftar terlihat → muat halaman berikutnya; bila gagal, tombol "Coba lagi"
                    LaunchedEffect(l.size, more) {
                        if (!more) {
                            more = true
                            runCatching { AnimeApi.searchIn(cat, applied, type, page + 1) }
                                .onSuccess { r -> items = l + r.items.filter { n -> l.none { it.id == n.id } }; hasNext = r.next; page++; more = false }
                                .onFailure { failed = true }
                        }
                    }
                    Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                        if (failed) NnButton("Coba lagi", { failed = false; more = false }, primary = false)
                        else CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(22.dp))
                    }
                }
            }
        }
    }
}

private fun ContentCategory.label() = if (this == ContentCategory.ANIME) "anime" else "donghua"
