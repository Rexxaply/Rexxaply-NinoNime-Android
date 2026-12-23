package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.Level
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.CrownIcon
import com.ninonime.app.ui.screens.LocalFxOn
import com.ninonime.app.ui.screens.RankBadge
import com.ninonime.app.ui.screens.fmtExp
import com.ninonime.app.ui.screens.fxTick
import com.ninonime.app.ui.screens.rememberFxTick
import com.ninonime.app.ui.theme.Nn

/** Ukuran podium. [blocks] = tinggi balok juara 1, 2, 3. */
internal class PodiumSize(val first: Dp, val other: Dp, val blocks: List<Dp>, val label: Float, val exp: Float, val gap: Dp, val crown: Dp) {
    companion object {
        val Phone = PodiumSize(84.dp, 62.dp, listOf(92.dp, 66.dp, 50.dp), 13.5f, 19f, 6.dp, 32.dp)
        val Wide = PodiumSize(112.dp, 82.dp, listOf(138.dp, 102.dp, 78.dp), 17f, 24f, 8.dp, 44.dp)
    }
}

/**
 * Kartu "The Big 3" halaman Level & Rank: latar teal dengan sorotan lampu ke juara 1, judul bermahkota + tag periode, dan podium 2 · 1 · 3.
 * Tiap kolom: foto berbingkai dengan nomor peringkat, label bernameplate, EXP besar, lalu balok polos sewarna medalinya.
 */
@Composable
internal fun BigThree(items: List<LeaderEntry>, periodLabel: String, worn: Map<String, Equipped>?, size: PodiumSize, onOpen: (String) -> Unit, modifier: Modifier = Modifier) {
    val shape = RoundedCornerShape(26.dp)
    val tick = rememberFxTick(); val fxOn = LocalFxOn.current // satu jam efek bersama; dibaca hanya saat menggambar
    Column(
        modifier.clip(shape).background(TEAL_BACK).border(1.dp, TEAL.copy(alpha = .38f), shape)
            .drawBehind { spotlight(fxTick(tick, fxOn) * 0.04f) },
    ) {
        Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 14.dp, top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            CrownIcon(21.dp)
            Spacer(Modifier.width(8.dp))
            Text("The Big 3", color = Nn.Tx, fontSize = 16.sp, fontWeight = FontWeight.ExtraBold, modifier = Modifier.weight(1f))
            Text(
                periodLabel, color = Color(0xFFE6F7FB), fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
                modifier = Modifier.clip(CircleShape).background(Color(0x6B051018)).padding(horizontal = 11.dp, vertical = 4.dp),
            )
        }
        Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.spacedBy(size.gap), verticalAlignment = Alignment.Bottom) {
            for (rank in listOf(2, 1, 3)) Champion(items.getOrNull(rank - 1), rank, worn, size, onOpen, Modifier.weight(if (rank == 1) 1.14f else 1f))
        }
    }
}

@Composable
private fun Champion(e: LeaderEntry?, rank: Int, worn: Map<String, Equipped>?, size: PodiumSize, onOpen: (String) -> Unit, modifier: Modifier) {
    val first = rank == 1; val face = if (first) size.first else size.other
    Column(if (e != null) modifier.tap { onOpen(e.uid) } else modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // jarak di bawah foto dilebihkan untuk juara 2 dan 3: bingkai dengan tentakel atau kilat menjulur ke bawah dan tidak boleh menutup nama
        Box(Modifier.padding(top = face * (if (first) .52f else .28f), bottom = face * (if (first) .28f else .40f)).size(face), contentAlignment = Alignment.Center) {
            Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) {
                if (e != null) CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, worn?.get(e.uid)?.frame, face, animated = true, hold = worn == null)
                else Box(Modifier.size(face).clip(CircleShape).background(Color.White.copy(alpha = .08f)))
            }
            if (first) CrownIcon(size.crown, Modifier.align(Alignment.TopCenter).offset(y = -face * .46f))
            RankBadge(rank, Modifier.align(Alignment.BottomCenter).offset(y = 8.dp), (size.label * 1.75f).dp)
        }
        if (e != null) {
            val fs = if (first) size.label else size.label * .92f
            ChampionLabel(e, remember(e.total, e.role) { Level.of(e.total, e.role) }, worn?.get(e.uid)?.nameplate, fs, Modifier.fillMaxWidth().padding(horizontal = 2.dp))
            Row(Modifier.padding(top = 6.dp, bottom = 7.dp), verticalAlignment = Alignment.Bottom) {
                FitText(fmtExp(e.exp), if (first) Nn.Gold else Nn.Tx, if (first) size.exp else size.exp * .85f, 11f, FontWeight.ExtraBold, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(3.dp))
                Text("EXP", color = Nn.Soft, fontSize = (size.exp * .5f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
        Block(medalOf(rank), size.blocks[rank - 1])
    }
}

/** Balok podium polos: permukaan atas menyala (trapesium), sisi depan memudar ke bawah. */
@Composable
private fun Block(c: Color, height: Dp) = Box(
    Modifier.fillMaxWidth().height(height + 9.dp).drawBehind {
        val w = size.width; val cap = 9.dp.toPx(); val inset = w * .07f; val line = 1.5.dp.toPx()
        drawPath(Path().apply { moveTo(inset, 0f); lineTo(w - inset, 0f); lineTo(w, cap); lineTo(0f, cap); close() }, c.copy(alpha = .85f))
        drawLine(Color.White.copy(alpha = .6f), Offset(inset, 0f), Offset(w - inset, 0f), 1.dp.toPx())
        val front = Size(w, size.height - cap)
        drawRect(Brush.verticalGradient(listOf(c.copy(alpha = .50f), c.copy(alpha = .12f)), cap, size.height), Offset(0f, cap), front)
        val side = Brush.verticalGradient(listOf(c.copy(alpha = .8f), c.copy(alpha = .13f)), cap, size.height)
        drawRect(side, Offset(0f, cap), Size(line, front.height)); drawRect(side, Offset(w - line, cap), Size(line, front.height))
        drawRect(c, Offset(0f, cap), Size(w, line))
    },
)
