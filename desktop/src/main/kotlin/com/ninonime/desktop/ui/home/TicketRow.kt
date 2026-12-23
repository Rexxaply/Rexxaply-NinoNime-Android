package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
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
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Movie: tiket bioskop dengan sampul di bagian sobekannya. */
@Composable
fun TicketRow(name: String, items: List<Anime>, accent: Color, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.tickets
    DragRow(name, items, fit, { it.id }) { a, _ -> TicketCard(a, fit.width, accent) { onOpen(a) } }
}

/** Persegi bersudut bulat dengan dua takik setengah lingkaran di garis sobekan ([at] = letaknya dari kiri, dp). */
internal class TicketShape(private val at: Float, private val radius: Float, private val notch: Float = 9f) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline = with(density) {
        val body = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(radius.dp.toPx()))) }
        val holes = Path().apply { for (y in listOf(0f, size.height)) addOval(Rect(Offset(at.dp.toPx(), y), notch.dp.toPx())) }
        Outline.Generic(Path().apply { op(body, holes, PathOperation.Difference) })
    }
}

@Composable
fun TicketCard(a: Anime, width: Float, accent: Color, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val h = (width * .44f).coerceIn(136f, 230f); val coverW = h * 2 / 3
    val shape = remember(h, m.radius) { TicketShape(coverW, m.radius * 1.2f) }
    val lines = ((h - 28 - m.small * 4.1f - 12) / (m.small * 1.45f)).toInt().coerceAtLeast(1)     // hanya baris yang muat utuh
    val p by animateFloatAsState(if (over) 1f else 0f, spring(dampingRatio = .5f, stiffness = 280f))
    Row(
        Modifier.fillMaxWidth().height(h.dp).graphicsLayer { rotationZ = -1.1f * p; translationY = -3.dp.toPx() * p }.press(src, shape, onClick = onClick)
            .background(Brush.linearGradient(listOf(Color(0xFF17243A), Color(0xFF111A29)))).drawBehind {
                val x = coverW.dp.toPx()
                drawLine(accent.copy(alpha = .55f), Offset(x, 16.dp.toPx()), Offset(x, size.height - 16.dp.toPx()), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 5.dp.toPx())))
            },
    ) {
        Box(Modifier.width((coverW - 1).dp).fillMaxHeight().clip(RectangleShape)) { Cover(a.cover, null, coverW, Modifier.fillMaxSize()); PlayMark(over, 40f, accent) }
        Column(Modifier.weight(1f).padding(start = 18.dp, end = 16.dp, top = 14.dp, bottom = 14.dp).fillMaxHeight(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(a.title, fontSize = (m.small + 1.5f).sp, lineHeight = (m.small * 1.4f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(filmMeta(a).replace("Film   ", ""), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = accent, maxLines = 1)
            if (a.synopsis.isNotBlank()) Text(a.synopsis, fontSize = (m.small - .5f).sp, lineHeight = (m.small * 1.45f).sp, color = Nn.Mu, maxLines = lines, overflow = TextOverflow.Ellipsis)
            else if (a.genres.isNotEmpty()) Text(a.genres.take(4).joinToString(", "), fontSize = (m.small - .5f).sp, lineHeight = (m.small * 1.45f).sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
