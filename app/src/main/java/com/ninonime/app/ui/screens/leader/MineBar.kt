package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderRules
import com.ninonime.app.data.Level
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.MemberRow
import com.ninonime.app.ui.screens.fmtExp
import com.ninonime.app.ui.theme.Nn

/**
 * Peringkat sendiri yang menempel di bawah daftar: satu kalimat jarak ke peringkat di atasnya, lalu baris yang bentuknya sama dengan baris lain. Diletakkan sesudah daftarnya (bukan di atasnya), jadi baris
 * terakhir tidak pernah tertutup. Peringkatnya dari `me` di nn_leaderboard, yang tetap terisi walau di luar 50 besar. Belum masuk = tidak tampil.
 * [max] = lebar terbesar barisnya, sama dengan daftar di atasnya.
 */
@Composable
internal fun MineBar(board: LeaderBoard?, worn: Equipped?, hold: Boolean, max: Dp, onOpen: (String) -> Unit, modifier: Modifier = Modifier, inner: PaddingValues = PaddingValues(), move: Int? = null) {
    val uid = Supa.session?.userId ?: return
    val p = Account.profile; val me = board?.me
    if (p == null && me == null) return
    val total = me?.total ?: p?.exp ?: 0L; val role = me?.role ?: p?.role.orEmpty()
    val lvi = remember(total, role) { Level.of(total, role) }
    val items = board?.items.orEmpty()
    val above = me?.let { m -> items.firstOrNull { it.rank == m.rank - 1 } }
    val line = LeaderRules.mineLine(me?.rank, me?.exp ?: 0L, above?.exp, items.lastOrNull()?.exp, board != null, Leader.failed, role, above?.name, ::fmtExp)
    val name = me?.name ?: p?.name?.ifBlank { null } ?: Account.displayName
    Box(
        modifier.fillMaxWidth().drawBehind {
            // garis dan bayangan halus di atas batasnya
            val h = 14.dp.toPx()
            drawRect(Brush.verticalGradient(listOf(Color.Transparent, Color(0x80000000)), -h, 0f), Offset(0f, -h), Size(size.width, h))
            drawRect(Nn.Line, Offset.Zero, Size(size.width, 1.dp.toPx()))
        }.padding(inner).navigationBarsPadding().padding(top = 11.dp, bottom = 10.dp),
        contentAlignment = Alignment.TopCenter,
    ) {
        Column(Modifier.widthIn(max = max).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(line, color = Nn.Soft, fontSize = 12.5.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.padding(horizontal = 4.dp))
            LeaderRules.chase(me?.rank, me?.exp ?: 0L, above?.exp)?.let { ChaseBar(it, Modifier.padding(horizontal = 4.dp)) }
            MemberRow(me?.let { "#${it.rank}" }, name, me?.verified ?: p?.verified ?: false, lvi, me?.exp, worn?.nameplate, Modifier.tap { onOpen(uid) }, mine = true, tile = true, look = NameLooks.mine, move = move) {
                CosmeticAvatar(name, me?.avatar ?: p?.avatar.orEmpty(), me?.frame ?: Wallet.frame, total, role, worn?.frame, 42.dp, animated = true, hold = hold)
            }
        }
    }
}
