package com.ninonime.desktop.ui.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.ui.screens.RankTier
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.theme.Nn

/**
 * Label juara di bawah fotonya: nameplate tampil terang memenuhi label (gambarnya di kanan), nama dan rank di kiri di atas bayangan tipis.
 * Garis tepi dan permata di kedua sisi berwarna ranknya. Tanpa nameplate = latar rank polos.
 */
@Composable
internal fun ChampionLabel(who: Person, fs: Float, move: Boolean) {
    val t = RankTier.ALL[who.tier.coerceIn(0, RankTier.ALL.size - 1)]
    val shape = RoundedCornerShape((fs * .95f).dp)
    val shade = LocalTextStyle.current.copy(shadow = Shadow(Color.Black.copy(alpha = .85f), Offset(0f, 1f), 5f))
    Box(Modifier.fillMaxWidth().height((fs * 3.6f).dp).drawBehind {
        val r = 4.dp.toPx(); val cy = size.height / 2
        for (cx in floatArrayOf(0f, size.width)) drawPath(Path().apply { moveTo(cx, cy - r); lineTo(cx + r, cy); lineTo(cx, cy + r); lineTo(cx - r, cy); close() }, t.border1)
    }.clip(shape).background(Brush.verticalGradient(listOf(t.bgStart, t.bgEnd)))) {
        who.worn.nameplate?.let {
            NameplateStrip(it, Modifier.matchParentSize(), move)
            Box(Modifier.matchParentSize().background(Brush.horizontalGradient(0f to Color(0x9E06080E), .55f to Color(0x4D06080E), .85f to Color.Transparent)))
        }
        Column(Modifier.fillMaxSize().padding(horizontal = (fs * .7f).dp), Arrangement.Center) {
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(who.name, Modifier.weight(1f, fill = false), fontSize = fs.sp, lineHeight = (fs * 1.3f).sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis, style = shade)
                if (who.verified) Verified((fs * .95f).toInt())
                if (who.mine) Box(Modifier.size(7.dp).background(Nn.Gold, CircleShape))
            }
            // nama rank panjang mengecil dulu, baru dipotong
            val line = "${who.level.rank.uppercase()} Lv.${who.level.lv}"
            var size by remember(line, fs) { mutableFloatStateOf(fs * .66f) }
            Text(line, fontSize = size.sp, lineHeight = (fs * .95f).sp, fontWeight = FontWeight.Bold, color = t.border1, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, style = shade, onTextLayout = { if (it.hasVisualOverflow && size > 6f) size = (size - .4f).coerceAtLeast(6f) })
        }
        Box(Modifier.matchParentSize().border(1.5.dp, Brush.horizontalGradient(listOf(t.border1, t.border2, t.border1)), shape))
    }
}
