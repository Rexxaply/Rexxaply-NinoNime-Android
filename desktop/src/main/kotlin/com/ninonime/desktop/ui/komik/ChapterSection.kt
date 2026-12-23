package com.ninonime.desktop.ui.komik

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikChapter
import com.ninonime.app.data.komik.KomikTime
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.favorites.FindField

/** Daftar chapter sebagai baris LazyColumn: seri dengan ribuan chapter tetap ringan. */
internal fun LazyListScope.chapterSection(
    all: List<KomikChapter>, find: String, oldest: Boolean, seen: Set<String>, last: String?, m: Metrics,
    onFind: (String) -> Unit, onOrder: () -> Unit, onRead: (String) -> Unit,
) {
    item("ch-judul") {
        Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text("Chapter (${all.size})", Modifier.weight(1f), fontSize = m.h2.sp, fontWeight = FontWeight.Bold, maxLines = 1)
            if (all.size > 12) FindField(find, "Cari nomor", Modifier.width(if (m.compact) 150.dp else 240.dp), onFind)
            IconBtn("updown", if (oldest) "Urutkan dari yang terbaru" else "Urutkan dari yang pertama", onClick = onOrder)
        }
    }
    val q = find.trim()
    val shown = all.filter { q.isEmpty() || it.ch.startsWith(q, true) || it.title.contains(q, true) }.let { if (oldest) it.asReversed() else it }
    if (shown.isEmpty()) { item("ch-kosong") { Text(if (all.isEmpty()) "Belum ada chapter." else "Tidak ada chapter \"$q\".", Modifier.padding(horizontal = m.pad.dp), color = Nn.Mu) }; return }
    val columns = when { m.content < 620 -> 1; m.content < 1100 -> 2; m.content < 1700 -> 3; else -> 4 }
    // beberapa baris sekaligus per item, supaya jaraknya rapat
    val packs = shown.chunked(columns * 6)
    items(packs.size, key = { "ch-$it" }) { p ->
        Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(10.dp)) {
            packs[p].chunked(columns).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(m.gap.dp)) {
                    row.forEach { c -> ChapterRow(c, c.id == last, c.id in seen, Modifier.weight(1f)) { onRead(c.id) } }
                    repeat(columns - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

@Composable
internal fun ChapterRow(c: KomikChapter, last: Boolean, seen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val now = remember { System.currentTimeMillis() }
    val shape = RoundedCornerShape(14.dp)
    val bg by animateColorAsState(if (last) Color(0xFF2A1A1F) else if (src.hovered()) Nn.S2 else Nn.S1)
    Row(modifier.heightIn(min = 60.dp).press(src, shape, onClick = onClick).background(bg).padding(horizontal = 16.dp, vertical = 9.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(chapterName(c.ch) + if (c.title.isNotBlank() && !c.title.contains("chapter", true)) ": ${c.title}" else "", fontSize = m.small.sp, fontWeight = FontWeight.Bold, color = if (last) Nn.RedT else if (seen) Nn.Mu else Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val note = listOf(if (last) "terakhir dibaca" else if (seen) "sudah dibaca" else "", KomikTime.ago(c.at, now)).filter { it.isNotEmpty() }.joinToString(", ")
            if (note.isNotEmpty()) Text(note, fontSize = (m.small - 1.5f).sp, color = Nn.Mu, maxLines = 1)
        }
        if (KomikTime.isNew(c.at, now) && !seen) Text("BARU", Modifier.background(Nn.Gold, RoundedCornerShape(7.dp)).padding(horizontal = 7.dp, vertical = 2.dp), fontSize = 10.5.sp, fontWeight = FontWeight.Bold, color = Nn.Bg)
        Ic(if (last) "book" else if (seen) "check" else "chev", size = 16.dp, tint = if (last) Nn.RedT else Nn.Mu)
    }
}
