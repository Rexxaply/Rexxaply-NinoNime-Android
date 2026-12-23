package com.ninonime.desktop.ui.komik

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikItem
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.Fit
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Yang paling banyak dibaca, dijajarkan seperti buku di rak: sampulnya utuh, tepi halamannya terlihat di kanan, dan bukunya terangkat saat disorot. */
@Composable
internal fun BookRow(items: List<KomikItem>, onOpen: (KomikItem) -> Unit) {
    val m = LocalMetrics.current
    val fit = Fit(if (m.compact) 2 else (m.posters.count - 2).coerceIn(3, 7), 0f).let { val room = m.content - 2 * m.pad; Fit(it.count, (room - m.gap * (it.count - 1)) / it.count) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Paling banyak dibaca", "hot", Nn.Gold) { Comics.query = Comics.query.copy(q = "", type = "", sort = "popular", genres = emptyList()); Comics.tab = ComicTab.FIND }
        Box {
            // papan raknya
            Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = (m.pad * .6f).dp).height(10.dp).background(Brush.verticalGradient(listOf(Color(0xFF344159), Nn.S2)), RoundedCornerShape(4.dp)))
            DragRow("Paling banyak dibaca", items, fit, { it.src + it.id }, Modifier.padding(bottom = 9.dp)) { c, i -> Book(c, i + 1, fit.width) { onOpen(c) } }
        }
    }
}

@Composable
private fun Book(c: KomikItem, rank: Int, width: Float, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val lift by animateFloatAsState(if (src.hovered()) 1f else 0f, spring(dampingRatio = .6f, stiffness = 320f))
    val left = RoundedCornerShape(topStart = 5.dp, bottomStart = 5.dp, topEnd = 2.dp, bottomEnd = 2.dp)
    Box(Modifier.fillMaxWidth().padding(top = 16.dp).graphicsLayer { translationY = -12.dp.toPx() * lift; rotationZ = -1.2f * lift }.press(src, left, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().aspectRatio(.69f)) {
            Box(Modifier.weight(1f).fillMaxHeight().clip(left)) {
                Cover(remember(c) { ComicFetch.cover(c.src, c.cover) }, null, width, Modifier.fillMaxSize())
                // lipatan punggung buku
                Box(Modifier.fillMaxHeight().width((width * .06f).dp).background(Brush.horizontalGradient(listOf(Color.White.copy(alpha = .16f), Color.Black.copy(alpha = .30f), Color.Transparent))))
                Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().fillMaxHeight(.42f).background(Brush.verticalGradient(listOf(Color.Transparent, Color(0xF20B1018)))))
                Column(Modifier.align(Alignment.BottomStart).padding(start = (width * .09f).dp, end = 10.dp, bottom = 12.dp)) {
                    Text("$rank", fontSize = (width * .2f).coerceIn(28f, 60f).sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
                    Text(c.title, fontSize = m.small.sp, lineHeight = (m.small * 1.3f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
            // tepi halaman
            Canvas(Modifier.padding(vertical = 5.dp).fillMaxHeight().width((width * .035f).coerceIn(5f, 11f).dp)) {
                drawRect(Color(0xFFE9E3D3)); val n = 5
                for (i in 1..n) drawLine(Color(0xFFB9B19D), Offset(size.width * i / (n + 1), 0f), Offset(size.width * i / (n + 1), size.height), 1f)
            }
        }
    }
}
