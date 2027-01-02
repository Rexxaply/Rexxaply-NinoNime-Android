package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.HomeStore
import com.ninonime.app.data.SoonLogic
import com.ninonime.app.data.SoonStore
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.toAnime
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.edgeToEdge
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.cover.BentoStripShelf
import com.ninonime.app.ui.cover.BentoStripSkeleton
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.ui.cover.CoverShape
import com.ninonime.app.ui.cover.CoverTitle
import com.ninonime.app.ui.cover.EpisodeBadge
import com.ninonime.app.ui.cover.NumberedShelf
import com.ninonime.app.ui.cover.NumberedSkeleton
import com.ninonime.app.ui.cover.PosterImage
import com.ninonime.app.ui.cover.SharpCovers
import com.ninonime.app.ui.cover.SoftCover
import androidx.compose.ui.platform.LocalContext
import com.ninonime.app.ui.cover.SpotlightShelf
import com.ninonime.app.ui.cover.SpotlightSkeleton
import com.ninonime.app.ui.cover.StageShelf
import com.ninonime.app.ui.cover.StageSkeleton
import com.ninonime.app.ui.cover.Tile
import com.ninonime.app.ui.cover.marathon
import com.ninonime.app.ui.cover.phoneLayout
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.player.PlayerHost
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/** Rak Beranda NinoNime yang punya susunan sendiri di HP: Anime = panggung satu poster besar, Donghua = Bento + strip, Movie = Spotlight, Tamat = daftar bernomor. */
private val PHONE_SHELVES = setOf("anime", "donghua", "movie", "end")

/** Rak [kind] memakai susunan di berkas ini. Panggung Anime dipakai di semua layar, yang lain hanya di HP tegak. */
@Composable
internal fun ownShelf(kind: String): Boolean = kind == "anime" || (kind in PHONE_SHELVES && phoneLayout())

/** "Ep 12 · ★ 8,1"; Movie: "2026 · ★ 8,1". */
private fun lineOf(a: Anime, ep: EpSummary?): String = listOfNotNull(
    if (a.type.equals("Movie", true)) a.year?.takeIf { it > 0 }?.toString() ?: "Film"
    else ep?.rows?.firstOrNull()?.let { EpCode.ep(a.category, it.n) } ?: a.eps?.takeIf { it > 0 }?.let { "Ep $it" } ?: a.type.ifEmpty { null },
    fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { "★ $it" },
).joinToString(" · ")

/** Tamat: perkiraan lama maraton ("13 eps, ±5 jam") menggantikan nomor episode; Movie dan yang jumlah episodenya belum diketahui tetap seperti [lineOf]. */
private fun marathonOf(a: Anime, ep: EpSummary?): String = marathon(a, a.eps?.takeIf { it > 0 } ?: ep?.rows?.firstOrNull()?.n ?: 0).takeIf { '±' in it }.orEmpty()

@Composable
private fun tileOf(a: Anime, ep: EpSummary?, from: String): Tile {
    val open = LocalOpenAnime.current
    return remember(a, ep, from, open) {
        val note = if (from == "end") marathonOf(a, ep) else ""
        Tile(
            key = "${a.id}", title = a.title, genres = a.genres.take(3).joinToString(", "), note = note, about = a.synopsis,
            line = if (note.isEmpty()) lineOf(a, ep) else fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { "★ $it" }.orEmpty(),
            art = { m -> Box(Modifier.sharedCover(coverKey(a.id, from), 12.dp).then(m)) { PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize()) } },
            soft = { m -> SoftCover(uprightCover(a, sharp = false), m) },
            badge = { m -> EpisodeBadge(a, ep, null, m) },
            onPlay = { PlayerHost.openFirst(a) }, onOpen = { open(a, from) },
        )
    }
}

@Composable
internal fun PhoneShelf(kind: String, list: List<Anime>, eps: Map<Int, EpSummary?>, state: LazyListState) {
    val tiles = list.map { tileOf(it, eps[it.id], kind) }
    val wide = Modifier.edgeToEdge(20.dp); val ctx = LocalContext.current
    // sampul tajam hanya untuk poster yang tampil besar: di panggung Anime yang di depan dan dua sesudahnya, di Donghua dan Movie yang pertama
    LaunchedEffect(kind, list) { if (kind != "end") SharpCovers.want(ctx, if (kind == "anime") list.drop(HomeStore.shelfPage[kind] ?: 0).take(3) else list.take(1)) }
    when (kind) {
        "donghua" -> BentoStripShelf(tiles, state, wide)
        "movie" -> SpotlightShelf(tiles, state, "Tonton", "Film pilihan", wide)
        "end" -> NumberedShelf(tiles)
        else -> StageShelf(tiles, HomeStore.shelfPage[kind] ?: 0, { HomeStore.shelfPage[kind] = it; SharpCovers.want(ctx, list.drop(it).take(3)) }, wide)
    }
}

@Composable
internal fun PhoneShelfSkeleton(kind: String) = when (kind) {
    "donghua" -> BentoStripSkeleton()
    "movie" -> SpotlightSkeleton()
    "end" -> NumberedSkeleton()
    else -> StageSkeleton()
}

// ---------------------------------------------------------------------------------------------------------------------
// Segera Tayang: poster di bawah tanggal tayangnya, terdekat di depan
// ---------------------------------------------------------------------------------------------------------------------
private val SOON_W = 122.dp

@Composable
internal fun SoonSection() {
    val open = LocalOpenAnime.current
    val scope = rememberCoroutineScope()
    LaunchedEffect(Unit) { SoonStore.load() }
    val list = SoonStore.shown
    if (SoonStore.items != null && list.isEmpty()) return
    val now = System.currentTimeMillis()
    Column {
        Column(Modifier.fillMaxWidth().padding(top = 26.dp, bottom = 12.dp)) {
            Text("Segera Tayang", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 24.sp, lineHeight = 28.sp))
            Text("Anime baru yang paling ditunggu", style = MaterialTheme.typography.bodySmall, color = Nn.Mu)
        }
        if (SoonStore.failed) Text(
            "Daftar belum bisa dimuat. Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.clickable { scope.launch { SoonStore.load(force = true) } },
        )
        else LazyRow(Modifier.edgeToEdge(20.dp), contentPadding = PaddingValues(horizontal = 20.dp), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            if (list.isEmpty()) items(5) { Column(Modifier.width(SOON_W), Arrangement.spacedBy(8.dp)) { DateHead(" ", " "); Box(Modifier.fillMaxWidth().aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S1)); CoverTitle(" ") } }
            items(list, key = { it.id }) { s ->
                Column(Modifier.width(SOON_W).clip(CoverShape).clickable { open(s.toAnime(), "soon") }, Arrangement.spacedBy(8.dp)) {
                    DateHead(SoonLogic.shortDate(s, now), SoonLogic.countdown(s, now).ifEmpty { if (s.y > 0 && s.m > 0) "Tanggal menyusul" else "Belum bertanggal" })
                    Box(Modifier.fillMaxWidth().sharedCover(coverKey(s.id, "soon")).aspectRatio(COVER_RATIO).clip(CoverShape).background(Nn.S2)) { PosterImage(s.cover, s.title, Modifier.fillMaxSize()) }
                    CoverTitle(s.title)
                }
            }
        }
        SectionDivider()
    }
}

@Composable
private fun DateHead(date: String, note: String) = Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
    Box(Modifier.width(3.dp).height(28.dp).clip(CircleShape).background(if (date.isBlank()) Nn.S1 else Nn.Red))
    Column {
        Text(date, fontSize = 14.sp, lineHeight = 17.sp, fontWeight = FontWeight.ExtraBold, color = Nn.Tx, maxLines = 1, softWrap = false)
        Text(note, fontSize = 10.5.sp, lineHeight = 13.sp, color = Nn.Mu, maxLines = 1, softWrap = false)
    }
}
