package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Supa
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.statusName
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.SharpCovers
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/** Kata yang terakhir dicari, terpisah per tab (nama section, atau "komik" untuk Ninokuu) dan hanya di HP ini. Dicatat saat hasilnya dibuka atau tombol cari di keyboard ditekan. */
internal object SearchRecent {
    private const val MAX = 8
    private val lists = mutableStateMapOf<String, List<String>>()
    private fun key(c: String) = "cari_terakhir_$c"
    fun of(c: String): List<String> = lists[c] ?: Supa.prefs().getString(key(c), null).orEmpty().split('\n').filter { it.isNotBlank() }
    private fun keep(c: String, l: List<String>) { lists[c] = l; Supa.prefs().edit().putString(key(c), l.joinToString("\n")).apply() }
    fun add(c: String, q: String) {
        val t = q.trim().replace('\n', ' '); if (t.length < 2) return
        // "sora" lalu "sora no oto": yang lebih pendek cuma ketikan di tengah jalan
        keep(c, (listOf(t) + of(c).filterNot { t.startsWith(it, true) }).take(MAX))
    }
    fun clear(c: String) = keep(c, emptyList())
}

/** "TV · 2009 · 13 eps"; yang tidak diketahui dilewati. */
internal fun factsOf(a: Anime, eps: Boolean = true): String = listOfNotNull(
    a.type.ifEmpty { null }?.let { if (it.equals("Movie", true)) "Film" else it }, a.year?.takeIf { it > 0 }?.toString(), a.eps?.takeIf { eps && it > 1 }?.let { "$it eps" },
).joinToString(" · ")

/** Pilihan Anime, Donghua, Drama di sebelah judul halaman. */
@Composable
internal fun SectionPills(items: List<Pair<String, String>>, on: String, onPick: (String) -> Unit) =
    Box(Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).padding(4.dp)) {
        MorphChips(items, on, plain = true, idleFg = Nn.Soft, padH = 13.dp, padV = 7.dp, gap = 0.dp, fontSize = 13.sp, onSel = onPick)
    }

/** Tombol saringan di sebelah kolom cari; angkanya = banyaknya saringan yang sedang dipakai. */
@Composable
internal fun FilterButton(count: Int, onClick: () -> Unit) = Box(Modifier.size(52.dp)) {
    val shape = RoundedCornerShape(16.dp)
    Box(Modifier.fillMaxSize().clip(shape).background(if (count > 0) Nn.Red.copy(alpha = .16f) else Nn.S1).border(1.dp, if (count > 0) Nn.RedT.copy(alpha = .5f) else Nn.Line, shape).clickable(onClick = onClick), Alignment.Center) {
        Icon(NnIcons.get("filter", 2f), if (count > 0) "Saringan, $count dipakai" else "Saringan", Modifier.size(21.dp), if (count > 0) Nn.RedT else Nn.Tx)
    }
    if (count > 0) Box(Modifier.align(Alignment.TopEnd).padding(5.dp).size(16.dp).clip(CircleShape).background(Nn.Red), Alignment.Center) {
        Text("$count", fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.ExtraBold, color = Color.White)
    }
}

/**
 * Baris saringan: selama ada yang dipakai ([active]), tombol Reset diam di kiri dan tidak ikut tergulir,
 * jadi semua saringan bisa dilepas sekali tekan tanpa membuka lembar Filter.
 */
@Composable
internal fun FilterStrip(active: Boolean, onReset: () -> Unit, modifier: Modifier = Modifier, content: @Composable RowScope.() -> Unit) = Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
    AnimatedVisibility(
        active, enter = fadeIn(tween(300)) + expandHorizontally(tween(380, easing = FastOutSlowInEasing)), exit = fadeOut(tween(200)) + shrinkHorizontally(tween(380, easing = FastOutSlowInEasing)),
    ) {
        Row(
            Modifier.padding(start = 20.dp).height(36.dp).clip(CircleShape).background(Nn.Red.copy(alpha = .16f)).border(1.dp, Nn.RedT.copy(alpha = .5f), CircleShape).clickable(onClick = onReset).padding(start = 11.dp, end = 14.dp),
            Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
        ) {
            Icon(NnIcons.get("undo", 2.2f), null, Modifier.size(15.dp), Nn.RedT)
            Text("Reset", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.RedT, maxLines = 1, softWrap = false)
        }
    }
    val start by animateDpAsState(if (active) 10.dp else 20.dp, tween(380, easing = FastOutSlowInEasing), label = "awalChip")
    val scroll = rememberScrollState()
    LaunchedEffect(active) { if (!active) scroll.animateScrollTo(0, tween(420, easing = FastOutSlowInEasing)) }      // sudah direset: kembali ke "Semua"
    ChipStrip(Modifier.weight(1f), start, scroll, content)
}

/** Saringan dari lembar Filter yang sedang dipakai; ditekan = dilepas satu itu saja. */
@Composable
internal fun UsedChip(label: String, onClear: () -> Unit) = Row(
    Modifier.clip(CircleShape).background(Nn.Red).border(1.dp, Nn.Red, CircleShape).clickable(onClick = onClear).padding(start = 14.dp, end = 11.dp, top = 7.dp, bottom = 7.dp),
    Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
) {
    Text(label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false, color = Color.White)
    Icon(NnIcons.get("x", 2.2f), "Lepas saringan $label", Modifier.size(14.dp), Color.White)
}

/** Baris chip; ujungnya memudar, jadi chip yang belum terlihat tidak tampak terpotong. */
@Composable
private fun ChipStrip(modifier: Modifier, start: Dp, scroll: ScrollState, content: @Composable RowScope.() -> Unit) = Box(
    modifier.graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }.drawWithContent {
        drawContent()
        drawRect(Brush.horizontalGradient(0f to Color.Transparent, .03f to Color.Black, .93f to Color.Black, 1f to Color.Transparent), blendMode = BlendMode.DstIn)
    },
) { Row(Modifier.horizontalScroll(scroll).padding(start = start, end = 20.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically, content) }

/** Kepala daftar: banyaknya hasil (atau nama urutannya saat belum mencari), dan tombol ganti tampilan. */
@Composable
internal fun ResultHead(title: String, sub: String, grid: Boolean, onGrid: () -> Unit) = Row(Modifier.fillMaxWidth().padding(top = 2.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text(title, fontSize = 17.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (sub.isNotEmpty()) Text(sub, fontSize = 12.sp, lineHeight = 16.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
    Row(Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).padding(3.dp)) {
        for (g in listOf(true, false)) Box(
            Modifier.size(38.dp, 32.dp).clip(CircleShape).background(if (g == grid) Color(0xFF2A3346) else Color.Transparent).clickable { if (g != grid) onGrid() }, Alignment.Center,
        ) { Icon(NnIcons.get(if (g) "grid" else "list", 2f), if (g) "Tampilan grid" else "Tampilan daftar", Modifier.size(17.dp), if (g == grid) Nn.Tx else Nn.Mu) }
    }
}

/** Kata yang terakhir dicari, tampil selama kolomnya kosong. */
@Composable
internal fun RecentRow(list: List<String>, onPick: (String) -> Unit, onClear: () -> Unit) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(9.dp)) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("Terakhir dicari", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
        Text("Hapus", fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, modifier = Modifier.clip(CircleShape).clickable(onClick = onClear).padding(horizontal = 8.dp, vertical = 5.dp))
    }
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), Arrangement.spacedBy(8.dp)) {
        list.forEach { q ->
            Row(Modifier.clip(CircleShape).background(Nn.S1).border(1.dp, Nn.Line, CircleShape).clickable { onPick(q) }.padding(start = 11.dp, end = 14.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(7.dp), Alignment.CenterVertically) {
                Icon(NnIcons.get("clock", 2f), null, Modifier.size(14.dp), Nn.Mu)
                Text(q, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1)
            }
        }
    }
}

/** Hasil teratas ditampilkan besar dengan warna sampulnya: keterangannya lengkap, dan bisa langsung ditonton. */
@Composable
internal fun TopHit(a: Anime, onOpen: () -> Unit) {
    val ctx = LocalContext.current; val tone = rememberPageTone(a); val shape = RoundedCornerShape(22.dp)
    LaunchedEffect(a.id) { SharpCovers.want(ctx, listOf(a)) }
    Box(Modifier.fillMaxWidth().clip(shape).background(tone.card).border(1.dp, tone.line, shape).clickable(onClick = onOpen)) {
        Crossfade(a, Modifier.matchParentSize(), animationSpec = tween(700), label = "latarHasil") { Backdrop(it, Modifier.fillMaxSize().clipToBounds()) }
        Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to tone.back.copy(alpha = .62f), 1f to tone.back.copy(alpha = .92f))))
        Row(Modifier.padding(12.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            Box(Modifier.size(112.dp, 168.dp).sharedCover(coverKey(a.id, "cari-g")).clip(RoundedCornerShape(14.dp)).background(Nn.S2)) { PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize()) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                Text("Paling cocok", fontSize = 11.5.sp, lineHeight = 15.sp, fontWeight = FontWeight.Bold, color = tone.mark)
                Text(a.title, fontSize = 18.sp, lineHeight = 23.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 3, overflow = TextOverflow.Ellipsis)
                val line = listOf(factsOf(a), statusName(a), fmtScore(a.score).let { if (it.isEmpty()) "" else "★\u00A0$it" }).filter { it.isNotEmpty() }.joinToString(" · ")
                if (line.isNotEmpty()) Text(line, fontSize = 12.sp, lineHeight = 17.sp, color = Nn.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis)
                if (a.genres.isNotEmpty()) Text(a.genres.take(3).joinToString(", "), fontSize = 12.sp, lineHeight = 16.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(Modifier.padding(top = 5.dp).height(40.dp).clip(CircleShape).background(tone.button).clickable { PlayerHost.openFirst(a) }.padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    Icon(NnIcons.get("play", 2f), null, Modifier.size(15.dp), tone.onButton)
                    Text("Tonton", fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = tone.onButton, maxLines = 1)
                }
            }
        }
    }
}
