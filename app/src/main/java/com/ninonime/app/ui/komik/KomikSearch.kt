package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KOMIK_SOURCES
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay

private val TYPES = listOf("" to "Semua", "manga" to "Manga", "manhwa" to "Manhwa", "manhua" to "Manhua")
private val STATUSES = listOf("" to "Semua status", "ongoing" to "Berjalan", "completed" to "Tamat")

/** Pencarian (mengikuti Ninokuu): kolom cari + tombol filter, pill sumber, chip tipe + tata letak, "Terbaru di …", grid. */
@Composable
fun KomikSearch(onOpen: (src: String, id: String) -> Unit) {
    var q by rememberSaveable { mutableStateOf("") }
    var applied by rememberSaveable { mutableStateOf("") }
    var src by rememberSaveable { mutableStateOf("komiku") }
    var type by rememberSaveable { mutableStateOf("") }
    var status by rememberSaveable { mutableStateOf("") }
    var showStatus by rememberSaveable { mutableStateOf(false) }
    val st = remember { KomikListState() }
    val grid = rememberLazyGridState()
    val scope = rememberCoroutineScope()
    val focus = LocalFocusManager.current
    val fr = remember { FocusRequester() }
    // datang dari Beranda ("Jelajah kategori" / "Lihat semua"): terapkan sekali
    LaunchedEffect(KomikBrowseState.pendingType, KomikBrowseState.pendingSrc) {
        KomikBrowseState.pendingType?.let { type = it; KomikBrowseState.pendingType = null }
        KomikBrowseState.pendingSrc?.let { src = it; KomikBrowseState.pendingSrc = null }
        if (KomikBrowseState.pendingFocus) { KomikBrowseState.pendingFocus = false; delay(150); runCatching { fr.requestFocus() } }
    }
    LaunchedEffect(q) { if (q != applied) { delay(500); applied = q } }
    fun load() = st.more(scope) { p -> KomikApi.browse(src, q = applied.trim(), type = type, status = status, page = p) }
    LaunchedEffect(applied, src, type, status) { st.reset(); load() }
    val srcName = KOMIK_SOURCES.firstOrNull { it.id == src }?.name.orEmpty()
    KomikGrid(st, onOpen = { onOpen(it.src, it.id) }, onLoad = ::load, gridState = grid, empty = "Komik tidak ditemukan.", list = KomikBrowseState.listLayout) {
        Column {
            Text("Pencarian", color = Nn.Tx, fontSize = 24.sp, fontWeight = androidx.compose.ui.text.font.FontWeight.ExtraBold, modifier = Modifier.padding(top = 14.dp))
            Spacer(Modifier.height(14.dp))
            val shape = RoundedCornerShape(14.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Row(
                    Modifier.weight(1f).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                    BasicTextField(
                        q, { q = it }, singleLine = true, textStyle = TextStyle(color = Nn.Tx, fontSize = 15.sp), cursorBrush = SolidColor(Nn.Gold),
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { applied = q; focus.clearFocus() }),
                        modifier = Modifier.fillMaxWidth().focusRequester(fr),
                        decorationBox = { inner -> Box { if (q.isEmpty()) Text("Cari judul manga, manhwa, manhua", color = Nn.Mu, fontSize = 14.sp, maxLines = 1); inner() } },
                    )
                }
                Box(
                    Modifier.size(48.dp).clip(shape).background(if (showStatus || status.isNotEmpty()) androidx.compose.ui.graphics.Color(0x29E0242B) else Nn.S1).border(1.dp, Nn.Line, shape)
                        .clickable { showStatus = !showStatus },
                    contentAlignment = Alignment.Center,
                ) { Icon(NnIcons.get("filter", 2f), "Filter", tint = Nn.Tx, modifier = Modifier.size(19.dp)) }
            }
            Spacer(Modifier.height(12.dp))
            SourcePills(src) { src = it }
            if (showStatus) {
                Spacer(Modifier.height(8.dp))
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(STATUSES, key = { it.first }) { (k, n) -> KomikChip(n, status == k) { status = k } } }
            }
            Spacer(Modifier.height(10.dp))
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                LazyRow(Modifier.weight(1f), horizontalArrangement = Arrangement.spacedBy(8.dp)) { items(TYPES, key = { it.first }) { (k, n) -> KomikChip(n, type == k) { type = k } } }
                KomikIconBtn(if (KomikBrowseState.listLayout) "grid" else "list", "Tata letak") { KomikBrowseState.listLayout = !KomikBrowseState.listLayout }
            }
            Text(
                if (applied.isBlank()) "Terbaru di $srcName" else "Hasil di $srcName", color = Nn.Mu, fontSize = 12.sp,
                modifier = Modifier.padding(top = 12.dp, bottom = 10.dp),
            )
        }
    }
}
