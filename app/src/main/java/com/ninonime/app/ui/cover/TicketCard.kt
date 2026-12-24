package com.ninonime.app.ui.cover

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.fmtScore
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.coverKey
import com.ninonime.app.ui.common.sharedCover
import com.ninonime.app.ui.theme.Nn

internal const val TICKET_H = 156
private const val STUB = TICKET_H * 2f / 3f
private val Blue = Color(0xFF60A5FA)

/** Persegi bersudut bulat dengan dua takik setengah lingkaran di garis sobekan ([at] = letaknya dari kiri, dp). */
private class TicketShape(private val at: Float, private val radius: Float = 16f, private val notch: Float = 8f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val body = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius.dp.toPx()))) }
        val holes = Path().apply { for (y in listOf(0f, size.height)) addOval(Rect(Offset(at.dp.toPx(), y), notch.dp.toPx())) }
        Outline.Generic(Path().apply { op(body, holes, PathOperation.Difference) })
    }
}
private val Ticket = TicketShape(STUB)

/** Selebar layar HP dengan tiket berikutnya mengintip di tepinya. */
@Composable
internal fun ticketWidth(): Dp = (LocalConfiguration.current.screenWidthDp - 64).coerceIn(250, 340).dp

/** Movie: tiket bioskop dengan sampul di bagian sobekannya. */
@Composable
internal fun TicketCard(a: Anime, modifier: Modifier = Modifier, from: String = "movie") {
    val open = LocalOpenAnime.current
    Row(
        modifier.height(TICKET_H.dp).clip(Ticket).background(Brush.linearGradient(listOf(Color(0xFF17243A), Color(0xFF111A29)))).clickable { open(a, from) }.drawWithContent {
            drawContent()
            val x = STUB.dp.toPx(); val dash = 5.dp.toPx()
            drawLine(Blue.copy(alpha = .55f), Offset(x, 16.dp.toPx()), Offset(x, size.height - 16.dp.toPx()), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(dash, dash)))
        },
    ) {
        Box(Modifier.fillMaxHeight().sharedCover(coverKey(a.id, from)).aspectRatio(COVER_RATIO).clip(RoundedCornerShape(topStart = 16.dp, bottomStart = 16.dp)).background(Nn.S2)) {
            PosterImage(uprightCover(a), a.title, Modifier.fillMaxSize())
        }
        Column(Modifier.weight(1f).padding(start = 15.dp, end = 14.dp, top = 13.dp, bottom = 12.dp), Arrangement.spacedBy(5.dp)) {
            Text(a.title, fontSize = 14.5.sp, lineHeight = 18.5.sp, fontWeight = FontWeight.Bold, color = Nn.Tx, maxLines = 2, overflow = TextOverflow.Ellipsis)
            filmMeta(a, film = false).takeIf { it.isNotEmpty() }?.let { Text(it, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Blue, maxLines = 1, overflow = TextOverflow.Ellipsis) }
            val about = a.synopsis.ifBlank { a.genres.take(4).joinToString(", ") }
            if (about.isNotEmpty()) Text(about, fontSize = 11.5.sp, lineHeight = 16.sp, color = Nn.Mu, maxLines = 3, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** "Film · 2026 · Skor 7,8"; [film] = false bila jenisnya sudah jelas dari raknya. */
internal fun filmMeta(a: Anime, film: Boolean = true): String = listOfNotNull(
    (if (a.type.equals("Movie", true)) "Film" else a.type.ifBlank { null })?.takeIf { film }, a.year?.takeIf { it > 0 }?.toString(), fmtScore(a.score).takeIf { it.isNotEmpty() }?.let { "Skor $it" },
).joinToString(" · ")
