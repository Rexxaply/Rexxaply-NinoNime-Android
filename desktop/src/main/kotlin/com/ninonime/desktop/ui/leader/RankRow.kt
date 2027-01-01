package com.ninonime.desktop.ui.leader

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.LeaderRules
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.screens.leader.LevelText
import com.ninonime.app.ui.screens.leader.Moved
import com.ninonime.app.ui.screens.leader.RankChip
import com.ninonime.app.ui.screens.leader.onPlate
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.account.Face
import com.ninonime.desktop.ui.account.number
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private val RowShape = RoundedCornerShape(18.dp)

/**
 * Baris peringkat halaman penuh, susunannya sama dengan `MemberRow` di HP: nomor, foto, nama dengan label rank berlambang di bawahnya, lalu EXP dan
 * level di kanan. Nameplate dan bingkainya bergerak saat didekati kursor. [exp] null = belum punya peringkat. [tile] = baris sendiri yang menempel di
 * bawah: nomornya di kotak emas, jadi tanda "Kamu" tidak perlu.
 */
@Composable
internal fun RankRow(who: Person, rank: Int?, exp: Long?, tile: Boolean = false, move: Int? = null, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val over = src.hovered(); val alive = over && Looks.moving
    val lift by animateColorAsState(if (over) Color.White.copy(alpha = .06f) else Color.White.clear())
    val mine = who.mine || tile; val plate = who.worn.nameplate
    Box(Modifier.fillMaxWidth().height(68.dp).press(src, RowShape, onClick = onClick).clip(RowShape).background(Nn.S1).border(if (mine) 2.dp else 1.dp, if (mine) Nn.Gold else if (plate != null) Color.White.copy(alpha = .09f) else Nn.Line, RowShape)) {
        plate?.let { NameplateStrip(it, Modifier.matchParentSize(), alive) }
        Row(Modifier.fillMaxSize().background(lift).padding(horizontal = 14.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            if (rank != null && tile) MaybeMoved(move) { Box(Modifier.size(44.dp, if (move == null) 44.dp else 36.dp).background(Nn.Gold, RoundedCornerShape(12.dp)), Alignment.Center) {
                Text("#$rank", fontSize = (LeaderRules.rankSize("$rank") + 1f).sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A1200), maxLines = 1, softWrap = false)
            } } else if (rank != null) MaybeMoved(move) { Text("$rank", Modifier.width(30.dp), fontSize = LeaderRules.rankSize("$rank").sp, fontWeight = FontWeight.Bold, color = Nn.Soft, textAlign = TextAlign.Center, maxLines = 1, softWrap = false, lineHeight = 20.sp) }
            Box(Modifier.size(56.dp), Alignment.Center) { Face(who, 42f, Modifier.requiredSize(63.dp), alive) }
            Column(Modifier.weight(1f), Arrangement.spacedBy(5.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    NameText(who.name, who.look(), 15f, Nn.Tx, Modifier.weight(1f, fill = false), style = onPlate(), lineHeight = 19.sp)
                    if (who.verified) Verified(15)
                    if (who.mine && !tile) Text("Kamu", Modifier.background(Nn.Gold, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp), fontSize = 11.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A1200), maxLines = 1, softWrap = false)
                }
                RankChip(who.level, 9.5f, emblem = true)
            }
            // di atas gambar nameplate angkanya diberi alas gelap kecil; nameplate-nya sendiri tidak digelapkan
            Column(if (plate != null) Modifier.background(Color(0x8C06080E), RoundedCornerShape(11.dp)).padding(horizontal = 9.dp, vertical = 5.dp) else Modifier, horizontalAlignment = Alignment.End) {
                if (exp != null) Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.Bottom) {
                    Text(number(exp), fontSize = 15.5.sp, lineHeight = 19.sp, fontWeight = FontWeight.Bold, color = if (mine) Nn.Gold else Nn.Tx, maxLines = 1, softWrap = false)
                    Text("EXP", fontSize = 10.5.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, maxLines = 1, softWrap = false)
                }
                LevelText(who.level, 12.5f)
            }
        }
    }
}

@Composable
private fun MaybeMoved(move: Int?, number: @Composable () -> Unit) = if (move == null) number() else Moved(move, 11f, content = number)
