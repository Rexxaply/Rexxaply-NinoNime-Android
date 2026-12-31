package com.ninonime.desktop.ui.comment

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Comment
import com.ninonime.app.data.Level
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.social.LocalAuthor
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.leader.Verified
import com.ninonime.desktop.ui.talk.PhotoArt
import com.ninonime.desktop.ui.talk.StickerArt
import com.ninonime.desktop.ui.talk.ago
import com.ninonime.desktop.ui.talk.stickerSize

/** Foto bulat dengan cincin warna rank. Komentar memang tidak membawa bingkai dekorasi. */
@Composable
internal fun RingFace(name: String, avatar: String, exp: Long, role: String, size: Float, modifier: Modifier = Modifier) =
    Box(modifier.size(size.dp).border(2.dp, Level.of(exp, role).color.copy(alpha = .85f), CircleShape).padding(3.5.dp).clip(CircleShape).background(Nn.S2), Alignment.Center) {
        if (avatar.isEmpty()) Text(name.take(1).uppercase().ifEmpty { "?" }, fontSize = (size * .38f).sp, fontWeight = FontWeight.Bold, color = Nn.Gold) else MovingCover(avatar, size, Looks.moving, Modifier.fillMaxSize())
    }

/** Satu komentar atau balasan ([small]). "@nama" hanya tampil bila membalas sebuah balasan. */
@Composable
internal fun CommentRow(c: Comment, small: Boolean, replying: Boolean, onReply: () -> Unit, onDelete: () -> Unit) {
    val open = LocalAuthor.current; val who = { open?.invoke("comment", c.id, c.mine); Unit }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(13.dp)) {
        RingFace(c.name, c.avatar, c.exp, c.role, if (small) 34f else 42f, Modifier.press(remember { MutableInteractionSource() }, CircleShape, open != null, onClick = who))
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalAlignment = Alignment.CenterVertically) {
                NameText(c.name, lookOf("comment", "${c.id}", c.mine), 14f, Nn.Tx, Modifier.weight(1f, fill = false).press(remember { MutableInteractionSource() }, RoundedCornerShape(6.dp), open != null, cut = false, onClick = who))
                if (c.verified) Verified(14)
                Text(ago(c.at), fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1)
            }
            val tag = c.replyTo != null && c.replyTo != c.rootId && c.replyName.isNotEmpty()
            if (tag || c.body.isNotBlank()) Text(
                buildAnnotatedString { if (tag) withStyle(SpanStyle(Nn.Gold, fontWeight = FontWeight.Bold)) { append("@${c.replyName} ") }; append(c.body) }, fontSize = 14.5.sp, lineHeight = 22.sp, color = Nn.Soft,
            )
            c.photo?.let { PhotoArt(it, if (small) 240.dp else 320.dp, Modifier.padding(top = 4.dp)) }
            c.sticker?.let { StickerArt(it, Looks.moving, Modifier.padding(top = 4.dp).stickerSize(it, c.stickerRatio, if (small) 104 else 124)) }
            Row(Modifier.offset(x = (-7).dp), Arrangement.spacedBy(4.dp)) { Small("Balas", replying, onReply); if (c.mine) Small("Hapus", false, onDelete) }
        }
    }
}

@Composable
internal fun Small(text: String, on: Boolean = false, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Text(text, Modifier.press(src, RoundedCornerShape(8.dp), onClick = onClick).padding(horizontal = 7.dp, vertical = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.Gold else if (src.hovered()) Nn.Tx else Nn.Mu)
}
