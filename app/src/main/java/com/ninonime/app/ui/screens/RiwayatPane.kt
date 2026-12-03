package com.ninonime.app.ui.screens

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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/**
 * Riwayat tontonan. Hapus SINGLE: ikon tong sampah di tiap baris. Hapus MULTI: tekan lama satu baris untuk masuk mode pilih,
 * ketuk baris lain untuk menambah/melepas, lalu "Hapus". Menghapus selalu minta konfirmasi.
 */
@Composable
internal fun RiwayatPane() {
    LaunchedEffect(Unit) { WatchHistory.ensure() }
    val list = WatchHistory.entries
    val open = LocalOpenAnime.current
    var picked by remember { mutableStateOf<Set<Int>>(emptySet()) }
    var selecting by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Set<Int>?>(null) }      // id yang menunggu konfirmasi hapus
    // item yang sudah terhapus tidak boleh tersisa di pilihan
    val live = picked.filter { id -> list.any { it.animeId == id } }.toSet()
    if (selecting && list.isEmpty()) selecting = false

    if (selecting) Row(
        Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text("${live.size} dipilih", fontSize = 14.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
        Chip(if (live.size == list.size) "Lepas semua" else "Pilih semua") { picked = if (live.size == list.size) emptySet() else list.map { it.animeId }.toSet() }
        Chip("Hapus", danger = true, enabled = live.isNotEmpty()) { ask = live }
        Chip("Batal") { selecting = false; picked = emptySet() }
    } else Box(Modifier.height(10.dp))

    if (list.isEmpty()) Column(Modifier.fillMaxWidth().padding(top = 50.dp, start = 28.dp, end = 28.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(NnIcons.get("clock", 1.8f), null, tint = Nn.Mu, modifier = Modifier.size(34.dp))
        Text("Belum ada riwayat tontonan.", color = Nn.Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text("Episode yang kamu tonton akan muncul di sini.", color = Nn.Mu, fontSize = 12.5.sp, textAlign = TextAlign.Center)
    } else LazyColumn(
        modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 130.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        itemsIndexed(list, key = { _, e -> e.animeId }) { i, e ->
            HistoryRow(
                Modifier.animateItem().appear(i), e, selecting, e.animeId in live,
                onClick = { if (selecting) picked = if (e.animeId in live) live - e.animeId else live + e.animeId else open(e.anime, "fav") },
                onLong = { if (!selecting) { selecting = true; picked = setOf(e.animeId) } },
                onDelete = { ask = setOf(e.animeId) },
            )
        }
    }

    ask?.let { ids ->
        AlertDialog(
            onDismissRequest = { ask = null }, containerColor = Nn.S2,
            title = { Text(if (ids.size == 1) "Hapus dari riwayat?" else "Hapus ${ids.size} anime dari riwayat?", style = androidx.compose.material3.MaterialTheme.typography.titleMedium) },
            text = { Text("Riwayat tontonan dan penanda episode yang sudah ditonton untuk ${if (ids.size == 1) "anime ini" else "anime-anime ini"} akan hilang dari HP ini.", color = Nn.Soft, fontSize = 13.sp) },
            dismissButton = { TextButton({ ask = null }) { Text("Batal", color = Nn.Mu) } },
            confirmButton = { TextButton({ WatchHistory.remove(ids); ask = null; selecting = false; picked = emptySet() }) { Text("Hapus", color = Nn.RedT) } },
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

@OptIn(androidx.compose.foundation.ExperimentalFoundationApi::class)
@Composable
private fun HistoryRow(modifier: Modifier, e: WatchEntry, selecting: Boolean, on: Boolean, onClick: () -> Unit, onLong: () -> Unit, onDelete: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    val src = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val bg by androidx.compose.animation.animateColorAsState(if (on) Color(0x29E0242B) else Nn.S1, androidx.compose.animation.core.tween(220), label = "hb")
    val bd by androidx.compose.animation.animateColorAsState(if (on) Nn.Red else Nn.Line, androidx.compose.animation.core.tween(220), label = "hd")
    Row(
        modifier.pressScale(src).fillMaxWidth().clip(shape).background(bg).border(1.dp, bd, shape)
            .combinedClickable(interactionSource = src, indication = null, onClick = onClick, onLongClick = onLong).padding(10.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(64.dp).sharedCover(coverKey(e.animeId, "fav")).aspectRatio(2f / 2.85f).clip(RoundedCornerShape(12.dp)).background(Nn.S2)) {
            CoverImage(e.cover, e.title, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(e.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            val h = ((System.currentTimeMillis() - e.at) / 3_600_000L).coerceAtLeast(0)
            Text("Episode ${e.episode} · ${if (h < 1) "baru saja" else agoText(h) + " lalu"}", fontSize = 12.sp, color = Nn.Mu)
            if (e.durMs > 0) Box(Modifier.fillMaxWidth().height(4.dp).clip(CircleShape).background(Nn.S2)) {
                var go by remember { mutableStateOf(false) }
                LaunchedEffect(Unit) { go = true }
                val pr by androidx.compose.animation.core.animateFloatAsState(if (go) e.progress.coerceAtLeast(.02f) else 0f, androidx.compose.animation.core.tween(700), label = "hp")
                Box(Modifier.fillMaxWidth(pr).height(4.dp).clip(CircleShape).background(Nn.Red))
            }
        }
        if (selecting) Box(
            Modifier.size(24.dp).clip(CircleShape).background(if (on) Nn.Red else Color.Transparent).border(1.5.dp, if (on) Nn.Red else Nn.Mu, CircleShape),
            contentAlignment = Alignment.Center,
        ) { if (on) Icon(NnIcons.get("check", 2.6f), null, tint = Color.White, modifier = Modifier.size(14.dp)) }
        else Box(Modifier.size(38.dp).clip(CircleShape).combinedClickable(onClick = onDelete), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("trash", 2f), "Hapus dari riwayat", tint = Nn.Mu, modifier = Modifier.size(18.dp))
        }
    }
}
