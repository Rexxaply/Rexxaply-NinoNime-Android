package com.ninonime.desktop.ui.leader

import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.Face
import com.ninonime.desktop.ui.account.number
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Tiga besar: juara 2 di kiri, juara 1 di tengah dan paling tinggi, juara 3 di kanan. [big] = ukuran halaman penuh. */
@Composable
internal fun Podium(items: List<LeaderEntry>, worn: Map<String, Equipped>, big: Boolean, modifier: Modifier = Modifier, onOpen: (String) -> Unit) =
    Row(modifier.fillMaxWidth().drawBehind { spotlight() }, Arrangement.spacedBy(if (big) 14.dp else 8.dp, Alignment.CenterHorizontally), Alignment.Bottom) {
        for (rank in listOf(2, 1, 3)) {
            val e = items.getOrNull(rank - 1)
            Box(Modifier.weight(if (rank == 1) 1.12f else 1f, fill = false).widthIn(max = if (big) 270.dp else 210.dp)) { if (e != null) Champion(e, rank, worn[e.uid], big) { onOpen(e.uid) } }
        }
    }

/** Sorot lampu dari atas ke juara 1. */
private fun androidx.compose.ui.graphics.drawscope.DrawScope.spotlight() {
    val w = size.width; val h = size.height
    val cone = Path().apply { moveTo(w * .45f, 0f); lineTo(w * .55f, 0f); lineTo(w * .76f, h); lineTo(w * .24f, h); close() }
    drawPath(cone, Brush.verticalGradient(0f to Color.Transparent, .22f to Teal.copy(alpha = .30f), .6f to Teal.copy(alpha = .10f), 1f to Color.Transparent, startY = 0f, endY = h * .95f))
    drawCircle(Brush.radialGradient(listOf(Color(0xFFF2B33D).copy(alpha = .22f), Color.Transparent), Offset(w / 2, h * .36f), h * .5f), h * .5f, Offset(w / 2, h * .36f))
}

/** Satu juara: foto berbingkai dengan nomor peringkat, label bernameplate, EXP, lalu balok polos sewarna medalinya. */
@Composable
private fun Champion(e: LeaderEntry, rank: Int, worn: Equipped?, big: Boolean, onOpen: () -> Unit) {
    val who = remember(e, worn) { Person.of(e, worn) }
    val src = remember { MutableInteractionSource() }; val over = src.hovered()
    val first = rank == 1; val c = medal(rank)
    val face = if (big) (if (first) 104f else 78f) else if (first) 66f else 50f
    val step = if (big) listOf(112, 82, 62)[rank - 1] else listOf(56, 38, 26)[rank - 1]
    // baloknya naik sedikit saat didekati kursor
    val rise by animateDpAsState(step.dp + if (over) 10.dp else 0.dp, spring(dampingRatio = .5f, stiffness = 380f))
    Column(Modifier.fillMaxWidth().press(src, RoundedCornerShape(18.dp), onClick = onOpen), horizontalAlignment = Alignment.CenterHorizontally) {
        // jarak di bawah foto dilebihkan untuk juara 2 dan 3: bingkai dengan tentakel atau kilat menjulur ke bawah dan tidak boleh menutup nama
        Box(Modifier.padding(top = (face * if (first) .50f else .26f).dp, bottom = (face * if (first) .28f else .40f).dp).size(face.dp), Alignment.Center) {
            Face(who, face, Modifier.requiredSize((face * 1.5f).dp), Looks.moving && (first || over))
            if (first) Crown(if (big) 42.dp else 26.dp, Modifier.align(Alignment.TopCenter).offset(y = (-face * .45f).dp))
            Box(Modifier.align(Alignment.BottomCenter).offset(y = (if (big) 10 else 7).dp).size((if (big) 28 else 20).dp).background(c, CircleShape).border(2.dp, Color(0xFF0D3A4C), CircleShape), Alignment.Center) {
                Text("$rank", fontSize = if (big) 14.sp else 11.sp, lineHeight = if (big) 16.sp else 13.sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1018))
            }
        }
        ChampionLabel(who, if (big) (if (first) 18f else 16.5f) else if (first) 14f else 12.5f, over && Looks.moving)
        Row(Modifier.padding(top = 7.dp, bottom = 8.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
            Text(number(e.exp), fontSize = if (big) (if (first) 25.sp else 21.sp) else if (first) 17.sp else 14.sp, fontWeight = FontWeight.Bold, color = if (first) Nn.Gold else Color.White, maxLines = 1, softWrap = false)
            Text("EXP", Modifier.padding(bottom = 2.dp), fontSize = if (big) 12.sp else 10.5.sp, fontWeight = FontWeight.Bold, color = Nn.Soft)
        }
        Block(c, rise, if (big) 14.dp else 8.dp)
    }
}

/** Balok podium polos: permukaan atas menyala (trapesium), sisi depan memudar ke bawah. */
@Composable
private fun Block(c: Color, height: Dp, cap: Dp) = Box(
    Modifier.fillMaxWidth().height(height + cap).drawBehind {
        val w = size.width; val top = cap.toPx(); val cut = w * .07f; val line = 1.5.dp.toPx(); val h = size.height
        drawPath(Path().apply { moveTo(cut, 0f); lineTo(w - cut, 0f); lineTo(w, top); lineTo(0f, top); close() }, c.copy(alpha = .85f))
        drawLine(Color.White.copy(alpha = .6f), Offset(cut, 0f), Offset(w - cut, 0f), 1.dp.toPx())
        drawRect(Brush.verticalGradient(listOf(c.copy(alpha = .50f), c.copy(alpha = .12f)), top, h), Offset(0f, top), Size(w, h - top))
        val side = Brush.verticalGradient(listOf(c.copy(alpha = .8f), c.copy(alpha = .13f)), top, h)
        drawRect(side, Offset(0f, top), Size(line, h - top)); drawRect(side, Offset(w - line, top), Size(line, h - top))
        drawRect(c, Offset(0f, top), Size(w, line))
    },
)
