package com.ninonime.desktop.ui.drama

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.source.drama.DramaShelf
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.BackPill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/**
 * Menu khusus Drama & Film di atas gambar. Di jendela lebar sebaris dengan kolom cari, selain itu tepat di bawahnya. Latarnya baru muncul
 * setelah banner tergulir, supaya kolom cari tetap terbaca di atas kartu.
 */
@Composable
internal fun DramaBar(shown: () -> Float, onBrowse: (String) -> Unit, onCountry: () -> Unit, onGenre: () -> Unit) {
    val m = LocalMetrics.current
    val inline = m.content >= 1250
    Box(Modifier.fillMaxWidth().height(m.topBar.dp).graphicsLayer { alpha = shown() }.background(Nn.Bg.copy(alpha = .95f)))
    Row(
        Modifier.padding(start = (m.pad - 4).dp, top = (if (inline) 8f else m.topBar + 4).dp).graphicsLayer { if (!inline) { alpha = 1 - shown(); translationY = -20.dp.toPx() * shown() } },
        Arrangement.spacedBy(2.dp), Alignment.CenterVertically,
    ) {
        if (LocalNavigator.current.stack.size > 1) BackPill(Modifier.padding(end = 8.dp))
        BarItem("Film") { onBrowse(DramaShelf.LATEST_MOVIES.kind) }
        BarItem("Serial") { onBrowse(DramaShelf.LATEST_SERIES.kind) }
        BarItem("Negara", onCountry)
        BarItem("Genre", onGenre)
    }
}

@Composable
private fun BarItem(text: String, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val over = src.hovered()
    val color by animateColorAsState(if (over) Nn.Tx else Nn.Tx.copy(alpha = .82f))
    val line = animateFloatAsState(if (over) 1f else 0f)
    Box(Modifier.height(40.dp).press(src, RoundedCornerShape(10.dp), onClick = onClick).padding(horizontal = 12.dp).drawBehind {
        val w = size.width * line.value
        drawRoundRect(Nn.Red, Offset((size.width - w) / 2, size.height - 7.dp.toPx()), Size(w, 3.dp.toPx()), CornerRadius(2.dp.toPx()))
    }, Alignment.Center) { Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1) }
}
