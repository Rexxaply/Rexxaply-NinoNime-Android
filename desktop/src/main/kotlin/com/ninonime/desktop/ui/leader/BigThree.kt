package com.ninonime.desktop.ui.leader

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.PointerIcon
import androidx.compose.ui.input.pointer.pointerHoverIcon
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.screens.leader.Arc
import com.ninonime.app.ui.screens.leader.FitText
import com.ninonime.app.ui.screens.leader.LevelText
import com.ninonime.app.ui.screens.leader.Moved
import com.ninonime.app.ui.screens.leader.RankChip
import com.ninonime.app.ui.screens.leader.halo
import com.ninonime.app.ui.screens.leader.moveSlot
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.Face
import com.ninonime.desktop.ui.account.number
import com.ninonime.desktop.ui.common.focusGlow
import com.ninonime.desktop.ui.common.hovered

/**
 * Tiga besar halaman penuh, susunannya sama dengan di HP dan tablet (`ui/screens/leader/Podium.kt`): foto berbingkai (2 · 1 · 3), lengkung cahaya,
 * nama, level, label rank berlambang, lalu EXP. Tanpa kartu dan tanpa nameplate. [first] = ukuran foto juara 1; ukuran lainnya mengikutinya.
 */
@Composable
internal fun BigThree(items: List<LeaderEntry>, worn: Map<String, Equipped>, first: Float, modifier: Modifier = Modifier, moves: Map<String, Int> = emptyMap(), onOpen: (String) -> Unit) =
    Row(modifier.widthIn(max = (first * 5.4f).dp).fillMaxWidth(), Arrangement.spacedBy((first * .1f).dp), Alignment.Bottom) {
        // hiasan juara 1 di belakang foto juara lain
        for (rank in listOf(2, 1, 3)) Champion(items.getOrNull(rank - 1), rank, worn, first, items.getOrNull(rank - 1)?.let { moves[it.uid] }, Modifier.weight(if (rank == 1) 1.14f else 1f).zIndex(if (rank == 1) -1f else 0f), onOpen)
    }

@Composable
private fun Champion(e: LeaderEntry?, rank: Int, worn: Map<String, Equipped>, size: Float, move: Int?, modifier: Modifier, onOpen: (String) -> Unit) {
    val first = rank == 1; val face = if (first) size else size * .75f; val fs = size * .13f * (if (first) 1f else .92f)
    val src = remember { MutableInteractionSource() }
    val grow by animateFloatAsState(if (src.hovered()) 1.06f else 1f, spring(dampingRatio = .5f, stiffness = 380f))
    // bukan press(): sudutnya akan memotong pancaran dan daun yang menjulur keluar
    val tap = if (e == null) modifier else modifier.focusGlow(src, RoundedCornerShape(18.dp)).hoverable(src).clickable(src, null, role = Role.Button) { onOpen(e.uid) }.pointerHoverIcon(PointerIcon.Hand)
    Column(tap, horizontalAlignment = Alignment.CenterHorizontally) {
        // bingkai dengan sayap, tentakel, atau kilat menjulur ke atas dan bawah; ruang ini menjaganya tidak menutup nama
        Box(Modifier.padding(top = (face * .30f).dp, bottom = (face * if (first) .28f else .36f).dp).size(face.dp).then(if (first) Modifier.halo() else Modifier), Alignment.Center) {
            if (e == null) Box(Modifier.size(face.dp).background(Color.White.copy(alpha = .08f), CircleShape))
            else Face(remember(e, worn[e.uid]) { Person.of(e, worn[e.uid]) }, face, Modifier.requiredSize((face * 1.5f).dp).graphicsLayer { scaleX = grow; scaleY = grow }, Looks.moving)
            val small = (size * .1f).coerceAtLeast(10.5f)
            Moved(move, small, Modifier.align(Alignment.BottomCenter).offset(y = (size * .08f).dp + moveSlot(small)), dark = true) { Medal(rank, size * .13f, Modifier) }
        }
        Arc(medal(rank))
        if (e != null) {
            val who = remember(e) { Person.of(e, null) }
            Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
                val look = who.look(); val room = Modifier.weight(1f, fill = false)
                if (look == null) FitText(who.name, Color.White, fs * 1.18f, fs * .8f, FontWeight.Bold, room) else NameText(who.name, look, fs * 1.18f, Color.White, room, min = fs * .8f)
                if (who.verified) Verified(fs.toInt())
            }
            LevelText(who.level, fs * .92f, Modifier.padding(top = 1.dp))
            RankChip(who.level, fs * .74f, Modifier.padding(top = 5.dp), emblem = true, animate = true)
            Row(Modifier.padding(top = 8.dp), Arrangement.spacedBy(4.dp), Alignment.Bottom) {
                FitText(number(e.exp), if (first) Nn.Gold else Nn.Tx, size * if (first) .185f else .157f, 11f, FontWeight.Bold, Modifier.weight(1f, fill = false))
                Text("EXP", Modifier.padding(bottom = 2.dp), fontSize = (size * .092f).sp, fontWeight = FontWeight.Bold, color = Nn.Soft, maxLines = 1, softWrap = false)
            }
        }
    }
}

/** Pil medali di bawah foto: mahkota dan nomor peringkat. */
@Composable
private fun Medal(rank: Int, fs: Float, modifier: Modifier) {
    val c = medal(rank)
    Row(
        modifier.background(Nn.Bg, CircleShape).padding(2.dp).background(Brush.verticalGradient(listOf(lerp(c, Color.White, .28f), c)), CircleShape).padding(horizontal = (fs * .62f).dp, vertical = (fs * .14f).dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        Crown((fs * 1.05f).dp)
        Text("$rank", fontSize = fs.sp, lineHeight = (fs * 1.25f).sp, fontWeight = FontWeight.Bold, color = Color(0xFF0B1018), maxLines = 1)
    }
}
