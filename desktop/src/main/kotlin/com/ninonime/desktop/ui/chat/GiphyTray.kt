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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Giphy
import com.ninonime.app.data.GiphyItem
import com.ninonime.app.data.GiphyKind
import com.ninonime.app.data.GiphyNotice
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.Sticker
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Field
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.talk.StickerArt
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Isi tab GIPHY: pilihan Stiker/GIF, kolom cari, trending bila kolomnya kosong, dan tulisan sumbernya. Gambarnya bergerak saat didekati, klik = kirim.
 * Trending baru dimuat saat tab ini dibuka, dan pencarian menunggu [GiphyRules.TYPING_MS] sesudah berhenti mengetik; sama dengan GiphyPane di HP.
 */
@Composable
internal fun GiphyTray(onPick: (Sticker) -> Unit) = Column(Modifier.fillMaxSize(), Arrangement.spacedBy(9.dp)) {
    var kind by remember { mutableStateOf(GiphyKind.STICKER) }
    var typed by remember { mutableStateOf("") }; var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<GiphyItem>?>(null) }; var next by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf<GiphyNotice?>(null) }; var kick by remember { mutableIntStateOf(0) }; var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(typed) { val q = GiphyRules.query(typed); if (q != query) { delay(GiphyRules.TYPING_MS); query = q } }
    LaunchedEffect(kind, query, kick) {
        items = null; note = null; next = null
        try { val p = Giphy.page(kind, query); items = p.items; next = p.next }
        catch (e: CancellationException) { throw e } catch (e: Exception) { note = e as? GiphyNotice ?: GiphyNotice(GiphyRules.LATER) }
    }
    fun older(from: Int) {
        if (busy) return
        busy = true; val k = kind; val q = query
        scope.launch {
            try { val p = Giphy.page(k, q, from); if (k == kind && q == query) { items = (items.orEmpty() + p.items).distinctBy { it.id }; next = p.next } }
            catch (e: CancellationException) { throw e } catch (e: Exception) { Toasts.show(e.message ?: GiphyRules.LATER) } finally { busy = false }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Field("", typed, { typed = it.take(GiphyRules.MAX_QUERY) }, Modifier.weight(1f), placeholder = "Cari di GIPHY", icon = "search")
        GiphyKind.entries.forEach { k -> Pill(k.label, k == kind, Nn.Gold) { kind = k } }
    }
    Box(Modifier.weight(1f).fillMaxWidth()) {
        val l = items; val n = note
        when {
            n != null -> Middle { Text(n.message.orEmpty(), fontSize = 13.5.sp, lineHeight = 20.sp, color = Nn.Soft, textAlign = TextAlign.Center); if (n.again) LinkText("Coba lagi") { kick++ } }
            l == null -> Middle { Text("Memuat dari GIPHY…", fontSize = 13.5.sp, color = Nn.Mu) }
            l.isEmpty() -> Middle { Text("Tidak ada hasil untuk \"$query\". Coba kata lain.", fontSize = 13.5.sp, color = Nn.Mu, textAlign = TextAlign.Center) }
            else -> LazyVerticalGrid(GridCells.Adaptive(76.dp), Modifier.fillMaxSize(), contentPadding = PaddingValues(bottom = 6.dp), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                items(l, { it.id }) { g ->
                    val src = remember { MutableInteractionSource() }; val over = src.hovered()
                    Box(Modifier.aspectRatio(1f).press(src, RoundedCornerShape(13.dp)) { onPick(Sticker.of(g)) }.background(if (over) Nn.Line else Nn.S2)) { StickerArt(g.preview, over, Modifier.fillMaxSize().padding(6.dp)) }
                }
                next?.let { from -> item(span = { GridItemSpan(maxLineSpan) }) { Box(Modifier.fillMaxWidth(), Alignment.Center) { LinkText(if (busy) "Memuat…" else "Muat lagi", enabled = !busy) { older(from) } } } }
            }
        }
    }
    Text(GiphyRules.CREDIT, Modifier.fillMaxWidth(), fontSize = 11.5.sp, fontWeight = FontWeight.Bold, color = Nn.Soft, textAlign = TextAlign.End)
}
