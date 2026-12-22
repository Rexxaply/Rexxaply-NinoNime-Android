package com.ninonime.desktop.ui.home

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import com.ninonime.app.data.Anime
import com.ninonime.desktop.layout.HeroLayout
import com.ninonime.desktop.ui.common.PointerParallax
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.MetaLine

/** Lapis terdepan: judul, keterangan, sinopsis, dan tombol. Memudar saat halaman digulir. */
@Composable
fun BoxScope.HeroText(a: Anime, layout: HeroLayout, pointer: PointerParallax, scrolled: () -> Float, onPlay: (Anime) -> Unit, onOpen: (Anime) -> Unit) {
    val m = LocalMetrics.current
    val side = !m.compact
    Column(
        Modifier.align(if (side) Alignment.BottomStart else Alignment.BottomCenter).zIndex(50f)
            .padding(start = if (side) m.pad.dp else 0.dp, bottom = layout.textBottom.dp).width(layout.textW.dp)
            .graphicsLayer {
                translationX = 5.dp.toPx() * pointer.now.x
                translationY = (scrolled() * .22f).dp.toPx(); alpha = (1f - scrolled() / 520f).coerceIn(0f, 1f)
            },
        horizontalAlignment = if (side) Alignment.Start else Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy((layout.height * .022f).coerceIn(8f, 20f).dp),
    ) {
        val align = if (side) TextAlign.Start else TextAlign.Center
        Text(a.title, fontSize = layout.title.sp, lineHeight = (layout.title * 1.1f).sp, letterSpacing = (-.4).sp, fontWeight = FontWeight.Bold, textAlign = align,
            maxLines = if (side) 3 else 2, overflow = TextOverflow.Ellipsis, style = LocalTextStyle.current.copy(lineBreak = LineBreak.Heading))
        MetaLine(a, m.small)
        if (layout.showSynopsis && a.synopsis.isNotBlank()) Text(a.synopsis, Modifier.widthIn(max = 760.dp), fontSize = m.text.sp, lineHeight = (m.text * 1.6f).sp, color = Nn.Soft, maxLines = 3, overflow = TextOverflow.Ellipsis)
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            MainButton("Tonton", icon = "play") { onPlay(a) }
            GhostButton("Info") { onOpen(a) }
        }
    }
}
