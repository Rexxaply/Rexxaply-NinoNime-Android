package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.Level
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.NameplateBg
import com.ninonime.app.ui.screens.fmtExp
import com.ninonime.app.ui.screens.rememberNameplateInfo
import com.ninonime.app.ui.theme.Nn

/** Ringkasan akun sendiri berlatar nameplate-nya: rank, posisi, dan berapa EXP lagi untuk naik satu peringkat di periode ini. */
@Composable
internal fun MineCard(board: LeaderBoard?, worn: Equipped?, hold: Boolean, modifier: Modifier = Modifier) {
    val p = Account.profile; val me = board?.me
    val exp = p?.exp ?: 0L; val role = p?.role.orEmpty(); val lvi = Level.of(exp, role)
    val above = if (me == null) null else board?.items?.firstOrNull { it.rank == me.rank - 1 }
    val level = Level.progress(exp, role)
    val part = when {
        me != null && above != null && above.exp > 0 -> me.exp.toFloat() / above.exp
        me != null && me.rank == 1 -> 1f
        else -> level?.let { it.first.toFloat() / it.second } ?: 1f
    }
    val note = when {
        role == "developer" -> "Akun developer tidak ikut peringkat."
        me != null && me.rank == 1 -> "Kamu di puncak"
        me != null && above != null -> "${fmtExp((above.exp - me.exp).coerceAtLeast(1))} EXP lagi untuk naik ke #${above.rank}"
        board != null && me == null -> "Belum ada EXP di periode ini."
        level != null -> "${fmtExp(level.second - level.first)} EXP lagi ke level berikutnya"
        else -> "Level maksimum"
    }
    val shape = RoundedCornerShape(22.dp); val plate = worn?.nameplate
    // posisi (#5) berhenti sebelum gambar nameplate supaya tidak menutupinya
    val art = plate?.let { rememberNameplateInfo(it.staticUrl).reserve } ?: 0f
    Box(modifier.fillMaxWidth().clip(shape).background(Nn.S1)) {
        if (plate != null) NameplateBg(plate, Modifier.matchParentSize(), animated = false)
        Column(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(9.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Box(Modifier.padding(start = 6.dp).size(48.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) {
                        CosmeticAvatar(p?.name?.ifBlank { null } ?: Account.displayName, p?.avatar.orEmpty(), Wallet.frame, exp, role, worn?.frame, 46.dp, hold = hold)
                    }
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    Text(p?.name?.ifBlank { null } ?: Account.displayName, color = Nn.Tx, fontSize = 17.sp, lineHeight = 21.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis, style = onPlate())
                    RankChip(lvi, 10.5f)
                }
                if (me != null) Text("#${me.rank}", color = Nn.Gold, fontSize = 32.sp, lineHeight = 36.sp, fontWeight = FontWeight.ExtraBold, maxLines = 1, softWrap = false, style = onPlate(), modifier = Modifier.padding(end = (art * 200f).coerceAtMost(64f).dp))
            }
            Box(Modifier.fillMaxWidth().height(7.dp).clip(CircleShape).background(Color(0x61000000))) {
                Box(Modifier.fillMaxWidth(part.coerceIn(.02f, 1f)).height(7.dp).clip(CircleShape).background(Brush.horizontalGradient(listOf(Color(0xFFFF7DBA), Nn.Gold))))
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("${fmtExp(me?.exp ?: exp)} EXP", color = Nn.Tx, fontSize = 12.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, style = onPlate())
                Text(note, color = Color(0xFFE6E9F0), fontSize = 12.sp, textAlign = TextAlign.End, maxLines = 2, overflow = TextOverflow.Ellipsis, style = onPlate(), modifier = Modifier.weight(1f))
            }
        }
        Box(Modifier.matchParentSize().border(1.dp, Color.White.copy(alpha = .10f), shape))
    }
}
