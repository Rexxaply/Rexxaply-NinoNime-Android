package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Popup
import androidx.compose.ui.window.PopupProperties
import com.ninonime.app.data.komik.KomikApi
import com.ninonime.app.data.komik.KomikLibrary
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.komik.ShelfLogic
import com.ninonime.desktop.theme.Jakarta
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.launch

/** Simpan, notifikasi, rak, dan suka. Semuanya milik akun yang sama dengan HP. */
@Composable
internal fun ComicActions(info: Comics.Info) {
    val row = KomikLibrary.lib.firstOrNull { it.src == info.src && it.id == info.id }
    var busy by remember(info) { mutableStateOf(false) }
    fun run(done: String, work: suspend () -> Unit) {
        busy = true
        Boot.scope.launch { runCatching { work() }.onSuccess { Toasts.show(done) }.onFailure { Toasts.show("Belum tersimpan. Periksa koneksi internetmu.") }; busy = false }
    }
    GhostButton(if (row != null) "Tersimpan" else "Simpan", icon = if (row != null) "heartF" else "heart", active = row != null, enabled = !busy) {
        if (row != null) run("Dihapus dari Koleksi") { KomikLibrary.remove(listOf(info.src to info.id)) }
        else run("Disimpan ke Koleksi") { KomikLibrary.add(info.src, info.id, info.title, info.cover) }
    }
    if (row != null) {
        GhostButton(if (row.notify) "Notifikasi menyala" else "Beri tahu", icon = "bell", active = row.notify, enabled = !busy) {
            run(if (row.notify) "Notifikasi dimatikan" else "HP-mu diberi tahu saat ada chapter baru") { KomikLibrary.setNotify(info.src, info.id, !row.notify) }
        }
        ShelfPicker(row.shelf) { name -> run(if (name == null) "Dikeluarkan dari rak" else "Dipindah ke rak $name") { KomikLibrary.setShelf(listOf(info.src to info.id), name) } }
    }
    LikeButton(info)
}

@Composable
private fun LikeButton(info: Comics.Info) {
    var like by remember(info) { mutableStateOf<KomikApi.LikeInfo?>(null) }
    LaunchedEffect(info) { like = runCatching { KomikApi.likeInfo(info.src, info.id) }.getOrNull() }
    val now = like ?: return
    GhostButton(if (now.count > 0) "${now.count} suka" else "Suka", icon = "star", active = now.liked) {
        val next = KomikApi.LikeInfo((now.count + if (now.liked) -1 else 1).coerceAtLeast(0), !now.liked)
        like = next
        Boot.scope.launch { runCatching { KomikApi.setLike(info.src, info.id, "", info.title, next.liked) }.onFailure { like = now; Toasts.show("Belum tersimpan. Periksa koneksi internetmu.") } }
    }
}

/** Pindah rak, atau tulis nama rak baru. */
@Composable
private fun ShelfPicker(now: String, onPick: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var name by remember { mutableStateOf("") }
    Box {
        GhostButton(now.ifEmpty { "Rak" }, icon = "bookmark", active = now.isNotEmpty()) { open = true }
        if (open) Popup(Alignment.TopStart, IntOffset(0, with(LocalDensity.current) { 60.dp.roundToPx() }), { open = false }, PopupProperties(focusable = true)) {
            fun pick(s: String?) { open = false; name = ""; if (s.orEmpty() != now) onPick(s) }
            Column(Modifier.width(280.dp).background(Nn.S2, RoundedCornerShape(18.dp)).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(8.dp), Arrangement.spacedBy(2.dp)) {
                (listOf("") + ShelfLogic.shelves(KomikLibrary.lib)).forEach { s ->
                    val src = remember { MutableInteractionSource() }
                    Row(Modifier.fillMaxWidth().height(42.dp).press(src, RoundedCornerShape(11.dp)) { pick(s.ifEmpty { null }) }.background(if (src.hovered()) Nn.Line else Nn.S2).padding(horizontal = 13.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                        Text(s.ifEmpty { "Tanpa rak" }, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = if (s == now) Nn.RedT else Nn.Tx, maxLines = 1)
                        if (s == now) Ic("check", size = 16.dp, tint = Nn.RedT)
                    }
                }
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    ShelfName(name, Modifier.weight(1f)) { name = it }
                    IconBtn("plus", "Buat rak", enabled = name.isNotBlank()) { pick(name.trim()) }
                }
            }
        }
    }
}

@Composable
private fun ShelfName(text: String, modifier: Modifier, onChange: (String) -> Unit) = Box(modifier.height(42.dp).background(Nn.Bg, RoundedCornerShape(11.dp)).padding(horizontal = 13.dp), Alignment.CenterStart) {
    if (text.isEmpty()) Text("Nama rak baru", fontSize = 14.sp, color = Nn.Mu)
    BasicTextField(text, { onChange(it.take(30)) }, Modifier.fillMaxWidth().semantics { contentDescription = "Nama rak baru" }, singleLine = true, cursorBrush = SolidColor(Nn.Gold), textStyle = TextStyle(fontFamily = Jakarta, fontSize = 14.sp, color = Nn.Tx))
}
