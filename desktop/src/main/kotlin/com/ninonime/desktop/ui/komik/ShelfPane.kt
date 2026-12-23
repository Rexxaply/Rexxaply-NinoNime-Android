package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikHistItem
import com.ninonime.app.data.komik.KomikLatest
import com.ninonime.app.data.komik.KomikLibItem
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.boot.Fresh
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.ShelfItem
import com.ninonime.desktop.komik.ShelfLogic
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.PickMenu
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.common.tilt
import com.ninonime.desktop.ui.common.titled
import com.ninonime.desktop.ui.favorites.FindField
import kotlinx.coroutines.launch

/** Koleksi komik akun ini, dengan raknya dan tanda chapter baru. */
@Composable
internal fun ShelfPane() {
    val nav = LocalNavigator.current
    LaunchedEffect(Fresh.tick) { KomikLibrary.readPrefs(); KomikLibrary.refresh(); KomikLibrary.refreshLatest() }
    ShelfGrid(KomikLibrary.lib, KomikLibrary.hist, KomikLibrary.latest, KomikLibrary.loaded, KomikLibrary.error, { Boot.scope.launch { KomikLibrary.refresh(true) } }) { nav.comic(it.src, it.id, it.title, it.cover) }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShelfGrid(lib: List<KomikLibItem>, hist: List<KomikHistItem>, latest: Map<String, KomikLatest>, loaded: Boolean, error: String?, onRetry: () -> Unit, onOpen: (KomikLibItem) -> Unit) {
    val m = LocalMetrics.current
    val state = rememberLazyListState()
    var shelf by rememberSaveable { mutableStateOf<String?>(null) }
    var find by rememberSaveable { mutableStateOf("") }
    val sort = KomikLibrary.sort
    val rows by remember(lib, hist, latest, shelf, find, sort) { derivedStateOf { ShelfLogic.rows(lib.toList(), hist.toList(), latest.toMap(), shelf, sort, find) } }
    val shelves = ShelfLogic.shelves(lib)
    Box(Modifier.fillMaxSize()) {
        LazyColumn(Modifier.fillMaxSize(), state, PaddingValues(bottom = 40.dp), verticalArrangement = Arrangement.spacedBy((m.gap + 6).dp)) {
            if (lib.isNotEmpty()) item("kepala") {
                Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(14.dp)) {
                    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                        FindField(find, "Cari di koleksi komik", Modifier.weight(1f).widthIn(max = 460.dp)) { find = it }
                        PickMenu("sort", sort, ShelfLogic.sorts, onPick = KomikLibrary::chooseSort)
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Pill("Semua ${lib.size}", shelf == null, Nn.RedT) { shelf = null }
                        shelves.forEach { s -> Pill("$s ${lib.count { it.shelf == s }}", shelf == s, Nn.RedT) { shelf = if (shelf == s) null else s } }
                    }
                }
            }
            when {
                lib.isEmpty() && error != null -> item("galat") { Notice("Koleksi komik belum bisa dimuat", "Periksa koneksi internetmu, lalu coba lagi.", icon = "refresh", action = "Coba lagi", onAction = onRetry) }
                lib.isEmpty() && !loaded -> item("tunggu") { Spinner(260) }
                lib.isEmpty() -> item("kosong") { Notice("Belum ada komik yang disimpan", "Tekan Simpan di halaman komiknya, dan chapter barunya ditandai di sini.", icon = "favorite", action = "Jelajahi komik") { Comics.tab = ComicTab.FIND } }
                rows.isEmpty() -> item("cocok") { Notice("Tidak ada yang cocok", "Ubah pencarian atau pilih rak lain.", icon = "favorite") }
                else -> items(rows.chunked(m.posters.count), { l -> l.first().item.let { it.src + it.id } }) { line ->
                    Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
                        line.forEach { r -> ShelfCard(r, m.posters.width, Modifier.weight(1f)) { onOpen(r.item) } }
                        repeat(m.posters.count - line.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
        VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}

/** Chapter terbaru atau yang terakhir dibaca, di atas sampulnya seperti di HP. */
@Composable
private fun ChapterTag(text: String, color: Color) = Text(text, Modifier.background(color, RoundedCornerShape(8.dp)).padding(horizontal = 8.dp, vertical = 3.dp), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Color.White, maxLines = 1)

/** Sampul dengan jumlah chapter yang belum dibaca, chapter terbaru, dan yang terakhir dibaca. */
@Composable
private fun ShelfCard(r: ShelfItem, width: Float, modifier: Modifier, onClick: () -> Unit) {
    val m = LocalMetrics.current
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    val c = r.item
    Column(modifier.press(src, titled(m.radius), onClick = onClick), Arrangement.spacedBy(8.dp)) {
        Box(Modifier.fillMaxWidth().aspectRatio(2f / 3f).tilt(shape)) {
            ComicCover(c.src, c.id, c.cover, null, width, Modifier.fillMaxSize())
            val type = r.latest?.type.orEmpty(); if (type.isNotEmpty()) TypeTag(type, Modifier.align(Alignment.TopStart))
            if (r.unread > 0) Text("+${r.unread}", Modifier.align(Alignment.TopEnd).padding(7.dp).background(Nn.Gold, RoundedCornerShape(9.dp)).padding(horizontal = 9.dp, vertical = 3.dp), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Bg)
            Column(Modifier.align(Alignment.BottomStart).padding(7.dp), Arrangement.spacedBy(4.dp)) {
                r.latest?.ch?.takeIf { it.isNotEmpty() }?.let { ChapterTag("Terbaru $it", Nn.Red) }
                ChapterTag(if (r.read.isNullOrEmpty()) "Belum dibaca" else "Dibaca ${r.read}", Nn.Bg.copy(alpha = .86f))
            }
            if (c.notify) Box(Modifier.align(Alignment.BottomEnd).padding(7.dp).size(28.dp).background(Nn.Bg.copy(alpha = .82f), CircleShape), Alignment.Center) { Ic("bell", "Notifikasi menyala", 15.dp, Nn.Gold) }
        }
        Column(Modifier.padding(horizontal = 2.dp), Arrangement.spacedBy(2.dp)) {
            Text(c.title, fontSize = m.small.sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (src.hovered()) Nn.RedT else Nn.Tx, maxLines = 2, minLines = 2, overflow = TextOverflow.Ellipsis)
            Text(Comics.sourceName(c.src), fontSize = (m.small - 1).sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
