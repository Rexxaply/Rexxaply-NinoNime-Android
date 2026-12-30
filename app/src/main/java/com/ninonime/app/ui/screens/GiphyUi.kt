package com.ninonime.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.ninonime.app.data.Giphy
import com.ninonime.app.data.GiphyItem
import com.ninonime.app.data.GiphyKind
import com.ninonime.app.data.GiphyNotice
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.StickerConfig
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.nio.ByteBuffer

/**
 * Isi tab GIPHY di panel stiker: pilihan Stiker/GIF, kolom cari, trending bila kolomnya kosong, dan tulisan sumbernya. Ketuk = kirim.
 * Trending baru dimuat saat tab ini dibuka, dan pencarian menunggu [GiphyRules.TYPING_MS] sesudah berhenti mengetik (jatahnya dipakai bersama).
 */
@Composable
internal fun ColumnScope.GiphyPane(cell: Int, onPick: (Sticker) -> Unit) {
    val scope = rememberCoroutineScope()
    var kind by remember { mutableStateOf(GiphyKind.STICKER) }
    var typed by remember { mutableStateOf("") }
    var query by remember { mutableStateOf("") }
    var items by remember { mutableStateOf<List<GiphyItem>?>(null) }
    var next by remember { mutableStateOf<Int?>(null) }
    var note by remember { mutableStateOf<GiphyNotice?>(null) }
    var more by remember { mutableStateOf(false) }
    var kick by remember { mutableIntStateOf(0) }

    LaunchedEffect(typed) { val q = GiphyRules.query(typed); if (q != query) { delay(GiphyRules.TYPING_MS); query = q } }
    LaunchedEffect(kind, query, kick) {
        items = null; note = null; next = null
        try { val p = Giphy.page(kind, query); items = p.items; next = p.next }
        catch (e: CancellationException) { throw e }
        catch (e: Exception) { note = e as? GiphyNotice ?: GiphyNotice(GiphyRules.LATER) }
    }

    NnField("", typed, { typed = it.take(GiphyRules.MAX_QUERY) }, Modifier.padding(bottom = 10.dp), placeholder = "Cari di GIPHY")
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
        GiphyKind.entries.forEach { k ->
            val on = kind == k
            Text(
                k.label, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.Gold else Nn.Mu,
                modifier = Modifier.clip(CircleShape).background(if (on) Nn.Gold.copy(alpha = .12f) else Nn.S1).border(1.dp, if (on) Nn.Gold.copy(alpha = .5f) else Nn.Line, CircleShape)
                    .clickable { kind = k }.padding(horizontal = 14.dp, vertical = 6.dp),
            )
        }
        Text(GiphyRules.CREDIT, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Nn.Soft, textAlign = TextAlign.End, maxLines = 1, modifier = Modifier.weight(1f))
    }
    val l = items; val n = note
    when {
        n != null -> Column(Modifier.weight(1f).fillMaxWidth().padding(24.dp), Arrangement.spacedBy(12.dp, Alignment.CenterVertically), Alignment.CenterHorizontally) {
            Icon(NnIcons.get("smile", 2f), null, tint = Nn.Gold, modifier = Modifier.size(28.dp))
            Text(n.message.orEmpty(), fontSize = 13.sp, lineHeight = 19.sp, color = Nn.Soft, textAlign = TextAlign.Center)
            if (n.again) Text(
                "Coba lagi", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = Nn.Tx,
                modifier = Modifier.clip(CircleShape).background(Nn.S2).clickable { kick++ }.padding(horizontal = 18.dp, vertical = 9.dp),
            )
        }
        l == null -> Box(Modifier.weight(1f).fillMaxWidth(), Alignment.Center) { CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.size(26.dp)) }
        l.isEmpty() -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), Alignment.Center) {
            Text("Tidak ada hasil untuk \"$query\". Coba kata lain.", fontSize = 12.5.sp, color = Nn.Mu, textAlign = TextAlign.Center)
        }
        else -> LazyVerticalGrid(
            GridCells.Adaptive(cell.dp), Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(bottom = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(l, key = { it.id }) { g ->
                Box(Modifier.aspectRatio(1f).clip(RoundedCornerShape(16.dp)).background(Nn.S1).clickable { onPick(Sticker.of(g)) }.padding(if (kind == GiphyKind.STICKER) 6.dp else 0.dp)) {
                    GiphyImage(g.preview, Modifier.fillMaxSize(), if (kind == GiphyKind.STICKER) ContentScale.Fit else ContentScale.Crop, g.title.ifEmpty { kind.label })
                }
            }
            next?.let { from ->
                item(key = "more", span = { GridItemSpan(maxLineSpan) }) {
                    Box(Modifier.fillMaxWidth().padding(6.dp), Alignment.Center) {
                        if (more) CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        else Text(
                            "Muat lagi", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clip(CircleShape).clickable {
                                more = true
                                val k = kind; val q = query
                                scope.launch {
                                    try {
                                        val p = Giphy.page(k, q, from)
                                        if (k == kind && q == query) { items = (items.orEmpty() + p.items).distinctBy { it.id }; next = p.next }
                                    } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: GiphyRules.LATER) } finally { more = false }
                                }
                            }.padding(horizontal = 14.dp, vertical = 8.dp),
                        )
                    }
                }
            }
        }
    }
}

/** Gambar GIPHY, diambil langsung dari servernya dan tidak ditulis ke cache gambar HP (syarat GIPHY). */
@Composable
internal fun GiphyImage(url: String, modifier: Modifier, scale: ContentScale = ContentScale.Fit, label: String = "GIF", onError: () -> Unit = {}) {
    var data by remember(url) { mutableStateOf(Giphy.recent(url)?.let { ByteBuffer.wrap(it) }) }
    LaunchedEffect(url) { if (data == null) { val b = Giphy.bytes(url); if (b == null) onError() else data = ByteBuffer.wrap(b) } }
    val d = data
    if (d == null) Box(modifier) else AsyncImage(d, label, modifier, contentScale = scale, onError = { onError() })
}

/** Gambar kecil stiker atau GIF di kutipan dan bilah balas. */
@Composable
internal fun StickerThumb(key: String, sz: Int, modifier: Modifier = Modifier) {
    if (GiphyRules.isGif(key)) GiphyImage(key, modifier.size(sz.dp))
    else AsyncImage(StickerConfig.url(key), null, modifier.size(sz.dp), contentScale = ContentScale.Fit)
}

/** Stiker di dalam komentar atau diskusi. Ketuk → lembar opsinya (favorit, pembuat); mengirimnya lagi lewat tombol stiker di kolom tulis. */
@Composable
internal fun CommentSticker(key: String, ratio: Float, sz: Int, modifier: Modifier = Modifier) {
    var open by remember(key) { mutableStateOf(false) }
    StickerImage(key, sz, modifier.clip(RoundedCornerShape(14.dp)).clickable { open = true }, ratio)
    if (open) StickerOptions(key, onSend = null, onViewUser = null, onClose = { open = false }, ratio = ratio)
}
