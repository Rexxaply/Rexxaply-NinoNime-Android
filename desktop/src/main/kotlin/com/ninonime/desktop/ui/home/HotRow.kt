package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt
import com.ninonime.desktop.ui.common.titled

const val HOT_TITLE = "10 Hot Anime"

/** Peringkat 10 besar: angka raksasa di belakang sampul; tiga teratas berwarna emas, perak, dan perunggu. */
@Composable
fun HotRow(items: List<Anime>, onOpen: (Anime) -> Unit, onAll: () -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle(HOT_TITLE, "hot", Look.of("hot").accent, onAll)
    RankRow(HOT_TITLE, items, onOpen)
}

/** Baris berperingkat; juga dipakai rak "Top Drama" di halaman Drama & Film. */
@Composable
fun RankRow(name: String, items: List<Anime>, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.ranks
    DragRow(name, items, fit, { it.id }) { a, i -> RankCard(a, i + 1, fit.width) { onOpen(a) } }
}

private fun medal(rank: Int): List<Color>? = when (rank) {
    1 -> listOf(Color(0xFFFFE08A), Color(0xFFD98A12))
    2 -> listOf(Color(0xFFF1F5FA), Color(0xFF8793A6))
    3 -> listOf(Color(0xFFF0B486), Color(0xFF99532A))
    else -> null
}

@Composable
private fun RankCard(a: Anime, rank: Int, width: Float, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    val coverW = width * .64f; val h = coverW * 1.5f
    val push by animateFloatAsState(if (src.hovered()) 1f else 0f, spring(dampingRatio = .55f, stiffness = 300f))
    val pen = rememberTextMeasurer()
    val digits = remember(rank, width) { pen.measure("$rank", TextStyle(fontFamily = Jakarta, fontWeight = FontWeight.Bold, fontSize = (h * .84f).sp, letterSpacing = (-h * .075f).sp)) }
    Column(Modifier.fillMaxWidth().press(src, titled(m.radius), onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().height(h.dp)) {
            // angkanya bergeser menjauh saat sampulnya disorot
            Canvas(Modifier.fillMaxSize()) {
                val at = Offset(-4.dp.toPx() * push, size.height - digits.size.height * .9f)
                val colors = medal(rank)
                if (colors != null) drawText(digits, Brush.verticalGradient(colors, at.y + digits.size.height * .2f, at.y + digits.size.height * .85f), at)
                else { drawText(digits, Color(0xFF131B28), at); drawText(digits, Color(0xFF5C6B84), at, drawStyle = Stroke(2.dp.toPx())) }
            }
            Box(Modifier.align(Alignment.CenterEnd).size(coverW.dp, h.dp).tilt(shape)) { Cover(a.cover, null, coverW, Modifier.fillMaxSize()); PlayMark(src.hovered()) }
        }
        Text(a.title, Modifier.padding(start = (width - coverW).dp), fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (src.hovered()) Nn.Gold else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
