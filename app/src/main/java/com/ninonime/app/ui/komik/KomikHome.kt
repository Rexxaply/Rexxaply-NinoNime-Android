package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

private val SORTS = listOf("update" to "Terbaru", "popular" to "Populer")
private val CATS = listOf(
    Triple("manga", "Manga" to "Jepang", "🇯🇵"), Triple("manhwa", "Manhwa" to "Korea", "🇰🇷"),
    Triple("manhua", "Manhua" to "Tiongkok", "🇨🇳"), Triple("", "Semua" to "Cari judul", ""),
)

/**
 * Beranda Mode Baca (mengikuti Ninokuu): Top 10 populer, Jelajah kategori (2×2), Update terbaru
 * (Lihat semua, filter urutan, tata letak grid/daftar, pill sumber, grid 3 kolom).
 */
@Composable
fun KomikHome(onOpen: (src: String, id: String) -> Unit, onSearch: () -> Unit) {
    var src by rememberSaveable { mutableStateOf("komiku") }
    var sort by rememberSaveable { mutableStateOf("update") }
    var showSort by rememberSaveable { mutableStateOf(false) }
    val st = remember { KomikListState() }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    var top by remember { mutableStateOf<List<KomikItem>>(emptyList()) }
    LaunchedEffect(Unit) { top = runCatching { KomikApi.browse("komiku", sort = "popular", limit = 10).items.take(10) }.getOrDefault(emptyList()) }
    fun load() = st.more(scope) { p -> KomikApi.browse(src, sort = sort, page = p) }
    LaunchedEffect(src, sort) { st.reset(); load() }
    KomikGrid(st, onOpen = { onOpen(it.src, it.id) }, onLoad = ::load, gridState = grid, empty = "Belum ada komik dari sumber ini.", list = KomikBrowseState.listLayout) {
        Column {
            KomikHeader()
            if (top.isNotEmpty()) {
                SectionTitle("Top 10 populer", Modifier.padding(top = 20.dp, bottom = 10.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    items(top.size, key = { top[it].src + top[it].id }) { i -> TopCard(i + 1, top[i]) { onOpen(top[i].src, top[i].id) } }
                }
            }
            SectionTitle("Jelajah kategori", Modifier.padding(top = 22.dp, bottom = 10.dp))
            CATS.chunked(2).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    row.forEach { (type, name, flag) ->
                        CategoryCard(name.first, name.second, flag, Modifier.weight(1f)) {
                            KomikBrowseState.pendingType = type; KomikBrowseState.pendingSrc = src; KomikBrowseState.pendingFocus = type.isEmpty(); onSearch()
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(top = 14.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Update terbaru", color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "Lihat semua", color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { KomikBrowseState.pendingSrc = src; KomikBrowseState.pendingType = ""; onSearch() }.padding(horizontal = 6.dp, vertical = 6.dp),
                    )
                    KomikIconBtn("filter", "Urutan", on = showSort) { showSort = !showSort }
                    KomikIconBtn(if (KomikBrowseState.listLayout) "grid" else "list", "Tata letak") { KomikBrowseState.listLayout = !KomikBrowseState.listLayout }
                }
            }
            Spacer(Modifier.height(12.dp))
            SourcePills(src) { src = it }
            if (showSort) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(SORTS, key = { it.first }) { (k, n) -> KomikChip(n, sort == k) { sort = k } } }
            }
            Spacer(Modifier.height(14.dp))
        }
    }
}

@Composable
internal fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, color = Nn.Tx, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, modifier = modifier)
}

@Composable
private fun TopCard(rank: Int, item: KomikItem, onClick: () -> Unit) {
    Box(Modifier.width(132.dp).aspectRatio(0.72f).clip(RoundedCornerShape(16.dp)).background(Nn.S2).clickable(onClick = onClick)) {
        KomikCover(item.cover, item.src, item.title, Modifier.fillMaxWidth().aspectRatio(0.72f))
        Box(Modifier.align(Alignment.BottomStart).fillMaxWidth().background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xE6000000)))).padding(10.dp, 26.dp, 10.dp, 10.dp)) {
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("$rank", color = Nn.Gold, fontSize = 30.sp, fontWeight = FontWeight.ExtraBold)
                Text(item.title, color = Color.White, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
            }
        }
    }
}

@Composable
private fun CategoryCard(title: String, sub: String, flag: String, modifier: Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(Modifier.size(38.dp).clip(RoundedCornerShape(11.dp)).background(Nn.S2), contentAlignment = Alignment.Center) {
            if (flag.isNotEmpty()) Text(flag, fontSize = 20.sp) else Icon(NnIcons.get("search", 2f), null, tint = Nn.Gold, modifier = Modifier.size(18.dp))
        }
        Column {
            Text(title, color = Nn.Tx, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            Text(sub, color = Nn.Mu, fontSize = 11.sp, maxLines = 1)
        }
    }
}
