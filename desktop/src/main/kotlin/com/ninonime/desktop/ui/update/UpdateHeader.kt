package com.ninonime.desktop.ui.update

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.update.UpdateStep

/** Ikon NinoNime dengan lingkaran cahaya yang menyebar, judul, dan perpindahan versinya. */
@Composable
internal fun UpdateHeader(current: String, next: String, step: UpdateStep) {
    val wave by rememberInfiniteTransition().animateFloat(0f, 1f, infiniteRepeatable(tween(3600, easing = LinearEasing), RepeatMode.Restart))
    Row(
        Modifier.fillMaxWidth().height(148.dp).clipToBounds().background(Brush.linearGradient(listOf(Color(0xFFB3161D), Color(0xFF5E1420), Color(0xFF1B1626)))).drawBehind {
            val c = Offset(72.dp.toPx(), size.height / 2)
            for (i in 0..2) { val t = (wave + i / 3f) % 1f; drawCircle(Color.White.copy(alpha = .20f * (1 - t)), 40.dp.toPx() + 190.dp.toPx() * t, c, style = Stroke(1.5.dp.toPx())) }
        }.padding(horizontal = 28.dp),
        Arrangement.spacedBy(20.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(88.dp).background(Nn.Bg.copy(alpha = .55f), RoundedCornerShape(24.dp)), Alignment.Center) { Image(Art.icon, null, Modifier.size(58.dp)) }
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            val title = when (step) { UpdateStep.Offer -> "Versi baru sudah siap"; is UpdateStep.Downloading -> "Mengunduh"; UpdateStep.Installing -> "Memasang"; is UpdateStep.Failed -> "Belum berhasil" }
            Text(title, fontSize = 23.sp, lineHeight = 28.sp, fontWeight = FontWeight.Bold, color = Color.White)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(current, fontSize = 15.sp, color = Color.White.copy(alpha = .75f))
                Ic("chev", size = 15.dp, tint = Color.White.copy(alpha = .75f))
                Text(next, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
            }
        }
    }
}
