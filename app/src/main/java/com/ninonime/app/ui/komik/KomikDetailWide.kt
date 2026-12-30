package com.ninonime.app.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.cover.ComicImage
import com.ninonime.app.ui.cover.COVER_RATIO
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikDetail
import com.ninonime.app.ui.theme.Nn

/** Kepala Info komik di tablet miring: sampul besar di kiri, semua keterangan dan tombol di kanannya. [updated] = umur chapter terbaru. */
@Composable
internal fun WideHead(x: KomikDetail, chapters: Int, updated: String, onGenre: (String) -> Unit, actions: @Composable () -> Unit) {
    var expanded by remember(x.id) { mutableStateOf(false) }
    Row(Modifier.statusBarsPadding().padding(top = 28.dp), horizontalArrangement = Arrangement.spacedBy(28.dp)) {
        // sejajar dengan tombol Kembali yang melayang di kiri atas
        Spacer(Modifier.width(28.dp))
        ComicImage(x.src, x.id, x.cover, x.title, Modifier.width(214.dp).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(18.dp)).background(Nn.S2), w = 640)
        Column(Modifier.weight(1f).padding(end = 48.dp), verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Text(x.title, color = Nn.Tx, fontSize = 30.sp, lineHeight = 35.sp, fontWeight = FontWeight.ExtraBold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
                val score = scoreText(x.score, x.src)
                if (score.isNotEmpty()) Fact("★ $score", Nn.Gold)
                if (x.type.isNotEmpty()) Fact(typeName(x.type), Nn.Tx)
                val (status, color) = statusLook(x.status)
                if (status.isNotEmpty()) Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(7.dp).clip(CircleShape).background(color)); Fact(status, color)
                }
                Fact("$chapters chapter", Nn.Tx); Fact(srcName(x.src), Nn.Mu)
            }
            val credits = listOfNotNull(
                x.author.ifEmpty { null }, x.publisher.ifEmpty { null }, x.views.ifEmpty { null }?.let { "dibaca ${fmtViews(it)}" }, updated.ifEmpty { null }?.let { "update $it" },
            )
            if (credits.isNotEmpty()) Text(credits.joinToString(" · "), color = Nn.Mu, fontSize = 12.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (x.desc.isNotEmpty()) Text(
                x.desc, Modifier.widthIn(max = 680.dp).clickable { expanded = !expanded }, color = Nn.Soft, fontSize = 13.5.sp, lineHeight = 20.sp,
                maxLines = if (expanded) Int.MAX_VALUE else 3, overflow = TextOverflow.Ellipsis,
            )
            if (x.tags.isNotEmpty()) FlowChips(x.tags.take(8), Modifier, onGenre)
            Column(Modifier.widthIn(max = 560.dp)) { actions() }
        }
    }
}

@Composable
private fun Fact(text: String, color: androidx.compose.ui.graphics.Color) = Text(text, color = color, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, maxLines = 1)

/** Kolom chapter di tablet miring. */
internal const val WIDE_CHAPTERS = 3

/** Satu baris berisi [cols] chapter; baris terakhir yang tidak penuh tetap rata kiri. */
@Composable
internal fun ChapterCells(row: List<KomikChapter>, cols: Int, cell: @Composable (KomikChapter) -> Unit) {
    if (cols == 1) { cell(row[0]); return }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        row.forEach { Box(Modifier.weight(1f)) { cell(it) } }
        repeat(cols - row.size) { Spacer(Modifier.weight(1f)) }
    }
}

/** Pratinjau di Info komik: chapter terbaru, dan yang terakhir dibaca selalu ikut. */
internal fun widePreview(all: List<KomikChapter>, lastId: String?): List<KomikChapter> {
    val top = all.take(4 * WIDE_CHAPTERS)
    val cur = lastId?.let { id -> all.firstOrNull { it.id == id } } ?: return top
    return if (top.any { it.id == cur.id }) top else top.dropLast(1) + cur
}
