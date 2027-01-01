package com.ninonime.desktop.ui.talk

import com.ninonime.app.ui.common.Paper
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.text.withStyle
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.MentionNames
import com.ninonime.desktop.theme.Nn

/** Warna #judul di chat, sama dengan di HP. */
internal val TagBlue = Color(0xFF6FD0FF)

/** Isi pesan dengan @sebutan (emas, memakai nama tampilannya) dan #judul (biru, bisa diklik). Yang bertumpuk dilewati. */
internal fun talkText(body: String, tags: List<AnimeTag>, me: String?, paper: Boolean = false, onTag: (AnimeTag) -> Unit): AnnotatedString {
    val blue = if (paper) Paper.TAG else TagBlue; val gold = if (paper) Paper.NAME else Nn.Gold
    class Span(val from: Int, val to: Int, val tag: AnimeTag?, val self: Boolean, val shown: String?)
    val spans = ArrayList<Span>()
    for (t in tags) { val word = "#" + t.title; var i = body.indexOf(word); while (i >= 0) { spans += Span(i, i + word.length, t, false, null); i = body.indexOf(word, i + word.length) } }
    for (m in ChatFlow.MENTION.findAll(body)) { val u = m.groupValues[1].lowercase(); spans += Span(m.range.first, m.range.last + 1, null, me != null && (u == me || u.trimEnd('.') == me), MentionNames.shown(m.groupValues[1])?.let { "@$it" }) }
    spans.sortBy { it.from }
    return buildAnnotatedString {
        var at = 0
        for (s in spans) {
            if (s.from < at) continue
            append(body.substring(at, s.from)); val part = body.substring(s.from, s.to); val tag = s.tag
            if (tag != null) withLink(LinkAnnotation.Clickable("judul:${tag.id}", TextLinkStyles(SpanStyle(blue, fontWeight = FontWeight.Bold), hoveredStyle = SpanStyle(blue, textDecoration = TextDecoration.Underline))) { onTag(tag) }) { append(part) }
            else withStyle(SpanStyle(gold, fontWeight = FontWeight.Bold, background = if (s.self) gold.copy(alpha = .16f) else Color.Unspecified)) { append(s.shown ?: part) }
            at = s.to
        }
        append(body.substring(at))
    }
}
