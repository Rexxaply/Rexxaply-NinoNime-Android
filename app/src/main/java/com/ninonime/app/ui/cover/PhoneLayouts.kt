package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons

/* Susunan rak Beranda khusus HP tegak, dipakai NinoNime dan Ninokuu. Tablet, HP miring, dan PC tetap memakai rak lamanya. Sampul selalu tampil utuh:
   di kartu mendatar ia berdiri di atas versi buramnya, tidak dipotong. */

/** HP tegak. Tablet (sisi terpendek 600 dp ke atas) dan HP miring tidak termasuk. */
@Composable
internal fun phoneLayout(): Boolean = LocalConfiguration.current.let { it.smallestScreenWidthDp < 600 && it.screenWidthDp < 600 }

/** Satu judul di rak. [art] = sampul tegaknya, [soft] = versi buramnya untuk latar kartu mendatar, [badge] = lencana di sudut sampul, [note] = baris hijau di daftar bernomor. */
internal class Tile(
    val key: String, val title: String, val line: String, val genres: String = "", val note: String = "",
    val art: @Composable (Modifier) -> Unit, val soft: @Composable (Modifier) -> Unit, val badge: @Composable (Modifier) -> Unit = {},
    val onPlay: () -> Unit = {}, val onOpen: () -> Unit,
)

private val GAP = 10.dp
private val Big = RoundedCornerShape(18.dp)
private val SHADE = Brush.verticalGradient(.35f to Color.Transparent, .7f to Color(0x990B1018), 1f to Color(0xF20B1018))
private val SIDE_SHADE = Brush.horizontalGradient(0f to Color(0xE60B1018), .55f to Color(0xA60B1018), 1f to Color(0x4D0B1018))

/** Lebar isi Beranda (tepi 20 dp kiri dan kanan). */
@Composable
private fun contentWidth(): Dp = (LocalConfiguration.current.screenWidthDp - 40).dp

@Composable
private fun Line(text: String, modifier: Modifier = Modifier, color: Color = Nn.Soft) {
    if (text.isNotEmpty()) Text(text, modifier, fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

// ---------------------------------------------------------------- Bento: satu poster besar + dua kartu mendatar bertumpuk
@Composable
private fun bentoWidth(): Dp = contentWidth() - 18.dp          // papan berikutnya mengintip di tepi
private const val LEFT = .46f
@Composable
private fun bentoHeight(w: Dp = bentoWidth()): Dp = w * LEFT * 1.5f

/** Papan berisi tiga judul; digeser ke samping untuk papan berikutnya, dan letak poster besarnya bergantian kiri dan kanan. */
@Composable
internal fun BentoShelf(tiles: List<Tile>, state: LazyListState, modifier: Modifier = Modifier) {
    val w = bentoWidth()
    val boards = tiles.chunked(3).let { l -> if (l.size > 1) l.filter { it.size == 3 } else l }
    LazyRow(modifier, state, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        itemsIndexed(boards, key = { i, b -> "${b.first().key}_$i" }) { i, b ->
            BentoBoard(b, w, flip = i % 2 == 1)
        }
    }
}

/** Satu papan: poster besar di kiri ([flip] = kanan) dan dua kartu mendatar di sebelahnya. */
@Composable
private fun BentoBoard(b: List<Tile>, w: Dp, flip: Boolean = false) = Row(Modifier.width(w).height(bentoHeight(w)), Arrangement.spacedBy(GAP)) {
    val big: @Composable () -> Unit = { BigPoster(b[0], Modifier.width(w * LEFT).fillMaxHeight()) }
    if (!flip) big()
    if (b.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(GAP)) {
        b.drop(1).forEach { t -> SideCard(t, Modifier.weight(1f).fillMaxWidth()) }
        if (b.size == 2) Box(Modifier.weight(1f))
    }
    if (flip) big()
}

/** Satu papan tetap selebar layar untuk judul 1-3, lalu sisanya sebaris kartu ringkas yang digeser. */
@Composable
internal fun BentoStripShelf(tiles: List<Tile>, state: LazyListState, rowModifier: Modifier = Modifier) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    BentoBoard(tiles.take(3), contentWidth())
    if (tiles.size > 3) StripShelf(tiles.drop(3), state, rowModifier, rows = 1)
}

@Composable
internal fun BentoStripSkeleton() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { BentoSkeleton(contentWidth()); StripSkeleton(1) }

@Composable
private fun BigPoster(t: Tile, modifier: Modifier) = Box(modifier.clip(Big).background(Nn.S2).clickable(onClick = t.onOpen)) {
    t.art(Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(SHADE))
    t.badge(Modifier.align(Alignment.TopStart).padding(8.dp))
    Column(Modifier.align(Alignment.BottomStart).padding(11.dp), Arrangement.spacedBy(3.dp)) {
        Text(t.title, fontSize = 14.5.sp, lineHeight = 18.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Line(t.line)
    }
}

@Composable
private fun SideCard(t: Tile, modifier: Modifier) = Box(modifier.clip(Big).background(Nn.S1).clickable(onClick = t.onOpen)) {
    t.soft(Modifier.fillMaxSize())
    Box(Modifier.fillMaxSize().background(SIDE_SHADE))
    Row(Modifier.fillMaxSize().padding(8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f).padding(start = 3.dp), Arrangement.spacedBy(4.dp)) {
            Text(t.title, fontSize = 12.5.sp, lineHeight = 15.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 3, overflow = TextOverflow.Ellipsis)
            Line(t.line)
        }
        t.art(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(11.dp)).background(Nn.S2))
    }
}

@Composable
internal fun BentoSkeleton(w: Dp = bentoWidth()) = Row(Modifier.width(w).height(bentoHeight(w)), Arrangement.spacedBy(GAP)) {
    Box(Modifier.width(w * LEFT).fillMaxHeight().clip(Big).background(Nn.S1))
    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(GAP)) { repeat(2) { Box(Modifier.weight(1f).fillMaxWidth().clip(Big).background(Nn.S1)) } }
}

// ---------------------------------------------------------------- Strip ringkas: kartu tipis (bawaan dua baris) yang digeser bersama
private val STRIP_H = 90.dp
@Composable
private fun stripWidth(): Dp = (contentWidth() * .84f).coerceAtMost(320.dp)

@Composable
internal fun StripShelf(tiles: List<Tile>, state: LazyListState, modifier: Modifier = Modifier, rows: Int = 2) {
    val w = stripWidth()
    LazyRow(modifier, state, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        itemsIndexed(tiles.chunked(rows), key = { i, c -> "${c.first().key}_$i" }) { _, c ->
            Column(Modifier.width(w), Arrangement.spacedBy(GAP)) { c.forEach { StripCard(it) } }
        }
    }
}

@Composable
private fun StripCard(t: Tile) = Row(
    Modifier.fillMaxWidth().height(STRIP_H).clip(RoundedCornerShape(14.dp)).background(Nn.S1).clickable(onClick = t.onOpen).padding(7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
) {
    t.art(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(9.dp)).background(Nn.S2))
    Column(Modifier.weight(1f).padding(end = 6.dp), Arrangement.spacedBy(3.dp)) {
        Text(t.title, fontSize = 13.sp, lineHeight = 16.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Line(t.line, color = Nn.Gold)
        Line(t.genres, color = Nn.Mu)
    }
}

@Composable
internal fun StripSkeleton(rows: Int = 2) = Column(Modifier.width(stripWidth()), Arrangement.spacedBy(GAP)) { repeat(rows) { Box(Modifier.fillMaxWidth().height(STRIP_H).clip(RoundedCornerShape(14.dp)).background(Nn.S1)) } }

// ---------------------------------------------------------------- Spotlight: satu kartu lebar bertombol, tiga sampul kecil di bawahnya
@Composable
private fun miniWidth(): Dp = (contentWidth() - GAP * 2) / 3

/** Judul pertama jadi sorotan; sisanya sampul kecil, tiga sekali tampil dan bisa digeser. [label] = "Tonton" atau "Baca". */
@Composable
internal fun SpotlightShelf(tiles: List<Tile>, state: LazyListState, label: String, kicker: String, rowModifier: Modifier = Modifier) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    val t = tiles.first()
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9.6f).clip(RoundedCornerShape(20.dp)).background(Nn.S1).clickable(onClick = t.onOpen)) {
        t.soft(Modifier.fillMaxSize())
        Box(Modifier.fillMaxSize().background(SIDE_SHADE))
        Row(Modifier.fillMaxSize().padding(13.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f).fillMaxHeight()) {
                // tulisan mengalah bila huruf HP diperbesar; tombolnya selalu utuh
                Column(Modifier.weight(1f).clipToBounds(), Arrangement.spacedBy(5.dp)) {
                    CoverBadge(kicker)
                    Text(t.title, fontSize = 18.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold, color = Color.White, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    Line(t.line); Line(t.genres, color = Nn.Mu)
                }
                Row(
                    Modifier.clip(CircleShape).background(Nn.Red).clickable(onClick = t.onPlay).padding(start = 14.dp, end = 18.dp, top = 10.dp, bottom = 10.dp),
                    Arrangement.spacedBy(7.dp), Alignment.CenterVertically,
                ) {
                    Icon(NnIcons.get("play", 2.2f), null, Modifier.size(15.dp), Color.White)
                    Text(label, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
                }
            }
            t.art(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(13.dp)).background(Nn.S2))
        }
    }
    if (tiles.size > 1) LazyRow(rowModifier, state, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        itemsIndexed(tiles.drop(1), key = { i, m -> "${m.key}_$i" }) { _, m ->
            Column(Modifier.width(miniWidth()).clip(CoverShape).clickable(onClick = m.onOpen), Arrangement.spacedBy(6.dp)) {
                Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) { m.art(Modifier.fillMaxSize()); m.badge(Modifier.align(Alignment.TopStart).padding(6.dp)) }
                CoverTitle(m.title)
            }
        }
    }
}

@Composable
internal fun SpotlightSkeleton() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    Box(Modifier.fillMaxWidth().aspectRatio(16f / 9.6f).clip(RoundedCornerShape(20.dp)).background(Nn.S1))
    Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
        repeat(3) { Column(Modifier.width(miniWidth()), Arrangement.spacedBy(6.dp)) { Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S1)); CoverTitle(" ") } }
    }
}

// ---------------------------------------------------------------- Daftar kompak bernomor
private const val LIST_ROWS = 5
private val LIST_H = 86.dp

@Composable
internal fun NumberedShelf(tiles: List<Tile>) = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    tiles.take(LIST_ROWS).forEachIndexed { i, t ->
        Row(
            Modifier.fillMaxWidth().height(LIST_H).clip(RoundedCornerShape(14.dp)).clickable(onClick = t.onOpen).padding(vertical = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
        ) {
            Text("${i + 1}", Modifier.width(26.dp), fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = if (i < 3) Nn.Gold else Nn.Mu, textAlign = TextAlign.Center, maxLines = 1, softWrap = false)
            t.art(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(9.dp)).background(Nn.S2))
            Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
                Text(t.title, fontSize = 14.sp, lineHeight = 17.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Line(t.note, color = Nn.Ok)
                Line(listOf(t.line, t.genres).filter { it.isNotEmpty() }.joinToString(" · "), color = Nn.Mu)
            }
            Icon(NnIcons.get("chev", 2f), null, Modifier.size(16.dp), Nn.Mu)
        }
    }
}

@Composable
internal fun NumberedSkeleton() = Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
    repeat(LIST_ROWS) { Box(Modifier.fillMaxWidth().height(LIST_H).padding(vertical = 6.dp).clip(RoundedCornerShape(14.dp)).background(Nn.S1)) }
}
