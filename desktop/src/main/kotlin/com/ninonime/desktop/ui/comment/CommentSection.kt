package com.ninonime.desktop.ui.comment

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Comment
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.desktop.social.CommentRoom
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.SectionHead
import com.ninonime.desktop.ui.common.grabX
import kotlinx.coroutines.launch

/** Komentar sebuah judul: ruang judulnya, lalu satu ruang per episode di [codes]. [locked] = hanya ruang [start] (pemutar). */
@Composable
internal fun CommentSection(a: Anime, codes: List<Int>, start: Int, locked: Boolean = false) {
    val r = remember(a.id, if (locked) start else 0) { CommentRoom(a, start) }
    SideEffect { r.anime = a }        // data lengkapnya menyusul setelah halamannya terbuka
    LaunchedEffect(r, r.room) { r.load() }
    CommentBody(r, codes, locked)
}

@Composable
internal fun CommentBody(r: CommentRoom, codes: List<Int>, locked: Boolean) {
    val scope = rememberCoroutineScope(); val drama = r.anime.category == ContentCategory.DRAMA
    Column(Modifier.widthIn(max = 920.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) {
        val n = if (locked) r.counts[r.room] ?: 0 else r.counts.values.sum()
        SectionHead(if (n > 0) "Komentar ($n)" else "Komentar")
        if (!locked && codes.isNotEmpty()) Rooms(r, codes, drama)
        // tiap ruang punya ketikannya sendiri
        key(r.room) {
            CommentField(if (r.room == 0) "Tulis komentar" else "Komentar untuk ${EpCode.label(r.anime.category, r.room).replace("Episode", "episode")}", onSticker = { s -> r.post("", null, null, s) }) { t, p -> r.post(t, p, null) }
        }
        val l = r.items
        when {
            r.error != null -> Column { Text(r.error.orEmpty(), fontSize = 14.sp, color = Nn.RedT); LinkText("Coba lagi", icon = "refresh") { scope.launch { r.load() } } }
            l == null -> Text("Memuat komentar…", fontSize = 14.sp, color = Nn.Mu)
            l.isEmpty() -> Text("Belum ada komentar.", fontSize = 14.sp, color = Nn.Mu)
            else -> Column(verticalArrangement = Arrangement.spacedBy(20.dp)) {
                l.forEach { c -> key(c.id) { CommentThread(r, c) } }
                if (r.more) LinkText("Muat komentar lama") { scope.launch { r.older() } }
            }
        }
    }
}

/** Deretan ruang; bisa digenggam lalu digeser karena judul panjang punya ribuan episode. */
@Composable
private fun Rooms(r: CommentRoom, codes: List<Int>, drama: Boolean) {
    val rooms = remember(codes) { (listOf(0) + codes).distinct() }
    val list = rememberLazyListState((rooms.indexOf(r.room) - 1).coerceAtLeast(0))
    LazyRow(Modifier.fillMaxWidth().grabX(list, onMove = { list.dispatchRawDelta(-it) }) {}, list, PaddingValues(end = 20.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        items(rooms.size, { rooms[it] }) { i ->
            val c = rooms[i]; val n = r.counts[c] ?: 0; val name = if (c == 0) (if (drama) "Drama" else "Anime") else EpCode.eps(r.anime.category, c)
            Pill(if (n > 0) "$name ($n)" else name, c == r.room, Nn.Gold) { r.pick(c) }
        }
    }
}

/** Satu komentar utama dengan balasannya; kolom balas muncul tepat di bawah yang dibalas. */
@Composable
internal fun CommentThread(r: CommentRoom, c: Comment) {
    val scope = rememberCoroutineScope(); val open = c.id in r.opened
    var sure by remember { mutableStateOf<Comment?>(null) }
    val row = @Composable { x: Comment, small: Boolean ->
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            CommentRow(x, small, r.replying?.id == x.id, { r.replying = if (r.replying?.id == x.id) null else x }) { sure = x }
            if (sure?.id == x.id) Row(Modifier.padding(start = if (small) 47.dp else 55.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Text("Hapus komentar ini?", fontSize = 13.sp, color = Nn.Soft); Small("Ya, hapus", true) { sure = null; scope.launch { r.delete(x) } }; Small("Batal") { sure = null }
            }
            if (r.replying?.id == x.id) CommentField(if (x.mine) "Balas komentarmu" else "Balas ${x.name}", Modifier.padding(start = if (small) 47.dp else 55.dp), if (x.rootId != null) "@${x.name}" else null, { r.replying = null }, { s -> r.post("", null, x, s) }) { t, p -> r.post(t, p, x) }
        }
    }
    Column(verticalArrangement = Arrangement.spacedBy(13.dp)) {
        row(c, false)
        if (open) r.threads[c.id].orEmpty().forEach { x -> key(x.id) { Box(Modifier.padding(start = 55.dp)) { row(x, true) } } }
        if (c.replies > 0) Row(Modifier.padding(start = 55.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
            Box(Modifier.width(26.dp).height(1.dp).background(Nn.Mu.copy(alpha = .5f)))
            Small(if (open) "Sembunyikan balasan" else "Lihat ${c.replies} balasan") { scope.launch { r.toggle(c.id) } }
        }
    }
}
