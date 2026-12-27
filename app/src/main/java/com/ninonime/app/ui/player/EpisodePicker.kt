package com.ninonime.app.ui.player

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SeasonGroup
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.source.EpisodeMerge
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.SeasonChips
import com.ninonime.app.ui.cover.SoftCover
import com.ninonime.app.ui.screens.EpDownloadButton
import com.ninonime.app.ui.screens.epDisplayLabel
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlin.math.abs
import kotlinx.coroutines.launch

/** Tampilan daftar episode di pemutar: true = Detail (gambar, judul, keterangan), false = Nomor. Diingat di HP ini. */
internal object EpisodeView {
    private const val KEY = "player_ep_detail"
    var detail by mutableStateOf(Supa.prefs().getBoolean(KEY, false)); private set
    fun choose(v: Boolean) { detail = v; Supa.prefs().edit().putBoolean(KEY, v).apply() }
}

/** Seri yang lebih panjang dari ini mendapat tombol rentang ("1–30") untuk melompat jauh. */
private const val PAGE = 30

/**
 * Isi tab Episode. [flat] = di bawah pemutar HP: episodenya digeser ke samping; selain itu (panel di samping video, tablet) daftarnya ke bawah di [modifier].
 */
@Composable
internal fun EpisodePicker(a: Anime, codes: List<Int>, groups: List<SeasonGroup>, season: Int, onSeason: (Int) -> Unit, flat: Boolean, modifier: Modifier) {
    WatchHistory.ensure()
    var thumbs by remember(a.id) { mutableStateOf<Map<Int, String>>(emptyMap()) }
    LaunchedEffect(a.id, EpisodeView.detail) {
        if (EpisodeView.detail && thumbs.isEmpty()) runCatching { SourceRegistry.thumbs(a) }.onSuccess { thumbs = it }
    }
    Column(modifier.fillMaxWidth().then(if (flat) Modifier.padding(bottom = 24.dp) else Modifier), Arrangement.spacedBy(10.dp)) {
        SeasonChips(groups, season, onSeason)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(if (EpisodeView.detail) "Tampilan detail" else "Tampilan nomor", fontSize = 12.5.sp, color = Nn.Mu)
            ViewSwitch()
        }
        AnimatedContent(EpisodeView.detail, Modifier.fillMaxWidth().then(if (flat) Modifier else Modifier.weight(1f)), { fadeIn(tween(200, 60)) togetherWith fadeOut(tween(110)) }, label = "epView") { detail ->
            when {
                flat -> EpisodeStrip(a, codes, thumbs, detail)
                detail -> DetailList(a, codes, thumbs)
                else -> LazyVerticalGrid(
                    GridCells.Adaptive(58.dp), Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 24.dp), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                ) { items(codes.size, key = { i -> "${codes[i]}_$i" }) { i -> NumberCell(a, codes[i], Modifier) } }
            }
        }
    }
}

/** Dua pilihan bersebelahan: Detail dan Nomor. */
@Composable
private fun ViewSwitch() {
    val shape = RoundedCornerShape(11.dp)
    Row(Modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(3.dp), Arrangement.spacedBy(2.dp)) {
        for ((icon, label, value) in listOf(Triple("list", "Tampilan detail", true), Triple("grid", "Tampilan nomor", false))) {
            val on = EpisodeView.detail == value
            val bg by animateColorAsState(if (on) Nn.Red else Color.Transparent, tween(180), label = "epSw")
            Box(
                Modifier.size(40.dp, 34.dp).clip(RoundedCornerShape(8.dp)).background(bg).semantics { selected = on }.clickable(role = Role.Tab) { EpisodeView.choose(value) },
                Alignment.Center,
            ) { Icon(NnIcons.get(icon, 2.1f), label, tint = if (on) Color.White else Nn.Mu, modifier = Modifier.size(17.dp)) }
        }
    }
}

/** Episode berjajar ke samping, mulai dari yang sedang diputar; seri panjang punya tombol rentang di atasnya. */
@Composable
private fun EpisodeStrip(a: Anime, codes: List<Int>, thumbs: Map<Int, String>, detail: Boolean) = androidx.compose.runtime.key(a.id, codes.firstOrNull()) {
    val state = rememberLazyListState(codes.indexOf(PlayerHost.episode).coerceAtLeast(0))
    val scope = rememberCoroutineScope()
    val peek = with(LocalDensity.current) { 28.dp.roundToPx() }      // kartu sebelumnya sedikit terlihat
    LaunchedEffect(PlayerHost.episode, codes.size) {
        val i = codes.indexOf(PlayerHost.episode); if (i < 0) return@LaunchedEffect
        if (abs(i - state.firstVisibleItemIndex) > 8) state.scrollToItem(i, -peek) else state.animateScrollToItem(i, -peek)
    }
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (codes.size > PAGE) {
            val pages = remember(codes) { codes.chunked(PAGE) }
            // kartu pertama yang benar-benar terlihat, bukan sisa kartu di tepi kiri
            val at by remember(codes) { derivedStateOf { ((state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > 0) 1 else 0) / PAGE).coerceAtMost(pages.lastIndex) } }
            val chips = rememberLazyListState(at)
            LaunchedEffect(at) { chips.animateScrollToItem(at, -peek) }
            LazyRow(state = chips, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                items(pages.size) { i ->
                    val on = i == at
                    Text(
                        "${EpCode.cell(a.category, pages[i].first())}–${EpCode.cell(a.category, pages[i].last())}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Soft, maxLines = 1,
                        modifier = Modifier.clip(RoundedCornerShape(18.dp)).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, RoundedCornerShape(18.dp))
                            .clickable { scope.launch { state.scrollToItem(i * PAGE) } }.padding(horizontal = 14.dp, vertical = 7.dp),
                    )
                }
            }
        }
        LazyRow(Modifier.fillMaxWidth(), state, horizontalArrangement = Arrangement.spacedBy(if (detail) 10.dp else 8.dp)) {
            items(codes.size, key = { i -> "${codes[i]}_$i" }) { i ->
                if (detail) DetailCard(a, codes[i], thumbs[codes[i]].orEmpty()) else NumberCell(a, codes[i], Modifier.widthIn(min = 56.dp))
            }
        }
    }
}

@Composable
private fun DetailList(a: Anime, codes: List<Int>, thumbs: Map<Int, String>) {
    val state = rememberLazyListState((codes.indexOf(PlayerHost.episode) - 1).coerceAtLeast(0))
    LaunchedEffect(PlayerHost.episode, codes.size) { codes.indexOf(PlayerHost.episode).takeIf { it >= 0 }?.let { state.animateScrollToItem((it - 1).coerceAtLeast(0)) } }
    LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 24.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items(codes.size, key = { i -> "${codes[i]}_$i" }) { i -> DetailRow(a, codes[i], thumbs[codes[i]].orEmpty()) }
    }
}

/** Bahan satu episode, sama untuk kartu (HP) dan baris (tablet). */
private class EpisodeText(val label: String, val title: String?, val offline: Boolean, val note: Pair<String, Color>?)

@Composable
private fun textOf(a: Anime, n: Int, info: EpInfo?): EpisodeText {
    val label = epDisplayLabel(a.category, n, info)
    val title = info?.title.orEmpty().trim().takeIf { it.isNotEmpty() && !it.equals(label, true) && !BARE.matches(it) }
    val offline = Downloads.items.any { it.animeId == a.id && it.episode == n }
    val note = when { n == PlayerHost.episode -> "Sedang diputar" to Nn.RedT; offline -> "Tersimpan offline" to Nn.Ok; WatchHistory.watched(a.id, n) -> "Sudah ditonton" to Nn.Mu; else -> null }
    return EpisodeText(label, title, offline, note)
}

private fun Modifier.episodeBox(on: Boolean, onClick: () -> Unit): Modifier {
    val shape = RoundedCornerShape(14.dp)
    return clip(shape).background(if (on) Nn.Red.copy(alpha = .16f) else Nn.S1).border(1.dp, if (on) Nn.RedT.copy(alpha = .5f) else Nn.Line, shape).clickable(enabled = !on, onClick = onClick)
}

/** Kartu episode yang digeser ke samping: gambar di atas, lalu judul, keterangan, dan tombol unduhnya. Tingginya sama untuk semua. */
@Composable
private fun DetailCard(a: Anime, n: Int, thumb: String) {
    val info = PlayerHost.epInfos[n]
    val t = textOf(a, n, info)
    Column(Modifier.width(196.dp).episodeBox(n == PlayerHost.episode) { PlayerHost.open(a, n) }.padding(8.dp), Arrangement.spacedBy(8.dp)) {
        Thumb(a, n, thumb, info, Modifier.fillMaxWidth().aspectRatio(16f / 9f))
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Texts(t, n, Modifier.weight(1f).padding(start = 2.dp), titleLines = if (t.note != null && t.title != null) 1 else 2)
            EpDownloadButton(a, n, info, size = 40.dp)
        }
    }
}

/** Satu episode sebagai baris: gambar kecil, judul, keterangan (sedang diputar, tersimpan offline, sudah ditonton), dan tombol unduhnya. */
@Composable
private fun DetailRow(a: Anime, n: Int, thumb: String) {
    val info = PlayerHost.epInfos[n]
    Row(Modifier.fillMaxWidth().episodeBox(n == PlayerHost.episode) { PlayerHost.open(a, n) }.padding(8.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Thumb(a, n, thumb, info, Modifier.size(112.dp, 63.dp))
        Texts(textOf(a, n, info), n, Modifier.weight(1f), titleLines = 2)
        EpDownloadButton(a, n, info, size = 34.dp)
    }
}

@Composable
private fun Thumb(a: Anime, n: Int, thumb: String, info: EpInfo?, modifier: Modifier) {
    val on = n == PlayerHost.episode
    Box(modifier.clip(RoundedCornerShape(10.dp)).background(Nn.S2), Alignment.Center) {
        if (thumb.isNotEmpty()) CoverImage(thumb, a.title, Modifier.fillMaxSize())
        else {
            SoftCover(a.cover, Modifier.fillMaxSize())
            Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .45f)))
            if (!on) Text(EpisodeMerge.label(info?.noText.orEmpty(), EpCode.cell(a.category, n)), fontSize = 19.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
        }
        if (on) Box(Modifier.size(30.dp).clip(RoundedCornerShape(15.dp)).background(Nn.Red), Alignment.Center) { Icon(NnIcons.get("play", 2.4f), null, tint = Color.White, modifier = Modifier.size(15.dp)) }
    }
}

@Composable
private fun Texts(t: EpisodeText, n: Int, modifier: Modifier, titleLines: Int) {
    val on = n == PlayerHost.episode
    Column(modifier, Arrangement.spacedBy(3.dp)) {
        Text(t.title ?: t.label, fontSize = 13.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Tx, maxLines = titleLines, overflow = TextOverflow.Ellipsis)
        if (t.title != null) Text(t.label, fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1)
        if (t.note != null) Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            if (t.offline) Icon(NnIcons.get("check", 2.6f), if (on) "Tersimpan offline" else null, tint = Nn.Ok, modifier = Modifier.size(12.dp))
            Text(t.note.first, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, color = t.note.second, maxLines = 1)
        }
    }
}
private val BARE = Regex("^(episode|eps?)\\s*\\d+$", RegexOption.IGNORE_CASE)

/** Kotak nomor; merah = sedang diputar, teks merah = sudah ditonton. */
@Composable
private fun NumberCell(a: Anime, n: Int, modifier: Modifier) {
    val on = n == PlayerHost.episode
    val seen = WatchHistory.watched(a.id, n)
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier.height(44.dp).clip(shape).background(if (on) Nn.Red else Nn.S1)
            .border(1.dp, if (on) Nn.Red else if (seen) Nn.RedT.copy(alpha = .35f) else Nn.Line, shape)
            .clickable(enabled = !on) { PlayerHost.open(a, n) }.padding(horizontal = 6.dp),
        contentAlignment = Alignment.Center,
    ) { Text(EpisodeMerge.label(PlayerHost.epInfos[n]?.noText.orEmpty(), EpCode.cell(a.category, n)), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = if (on) Color.White else if (seen) Nn.RedT else Nn.Tx) }
}
