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
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderEntry
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.theme.clear
import com.ninonime.desktop.ui.account.Face
import com.ninonime.desktop.ui.account.RankLabel
import com.ninonime.desktop.ui.account.number
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private val RowShape = RoundedCornerShape(16.dp)

/**
 * Satu baris peringkat berlatar nameplate pemakainya; nameplate dan bingkainya bergerak saat didekati kursor.
 * Level dan EXP tidak pernah ditulis dalam satu kalimat: keduanya angka, jadi mudah tertukar. [wide] = label rank, level, dan EXP di kolomnya
 * masing-masing. Selain itu levelnya di kotak kecil dan EXP di sebelahnya, di bawah nama: sisi kanan milik gambar nameplate.
 */
@Composable
internal fun LeaderRow(e: LeaderEntry, worn: Equipped?, wide: Boolean, plain: Color, onClick: () -> Unit) {
    val who = remember(e, worn) { Person.of(e, worn) }
    val src = remember { MutableInteractionSource() }; val over = src.hovered(); val move = over && Looks.moving
    val lift by animateColorAsState(if (over) Color.White.copy(alpha = .07f) else Color.White.clear())
    val plate = who.worn.nameplate
    Box(Modifier.fillMaxWidth().height(70.dp).press(src, RowShape, onClick = onClick).clip(RowShape).background(plain).border(if (who.mine) 2.dp else 1.dp, if (who.mine) Nn.Gold else if (who.worn.nameplate != null) Color.White.copy(alpha = .09f) else Nn.Line, RowShape)) {
        plate?.let { NameplateStrip(it, Modifier.matchParentSize(), move) }
        Row(Modifier.fillMaxSize().background(lift).padding(start = 14.dp, end = 18.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text(if (e.rank > 0) "${e.rank}" else "–", Modifier.width(32.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = if (e.rank in 1..3) medal(e.rank) else Nn.Soft, textAlign = TextAlign.Center, maxLines = 1)
            Box(Modifier.size(58.dp), Alignment.Center) { Face(who, 40f, Modifier.requiredSize(60.dp), move) }
            Column(Modifier.weight(1f).padding(end = if (!wide && plate != null) 70.dp else 0.dp), Arrangement.spacedBy(if (wide) 2.dp else 4.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(who.name, Modifier.weight(1f, fill = false), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (who.verified) Verified(15)
                    if (who.mine) Text("Kamu", Modifier.background(Nn.Gold, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp), fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Color(0xFF1A1200), maxLines = 1, softWrap = false)
                }
                if (!wide) Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("Level ${who.level.lv}", Modifier.background(Color.Black.copy(alpha = .38f), RoundedCornerShape(6.dp)).padding(horizontal = 7.dp, vertical = 1.dp), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1, softWrap = false)
                    Text("${number(e.exp)} EXP", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, softWrap = false)
                } else if (who.username.isNotBlank()) Text("@${who.username}", fontSize = 12.5.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            if (wide) {
                Box(Modifier.width(170.dp), Alignment.CenterStart) { RankLabel(who.level, 34f) }
                Figure("${who.level.lv}", "Level", Color.White, Modifier.width(52.dp))
                Figure(number(e.exp), "EXP", Nn.Gold, Modifier.width(100.dp))
                // tempat gambar nameplate, supaya tidak tertimpa tulisan
                Box(Modifier.width(190.dp))
            }
        }
    }
}

/** Angka dengan namanya di bawah. */
@Composable
private fun Figure(value: String, name: String, color: Color, modifier: Modifier) = Column(modifier, horizontalAlignment = Alignment.End) {
    Text(value, fontSize = 16.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, softWrap = false)
    Text(name, fontSize = 11.sp, color = Nn.Soft, maxLines = 1, softWrap = false)
}

@Composable
internal fun Verified(size: Int) = Box(Modifier.size(size.dp).background(Color(0xFF0A84FF), CircleShape), Alignment.Center) { Ic("check", "Terverifikasi", (size * .62f).dp, Color.White) }
