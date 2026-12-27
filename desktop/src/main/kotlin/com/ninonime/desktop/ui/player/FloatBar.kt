package com.ninonime.desktop.ui.player

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.EpCode
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Selama videonya melayang: apa yang diputar, dan cara membawanya kembali atau menutupnya dari dalam aplikasi. */
@Composable
fun FloatBar(modifier: Modifier = Modifier) = AnimatedVisibility(Player.open && Player.floating, modifier, enter = fadeIn() + slideInVertically { it / 2 }, exit = fadeOut() + slideOutVertically { it / 2 }) {
    val a = Player.model?.anime
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(18.dp)
    if (a != null) Row(
        Modifier.widthIn(max = 380.dp).press(src, shape) { Player.toggleFloat() }.background(if (src.hovered()) Nn.Line else Nn.S2).border(1.dp, Nn.Line, shape).padding(8.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        Box(Modifier.size(38.dp, 57.dp).clip(RoundedCornerShape(9.dp))) { Cover(coverOf(a), null, 38f, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f, fill = false), Arrangement.spacedBy(3.dp)) {
            Text(a.title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val ep = if (Player.episode > 0 && Player.episodes?.single != true) (Player.episodes?.label(Player.episode) ?: EpCode.label(a.category, Player.episode)) + ", " else ""
            Text(ep + "klik untuk kembali ke sini", fontSize = 12.5.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        IconBtn("x", "Tutup mini player", tint = Nn.Soft) { Player.close() }
    }
}
