package com.ninonime.desktop.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Stickers
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.SlideTabs
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.talk.StickerArt
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/** Stiker siapa yang ditampilkan: null = tab biasa, selain itu hanya buatan orang itu. */
internal class StickerOwner(val uid: String, val name: String)

/** Kotak stiker di atas kolom tulis chat, komentar, dan diskusi. Klik = kirim; stikernya bergerak saat didekati. Tab terakhir GIPHY ([GiphyTray]). Membuat stiker baru masih dari HP. */
@Composable
internal fun StickerTray(owner: StickerOwner?, onOwner: (StickerOwner?) -> Unit, onDetail: (String) -> Unit, onPick: (Sticker) -> Unit, modifier: Modifier = Modifier) {
    var tab by remember { mutableIntStateOf(0) }
    var typed by remember { mutableStateOf("") }; var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<Sticker>?>(null) }; var more by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }; var kick by remember { mutableIntStateOf(0) }
    val scope = rememberCoroutineScope(); val giphy = owner == null && tab == 3
    suspend fun page(last: Sticker?, skip: Int) = when { owner != null -> Stickers.byUser(owner.uid, last?.id); tab == 0 -> Stickers.mineUsed(); tab == 1 -> Stickers.popular(skip, query); else -> Stickers.byUser(null, last?.id) }
    LaunchedEffect(typed) { if (typed.trim() != query) { delay(350); query = typed.trim() } }
    LaunchedEffect(tab, owner, if (tab == 1) query else "", kick) {
        items = null; error = null
        if (giphy) return@LaunchedEffect
        runCatching { page(null, 0) }.onSuccess { items = it; more = (owner != null || tab != 0) && it.size >= PAGE }.onFailure { error = it.message ?: "Stiker belum bisa dimuat." }
    }
    Column(modifier.background(Nn.S1, RoundedCornerShape(18.dp)).padding(10.dp), Arrangement.spacedBy(9.dp)) {
        if (owner != null) Row(verticalAlignment = Alignment.CenterVertically) { IconBtn("back", "Kembali", size = 38.dp) { onOwner(null) }; Text("Stiker dari ${owner.name}", fontSize = 14.5.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) }
        else SlideTabs(listOf("Dipakai", "Populer", "Buatanku", "GIPHY"), tab, Modifier.fillMaxWidth()) { tab = it }
        if (owner == null && tab == 1) Field("", typed, { typed = it.take(40) }, placeholder = "Cari nama, kata kunci, atau pembuat", icon = "search")
        val l = items
        when {
            giphy -> GiphyTray(onPick)
            error != null -> Middle { Text(error.orEmpty(), fontSize = 13.5.sp, color = Nn.RedT, textAlign = TextAlign.Center); LinkText("Coba lagi") { kick++ } }
            l == null -> Middle { Text("Memuat stiker…", fontSize = 13.5.sp, color = Nn.Mu) }
            l.isEmpty() -> Middle { Text(if (owner != null) "Belum ada stiker buatannya." else if (tab == 0) "Stiker yang kamu kirim nanti muncul di sini." else if (tab == 1) "Tidak ada stiker untuk kata itu." else "Belum ada stiker buatanmu. Buat dari aplikasi di HP.", fontSize = 13.5.sp, lineHeight = 20.sp, color = Nn.Mu, textAlign = TextAlign.Center) }
            else -> LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(l, { it.key }) { s -> Cell(s, onDetail) { onPick(s) } }
                if (more) item(span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth(), Alignment.Center) { LinkText("Muat lagi") { scope.launch { runCatching { page(l.last(), l.size) }.onSuccess { n -> items = (l + n).distinctBy { it.key }; more = n.size >= PAGE } } } }
                }
            }
        }
    }
}
private const val PAGE = 60

@Composable
private fun Cell(s: Sticker, onDetail: (String) -> Unit, onPick: () -> Unit) {
    val src = remember { MutableInteractionSource() }; val over = src.hovered()
    Box(Modifier.aspectRatio(1f).press(src, RoundedCornerShape(13.dp), onClick = onPick).background(if (over) Nn.Line else Nn.S2)) {
        StickerArt(s.key, over, Modifier.fillMaxSize().padding(6.dp))
        if (over) IconBtn("info", "Tentang stiker ini", Modifier.align(Alignment.TopEnd).background(Nn.Bg.copy(alpha = .8f), RoundedCornerShape(14.dp)), size = 28.dp) { onDetail(s.key) }
    }
}

@Composable
internal fun Middle(content: @Composable () -> Unit) = Column(Modifier.fillMaxSize().padding(16.dp), Arrangement.Center, Alignment.CenterHorizontally) { content() }
