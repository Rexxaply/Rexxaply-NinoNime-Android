package com.ninonime.desktop.ui.leader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderRules
import com.ninonime.app.ui.screens.leader.ChaseBar
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.number

/** Peringkat sendiri yang menempel di bawah daftar: satu kalimat jarak ke peringkat di atasnya, lalu barisnya. Belum masuk = tidak tampil. */
@Composable
internal fun MineBar(board: LeaderBoard?, worn: Map<String, Equipped>, pad: Float, moves: Map<String, Int>, onOpen: (String) -> Unit) {
    val me = board?.me
    if (me == null && Account.profile == null) return
    val who = if (me != null) Person.of(me, worn[me.uid]) else Person.me()
    val items = board?.items.orEmpty()
    val above = me?.let { m -> items.firstOrNull { it.rank == m.rank - 1 } }
    val line = LeaderRules.mineLine(me?.rank, me?.exp ?: 0L, above?.exp, items.lastOrNull()?.exp, board != null, Leader.failed, who.role, above?.name, ::number)
    Box(
        Modifier.fillMaxWidth().drawBehind {
            // garis dan bayangan halus di atas batasnya
            val h = 14.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80000000)), -h, 0f), Offset(0f, -h), Size(size.width, h))
            drawRect(Nn.Line, Offset.Zero, Size(size.width, 1.dp.toPx()))
        }.padding(horizontal = pad.dp).padding(top = 11.dp, bottom = 16.dp),
        Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = ROW_MAX.dp).fillMaxWidth(), Arrangement.spacedBy(8.dp)) {
            Text(line, Modifier.padding(horizontal = 4.dp), fontSize = 13.sp, lineHeight = 17.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            LeaderRules.chase(me?.rank, me?.exp ?: 0L, above?.exp)?.let { ChaseBar(it, Modifier.padding(horizontal = 4.dp)) }
            RankRow(who, me?.rank, me?.exp, tile = true, move = moves[who.uid]) { onOpen(who.uid) }
        }
    }
}
