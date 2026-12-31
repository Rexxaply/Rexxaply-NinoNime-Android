package com.ninonime.desktop.ui.comment

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.Discussion
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.Social
import com.ninonime.app.data.Supa
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.DragRow
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.leader.Verified
import com.ninonime.desktop.ui.talk.ago

/** Diskusi terbaru dari semua judul, di bawah Beranda. Tidak tampil selama belum ada isinya. */
@Composable
internal fun DiscussSection() {
    val nav = LocalNavigator.current
    var list by remember { mutableStateOf(Social.discussCache) }
    LaunchedEffect(Unit) { if (Supa.session != null) runCatching { Social.discussions(limit = 20) }.onSuccess { list = it; Social.discussCache = it } }
    list?.takeIf { it.isNotEmpty() }?.let { DiscussRow(it, { nav.go(Route.Discuss) }) { d -> nav.discuss(d) } }
}

/** Membuka utasnya; data cadangan yang tidak punya utas membuka komentar di halaman Info. */
internal fun Navigator.discuss(d: Discussion) { if (d.threaded) { Social.keep(d); go(Route.Thread(d.c.id)) } else { CommentJump.set(d.animeId, d.episode); open(d.anime) } }

@Composable
internal fun DiscussRow(list: List<Discussion>, onAll: () -> Unit, onOpen: (Discussion) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle("Diskusi", "talk", Nn.Gold, onAll)
    DragRow("Diskusi", list.take(12), LocalMetrics.current.tickets, { it.c.id }) { d, _ -> DiscussCard(d, 3, Modifier.height(238.dp)) { onOpen(d) } }
}

/** Kartu diskusi: judul yang dibicarakan, penulis, isinya, dan jumlah balasan. */
@Composable
internal fun DiscussCard(d: Discussion, lines: Int, modifier: Modifier = Modifier, onOpen: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val shape = RoundedCornerShape(20.dp); val c = d.c
    Column(modifier.fillMaxWidth().press(src, shape, onClick = onOpen).background(if (src.hovered()) Nn.S2 else Nn.S1).border(1.dp, Nn.Line, shape).padding(16.dp), Arrangement.spacedBy(11.dp)) {
        AboutLine(d)
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            RingFace(c.name, c.avatar, c.exp, c.role, 36f)
            Column {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) { NameText(c.name, lookOf("comment", "${c.id}", c.mine), 14f, Nn.Tx, Modifier.weight(1f, fill = false)); if (c.verified) Verified(14) }
                Text(ago(c.at), fontSize = 12.5.sp, color = Nn.Mu)
            }
        }
        Text(c.body.ifBlank { if (c.sticker == null) "Mengirim foto" else "Mengirim ${if (GiphyRules.isGif(c.sticker)) "GIF" else "stiker"}" }, fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Soft, maxLines = lines, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.weight(1f, fill = false))
        Text(if (c.replies > 0) "${c.replies} balasan" else "Belum dibalas", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (c.replies > 0) Nn.Gold else Nn.Mu)
    }
}

/** Sampul kecil, judul, dan ruangnya. */
@Composable
internal fun AboutLine(d: Discussion) = Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.size(26.dp, 36.dp).clip(RoundedCornerShape(6.dp))) { Cover(d.cover, null, 26f, Modifier.fillMaxSize()) }
    Text(d.title.ifEmpty { "Anime" }, Modifier.weight(1f, fill = false), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(d.room, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.RedT, maxLines = 1)
}
