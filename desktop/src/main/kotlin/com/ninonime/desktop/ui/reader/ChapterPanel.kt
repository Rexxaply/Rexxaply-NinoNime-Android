package com.ninonime.desktop.ui.reader

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikReadMarks
import com.ninonime.desktop.komik.Reader
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.favorites.FindField
import com.ninonime.desktop.ui.komik.ChapterRow

/** Daftar chapter di sisi kanan pembaca; terbuka tepat di chapter yang sedang dibaca. */
@Composable
internal fun ChapterPanel(modifier: Modifier) {
    val info = Reader.info ?: return
    val all = info.detail?.chapters.orEmpty()
    var find by remember { mutableStateOf("") }
    val shown = all.filter { find.isBlank() || it.ch.startsWith(find.trim(), true) || it.title.contains(find.trim(), true) }
    val list = rememberLazyListState((all.indexOfFirst { it.id == Reader.chapterId } - 3).coerceAtLeast(0))
    val seen = KomikReadMarks.ids(info.src, info.id)
    Column(modifier.fillMaxHeight().background(Color(0xFF0E141E)).padding(14.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text("Chapter (${all.size})", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            IconBtn("x", "Tutup daftar chapter") { Reader.chapters = false }
        }
        FindField(find, "Cari nomor", Modifier.fillMaxWidth()) { find = it }
        Box(Modifier.weight(1f)) {
            LazyColumn(Modifier.fillMaxSize().padding(end = 10.dp), list, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                items(shown, { it.id }) { c -> ChapterRow(c, c.id == Reader.chapterId, c.id in seen, Modifier.fillMaxWidth()) { Reader.chapters = false; Reader.go(c.id) } }
            }
            VerticalScrollbar(rememberScrollbarAdapter(list), Modifier.align(Alignment.CenterEnd).fillMaxHeight())
        }
    }
}
