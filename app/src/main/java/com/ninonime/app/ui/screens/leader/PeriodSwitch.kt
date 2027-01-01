package com.ninonime.app.ui.screens.leader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn

/** [widths] = lebar tiap pilihan. Saklar periode: indikator tebal yang "meregang" — sisi depan bergerak cepat, sisi belakang menyusul (morph ala iOS). */
@Composable
internal fun PeriodSwitch(labels: List<String>, sel: Int, widths: List<Dp> = labels.map { 44.dp }, h: Dp = 30.dp, onSel: (Int) -> Unit) {
    val stops = remember(widths) { widths.runningFold(0f) { sum, w -> sum + w.value } }
    var prev by remember { mutableIntStateOf(sel) }
    val right = sel >= prev
    LaunchedEffect(sel) { prev = sel }
    val left by animateFloatAsState(stops[sel], spring(.78f, if (right) 240f else 560f), label = "indL")
    val rightEdge by animateFloatAsState(stops[sel + 1], spring(.78f, if (right) 560f else 240f), label = "indR")
    Box(Modifier.height(h).width(stops.last().dp).clip(CircleShape).background(Color(0x59000000))) {
        Box(
            Modifier.offset(x = left.dp).width((rightEdge - left).coerceAtLeast(0f).dp).fillMaxHeight().padding(2.dp).clip(CircleShape).background(Nn.Gold),
        )
        Row(Modifier.fillMaxSize()) {
            for ((i, p) in labels.withIndex()) {
                val on = i == sel
                val col by animateFloatAsState(if (on) 1f else 0f, tween(200), label = "swTx")
                Box(
                    Modifier.width(widths[i]).fillMaxHeight().clickable(indication = null, interactionSource = remember { MutableInteractionSource() }) { onSel(i) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(p, fontSize = if (h > 30.dp) 13.sp else 12.sp, fontWeight = FontWeight.ExtraBold, color = lerpColor(Nn.Mu, Color(0xFF0B1018), col), maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

private fun lerpColor(a: Color, b: Color, f: Float) = androidx.compose.ui.graphics.lerp(a, b, f)
