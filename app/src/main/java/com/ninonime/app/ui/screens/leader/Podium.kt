package com.ninonime.app.ui.screens.leader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentSize
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.screens.CosmeticAvatar
import com.ninonime.app.ui.screens.CrownIcon
import com.ninonime.app.ui.screens.VerifiedBadge
import com.ninonime.app.ui.screens.fmtExp
import com.ninonime.app.ui.theme.Nn

/** Ukuran podium: foto juara 1 dan juara lain, huruf label, dan huruf EXP. */
internal class PodiumSize(val first: Dp, val other: Dp, val label: Float, val exp: Float, val gap: Dp) {
    companion object {
        /** Kartu di Beranda. */
        val Card = PodiumSize(76.dp, 58.dp, 12f, 16f, 4.dp)
        val Phone = PodiumSize(98.dp, 74.dp, 13.5f, 19f, 8.dp)
        val Wide = PodiumSize(132.dp, 98.dp, 17f, 24f, 14.dp)
    }
}

/**
 * Tiga besar halaman Level & Rank, langsung di latar halaman tanpa kartu: foto berbingkai besar (2 · 1 · 3), lengkung cahaya sewarna medalinya,
 * nama, level, label rank berlambang, lalu EXP. Nameplate sengaja tidak dipakai di sini (permintaan Reza), hanya di baris daftar. Juara 1 menonjol karena fotonya lebih besar dan disorot lampu ([lamp], dipasang halamannya).
 */
@Composable
internal fun BigThree(items: List<LeaderEntry>, worn: Map<String, Equipped>?, size: PodiumSize, onOpen: (String) -> Unit, modifier: Modifier = Modifier, moves: Map<String, Int> = emptyMap()) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(size.gap), verticalAlignment = Alignment.Bottom) {
        for (rank in listOf(2, 1, 3)) Champion(items.getOrNull(rank - 1), rank, worn, size, items.getOrNull(rank - 1)?.let { moves[it.uid] }, onOpen, Modifier.weight(if (rank == 1) 1.14f else 1f).zIndex(if (rank == 1) -1f else 0f))          // hiasan juara 1 di belakang foto juara lain
    }
}

@Composable
private fun Champion(e: LeaderEntry?, rank: Int, worn: Map<String, Equipped>?, size: PodiumSize, move: Int?, onOpen: (String) -> Unit, modifier: Modifier) {
    val first = rank == 1; val face = if (first) size.first else size.other
    Column(if (e != null) modifier.tap { onOpen(e.uid) } else modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        // bingkai dengan sayap, tentakel, atau kilat menjulur ke atas dan bawah; ruang ini menjaganya tidak menutup nama
        Box(Modifier.padding(top = face * .30f, bottom = face * (if (first) .28f else .36f)).size(face).then(if (first) Modifier.halo() else Modifier), contentAlignment = Alignment.Center) {
            Box(Modifier.wrapContentSize(Alignment.Center, unbounded = true)) {
                if (e != null) CosmeticAvatar(e.name, e.avatar, e.frame, e.total, e.role, worn?.get(e.uid)?.frame, face, animated = true, hold = worn == null)
                else Box(Modifier.size(face).clip(CircleShape).background(Color.White.copy(alpha = .08f)))
            }
            val small = size.label * .8f
            Moved(move, small, Modifier.align(Alignment.BottomCenter).offset(y = 9.dp + moveSlot(small)), dark = true) { Medal(rank, size.label, Modifier) }
        }
        Arc(medalOf(rank))
        if (e != null) {
            val fs = if (first) size.label else size.label * .92f
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                val look = lookOf("user", e.uid, isMe(e.uid)); val room = Modifier.weight(1f, fill = false)
                if (look == null) FitText(e.name, Color.White, fs * 1.18f, fs * .8f, FontWeight.ExtraBold, room) else NameText(e.name, look, fs * 1.18f, Color.White, room, FontWeight.ExtraBold, min = fs * .8f)
                if (e.verified) VerifiedBadge(fs.dp)
            }
            val lvi = remember(e.total, e.role) { Level.of(e.total, e.role) }
            LevelText(lvi, fs * .92f, Modifier.padding(top = 1.dp))
            RankChip(lvi, fs * .74f, Modifier.padding(top = 5.dp), emblem = true, animate = true)
            Row(Modifier.padding(top = 8.dp), verticalAlignment = Alignment.Bottom) {
                FitText(fmtExp(e.exp), if (first) Nn.Gold else Nn.Tx, if (first) size.exp else size.exp * .85f, 11f, FontWeight.ExtraBold, Modifier.weight(1f, fill = false))
                Spacer(Modifier.width(3.dp))
                Text("EXP", color = Nn.Soft, fontSize = (size.exp * .5f).sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false, modifier = Modifier.padding(bottom = 2.dp))
            }
        }
    }
}

/** Pil medali di bawah foto: mahkota dan nomor peringkat. */
@Composable
private fun Medal(rank: Int, fs: Float, modifier: Modifier) {
    val c = medalOf(rank)
    Row(
        modifier.clip(CircleShape).background(Nn.Bg).padding(2.dp).clip(CircleShape).background(Brush.verticalGradient(listOf(lerp(c, Color.White, .28f), c))).padding(horizontal = (fs * .62f).dp, vertical = (fs * .14f).dp),
        Arrangement.spacedBy(4.dp), Alignment.CenterVertically,
    ) {
        CrownIcon((fs * 1.05f).dp)
        Text("$rank", color = Color(0xFF0B1018), fontSize = fs.sp, lineHeight = (fs * 1.25f).sp, fontWeight = FontWeight.ExtraBold, maxLines = 1)
    }
}
