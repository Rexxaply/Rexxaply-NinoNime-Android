package com.ninonime.desktop.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.PresenceBook
import com.ninonime.desktop.social.Announce
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.press

@Composable
internal fun ChatTop(online: Int, onClose: () -> Unit) = Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, bottom = 8.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
    Column(Modifier.weight(1f)) {
        Text("Chat Publik", fontSize = 18.sp, fontWeight = FontWeight.Bold)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
            if (online > 0) Box(Modifier.size(7.dp).background(Nn.Ok, CircleShape))
            Text(if (online > 0) "$online online" else "Pesan disimpan 30 hari", fontSize = 12.5.sp, color = if (online > 0) Nn.Ok else Nn.Mu)
        }
    }
    ChatLook()
    IconBtn("x", "Tutup chat", tint = Nn.Mu, onClick = onClose)
}

/** Pengumuman developer; klik untuk membaca utuh. */
@Composable
internal fun ChatPin() {
    var a by remember { mutableStateOf<Announce?>(null) }; var open by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) { a = Announce.now() }
    val now = a ?: return
    Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 8.dp).press(remember { MutableInteractionSource() }, RoundedCornerShape(14.dp)) { open = !open }.background(Nn.Gold.copy(alpha = .12f)).padding(start = 13.dp, top = 8.dp, bottom = 8.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
        Ic("bell", size = 18.dp, tint = Nn.Gold)
        Column(Modifier.weight(1f)) {
            Text(now.title, fontSize = 14.sp, lineHeight = 20.sp, fontWeight = FontWeight.Bold, maxLines = if (open) 6 else 1, overflow = TextOverflow.Ellipsis)
            if (open && now.body.isNotBlank()) Text(now.body, fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Soft)
        }
        IconBtn("x", "Sembunyikan 24 jam", tint = Nn.Mu, size = 38.dp) { now.hide(); a = null }
    }
}

/** Siapa yang sedang mengetik. Tempatnya selalu ada supaya kolom tulisnya tidak naik turun. */
@Composable
internal fun TypingLine(l: List<PresenceBook.Typer>) = Box(Modifier.fillMaxWidth().height(20.dp).padding(horizontal = 16.dp), Alignment.CenterStart) {
    if (l.isNotEmpty()) Text(when (l.size) { 1 -> "${l[0].name} sedang mengetik…"; 2 -> "${l[0].name} dan ${l[1].name} sedang mengetik…"; else -> "${l.size} orang sedang mengetik…" }, fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
}
