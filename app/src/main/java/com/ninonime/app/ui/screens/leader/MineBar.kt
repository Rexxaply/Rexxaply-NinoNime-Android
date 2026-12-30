package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Leader
import com.ninonime.app.data.LeaderBoard
import com.ninonime.app.data.LeaderRules
import com.ninonime.app.data.Level
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.MemberRow
import com.ninonime.app.ui.theme.Nn

/**
 * Peringkat sendiri yang menempel di bawah daftar, bentuknya sama dengan baris lain. Diletakkan sesudah daftarnya (bukan di atasnya), jadi baris
 * terakhir tidak pernah tertutup. Peringkatnya dari `me` di nn_leaderboard, yang tetap terisi walau di luar 50 besar. Belum masuk = tidak tampil.
 * [max] = lebar terbesar barisnya, sama dengan daftar di atasnya.
 */
@Composable
internal fun MineBar(board: LeaderBoard?, worn: Equipped?, hold: Boolean, max: Dp, onOpen: (String) -> Unit, modifier: Modifier = Modifier, inner: PaddingValues = PaddingValues()) {
    val uid = Supa.session?.userId ?: return
    val p = Account.profile; val me = board?.me
    if (p == null && me == null) return
    val total = me?.total ?: p?.exp ?: 0L; val role = me?.role ?: p?.role.orEmpty()
    val lvi = remember(total, role) { Level.of(total, role) }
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
        MemberRow(
            me?.let { "${it.rank}" } ?: "-", name, me?.verified ?: p?.verified ?: false, lvi, me?.exp ?: 0L, worn?.nameplate, Modifier.widthIn(max = max).tap { onOpen(uid) }, mine = true,
            note = LeaderRules.mineNote(me != null, board != null, Leader.failed, role),
        ) {
            CosmeticAvatar(name, me?.avatar ?: p?.avatar.orEmpty(), me?.frame ?: Wallet.frame, total, role, worn?.frame, 40.dp, animated = true, hold = hold)
        }
    }
}
