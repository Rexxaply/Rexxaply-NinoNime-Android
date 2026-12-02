package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import java.time.OffsetDateTime
import java.time.ZoneOffset

/** Bagian bersama tab Panel developer (kartu, judul bagian, tombol kecil, format ukuran & waktu). */
@Composable
internal fun DevCard(content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
}

@Composable
internal fun DevHead(t: String) {
    Text(t.uppercase(), style = MaterialTheme.typography.labelSmall, color = Nn.Mu, letterSpacing = 1.2.sp, modifier = Modifier.padding(start = 4.dp, top = 22.dp, bottom = 8.dp))
}

@Composable
internal fun DevBtn(text: String, tint: Color = Nn.Tx, onClick: () -> Unit) {
    Box(Modifier.clip(RoundedCornerShape(10.dp)).background(Nn.S2).clickable(onClick = onClick).padding(horizontal = 12.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Text(text, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}

@Composable
internal fun DevChip(text: String, tint: Color) {
    Text(text, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = tint, modifier = Modifier.clip(RoundedCornerShape(8.dp)).background(tint.copy(alpha = .14f)).padding(horizontal = 8.dp, vertical = 3.dp))
}

internal fun fmtBytes(b: Long): String = when {
    b < 1_048_576 -> "%.0f KB".format(b / 1024.0)
    b < 1_073_741_824 -> "%.1f MB".format(b / 1_048_576.0)
    else -> "%.2f GB".format(b / 1_073_741_824.0)
}

private val BLN = listOf("Jan", "Feb", "Mar", "Apr", "Mei", "Jun", "Jul", "Agu", "Sep", "Okt", "Nov", "Des")

/** "3 Des, 14.05" dalam WIB. */
internal fun fmtWhen(iso: String?): String {
    val t = runCatching { OffsetDateTime.parse(iso) }.getOrNull() ?: return ""
    val d = t.withOffsetSameInstant(ZoneOffset.ofHours(7))
    return "%d %s, %02d.%02d".format(d.dayOfMonth, BLN[d.monthValue - 1], d.hour, d.minute)
}
