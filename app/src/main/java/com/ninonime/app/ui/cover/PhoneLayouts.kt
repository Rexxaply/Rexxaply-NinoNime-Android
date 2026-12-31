package com.ninonime.app.ui.cover

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlin.math.abs
import kotlinx.coroutines.launch

/* Susunan rak Beranda khusus HP tegak, bergaya NinoNime (rak Ninokuu ada di ui/komik/HomeShelves.kt). Tablet, HP miring, dan PC tetap memakai rak lamanya, kecuali panggung Anime yang dipakai di semua layar. Sampul selalu tampil utuh:
   di kartu mendatar ia berdiri di atas versi buramnya, tidak dipotong. */

/** HP tegak. Tablet (sisi terpendek 600 dp ke atas) dan HP miring tidak termasuk. */
@Composable
internal fun phoneLayout(): Boolean = LocalConfiguration.current.let { it.smallestScreenWidthDp < 600 && it.screenWidthDp < 600 }

/** Satu judul di rak. [art] = sampul tegaknya, [soft] = versi buramnya untuk latar kartu mendatar, [badge] = lencana di sudut sampul, [note] = baris hijau di daftar bernomor, [about] = sinopsis di panggung layar lebar. */
internal class Tile(
    val key: String, val title: String, val line: String, val genres: String = "", val note: String = "", val about: String = "",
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
private const val LEFT = .46f
private fun bentoHeight(w: Dp): Dp = w * LEFT * 1.5f

/** Satu papan: poster besar di kiri dan dua kartu mendatar di sebelahnya. */
@Composable
private fun BentoBoard(b: List<Tile>, w: Dp) = Row(Modifier.width(w).height(bentoHeight(w)), Arrangement.spacedBy(GAP)) {
    BigPoster(b[0], Modifier.width(w * LEFT).fillMaxHeight())
    if (b.size > 1) Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(GAP)) {
        b.drop(1).forEach { t -> SideCard(t, Modifier.weight(1f).fillMaxWidth()) }
        if (b.size == 2) Box(Modifier.weight(1f))
    }
}

/** Satu papan tetap selebar layar untuk judul 1-3, lalu sisanya sebaris kartu ringkas yang digeser. */
@Composable
internal fun BentoStripShelf(tiles: List<Tile>, state: LazyListState, rowModifier: Modifier = Modifier) = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
    BentoBoard(tiles.take(3), contentWidth())
    if (tiles.size > 3) StripShelf(tiles.drop(3), state, rowModifier)
}

@Composable
internal fun BentoStripSkeleton() = Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { BentoSkeleton(contentWidth()); StripSkeleton() }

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
private fun BentoSkeleton(w: Dp) = Row(Modifier.width(w).height(bentoHeight(w)), Arrangement.spacedBy(GAP)) {
    Box(Modifier.width(w * LEFT).fillMaxHeight().clip(Big).background(Nn.S1))
    Column(Modifier.weight(1f).fillMaxHeight(), Arrangement.spacedBy(GAP)) { repeat(2) { Box(Modifier.weight(1f).fillMaxWidth().clip(Big).background(Nn.S1)) } }
}

// ---------------------------------------------------------------- Panggung (Anime): satu poster besar, berikutnya mengintip lebih kecil
private const val SMALL = .8f          // besar poster yang belum mendapat giliran
private val STAGE_GAP = 12.dp
private val Poster = RoundedCornerShape(16.dp)
private val STAGE_GLIDE = tween<Float>(260, easing = CubicBezierEasing(.32f, .72f, 0f, 1f))
/** Cahaya sampul melebur ke latar halaman di atas dan bawahnya. */
private val STAGE_MELT = Brush.verticalGradient(0f to Nn.Bg, .22f to Nn.Bg.copy(alpha = .25f), .6f to Nn.Bg.copy(alpha = .4f), 1f to Nn.Bg)
/**
 * Ukuran panggung dari lebar isinya [w]. Layar lebar: keterangannya pindah ke [panel] di kanan poster depan, dan poster lain mulai sesudahnya.
 * Tinggi layar ikut membatasi, supaya di layar mendatar yang pendek posternya tetap terlihat utuh.
 */
private class StageSize(w: Dp, screen: Dp) {
    val wide = w >= 540.dp
    val poster = (if (wide) (w * .27f).coerceIn(150.dp, 240.dp) else (w * .62f).coerceAtMost(260.dp)).coerceAtMost(screen * .62f / 1.5f)
    val height = poster * 1.5f
    val panel = if (wide) (w * .36f).coerceIn(230.dp, 360.dp) else 0.dp
}
@Composable
private fun stageSize(content: Dp): StageSize { val screen = LocalConfiguration.current.screenHeightDp.dp; return remember(content, screen) { StageSize(content, screen) } }

/** Poster di depan memenuhi panggung; sampulnya sengaja bersih, keterangannya berganti mengikuti geseran. [start] dan [onPage] = poster terakhir di depan. */
@Composable
internal fun StageShelf(tiles: List<Tile>, start: Int, onPage: (Int) -> Unit, modifier: Modifier = Modifier) = BoxWithConstraints(modifier) {
    val pager = rememberPagerState(start.coerceIn(tiles.indices)) { tiles.size }
    LaunchedEffect(pager) { snapshotFlow { pager.currentPage }.collect { onPage(it) } }
    val scope = rememberCoroutineScope()
    val full = maxWidth          // termasuk tepi 20 dp kiri dan kanan
    val s = stageSize(full - 40.dp)
    // jarak poster [p] dari depan: 0 = di depan, 1 = tepat di sebelah kanannya
    fun far(p: Int) = (p - pager.currentPage) - pager.currentPageOffsetFraction
    val front = tiles[pager.currentPage.coerceIn(tiles.indices)]
    for (p in (pager.currentPage - 1)..(pager.currentPage + 1)) if (p in tiles.indices) key(tiles[p].key) {
        tiles[p].soft(Modifier.matchParentSize().graphicsLayer { alpha = (1f - abs(far(p))).coerceIn(0f, 1f) })
    }
    Box(Modifier.matchParentSize().background(STAGE_MELT))
    Column(Modifier.padding(top = 10.dp, bottom = if (s.wide) 14.dp else 6.dp), Arrangement.spacedBy(14.dp)) {
        HorizontalPager(
            pager, Modifier.fillMaxWidth(), pageSize = PageSize.Fixed(s.poster), pageSpacing = STAGE_GAP, beyondViewportPageCount = 1,
            contentPadding = PaddingValues(start = 20.dp, end = (full - 20.dp - s.poster).coerceAtLeast(0.dp)),
            flingBehavior = PagerDefaults.flingBehavior(pager, PagerSnapDistance.atMost(4)), key = { "${tiles.getOrNull(it)?.key}_$it" },
        ) { p ->
            val t = tiles[p]
            Box(
                Modifier.fillMaxWidth().height(s.height).graphicsLayer {
                    val d = far(p)
                    val k = 1f - (1f - SMALL) * d.coerceIn(0f, 1f)
                    scaleX = k; scaleY = k; transformOrigin = TransformOrigin(0f, 1f)
                    // memberi tempat untuk keterangan di layar lebar, dan jarak antar poster kecil tetap rapat
                    translationX = (if (s.wide) (s.panel + STAGE_GAP * 2).toPx() * d.coerceIn(0f, 1f) else 0f) - (d - 1f).coerceAtLeast(0f) * (1f - SMALL) * size.width
                }.clip(Poster).background(Nn.S2).border(1.dp, Color(0x1FFFFFFF), Poster).clickable {
                    // yang masih kecil maju ke depan dulu, supaya sampulnya terbang ke Info dari ukuran penuh
                    if (p == pager.currentPage) t.onOpen() else scope.launch { pager.animateScrollToPage(p, animationSpec = STAGE_GLIDE); t.onOpen() }
                },
            ) {
                t.art(Modifier.fillMaxSize())
                // yang di depan sudah punya keterangannya sendiri
                Box(Modifier.align(Alignment.TopStart).padding(9.dp).graphicsLayer { alpha = far(p).coerceIn(0f, 1f) }) { t.badge(Modifier) }
            }
        }
        if (!s.wide) Row(
            Modifier.fillMaxWidth().padding(start = 22.dp, end = 20.dp).graphicsLayer { alpha = (1f - 2f * abs(pager.currentPageOffsetFraction)).coerceIn(0f, 1f) },
            Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
        ) {
            Box(Modifier.weight(1f)) {
                StageText(" ", " ", " ", 2)          // tinggi tetap: halaman tidak naik turun saat judulnya satu atau dua baris
                StageText(front.title, front.line, front.genres, 1)
            }
            Box(Modifier.size(50.dp).clip(CircleShape).background(Color.White).clickable(onClick = front.onPlay).semantics { contentDescription = "Tonton ${front.title}" }, Alignment.Center) { PlayMark() }
        }
    }
    // poster yang bergeser melewati tempat ini, jadi tulisannya sudah hilang sebelum tersusul
    if (s.wide) StagePanel(front, Modifier.padding(start = 20.dp + s.poster + STAGE_GAP * 2, top = 10.dp).width(s.panel).height(s.height).graphicsLayer { alpha = (1f - 5f * abs(pager.currentPageOffsetFraction)).coerceIn(0f, 1f) })
}

/** Keterangan di samping poster depan: judul, episode, genre, cuplikan sinopsis, lalu dua tombol di dasarnya. */
@Composable
private fun StagePanel(t: Tile, modifier: Modifier) = Column(modifier.padding(vertical = 6.dp), Arrangement.spacedBy(12.dp)) {
    Column(Modifier.weight(1f).clipToBounds(), Arrangement.spacedBy(9.dp)) {
        StageText(t.title, t.line, t.genres, 1, 24f)
        if (t.about.isNotBlank()) Text(t.about, fontSize = 13.sp, lineHeight = 20.sp, color = Nn.Soft, maxLines = 6, overflow = TextOverflow.Ellipsis)
    }
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.height(46.dp).clip(CircleShape).background(Color.White).clickable(onClick = t.onPlay).padding(start = 20.dp, end = 24.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
            PlayMark(); Text("Tonton", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Nn.Bg, maxLines = 1)
        }
        Box(Modifier.height(46.dp).clip(CircleShape).background(Color(0x29FFFFFF)).border(1.dp, Color(0x33FFFFFF), CircleShape).clickable(onClick = t.onOpen).padding(horizontal = 24.dp), Alignment.Center) {
            Text("Info", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        }
    }
}

/** Segitiga putar yang terisi, sudutnya membulat. */
@Composable
private fun PlayMark() = Canvas(Modifier.padding(start = 3.dp).size(15.dp, 17.dp)) {
    val p = Path().apply { moveTo(0f, 0f); lineTo(size.width, size.height / 2); lineTo(0f, size.height); close() }
    drawPath(p, Nn.Bg); drawPath(p, Nn.Bg, style = Stroke(3.dp.toPx(), join = StrokeJoin.Round))
}

@Composable
private fun StageText(title: String, line: String, genres: String, lines: Int, size: Float = 20f) = Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
    Text(title, fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, minLines = lines, maxLines = 2, overflow = TextOverflow.Ellipsis)
    if (line.isNotEmpty()) Text(line, fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    if (genres.isNotEmpty()) Text(genres, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.Medium, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
}

@Composable
internal fun StageSkeleton() = BoxWithConstraints(Modifier.fillMaxWidth()) {
    val s = stageSize(maxWidth)
    Column(Modifier.padding(top = 10.dp, bottom = if (s.wide) 14.dp else 6.dp), Arrangement.spacedBy(14.dp)) {
        Row(Modifier.fillMaxWidth().clipToBounds(), Arrangement.spacedBy(STAGE_GAP), Alignment.Bottom) {
            Box(Modifier.width(s.poster).height(s.height).clip(Poster).background(Nn.S1))
            if (s.wide) Box(Modifier.width(s.panel + STAGE_GAP))
            Box(Modifier.weight(1f).height(s.height * SMALL).clip(Poster).background(Nn.S1))
        }
        if (!s.wide) StageText(" ", " ", " ", 2)
    }
}

// ---------------------------------------------------------------- Strip ringkas: sebaris kartu tipis yang digeser
private val STRIP_H = 90.dp
@Composable
private fun stripWidth(): Dp = (contentWidth() * .84f).coerceAtMost(320.dp)

@Composable
private fun StripShelf(tiles: List<Tile>, state: LazyListState, modifier: Modifier) {
    val w = stripWidth()
    LazyRow(modifier, state, PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(GAP)) {
        itemsIndexed(tiles, key = { i, t -> "${t.key}_$i" }) { _, t -> StripCard(t, Modifier.width(w)) }
    }
}

@Composable
private fun StripCard(t: Tile, modifier: Modifier) = Row(
    modifier.height(STRIP_H).clip(RoundedCornerShape(14.dp)).background(Nn.S1).clickable(onClick = t.onOpen).padding(7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
) {
    t.art(Modifier.fillMaxHeight().aspectRatio(COVER_RATIO).clip(RoundedCornerShape(9.dp)).background(Nn.S2))
    Column(Modifier.weight(1f).padding(end = 6.dp), Arrangement.spacedBy(3.dp)) {
        Text(t.title, fontSize = 13.sp, lineHeight = 16.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Line(t.line, color = Nn.Gold)
        Line(t.genres, color = Nn.Mu)
    }
}

@Composable
private fun StripSkeleton() = Box(Modifier.width(stripWidth()).height(STRIP_H).clip(RoundedCornerShape(14.dp)).background(Nn.S1))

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
                    Icon(com.ninonime.app.ui.komik.KomikIcons.get(com.ninonime.app.ui.komik.KomikIcons.action(label), 2.2f), null, Modifier.size(15.dp), Color.White)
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
