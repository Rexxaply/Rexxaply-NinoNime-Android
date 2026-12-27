package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.data.Anime
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay

/**
 * Pencarian cepat khusus Drama (dari ikon Search di Top Bar Hub). Sebelum mengetik: "Pencarian Populer" bernomor dari judul trending
 * ([popular]). Mengetik (minimal 2 huruf, debounce 300 ms): maksimal 8 hasil instan; ketuk → [onOpen] (Detail). "Lihat semua hasil untuk …"
 * → [onAll] (grid Drama hasil cari). Hasil di-cache per kata selama sheet terbuka, dan permintaan lama otomatis dibatalkan saat kata berubah.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DramaSearchSheet(popular: List<Anime>, onDismiss: () -> Unit, onOpen: (Anime) -> Unit, onAll: (String) -> Unit) {
    var q by remember { mutableStateOf("") }
    val term = q.trim()
    val cache = remember { mutableStateMapOf<String, List<Anime>>() }
    var loading by remember { mutableStateOf(false) }
    var failed by remember { mutableStateOf(false) }
    val focus = remember { FocusRequester() }

    LaunchedEffect(Unit) { delay(150); runCatching { focus.requestFocus() } }
    // LaunchedEffect(term) otomatis dibatalkan saat term berubah → debounce + pembatalan permintaan lama
    LaunchedEffect(term) {
        failed = false
        if (term.length < 2 || cache.containsKey(term.lowercase())) { loading = false; return@LaunchedEffect }
        delay(300)
        loading = true
        runCatching { SourceRegistry.dramaSearch(term).take(8) }
            .onSuccess { cache[term.lowercase()] = it }
            .onFailure { failed = true }
        loading = false
    }
    val results = if (term.length >= 2) cache[term.lowercase()] else null

    ModalBottomSheet(
        onDismissRequest = onDismiss, sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Color(0xFF141B27), scrimColor = Color(0x9E03050A), shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        dragHandle = { Box(Modifier.padding(top = 10.dp, bottom = 4.dp).size(width = 40.dp, height = 4.dp).clip(CircleShape).background(Color(0xFF3A3F52))) },
    ) {
        Column(Modifier.fillMaxHeight(0.92f).fillMaxWidth().imePadding().navigationBarsPadding()) {
            SearchField(q, { if (it.length <= 60) q = it }, Modifier.focusRequester(focus)) { if (term.length >= 2) onAll(term) }
            LazyColumn(Modifier.fillMaxSize()) {
                when {
                    term.length < 2 -> {
                        item(key = "pop_h") { Text("Pencarian Populer", fontSize = 15.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, modifier = Modifier.padding(start = 20.dp, top = 14.dp, bottom = 6.dp)) }
                        if (popular.isEmpty()) item(key = "pop_e") { Text("Belum ada yang populer.", fontSize = 13.sp, color = Nn.Mu, modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) }
                        items(popular.size, key = { i -> "pop_${popular[i].id}_$i" }) { i -> ResultRow(popular[i], rank = i + 1) { onOpen(popular[i]) } }
                    }
                    results == null -> item(key = "wait") {
                        Box(Modifier.fillMaxWidth().padding(top = 36.dp), contentAlignment = Alignment.Center) {
                            if (failed) Text("Pencarian belum bisa dimuat. Ubah kata untuk coba lagi.", fontSize = 13.sp, color = Nn.RedT, modifier = Modifier.padding(horizontal = 20.dp))
                            else if (loading) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(24.dp))
                        }
                    }
                    else -> {
                        if (results.isEmpty()) item(key = "none") { Text("Tidak ada drama atau film untuk \"$term\".", fontSize = 13.sp, color = Nn.Mu, modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) }
                        items(results.size, key = { i -> "r_${results[i].id}_$i" }) { idx -> val a = results[idx]; ResultRow(a, rank = null) { onOpen(a) } }
                        item(key = "all") {
                            Row(
                                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 14.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S2)
                                    .clickable { onAll(term) }.padding(horizontal = 16.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text("Lihat semua hasil untuk \"$term\"", fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                                Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Gold, modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SearchField(value: String, onChange: (String) -> Unit, modifier: Modifier, onSearch: () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp).clip(shape).background(Nn.S2).border(1.dp, Nn.Line, shape).padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(NnIcons.get("search", 2.2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
        Box(Modifier.weight(1f)) {
            if (value.isEmpty()) Text("Cari drama atau film", fontSize = 15.sp, color = Nn.Mu)
            BasicTextField(
                value, onChange, modifier = modifier.fillMaxWidth(), singleLine = true,
                textStyle = TextStyle(fontSize = 15.sp, color = Nn.Tx), cursorBrush = SolidColor(Nn.Gold),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search), keyboardActions = KeyboardActions(onSearch = { onSearch() }),
            )
        }
        if (value.isNotEmpty()) Icon(
            NnIcons.get("x", 2.4f), "Hapus", tint = Nn.Mu,
            modifier = Modifier.size(18.dp).clip(CircleShape).clickable { onChange("") },
        )
    }
}

/** Satu baris hasil/populer: [rank] (#1, #2, …) hanya untuk daftar populer; sampul kecil, judul, Film/Series · tahun, ★ skor. */
@Composable
private fun ResultRow(a: Anime, rank: Int?, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(horizontal = 20.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (rank != null) Text("#$rank", fontSize = 14.sp, fontWeight = FontWeight.ExtraBold, color = if (rank <= 3) Nn.RedT else Nn.Mu, modifier = Modifier.width(26.dp))
        Box(Modifier.width(46.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(8.dp)).background(Nn.S2)) { PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(a.title, fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(
                listOfNotNull(if (a.type.equals("Movie", true)) "Film" else "Series", a.year?.toString()).joinToString(" · "),
                fontSize = 12.sp, color = Nn.Mu, maxLines = 1,
            )
        }
        a.score?.takeIf { it > 0 }?.let {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                Icon(NnIcons.get("star", 2f), null, tint = Nn.Gold, modifier = Modifier.size(13.dp))
                Text(String.format(java.util.Locale.US, "%.1f", it), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
            }
        }
    }
}
