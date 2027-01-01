package com.ninonime.desktop.ui.chat

import androidx.compose.foundation.layout.width
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.app.ui.common.ShareCard
import com.ninonime.app.data.ChatShare
import com.ninonime.app.ui.common.Paper
import com.ninonime.app.data.BubbleFeat
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntRect
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.round
import androidx.compose.ui.unit.roundToIntRect
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.MentionNames
import com.ninonime.app.data.Supa
import com.ninonime.desktop.account.Looks
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.MenuSpot
import com.ninonime.desktop.ui.common.RiseMenu
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.rightPress
import com.ninonime.desktop.ui.talk.PhotoArt
import com.ninonime.desktop.ui.talk.StickerArt
import com.ninonime.desktop.ui.talk.stickerSize
import com.ninonime.desktop.ui.talk.talkText

/** Yang bisa dilakukan pada satu pesan. */
internal interface BubbleEvents {
    fun reply(m: ChatMsg)
    fun copy(m: ChatMsg)
    fun delete(m: ChatMsg)
    fun jump(id: Long)
    fun sticker(key: String)
    fun tag(t: AnimeTag)
    /** Kartu anime diketuk; [play] = langsung menonton episodenya. */
    fun share(s: ChatShare, play: Boolean)
}

/** Satu pesan. Balas, Salin, dan Hapus ada di tombol ⋯ yang muncul saat didekati, dan di klik kanan. [lit] = baru saja dituju; [fresh] = baru masuk. */
@Composable
internal fun ChatBubble(m: ChatMsg, head: Boolean, me: String?, lit: Boolean, fresh: Boolean, on: BubbleEvents) {
    val src = remember { MutableInteractionSource() }
    val glow = remember { Animatable(0f) }; val enter = remember { Animatable(if (fresh) 0f else 1f) }
    LaunchedEffect(lit) { if (lit) { glow.snapTo(1f); glow.animateTo(0f, tween(1800)) } }
    LaunchedEffect(Unit) { if (enter.value < 1f) enter.animateTo(1f, tween(320, easing = FastOutSlowInEasing)) }
    LaunchedEffect(m.body) { if (Supa.session != null) MentionNames.ensure(ChatFlow.MENTION.findAll(m.body).map { it.groupValues[1] }.toList()) }
    val area = remember { arrayOfNulls<LayoutCoordinates>(1) }; var spot by remember { mutableStateOf(IntRect.Zero) }; var asked by remember { mutableStateOf<IntOffset?>(null) }
    val here = Modifier.onPlaced { c -> area[0]?.takeIf { it.isAttached }?.let { spot = it.localBoundingBoxOf(c, false).roundToIntRect() } }
    val lines = on.lines(m)
    val who = senderOf(m); val end = if (m.mine) Alignment.End else Alignment.Start
    Box(
        Modifier.fillMaxWidth().hoverable(src).drawBehind { if (glow.value > 0f) drawRect(Nn.Gold, alpha = .16f * glow.value) }
            .graphicsLayer { val p = enter.value; alpha = p; translationY = (1 - p) * 30.dp.toPx(); transformOrigin = TransformOrigin(if (m.mine) 1f else 0f, 1f) }
            .padding(horizontal = 8.dp).padding(top = if (head) 14.dp else 6.dp).onPlaced { area[0] = it }.rightPress { asked = it.round() },
    ) {
        Row(Modifier.fillMaxWidth(), if (m.mine) Arrangement.End else Arrangement.Start) {
            if (!m.mine) SideFace(m, who, head)
            Column(Modifier.weight(1f, fill = false).padding(horizontal = 5.dp), horizontalAlignment = end) {
                if (head) ChatHead(m, who, Modifier.padding(bottom = 5.dp))
                if (m.sticker != null) {
                    if (m.replyTo != null) Box(Modifier.widthIn(max = 250.dp).padding(bottom = 5.dp)) { ChatQuote(m) { m.replyTo?.let(on::jump) } }
                    Box(here.press(remember { MutableInteractionSource() }, RoundedCornerShape(14.dp)) { m.sticker?.let(on::sticker) }) { StickerArt(m.sticker.orEmpty(), Looks.moving, Modifier.stickerSize(m.sticker, m.stickerRatio, 136)) }
                    Text(ChatFlow.clock(m.at), fontSize = 11.5.sp, color = Nn.Mu)
                } else Body(m, me, themeOf(m, who.tier), on, here)
            }
            if (m.mine) SideFace(m, who, head)
        }
        // balon baru punya letak setelah digambar sekali
        val near = src.hovered(); val size = with(LocalDensity.current) { DOTS.dp.roundToPx() }; val gap = size / 5
        val dots = dotsAt(spot, area[0]?.size?.width ?: 0, m.mine, size, gap)
        BubbleDots(near && !spot.isEmpty, dots.end, lines, Modifier.offset { dots.at })
        asked?.let { RiseMenu(lines, MenuSpot(point = it), { asked = null }, modal = true) }
    }
}

@Composable
private fun Body(m: ChatMsg, me: String?, theme: Int, on: BubbleEvents, modifier: Modifier) {
    val mark = if (!m.mine && ChatFlow.mentions(m.body, me)) Nn.Gold.copy(alpha = .55f) else null
    val pic = m.photo; val paper = BubbleFeat.of(theme)?.paper == true
    Column(modifier.padding(vertical = 6.dp).widthIn(max = 300.dp).bubble(theme, mark).padding(horizontal = if (pic != null) 5.dp else 13.dp, vertical = if (pic != null) 5.dp else 9.dp), Arrangement.spacedBy(5.dp)) {
        ChatQuote(m, paper) { m.replyTo?.let(on::jump) }
        if (pic != null) PhotoArt(pic, 280.dp)
        val inside = Modifier.padding(horizontal = if (pic != null) 8.dp else 0.dp)
        if (m.text.isNotBlank()) Text(talkText(m.text, m.tags, me, paper, on::tag), inside, fontSize = 14.5.sp, lineHeight = 21.sp, color = if (paper) Paper.INK else Nn.Tx)
        m.share?.let { s -> ShareCard(s, paper, { url, title, mod -> Cover(url, title, 50f, mod) }, inside.fillMaxWidth(), { on.share(s, true) }) { on.share(s, false) } }
        Text(ChatFlow.clock(m.at), inside.align(Alignment.End), fontSize = 11.5.sp, color = if (paper) Paper.MUTE else Nn.Soft.copy(alpha = .85f))
    }
}
