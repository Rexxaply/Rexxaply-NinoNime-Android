package com.ninonime.desktop.ui.chat

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.GiphyRules
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Stickers
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.MainButton
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.talk.StickerArt
import com.ninonime.desktop.ui.talk.stickerSize
import kotlinx.coroutines.launch

/** Kartu satu stiker: pembuat, favorit, kirim, dan hapus bila milik sendiri. GIF GIPHY tidak ada di katalog stiker, jadi hanya bisa dikirim lagi. Klik di luarnya menutup. */
@Composable
internal fun StickerDetail(key: String, onClose: (changed: Boolean) -> Unit, onOwner: (StickerOwner) -> Unit, ratio: Float = 1f, onPick: (Sticker) -> Unit) {
    var info by remember(key) { mutableStateOf<Sticker?>(null) }; var ready by remember(key) { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }; var changed by remember(key) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val gif = GiphyRules.isGif(key)
    LaunchedEffect(key) { if (!gif) info = runCatching { Stickers.info(key) }.getOrNull(); ready = true }
    fun act(work: suspend () -> Unit) { if (!busy) { busy = true; scope.launch { runCatching { work() }.onFailure { Toasts.show(it.message ?: "Belum berhasil. Coba lagi.") }; busy = false } } }
    val shape = RoundedCornerShape(22.dp)
    Box(Modifier.fillMaxSize().background(Nn.Bg.copy(alpha = .8f)).pointerInput(Unit) { detectTapGestures { onClose(changed) } }.padding(18.dp), Alignment.Center) {
        Column(Modifier.widthIn(max = 320.dp).fillMaxWidth().background(Nn.S1, shape).border(1.dp, Nn.Line, shape).pointerInput(Unit) { detectTapGestures {} }.padding(20.dp), Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
            StickerArt(key, true, Modifier.stickerSize(key, ratio, 170))
            val s = info
            if (gif) {
                Text(GiphyRules.CREDIT, Modifier.padding(top = 6.dp), fontSize = 12.5.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
                MainButton("Kirim GIF", Modifier.padding(top = 10.dp).fillMaxWidth(), "send") { onPick(Sticker(0, key, "", "", "GIPHY", mine = false, fav = false, w = (200 * ratio).toInt(), h = 200)) }
            } else if (s == null) Text(if (ready) "Stiker ini sudah dihapus pembuatnya." else "Memuat…", fontSize = 13.5.sp, color = Nn.Mu, textAlign = TextAlign.Center)
            else {
                Text(s.wm, Modifier.padding(top = 6.dp), fontSize = 15.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, textAlign = TextAlign.Center)
                Text("Dibuat oleh ${if (s.mine) "kamu" else s.owner}", fontSize = 13.sp, color = Nn.Mu)
                MainButton("Kirim stiker", Modifier.padding(top = 10.dp).fillMaxWidth(), "send") { onPick(s) }
                LinkText(if (s.fav) "Hapus dari Favorit" else "Tambah ke Favorit", icon = if (s.fav) "heartF" else "heart", enabled = !busy) { act { val no = Stickers.setFav(key, !s.fav); if (no != null) Toasts.show(no) else { info = s.copy(fav = !s.fav); changed = true } } }
                if (!s.mine && s.uid.isNotEmpty()) LinkText("Stiker lain dari ${s.owner}", icon = "user") { onOwner(StickerOwner(s.uid, s.owner)) }
                if (s.mine) LinkText("Hapus stiker", icon = "trash", enabled = !busy) { act { Stickers.delete(key); Toasts.show("Stiker dihapus"); onClose(true) } }
            }
        }
    }
}
