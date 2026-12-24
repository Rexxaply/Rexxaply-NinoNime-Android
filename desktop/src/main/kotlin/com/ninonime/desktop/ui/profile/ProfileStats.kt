package com.ninonime.desktop.ui.profile

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.ui.screens.StatIcon
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.Plate
import com.ninonime.desktop.ui.account.number

private val Ink = Color(0xFF080C14)

/**
 * Level, EXP, dan streak dengan susunan yang sama seperti di tablet: ikon, angka, lalu nama kecil, tiga kolom sejajar bersekat tipis.
 * Dengan nameplate, ketiganya berdiri di atas lapisan gelap yang sama pekatnya dan gambarnya terlihat di sisi kanan yang kosong,
 * jadi tulisannya terbaca di nameplate terang maupun gelap dan di tema profil apa pun.
 */
@Composable
internal fun StatCard(level: Int, exp: Long, streak: Int?, plate: CosmeticItem?, modifier: Modifier = Modifier, base: Color = LocalSkin.current.panel) {
    val k = LocalSkin.current
    val big = if (plate != null) Color.White else k.text
    val small = if (plate != null) Color.White.copy(alpha = .74f) else k.soft
    val line = if (plate != null) Color.White.copy(alpha = .22f) else k.line
    Box(modifier.fillMaxWidth().height(80.dp).clip(PanelShape).background(if (plate != null) Nn.S1 else base)) {
        if (plate != null) {
            Plate(plate, Modifier.matchParentSize())
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Ink.copy(alpha = .60f), .50f to Ink.copy(alpha = .66f), .76f to Ink.copy(alpha = .84f), .90f to Ink.copy(alpha = .40f), 1f to Ink.copy(alpha = .10f))))
        }
        Row(Modifier.fillMaxWidth(if (plate != null) .78f else 1f).fillMaxHeight().padding(horizontal = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Stat("level", "$level", "LEVEL", big, small, Modifier.weight(1f))
            Split(line)
            Stat("exp", number(exp), "EXP", big, small, Modifier.weight(1.25f), if (exp >= 1_000_000) 14.5f else 17f)
            Split(line)
            Stat("streak", streak?.toString() ?: "—", "STREAK", big, small, Modifier.weight(1f))
        }
    }
}

@Composable
private fun Stat(icon: String, value: String, name: String, big: Color, small: Color, modifier: Modifier, size: Float = 17f) =
    Column(modifier, Arrangement.spacedBy(1.dp), Alignment.CenterHorizontally) {
        StatIcon(icon, 18.dp)
        Text(value, fontSize = size.sp, lineHeight = 22.sp, fontWeight = FontWeight.ExtraBold, color = big, maxLines = 1, softWrap = false)
        Text(name, fontSize = 9.5.sp, lineHeight = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp, color = small, maxLines = 1, softWrap = false)
    }

@Composable
private fun Split(color: Color) = Box(Modifier.width(1.dp).height(36.dp).background(Brush.verticalGradient(listOf(Color.Transparent, color, Color.Transparent))))
