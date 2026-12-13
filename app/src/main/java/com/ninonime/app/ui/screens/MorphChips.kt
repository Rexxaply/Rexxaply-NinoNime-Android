package com.ninonime.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.theme.Nn
import kotlinx.coroutines.launch

/**
 * Deretan chip berlebar berbeda dengan pil merah yang berubah bentuk (morph) saat pindah: sisi depan melaju dulu, sisi belakang menyusul.
 * Sama gayanya dengan [LvTabs] (pil mengerut di tengah jalan seperti Ninokuu); letak tiap chip diukur supaya pil mengikuti lebar chip tujuan. [plain] = tanpa latar tiap chip (untuk wadah yang sudah berlatar).
 */
@Composable
internal fun MorphChips(items: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, plain: Boolean = false,
    pill: Color = Nn.Red, activeFg: Color = Color.White, idleFg: Color = Nn.Mu, idleBg: Color = Nn.S1, border: Color = Nn.Line,
    padH: androidx.compose.ui.unit.Dp = 14.dp, padV: androidx.compose.ui.unit.Dp = 7.dp, gap: androidx.compose.ui.unit.Dp = 8.dp, fontSize: androidx.compose.ui.unit.TextUnit = 12.5.sp,
    onSel: (String) -> Unit,
) {
    val pos = remember { mutableStateMapOf<String, Pair<Float, Float>>() }      // nilai chip -> (x, lebar) dalam Row; kunci usang dibuang saat daftar chip berubah
    val l = remember { Animatable(0f) }
    val r = remember { Animatable(0f) }
    val idx = items.indexOfFirst { it.first == selected }.coerceAtLeast(0)
    val keys = items.map { it.first }
    val target = keys.getOrNull(idx)?.let { pos[it] }
    LaunchedEffect(keys) { pos.keys.retainAll(keys.toSet()) }
    LaunchedEffect(idx, target) {
        val (x, w) = target ?: return@LaunchedEffect
        if (r.value <= 0f) { l.snapTo(x); r.snapTo(x + w); return@LaunchedEffect }
        val right = x + w > r.value
        launch { l.animateTo(x, spring(.8f, if (right) 520f else 300f)) }
        launch { r.animateTo(x + w, spring(.8f, if (right) 300f else 520f)) }
    }
    // seberapa banyak chip [v] tertutup kapsul (0..1); sebelum kapsul pertama diletakkan, chip terpilih dianggap tertutup penuh
    fun cover(x: Float, w: Float, v: String): Float =
        if (r.value <= l.value) (if (v == selected) 1f else 0f) else ((minOf(r.value, x + w) - maxOf(l.value, x)) / w.coerceAtLeast(1f)).coerceIn(0f, 1f)
    Row(
        modifier.drawBehind {
            val line = 1.dp.toPx()
            // kotak tiap chip memudar saat tertutup kapsul → tidak ada "kotak ganda" di dalam kapsul yang sedang lewat
            if (!plain) items.forEach { (v0, _) -> val (x, w) = pos[v0] ?: return@forEach
                val a = 1f - cover(x, w, v0)
                drawRoundRect(idleBg.copy(alpha = idleBg.alpha * a), Offset(x, 0f), Size(w, size.height), CornerRadius(size.height / 2))
                drawRoundRect(border.copy(alpha = border.alpha * a), Offset(x + line / 2, line / 2), Size(w - line, size.height - line), CornerRadius(size.height / 2), style = Stroke(line))
            }
            if (r.value > l.value) drawRoundRect(pill, Offset(l.value, 0f), Size(r.value - l.value, size.height), CornerRadius(size.height / 2))
        },
        horizontalArrangement = Arrangement.spacedBy(gap),
    ) {
        items.forEach { (v, label) -> key(v) {
            val fg = pos[v]?.let { (x, w) -> androidx.compose.ui.graphics.lerp(idleFg, activeFg, cover(x, w, v)) } ?: if (v == selected) activeFg else idleFg
            Text(
                label, fontSize = fontSize, fontWeight = FontWeight.SemiBold, color = fg,
                modifier = Modifier.onGloballyPositioned { pos[v] = it.positionInParent().x to it.size.width.toFloat() }
                    .clip(androidx.compose.foundation.shape.CircleShape)
                    .clickable(remember { MutableInteractionSource() }, null) { onSel(v) }.padding(horizontal = padH, vertical = padV),
            )
        } }
    }
}
