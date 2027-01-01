package com.ninonime.desktop.ui.chat

import com.ninonime.app.ui.common.Paper
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.StickerConfig
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.rememberImage
import com.ninonime.desktop.ui.talk.StickerArt

/** Kutipan pesan yang dibalas, di dalam bubble. Klik = melompat ke pesan aslinya. */
@Composable
internal fun ChatQuote(m: ChatMsg, paper: Boolean = false, onJump: () -> Unit) {
    if (m.replyTo == null) return
    val gone = m.replyName == null
    Row(Modifier.press(remember { MutableInteractionSource() }, RoundedCornerShape(10.dp), !gone, onClick = onJump).background(if (paper) Paper.QUOTE else Color.White.copy(alpha = .08f)), verticalAlignment = Alignment.CenterVertically) {
        Lines(
            if (gone) "Pesan" else m.replyName.orEmpty(),
            if (gone) "Pesan yang dibalas sudah dihapus" else if (m.replySticker != null) GiphyRules.label(m.replySticker) else m.replyBody?.takeIf { it.isNotBlank() } ?: if (m.replyPhoto != null) "Foto" else "",
            Modifier.weight(1f, fill = false),
        )
        (m.replySticker ?: m.replyPhoto)?.let { Thumb(it, m.replySticker != null) }
    }
}

/** Yang sedang dibalas, di atas kolom tulis. */
@Composable
internal fun ReplyStrip(m: ChatMsg, onCancel: () -> Unit) = Row(Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1), verticalAlignment = Alignment.CenterVertically) {
    Lines(if (m.mine) "Membalas dirimu sendiri" else "Membalas ${m.name}", if (m.sticker != null) GiphyRules.label(m.sticker) else m.body.ifBlank { "Foto" }, Modifier.weight(1f))
    (m.sticker ?: m.photo?.key)?.let { Thumb(it, m.sticker != null) }
    IconBtn("x", "Batal membalas", tint = Nn.Mu, size = 38.dp, onClick = onCancel)
}

@Composable
private fun Lines(title: String, text: String, modifier: Modifier) = Row(modifier, verticalAlignment = Alignment.CenterVertically) {
    Box(Modifier.width(3.dp).height(42.dp).background(Nn.Gold))
    Column(Modifier.padding(horizontal = 10.dp, vertical = 5.dp), Arrangement.spacedBy(1.dp)) {
        Text(title, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(text, fontSize = 12.5.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

@Composable
private fun Thumb(key: String, whole: Boolean) {
    if (GiphyRules.isGif(key)) { StickerArt(key, false, Modifier.padding(end = 7.dp).size(34.dp)); return }
    val img by rememberImage(StickerConfig.url(key), 60f)
    Box(Modifier.padding(end = 7.dp).size(34.dp).clip(RoundedCornerShape(7.dp))) { img?.let { Image(it, null, Modifier.size(34.dp), contentScale = if (whole) ContentScale.Fit else ContentScale.Crop) } }
}
