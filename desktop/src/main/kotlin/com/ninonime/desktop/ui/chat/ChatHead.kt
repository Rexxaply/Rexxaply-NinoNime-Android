package com.ninonime.desktop.ui.chat

import com.ninonime.app.data.BubbleFeat
import com.ninonime.app.ui.common.TesterPill
import com.ninonime.app.data.Testers
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Style
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.screens.RankFrame
import com.ninonime.app.ui.screens.SovTheme
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.social.LocalAuthor
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.account.Face
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.leader.Verified
import com.ninonime.desktop.ui.talk.RolePill

private const val FACE = 36f
/** Lebar tempat foto beserta bingkainya. */
internal const val SIDE = FACE * 1.5f

/** Pengirim pesan. Pesan sendiri mengikuti dekorasi yang sedang dipakai, orang lain mengikuti yang dibawa pesannya. */
@Composable
internal fun senderOf(m: ChatMsg): Person {
    if (m.mine) return Person.me()
    val frame = m.cf?.let { Cosmetics.itemCache[it] }?.takeIf { it.type == Cosmetics.FRAME }
    return remember(m, frame) { Person("", false, m.name, m.username, m.avatar, m.frame, m.exp, m.role, Equipped(frame = frame), m.verified) }
}

/** Tema bubble: pilihan pengirim bila ada, selain itu rank-nya. */
internal fun themeOf(m: ChatMsg, tier: Int): Int = if (m.mine) Style.chatOr(tier) else m.sChat.takeIf { it in 0 until BubbleFeat.COUNT } ?: tier

@Composable
internal fun SideFace(m: ChatMsg, who: Person, head: Boolean) {
    val open = LocalAuthor.current
    if (!head) Spacer(Modifier.width(SIDE.dp))
    else Box(Modifier.press(remember { MutableInteractionSource() }, CircleShape, open != null) { open?.invoke("chat", m.id, m.mine) }) { Face(who, FACE) }
}

/** Nama, centang, DEV/MOD, dan rank beserta levelnya. */
@Composable
internal fun ChatHead(m: ChatMsg, who: Person, modifier: Modifier = Modifier) {
    val open = LocalAuthor.current; val l = who.level
    val label = (if (m.mine) Style.labelOr(who.tier) else m.sLabel.takeIf { it >= 0 } ?: who.tier).takeIf { it < 8 } ?: who.tier
    Row(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
        NameText(
            if (m.mine) "Kamu" else m.name, lookOf("name", m.username, m.mine), 13f, if (m.mine) Nn.Tx else l.color,
            Modifier.weight(1f, fill = false).press(remember { MutableInteractionSource() }, RoundedCornerShape(6.dp), open != null, cut = false) { open?.invoke("chat", m.id, m.mine) },
        )
        if (m.verified) Verified(14)
        RolePill(m.role)
        if (Testers.has(m.username)) TesterPill()
        RankFrame(label, "Lv. ${l.lv}", height = 30.dp, animate = false, emblem = true)
    }
}

/** Pemisah hari. */
@Composable
internal fun DayLine(text: String) = Box(Modifier.fillMaxWidth().padding(vertical = 10.dp), Alignment.Center) {
    Text(text, Modifier.background(Nn.S1, CircleShape).padding(horizontal = 13.dp, vertical = 4.dp), fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
}

/** Garis di atas pesan belum dibaca pertama. */
@Composable
internal fun NewLine(n: Int) = Row(Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp), Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
    Box(Modifier.weight(1f).height(1.dp).background(Nn.Gold.copy(alpha = .35f)))
    Text(if (n > 0) "$n pesan belum dibaca" else "Pesan baru", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
    Box(Modifier.weight(1f).height(1.dp).background(Nn.Gold.copy(alpha = .35f)))
}
