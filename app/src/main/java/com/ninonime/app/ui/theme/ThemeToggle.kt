package com.ninonime.app.ui.theme

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ThemeMode
import kotlinx.coroutines.launch
import kotlin.math.cos
import kotlin.math.sin

/**
 * Ikon Matahari ↔ Bulan digambar dengan Canvas (tanpa aset). [moon] 0 = Matahari, 1 = Bulan:
 * sinar menyusut & memudar, lingkaran "penggigit" bergeser masuk memotong bulatan menjadi bulan sabit.
 */
@Composable
fun SunMoonIcon(moon: Float, color: Color, modifier: Modifier = Modifier, size: Dp = 22.dp) {
    // offscreen agar potongan BlendMode.Clear hanya melubangi ikon, bukan latar di belakangnya
    Canvas(modifier.size(size).graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
        val c = center
        val r = this.size.minDimension / 2f
        val core = r * (0.42f + 0.16f * moon)          // bulan sedikit lebih besar dari inti matahari
        // sinar (8): memendek dan memudar saat menjadi bulan
        val rays = 1f - moon
        if (rays > 0.01f) for (i in 0 until 8) {
            val a = Math.toRadians(i * 45.0)
            val inner = core + r * 0.14f
            val outer = inner + r * 0.26f * rays
            drawLine(
                color.copy(alpha = color.alpha * rays), Offset(c.x + inner * cos(a).toFloat(), c.y + inner * sin(a).toFloat()),
                Offset(c.x + outer * cos(a).toFloat(), c.y + outer * sin(a).toFloat()), strokeWidth = r * 0.14f, cap = StrokeCap.Round,
            )
        }
        drawCircle(color, core, c)
        // penggigit: dari luar kanan-atas bergeser ke dalam → bulan sabit
        if (moon > 0.01f) {
            val d = core * (1.6f - 0.95f * moon)
            drawCircle(Color.Black, core * 0.92f, Offset(c.x + d * 0.72f, c.y - d * 0.72f), blendMode = BlendMode.Clear)
        }
    }
}

/**
 * Tombol pil Matahari ↔ Bulan. Ketuk = ganti Gelap/Terang seketika; ikon berputar 0→180° dengan pegas (~380 ms) dan membal tipis,
 * latar pil bertransisi warna (emas lembut saat Matahari, biru malam saat Bulan).
 */
@Composable
fun ThemeToggle(modifier: Modifier = Modifier) {
    val dark = NnTheme.dark
    val moon = remember { Animatable(if (dark) 1f else 0f) }
    val pop = remember { Animatable(1f) }
    LaunchedEffect(dark) {
        val target = if (dark) 1f else 0f
        if (moon.value == target) return@LaunchedEffect
        pop.snapTo(0.85f)
        kotlinx.coroutines.coroutineScope {
            launch { moon.animateTo(target, spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMediumLow)) }
            launch { pop.animateTo(1f, spring(dampingRatio = 0.45f, stiffness = Spring.StiffnessMedium)) }
        }
    }
    val bg by animateColorAsState(if (dark) Color(0xFF1B2230) else Color(0xFFFCE9C2), tween(380, easing = FastOutSlowInEasing), label = "ttBg")
    val edge by animateColorAsState(if (dark) Color(0xFF2E3A52) else Color(0xFFF2D28A), tween(380), label = "ttEdge")
    val fg = lerp(Color(0xFFD99A1E), Color(0xFFE6ECF5), moon.value)
    Box(
        modifier.size(width = 64.dp, height = 40.dp).clip(CircleShape).background(bg).border(1.dp, edge, CircleShape)
            .clickable(role = Role.Switch) { ThemePrefs.set(ThemeMode.toggled(dark)) }
            .semantics { contentDescription = if (dark) "Mode gelap aktif, ketuk untuk mode terang" else "Mode terang aktif, ketuk untuk mode gelap" },
        contentAlignment = Alignment.Center,
    ) {
        SunMoonIcon(
            moon.value, fg,
            Modifier.graphicsLayer { rotationZ = moon.value * 180f; scaleX = pop.value; scaleY = pop.value },
        )
    }
}

/** Kartu "Tampilan" di Akun: tombol Matahari ↔ Bulan + pilihan Gelap · Terang · Ikuti Sistem. */
@Composable
fun ThemeCard(modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(Nn.S1).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f)) {
                Text("Tema aplikasi", style = MaterialTheme.typography.titleSmall)
                Text(
                    when (ThemePrefs.mode) {
                        ThemeMode.DARK -> "Mode Gelap · nyaman untuk menonton malam"
                        ThemeMode.LIGHT -> "Mode Terang · bersih untuk siang hari"
                        ThemeMode.SYSTEM -> "Mengikuti tema HP (${if (NnTheme.dark) "gelap" else "terang"})"
                    },
                    style = MaterialTheme.typography.bodySmall,
                )
            }
            ThemeToggle()
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (m in ThemeMode.entries) {
                val on = ThemePrefs.mode == m
                Text(
                    m.label, fontSize = 13.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, color = if (on) Nn.RedT else Nn.Soft, maxLines = 1,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).background(if (on) Color(0x29E0242B) else Nn.S2)
                        .clickable { ThemePrefs.set(m) }.padding(vertical = 10.dp),
                )
            }
        }
    }
}
