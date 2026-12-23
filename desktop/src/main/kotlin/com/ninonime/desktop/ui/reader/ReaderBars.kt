package com.ninonime.desktop.ui.reader

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.desktop.komik.ReadMode
import com.ninonime.desktop.komik.ReadWindow
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.shell.WindowButtons
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.SlideTabs
import com.ninonime.desktop.ui.komik.chapterName
import kotlin.math.roundToInt

internal val Shade = Color(0xF00E141E)

/** Kembali, judul, chapter, daftar chapter, dan layar penuh. */
@Composable
internal fun ReaderTop(modifier: Modifier) {
    val m = LocalMetrics.current
    Row(modifier.fillMaxWidth().background(Shade).padding(horizontal = 12.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        IconBtn("back", "Tutup pembaca") { Reader.close() }
        Column(Modifier.weight(1f)) {
            Text(Reader.info?.title.orEmpty(), fontSize = 15.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            val n = Reader.pages?.size
            Text(chapterName(Reader.label) + if (n != null) ", halaman ${Reader.page} dari $n" else "", fontSize = 13.sp, color = Nn.Mu, maxLines = 1)
        }
        if (!m.compact) for ((c, text) in listOf(Reader.previous to "Sebelumnya", Reader.next to "Berikutnya")) if (c != null) LinkText(text) { Reader.go(c.id, 1) }
        IconBtn("list", "Daftar chapter", tint = if (Reader.chapters) Nn.RedT else Nn.Tx) { Reader.chapters = !Reader.chapters }
        IconBtn("popout", "Buka di mode baca fokus") { ReadWindow.toggle() }
        IconBtn(if (WindowControl.full) "exitfull" else "full", if (WindowControl.full) "Keluar dari fullscreen" else "Fullscreen") { WindowControl.full = !WindowControl.full }
        WindowButtons()
    }
}

/** Posisi halaman, cara baca, lalu lebar halaman atau arah bacanya. */
@Composable
internal fun ReaderBottom(modifier: Modifier) {
    val m = LocalMetrics.current
    val n = Reader.pages?.size ?: return
    var held by remember(n) { mutableStateOf<Float?>(null) }
    val modes: @Composable (Modifier) -> Unit = { SlideTabs(ReadMode.entries.map { it.label }, Reader.mode.ordinal, it) { i -> Reader.chooseMode(ReadMode.entries[i]) } }
    val extra: @Composable (Modifier) -> Unit = { mod ->
        if (Reader.mode == ReadMode.SCROLL) Row(mod, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Text("Lebar", fontSize = 13.5.sp, color = Nn.Mu)
            Slide((Reader.width - .25f) / .75f, "Lebar halaman", Modifier.weight(1f)) { Reader.chooseWidth(.25f + it * .75f) }
        } else SlideTabs(listOf("Kiri ke kanan", "Kanan ke kiri"), if (Reader.rtl) 1 else 0, mod) { Reader.chooseRtl(it == 1) }
    }
    fun pageAt(v: Float) = 1 + (v * (n - 1)).roundToInt()
    Column(modifier.fillMaxWidth().background(Shade).padding(horizontal = 20.dp, vertical = 12.dp), Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
            val at = held ?: if (n > 1) (Reader.page - 1f) / (n - 1) else 1f
            Text("${pageAt(at)}", Modifier.widthIn(min = 26.dp), fontSize = 13.5.sp, fontWeight = FontWeight.Bold)
            Slide(at, "Halaman", Modifier.weight(1f), { held = null; Reader.turnTo(pageAt(it)) }) { held = it }
            Text("$n", Modifier.widthIn(min = 26.dp), fontSize = 13.5.sp, color = Nn.Mu)
        }
        if (m.width < 820) { modes(Modifier.fillMaxWidth()); extra(Modifier.fillMaxWidth()) }
        else Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { modes(Modifier.width(400.dp)); extra(Modifier.width(300.dp)) }
    }
}
