package com.ninonime.desktop.ui.komik

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.app.data.komik.KomikReader
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.desktop.komik.ComicFetch
import com.ninonime.desktop.komik.ShelfLogic
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Komik yang sedang dibaca: sampul, chapter terakhir, dan kemajuan di chapter itu. */
@Composable
internal fun ReadingCard(h: KomikHistItem, modifier: Modifier = Modifier, onOpen: () -> Unit, onRead: () -> Unit, onDelete: (() -> Unit)? = null) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (src.hovered()) Nn.S2 else Nn.S1)
    val at = remember(h) { KomikReader.pageFrac(h.src, h.id, h.chapter, h.page) }
    val fresh = remember(h, KomikLibrary.latest[KomikLibrary.key(h.src, h.id)]) { ShelfLogic.unread(KomikLibrary.latest[KomikLibrary.key(h.src, h.id)]?.ch, h.chapter) }
    Row(modifier.press(src, RoundedCornerShape((m.radius * 1.1f).dp), onClick = onRead).background(bg).padding(10.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        val cover = remember { MutableInteractionSource() }
        Box(Modifier.size(74.dp, 108.dp).press(cover, RoundedCornerShape(9.dp), onClick = onOpen)) { Cover(remember(h.cover) { ComicFetch.cover(h.src, h.cover) }, "Info ${h.title}", 74f, Modifier.fillMaxSize()) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(6.dp)) {
            Text(h.title, fontSize = (m.small + 1).sp, lineHeight = (m.small * 1.4f).sp, fontWeight = FontWeight.Bold, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text("${chapterName(h.chapter)}, halaman ${h.page}", fontSize = m.small.sp, color = Nn.Soft, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(if (fresh > 0) "$fresh chapter baru" else KomikTime.ago(h.readAt, System.currentTimeMillis()), fontSize = (m.small - 1).sp, color = if (fresh > 0) Nn.Gold else Nn.Mu, maxLines = 1)
            if (at != null) Box(Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)).background(Color.White.copy(alpha = .18f))) { Box(Modifier.fillMaxWidth(at).fillMaxHeight().background(Nn.Red)) }
        }
        IconBtn("book", "Lanjut baca ${h.title}", Modifier.background(Nn.Red, CircleShape), Color.White, onClick = onRead)
        if (onDelete != null) IconBtn("trash", "Hapus ${h.title} dari riwayat", tint = Nn.Mu, onClick = onDelete)
    }
}
