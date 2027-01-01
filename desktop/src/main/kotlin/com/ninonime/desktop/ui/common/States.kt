package com.ninonime.desktop.ui.common

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.MascotPick
import com.ninonime.desktop.layout.Fit
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn

/** Kosong atau gagal: apa yang terjadi dan apa yang bisa dilakukan. Pose maskotnya dipilih dari [icon] dan tulisannya (`MascotPick.of`). */
@Composable
fun Notice(title: String, text: String, modifier: Modifier = Modifier, icon: String = "info", action: String? = null, onAction: () -> Unit = {}) = Column(
    modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 48.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp),
) {
    MascotLive(remember(icon, title, text) { MascotPick.of(icon, "$title $text") }, 146.dp, Modifier.padding(bottom = 8.dp))
    Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
    Text(text, Modifier.widthIn(max = 460.dp), fontSize = 14.sp, lineHeight = 21.sp, color = Nn.Mu, textAlign = TextAlign.Center)
    if (action != null) GhostButton(action, Modifier.padding(top = 8.dp), onClick = onAction)
}

/** Kerangka baris kartu selama isinya dimuat. */
@Composable
fun RowSkeleton(title: String, fit: Fit, ratio: Float) {
    val m = LocalMetrics.current
    val pulse by rememberInfiniteTransition().animateFloat(.45f, 1f, infiniteRepeatable(tween(850, easing = LinearEasing), RepeatMode.Reverse))
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHead(title)
        Row(Modifier.graphicsLayer { alpha = pulse }, horizontalArrangement = Arrangement.spacedBy(m.gap.dp)) {
            repeat(fit.count) { Box(Modifier.width(fit.width.dp).aspectRatio(ratio).background(Nn.S1, RoundedCornerShape(m.radius.dp))) }
        }
    }
}
