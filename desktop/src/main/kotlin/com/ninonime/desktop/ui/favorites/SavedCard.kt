package com.ninonime.desktop.ui.favorites

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpState
import com.ninonime.app.data.fmtScore
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Badge
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.PlayMark
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt
import com.ninonime.desktop.ui.common.titled

private val Seen = Color(0xFFF7A8C4)

/** Sampul seperti di HP: NEW di sudut kiri atas, skor di kanan atas, episode terbaru dan tanda tamat di bawah. */
@Composable
internal fun SavedCard(r: SavedRow, width: Float, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val shape = RoundedCornerShape(m.radius.dp)
    val a = r.anime; val top = r.ep?.rows?.firstOrNull(); val score = fmtScore(a.score)
    Column(modifier.press(src, titled(m.radius), onClick = onClick), Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).tilt(shape)) {
            Cover(coverOf(a), null, width, Modifier.fillMaxSize())
            if (top != null || a.category == ContentCategory.DONGHUA) Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.4f).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xCC000000)))))
            Row(Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                if (top != null) Text(EpCode.eps(a.category, top.n), fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = if (EpState.watched(a.id, top.n)) Seen else Color.White, maxLines = 1)
                if (r.ep?.tamat == true) Text("Tamat", fontSize = (m.small - 1).sp, fontWeight = FontWeight.Bold, color = Nn.Ok, maxLines = 1)
                else if (a.category == ContentCategory.DONGHUA) Text("Donghua", fontSize = (m.small - 1).sp, fontWeight = FontWeight.Bold, color = Color(0xFF4FD1C5), maxLines = 1)
            }
            PlayMark(over)
            if (r.isNew) Text("NEW", Modifier.background(Nn.Red, RoundedCornerShape(bottomEnd = 10.dp)).padding(horizontal = 11.dp, vertical = 5.dp), fontSize = 11.5.sp, letterSpacing = .6.sp, fontWeight = FontWeight.Bold)
            if (score.isNotEmpty()) Badge(score, Modifier.align(Alignment.TopEnd).padding(7.dp))
        }
        Text(a.title, Modifier.padding(horizontal = 2.dp), fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (over) Nn.RedT else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
