package com.ninonime.desktop.ui.home

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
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
import com.ninonime.desktop.ui.common.titled
import kotlin.math.roundToInt

/** Baru Tamat: tiap judul tampil sebagai tumpukan episode yang mekar saat disorot, dengan perkiraan lama maratonnya. */
@Composable
fun MarathonRow(items: List<Anime>, accent: Color, onOpen: (Anime) -> Unit) {
    val fit = LocalMetrics.current.posters
    DragRow("Baru Tamat", items, fit, { it.id }) { a, _ -> StackCard(a, fit.width, accent) { onOpen(a) } }
}

@Composable
fun StackCard(a: Anime, width: Float, accent: Color, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    val open by animateFloatAsState(if (src.hovered()) 1f else 0f, spring(dampingRatio = .5f, stiffness = 260f))
    Column(Modifier.fillMaxWidth().press(src, titled(m.radius), onClick = onClick), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f)) {
            // dua lembar di belakang mengintip dari atas; saat disorot keduanya miring ke samping
            Sheet(accent.copy(alpha = .30f), shape, .86f) { rotationZ = 5f * open; translationY = -2.dp.toPx() * open }
            Sheet(accent.copy(alpha = .55f), shape, .93f) { rotationZ = -3.5f * open; translationY = 6.dp.toPx() }
            Box(Modifier.align(Alignment.BottomCenter).fillMaxSize().padding(top = 14.dp).graphicsLayer { translationY = -3.dp.toPx() * open }.clip(shape)) { Cover(a.cover, null, width, Modifier.fillMaxSize()); PlayMark(src.hovered()) }
        }
        Text(a.title, fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(marathon(a), fontSize = (m.small - .5f).sp, lineHeight = (m.small * 1.35f).sp, color = accent, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Sheet(color: Color, shape: RoundedCornerShape, scale: Float, move: GraphicsLayerScope.() -> Unit) =
    Box(Modifier.fillMaxSize().graphicsLayer { transformOrigin = TransformOrigin(.5f, 0f); scaleX = scale; scaleY = .96f; move() }.background(Nn.Bg, shape).background(color, shape))

/** "12 episode, ±5 jam": perkiraan 24 menit per episode. */
internal fun marathon(a: Anime): String {
    val n = a.eps ?: 0
    if (n < 2 || a.type.equals("Movie", true)) return "Tamat"
    val hours = n * 24 / 60f
    return "$n episode, ±${if (hours < 1) "${n * 24} menit" else "${hours.roundToInt()} jam"}"
}
