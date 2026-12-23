package com.ninonime.desktop.ui.drama

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.source.drama.DramaCountries
import com.ninonime.app.data.source.drama.DramaCountry
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Look
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private val paints = listOf(
    0xFFE0444A to 0xFF7A1C22, 0xFF4B7BEC to 0xFF1E2F6B, 0xFFE8728F to 0xFF7B2141, 0xFF3FA7A0 to 0xFF14474A, 0xFFE79A3C to 0xFF7A4213, 0xFFD94A3A to 0xFF6B1F16, 0xFF8E6BD8 to 0xFF3A2470,
).map { Color(it.first) to Color(it.second) }

/** Jelajahi menurut negara asal. */
@Composable
fun CountryRow(onPick: (String) -> Unit) {
    val fit = LocalMetrics.current.ranks
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Dari negara mana?", "country", Look.of("drama").accent)
        DragRow("Negara", DramaCountries.ALL, fit, { it.code }) { c, i -> CountryCard(c, paints[i % paints.size]) { onPick(c.code) } }
    }
}

@Composable
private fun CountryCard(c: DramaCountry, paint: Pair<Color, Color>, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val p by animateFloatAsState(if (src.hovered()) 1f else 0f, spring(dampingRatio = .5f, stiffness = 260f))
    Box(Modifier.fillMaxWidth().height((m.ranks.width * .5f).coerceIn(84f, 170f).dp).press(src, RoundedCornerShape((m.radius * 1.2f).dp), onClick = onClick).background(Brush.linearGradient(listOf(paint.first, paint.second)))) {
        Text(c.code, Modifier.align(Alignment.BottomEnd).graphicsLayer { translationX = 8.dp.toPx() - 6.dp.toPx() * p; translationY = 18.dp.toPx() - 10.dp.toPx() * p; rotationZ = -8f + 4f * p; alpha = .28f + .2f * p }, fontSize = (m.ranks.width * .36f).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
        Text(c.name, Modifier.padding(16.dp), fontSize = (m.h2 * .95f).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)
    }
}
