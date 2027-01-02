package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpState
import com.ninonime.app.data.EpSummary
import com.ninonime.app.data.fmtScore
import com.ninonime.app.ui.theme.Nn

private val BadgeShape = RoundedCornerShape(7.dp)
private val Watched = Color(0xFFD4768A)

/** Lencana di sudut sampul: tulisan emas di atas gelap. */
@Composable
internal fun CoverBadge(text: String, modifier: Modifier = Modifier, color: Color = Nn.Gold, back: Color = Nn.Bg.copy(alpha = .86f), size: Float = 10f) = Text(
    text, modifier.background(back, BadgeShape).padding(horizontal = 7.dp, vertical = 2.5.dp),
    fontSize = size.sp, lineHeight = (size * 1.25f).sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false,
)

/**
 * Satu keterangan saja per kartu: "Film", nomor episode terakhir, atau skor. Episode baru berlatar merah, yang sudah ditonton berwarna merah
 * muda, dan seri tamat diberi END.
 */
@Composable
internal fun EpisodeBadge(a: Anime, ep: EpSummary?, label: String?, modifier: Modifier = Modifier) {
    val top = ep?.rows?.firstOrNull()
    val film = a.type.equals("Movie", true)
    when {
        label != null || film -> CoverBadge(label ?: "Film", modifier)
        top != null -> Row(
            modifier.background(if (top.isNew) Nn.Red else Nn.Bg.copy(alpha = .86f), BadgeShape).padding(horizontal = 7.dp, vertical = 2.5.dp),
            Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
        ) {
            val color = if (top.isNew) Color.White else if (EpState.watched(a.id, top.n)) Watched else Nn.Gold
            Text(EpCode.ep(a.category, top.n), fontSize = 10.sp, lineHeight = 12.5.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false)
            if (ep.tamat) Text("END", fontSize = 8.sp, lineHeight = 12.5.sp, fontWeight = FontWeight.ExtraBold, color = if (top.isNew) Color.White else Nn.Ok, maxLines = 1, softWrap = false)
        }
        (a.eps ?: 0) > 0 && a.category != ContentCategory.DRAMA -> CoverBadge("Ep ${a.eps}", modifier)
        else -> fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { CoverBadge(it, modifier) }
    }
}

/** Jenis komik dengan warnanya sendiri, menempel di sudut kiri atas seperti pita pembatas buku. */
@Composable
internal fun TypeRibbon(type: String, modifier: Modifier = Modifier) {
    val (name, color) = when (type.lowercase()) { "" -> return; "manhwa" -> "Manhwa" to Color(0xFF2F74E8); "manhua" -> "Manhua" to Color(0xFF0C8276); "manga" -> "Manga" to Nn.Red; else -> type.replaceFirstChar { it.uppercase() } to Nn.Red }
    Text(
        name, modifier.background(color, RoundedCornerShape(bottomEnd = 10.dp)).padding(horizontal = 9.dp, vertical = 3.5.dp),
        fontSize = 10.sp, lineHeight = 12.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false,
    )
}

/** Judul di bawah sampul; tingginya selalu dua baris supaya kartu sebaris rata. */
@Composable
internal fun CoverTitle(text: String, modifier: Modifier = Modifier, lines: Int = 2, least: Int = lines) = Text(
    text, modifier.padding(horizontal = 2.dp), fontSize = 12.5.sp, lineHeight = 16.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx,
    maxLines = lines, minLines = least, overflow = TextOverflow.Ellipsis,
)
