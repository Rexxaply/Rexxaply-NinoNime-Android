package com.ninonime.app.ui.screens

import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.watchCover
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton

import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.agoText
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Riwayat tontonan. Hapus SINGLE: ikon tong sampah di tiap baris. Hapus MULTI: tekan lama satu baris untuk masuk mode pilih,
 * ketuk baris lain untuk menambah/melepas, lalu "Hapus". Menghapus selalu minta konfirmasi.
 */
@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
internal fun RiwayatPane(state: androidx.compose.foundation.lazy.LazyListState, topPad: androidx.compose.ui.unit.Dp) {
    LaunchedEffect(Unit) { WatchHistory.ensure() }
    val list = WatchHistory.shown
    val open = LocalOpenAnime.current
    var picked by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selecting by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Set<Int>?>(null) }      // id yang menunggu konfirmasi hapus
    // item yang sudah terhapus tidak boleh tersisa di pilihan
    val live = picked.filter { id -> list.any { it.animeId == id } }.toSet()
    if (selecting && list.isEmpty()) selecting = false

    val q = FavStore.qR
    val shown = if (q.isBlank()) list else list.filter { it.title.contains(q.trim(), ignoreCase = true) }
    val last = if (q.isBlank()) shown.firstOrNull() else null
    val rest = if (last != null) shown.drop(1) else shown

    if (list.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = topPad + 50.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(NnIcons.get("clock", 1.8f), null, tint = Nn.Mu, modifier = Modifier.size(34.dp))
        Text("Belum ada riwayat tontonan.", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text("Episode yang kamu tonton muncul di sini.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center)
    } else {
    LazyColumn(
        state = state, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = topPad + 4.dp, bottom = 130.dp),
    ) {
        if (selecting) item(key = "sel") {
            Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("${live.size} dipilih", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Chip(if (live.size == list.size) "Lepas semua" else "Pilih semua") { picked = if (live.size == list.size) emptySet() else list.map { it.animeId }.toSet() }
        Chip("Hapus", danger = true, enabled = live.isNotEmpty()) { ask = live }
        Chip("Batal") { selecting = false; picked = emptySet() }
            }

        }
        if (last != null) {
            item(key = "h1") { Text("Terakhir ditonton", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.padding(top = 22.dp, bottom = 14.dp)) }
            item(key = "last") {
                LastCard(
                    Modifier.animateItem(), last, selecting, last.animeId in live,
                    onClick = { if (selecting) picked = if (last.animeId in live) live - last.animeId else live + last.animeId else open(last.anime, "fav") },
                    onLong = { if (!selecting) { selecting = true; picked = setOf(last.animeId) } },
                    onDelete = { ask = setOf(last.animeId) },
                )
            }
            item(key = "sep") { Box(Modifier.padding(top = 18.dp).fillMaxWidth().height(1.dp).background(Nn.Line)) }
        }
        item(key = "h2") {
            Row(Modifier.fillMaxWidth().padding(top = 22.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(if (q.isBlank()) "Tontonan sebelumnya" else "Hasil pencarian", fontSize = 21.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
                Text("${rest.size} judul", fontSize = 13.sp, color = Nn.Mu)
                if (q.isBlank()) Text(
                    "Bersihkan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = Nn.RedT,
                    modifier = Modifier.padding(start = 16.dp).clip(RoundedCornerShape(6.dp)).combinedClickable(onClick = { ask = list.map { it.animeId }.toSet() }),
                )
            }
        }
        if (shown.isEmpty()) item(key = "none") { Text("Tidak ada yang cocok.", color = Nn.Mu, fontSize = 13.sp, modifier = Modifier.padding(top = 20.dp)) }
        itemsIndexed(rest.distinctBy { it.animeId }, key = { _, e -> e.animeId }) { i, e ->
            Column(Modifier.animateItem()) {
                if (i > 0) Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
                HistoryRow(
                    Modifier.appear(i), e, selecting, e.animeId in live,
                    onClick = { if (selecting) picked = if (e.animeId in live) live - e.animeId else live + e.animeId else open(e.anime, "fav") },
                    onLong = { if (!selecting) { selecting = true; picked = setOf(e.animeId) } },
                    onDelete = { ask = setOf(e.animeId) },
                )
            }
        }
    }
    }

    ask?.let { ids ->
        NnAlert(
        danger = true,
            onDismissRequest = { ask = null }, containerColor = Nn.S2,
            title = { Text(if (ids.size == 1) "Hapus dari riwayat?" else if (ids.size == list.size) "Bersihkan semua riwayat?" else "Hapus ${ids.size} anime dari riwayat?", style = androidx.compose.material3.MaterialTheme.typography.titleMedium) },
            text = { Text("Riwayat tontonan dan penanda episode yang sudah ditonton untuk ${if (ids.size == 1) "anime ini" else "anime-anime ini"} akan hilang dari HP ini.", color = Nn.Soft, fontSize = 13.sp) },
            dismissButton = { NnTextButton({ ask = null }) { Text("Batal") } },
            confirmButton = { NnTextButton({ WatchHistory.remove(ids); ask = null; selecting = false; picked = emptySet() }) { Text("Hapus") } },
        )
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun Chip(text: String, danger: Boolean = false, enabled: Boolean = true, onClick: () -> Unit) {
    Text(
        text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (!enabled) Nn.Mu.copy(alpha = .5f) else if (danger) Nn.RedT else Nn.Soft,
        modifier = Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, if (danger && enabled) Nn.RedT.copy(alpha = .5f) else Nn.Line, CircleShape)
            .combinedClickable(enabled = enabled, onClick = onClick).padding(horizontal = 12.dp, vertical = 7.dp),
    )
}

private fun ago(e: WatchEntry): String {
    val h = ((System.currentTimeMillis() - e.at) / 3_600_000L).coerceAtLeast(0)
    return if (h < 1) "baru saja" else agoText(h) + " lalu"
}

@Composable
internal fun HistorySearch(q: String, hint: String = "Cari di riwayat", onChange: (String) -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val focused by src.collectIsFocusedAsState()
    com.ninonime.app.ui.common.ReleaseFocusWithKeyboard(focused)
    androidx.compose.foundation.text.BasicTextField(
        value = q, onValueChange = onChange, singleLine = true,
        textStyle = androidx.compose.ui.text.TextStyle(fontSize = 15.sp, color = Nn.Tx),
        cursorBrush = androidx.compose.ui.graphics.SolidColor(Nn.Red), interactionSource = src,
        decorationBox = { inner ->
            Row(
                Modifier.fillMaxWidth().height(52.dp).clip(RoundedCornerShape(26.dp)).background(Nn.S1).border(1.dp, if (focused) Nn.Red.copy(alpha = .55f) else Nn.Line, RoundedCornerShape(26.dp)).padding(horizontal = 18.dp),
                verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Icon(NnIcons.get("search", 2f), null, tint = Nn.Mu, modifier = Modifier.size(20.dp))
                Box(Modifier.weight(1f), contentAlignment = Alignment.CenterStart) { if (q.isEmpty()) Text(hint, color = if (focused) Nn.Mu.copy(alpha = .45f) else Nn.Mu, fontSize = 15.sp, modifier = Modifier.padding(start = 2.dp)); inner() }
            }
        },
    )
}

@Composable
private fun Progress(e: WatchEntry) {
    if (e.durMs <= 0) return
    Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Nn.S2)) {
        var go by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) { go = true }
        val pr by androidx.compose.animation.core.animateFloatAsState(if (go) e.progress.coerceAtLeast(.02f) else 0f, androidx.compose.animation.core.tween(700), label = "hp")
        Box(Modifier.fillMaxWidth(pr).height(4.dp).clip(CircleShape).background(Nn.Red))
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun PlayPill(text: String, big: Boolean, onClick: () -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(Nn.Red).combinedClickable(onClick = onClick)
            .padding(horizontal = if (big) 22.dp else 16.dp, vertical = if (big) 12.dp else 9.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Icon(NnIcons.get("play", 2f), null, tint = Color.White, modifier = Modifier.size(if (big) 18.dp else 15.dp))
        Text(text, color = Color.White, fontWeight = FontWeight.Bold, fontSize = if (big) 16.sp else 14.sp)
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun MoreMenu(onDelete: () -> Unit) {
    var open by remember { mutableStateOf(false) }
    Box {
        Box(Modifier.size(40.dp).clip(CircleShape).combinedClickable(onClick = { open = true }), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("dots", 2f), "Menu", tint = Nn.Soft, modifier = Modifier.size(22.dp))
        }
        com.ninonime.app.ui.common.NnMenu(open, { open = false }) {
            com.ninonime.app.ui.common.NnMenuItem("Hapus dari riwayat", { open = false; onDelete() }, icon = "trash", danger = true)
        }
    }
}

@Composable
private fun Pick(on: Boolean) = Box(
    Modifier.size(24.dp).clip(CircleShape).background(if (on) Nn.Red else Color.Transparent).border(1.5.dp, if (on) Nn.Red else Nn.Mu, CircleShape),
    contentAlignment = Alignment.Center,
) { if (on) Icon(NnIcons.get("check", 2.6f), null, tint = Color.White, modifier = Modifier.size(14.dp)) }

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun LastCard(modifier: Modifier, e: WatchEntry, selecting: Boolean, on: Boolean, onClick: () -> Unit, onLong: () -> Unit, onDelete: () -> Unit) {
    Row(
        modifier.fillMaxWidth().combinedClickable(onClick = onClick, onLongClick = onLong),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Box(Modifier.width(112.dp).sharedCover(coverKey(e.animeId, "fav")).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            PosterImage(watchCover(e), e.title, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                Text(e.title, fontSize = 18.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis, lineHeight = 24.sp, modifier = Modifier.weight(1f))
                if (selecting) Pick(on) else MoreMenu(onDelete)
            }
            Text("${e.category.name.lowercase().replaceFirstChar { it.uppercase() }} · ${ago(e)}", fontSize = 13.sp, color = Nn.Mu)
            Text(com.ninonime.app.data.EpCode.eps(e.category, e.episode), fontSize = 15.sp, fontWeight = FontWeight.Bold)
            Progress(e)
            if (!selecting) Box(Modifier.padding(top = 6.dp)) { PlayPill("Lanjut nonton", true, onClick) }
        }
    }
}

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(modifier: Modifier, e: WatchEntry, selecting: Boolean, on: Boolean, onClick: () -> Unit, onLong: () -> Unit, onDelete: () -> Unit) {
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bg by androidx.compose.animation.animateColorAsState(if (on) Color(0x29E0242B) else Color.Transparent, androidx.compose.animation.core.tween(220), label = "hb")
    Row(
        modifier.pressScale(src).fillMaxWidth().background(bg)
            .combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLong).padding(vertical = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(70.dp).sharedCover(coverKey(e.animeId, "fav")).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(10.dp)).background(Nn.S2)) {
            PosterImage(watchCover(e), e.title, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Text(e.title, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${e.category.name.lowercase().replaceFirstChar { it.uppercase() }} · ${ago(e)}", fontSize = 13.sp, color = Nn.Mu, maxLines = 1)
            Text(com.ninonime.app.data.EpCode.eps(e.category, e.episode), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Progress(e)
        }
        if (selecting) Pick(on) else {
            PlayPill("Lanjut", false, onClick)
            MoreMenu(onDelete)
        }
    }
}
