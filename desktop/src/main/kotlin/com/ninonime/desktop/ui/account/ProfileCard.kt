package com.ninonime.desktop.ui.account

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.NameLooks
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.NameText
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Kartu di puncak halaman Akun: avatar berbingkai, nama, label rank, dan sisa EXP. */
@Composable
fun ProfileCard(onOpen: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) Nn.S2 else Nn.S1)
    val p = Account.profile
    val lv = Level.of(p?.exp ?: 0, p?.role.orEmpty())
    val left = Level.progress(p?.exp ?: 0, p?.role.orEmpty())
    val shape = RoundedCornerShape(24.dp)
    Box(Modifier.fillMaxWidth().press(src, shape, onClick = onOpen).background(bg)) {
        Looks.equipped.nameplate?.let { Plate(it, Modifier.matchParentSize()) }
        Row(Modifier.padding(if (m.compact) 14.dp else 22.dp), Arrangement.spacedBy(if (m.compact) 12.dp else 22.dp), Alignment.CenterVertically) {
            Avatar(if (m.compact) 64f else 92f)
            Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(9.dp), verticalAlignment = Alignment.CenterVertically) {
                    NameText(Account.displayName, NameLooks.mine, m.h2 * 1.05f, Nn.Tx, Modifier.weight(1f, fill = false))
                    when (p?.role) { "developer" -> RoleTag("DEV", Nn.Gold); "moderator" -> RoleTag("MOD", Color(0xFF6FC3F2)) }
                }
                Text(listOfNotNull(Account.username?.takeIf { it.isNotBlank() }?.let { "@$it" }, Supa.session?.email?.takeIf { !m.compact }).joinToString("   "), fontSize = 13.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (p != null) RankLabel(lv, if (m.compact) 38f else 46f)
                Box(Modifier.widthIn(max = 420.dp).fillMaxWidth().height(6.dp).clip(CircleShape).background(Color.White.copy(alpha = .16f))) {
                    Box(Modifier.fillMaxWidth(left?.let { (it.first.toFloat() / it.second).coerceIn(.02f, 1f) } ?: 1f).fillMaxHeight().background(lv.color))
                }
                Row(Modifier.widthIn(max = 420.dp).fillMaxWidth(), Arrangement.SpaceBetween) {
                    Text("Level ${lv.lv}", fontSize = 12.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, softWrap = false)
                    Text(left?.let { "${number(it.second - it.first)} EXP lagi" + if (m.compact) "" else " ke level ${lv.lv + 1}" } ?: "Level tertinggi", fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1)
                }
            }
            if (!m.compact) Ic("chev", size = 18.dp, tint = Nn.Mu)
        }
    }
}

@Composable
internal fun RoleTag(text: String, color: Color) = Text(text, Modifier.border(1.dp, color.copy(alpha = .6f), RoundedCornerShape(6.dp)).padding(horizontal = 6.dp, vertical = 1.dp), fontSize = 10.5.sp, letterSpacing = .6.sp, fontWeight = FontWeight.Bold, color = color)

internal fun number(n: Long): String = java.text.NumberFormat.getIntegerInstance(java.util.Locale("id", "ID")).format(n)
