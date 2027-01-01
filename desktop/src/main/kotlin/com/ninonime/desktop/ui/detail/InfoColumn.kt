package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeAbout
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.RelatedAnime
import com.ninonime.app.data.fmtScore
import com.ninonime.app.data.statusName
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Keterangan judul sebagai pasangan nama dan isi. Yang tidak diketahui tidak ditulis. */
internal fun factsOf(a: Anime, about: AnimeAbout?): List<Pair<String, String>> = listOf(
    "Jenis" to a.type,
    "Status" to statusName(a),
    "Tayang" to about?.season.orEmpty().ifEmpty { a.year?.takeIf { it > 0 }?.toString().orEmpty() },
    "Episode" to (a.eps?.takeIf { it > 0 && a.category != ContentCategory.DRAMA }?.toString().orEmpty()),
    "Durasi" to a.duration.ifBlank { about?.minutes?.takeIf { it > 0 }?.let { "$it menit" }.orEmpty() },
    "Skor" to fmtScore(a.score),
    "Studio" to about?.studios.orEmpty().ifEmpty { a.studios }.joinToString(", "),
    "Asal cerita" to about?.source.orEmpty(),
    "Judul lain" to about?.titles.orEmpty().filter { !it.equals(a.title, true) }.joinToString("\n"),
).filter { it.second.isNotBlank() }

/** Kolom kiri: keterangan, genre, manga asalnya, lalu season sebelum dan sesudahnya. */
@Composable
internal fun InfoColumn(a: Anime, more: DetailMore, act: DetailActions) = Column(Modifier.fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
    val m = LocalMetrics.current
    Column(Modifier.fillMaxWidth().background(LocalPageTone.current.card, RoundedCornerShape((m.radius * 1.1f).dp)).padding(16.dp), Arrangement.spacedBy(13.dp)) {
        factsOf(a, more.about).forEach { (k, v) -> Fact(k, v) }
        Genres(a.genres)
    }
    more.manga?.let { MangaCard(it, onClick = act.manga) }
    more.relations.items.filter { it.relation == "Prequel" || it.relation == "Sequel" }.take(3).forEach { r -> SideLink(r, r.id == more.opening) { act.related(r) } }
}

/** Jendela sempit: keterangan yang sama, berjajar di atas tab. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun InfoStrip(a: Anime, more: DetailMore) {
    val m = LocalMetrics.current
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).background(LocalPageTone.current.card, RoundedCornerShape((m.radius * 1.1f).dp)).padding(16.dp), Arrangement.spacedBy(13.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(28.dp), verticalArrangement = Arrangement.spacedBy(13.dp)) {
            factsOf(a, more.about).filter { it.first != "Judul lain" }.forEach { (k, v) -> Box(Modifier.widthIn(max = 260.dp)) { Fact(k, v) } }
        }
        Genres(a.genres)
    }
}

@Composable
private fun Fact(name: String, text: String) {
    val m = LocalMetrics.current
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(name, fontSize = (m.small - 1).sp, color = Nn.Mu, maxLines = 1)
        Text(text, fontSize = (m.small + .5f).sp, lineHeight = (m.small * 1.45f).sp, color = Nn.Tx, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Genres(genres: List<String>) {
    val m = LocalMetrics.current
    if (genres.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        genres.forEach { Text(it, Modifier.background(Nn.S2, RoundedCornerShape(8.dp)).padding(horizontal = 10.dp, vertical = 5.dp), fontSize = (m.small - 1).sp, color = Nn.Soft, maxLines = 1) }
    }
}

@Composable
private fun SideLink(r: RelatedAnime, busy: Boolean, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape((m.radius * .9f).dp), !busy, onClick = onClick).background(if (src.hovered()) Nn.S2 else LocalPageTone.current.card).padding(9.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Box(Modifier.size(42.dp, 60.dp)) { Cover(r.cover, null, 42f, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(3.dp)) {
            Text(if (r.relation == "Prequel") "Sebelumnya" else "Lanjutannya", fontSize = (m.small - 1).sp, color = Nn.RedT, fontWeight = FontWeight.Bold)
            Text(if (busy) "Membuka…" else r.title, fontSize = m.small.sp, lineHeight = (m.small * 1.3f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
