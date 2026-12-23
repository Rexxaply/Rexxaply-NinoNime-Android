package com.ninonime.desktop.ui.update

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.MainButton

/** Daftar perubahan dan dua pilihan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UpdateOffer(notes: List<String>, room: Dp, onInstall: () -> Unit, onLater: () -> Unit) {
    if (notes.isNotEmpty()) Column(Modifier.heightIn(max = room).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        notes.take(8).forEach { n ->
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.padding(top = 1.dp).size(20.dp).background(Nn.Gold.copy(alpha = .16f), CircleShape), Alignment.Center) { Ic("check", size = 12.dp, tint = Nn.Gold) }
                Text(n.substringAfter(": "), fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Soft)
            }
        }
    }
    Text("NinoNime akan tertutup sebentar, lalu terbuka lagi sendiri.", fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Mu)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MainButton("Update", icon = "refresh", onClick = onInstall)
        GhostButton("Nanti", onClick = onLater)
    }
}

@Composable
internal fun UpdateDownload(part: Float, size: Long, onCancel: () -> Unit) {
    val w by animateFloatAsState(part.coerceIn(0f, 1f))
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
        Text("${(part * 100).toInt()}%", fontSize = 30.sp, fontWeight = FontWeight.Bold)
        Text("${megabytes((size * part).toLong())} dari ${megabytes(size)} MB", fontSize = 13.5.sp, color = Nn.Mu)
    }
    Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(4.dp)).background(Nn.S2)) {
        Box(Modifier.fillMaxWidth(w).fillMaxHeight().background(Brush.horizontalGradient(listOf(Nn.Red, Nn.Gold)), RoundedCornerShape(4.dp)))
    }
    GhostButton("Batalkan", onClick = onCancel)
}

@Composable
internal fun UpdateInstall() = Row(horizontalArrangement = Arrangement.spacedBy(16.dp), verticalAlignment = Alignment.CenterVertically) {
    CircularProgressIndicator(Modifier.size(28.dp), Nn.Red, 3.dp)
    Text("Jangan matikan PC-mu. NinoNime tertutup sebentar, lalu terbuka lagi sendiri.", fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Soft)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun UpdateFailed(why: String, onRetry: () -> Unit, onLater: () -> Unit) {
    Text(why, fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Soft)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        MainButton("Coba lagi", icon = "refresh", onClick = onRetry)
        GhostButton("Nanti", onClick = onLater)
    }
}

private fun megabytes(bytes: Long) = bytes / (1 shl 20)
