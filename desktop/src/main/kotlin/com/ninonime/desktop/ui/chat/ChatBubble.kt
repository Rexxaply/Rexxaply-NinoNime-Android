package com.ninonime.desktop.ui.chat

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.MentionNames
import com.ninonime.app.data.Supa
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.talk.PhotoArt
import com.ninonime.desktop.ui.talk.StickerArt
import com.ninonime.desktop.ui.talk.talkText

/** Yang bisa dilakukan pada satu pesan. */
internal interface BubbleEvents {
    fun reply(m: ChatMsg)
    fun copy(m: ChatMsg)
    fun delete(m: ChatMsg)
    fun jump(id: Long)
    fun sticker(key: String)
    fun tag(t: AnimeTag)
}

/** Satu pesan. Tombol Balas, Salin, dan Hapus muncul saat didekati. [lit] = baru saja dituju; [fresh] = baru masuk. */
@Composable
internal fun ChatBubble(m: ChatMsg, head: Boolean, me: String?, lit: Boolean, fresh: Boolean, on: BubbleEvents) {
    val src = remember { MutableInteractionSource() }
    val glow = remember { Animatable(0f) }; val enter = remember { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(lit) { if (lit) { glow.snapTo(1f); glow.animateTo(0f, tween(1800)) } }
    LaunchedEffect(Unit) { if (enter.value < 1f) enter.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    LaunchedEffect(m.body) { if (Supa.session != null) MentionNames.ensure(ChatFlow.MENTION.findAll(m.body).map { it.groupValues[1] }.toList()) }
    val who = senderOf(m); val end = if (m.mine) Alignment.End else Alignment.Start
    Box(
        Modifier.fillMaxWidth().hoverable(src).drawBehind { if (glow.value > 0f) drawRect(Nn.Gold, alpha = .16f * glow.value) }
            .graphicsLayer { val p = enter.value; alpha = p; translationY = (1 - p) * 30.dp.toPx(); transformOrigin = TransformOrigin(if (m.mine) 1f else 0f, 1f) }
            .padding(horizontal = 8.dp).padding(top = if (head) 14.dp else 6.dp),
    ) {
        Row(Modifier.fillMaxWidth(), if (m.mine) Arrangement.End else Arrangement.Start) {
            if (!m.mine) SideFace(m, who, head)
            Column(Modifier.weight(1f, fill = false).padding(horizontal = 5.dp), horizontalAlignment = end) {
                if (head) ChatHead(m, who, Modifier.padding(bottom = 5.dp))
                if (m.sticker != null) {
                    if (m.replyTo != null) Box(Modifier.widthIn(max = 250.dp).padding(bottom = 5.dp)) { ChatQuote(m) { m.replyTo?.let(on::jump) } }
                    Box(Modifier.press(remember { MutableInteractionSource() }, RoundedCornerShape(14.dp)) { m.sticker?.let(on::sticker) }) { StickerArt(m.sticker.orEmpty(), Looks.moving, Modifier.size(136.dp)) }
                    Text(ChatFlow.clock(m.at), fontSize = 11.5.sp, color = Nn.Mu)
                } else Body(m, me, themeOf(m, who.tier), on)
            }
            if (m.mine) SideFace(m, who, head)
        }
        if (src.hovered()) Tools(m, on)
    }
}

@Composable
private fun Body(m: ChatMsg, me: String?, theme: Int, on: BubbleEvents) {
    val mark = if (!m.mine && ChatFlow.mentions(m.body, me)) Nn.Gold.copy(alpha = .55f) else null
    val pic = m.photo
    Column(Modifier.padding(vertical = 6.dp).widthIn(max = 300.dp).bubble(theme, mark).padding(horizontal = if (pic != null) 5.dp else 13.dp, vertical = if (pic != null) 5.dp else 9.dp), Arrangement.spacedBy(5.dp)) {
        ChatQuote(m) { m.replyTo?.let(on::jump) }
        if (pic != null) PhotoArt(pic, 280.dp)
        val inside = Modifier.padding(horizontal = if (pic != null) 8.dp else 0.dp)
        if (m.body.isNotBlank()) Text(talkText(m.body, m.tags, me, on::tag), inside, fontSize = 14.5.sp, lineHeight = 21.sp, color = Nn.Tx)
        Text(ChatFlow.clock(m.at), inside.align(Alignment.End), fontSize = 11.5.sp, color = Nn.Soft.copy(alpha = .85f))
    }
}

@Composable
private fun BoxScope.Tools(m: ChatMsg, on: BubbleEvents) {
    val shape = RoundedCornerShape(12.dp)
    Row(Modifier.align(if (m.mine) Alignment.TopStart else Alignment.TopEnd).offset(y = (-4).dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(2.dp)) {
        IconBtn("reply", "Balas", size = 34.dp) { on.reply(m) }
        if (m.body.isNotBlank()) IconBtn("copy", "Salin", size = 34.dp) { on.copy(m) }
        if (m.mine) IconBtn("trash", "Hapus", tint = Nn.RedT, size = 34.dp) { on.delete(m) }
    }
}
