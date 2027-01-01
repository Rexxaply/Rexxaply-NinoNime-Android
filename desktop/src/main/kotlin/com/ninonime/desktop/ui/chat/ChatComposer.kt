package com.ninonime.desktop.ui.chat

import androidx.compose.runtime.mutableStateOf
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.border
import androidx.compose.foundation.background
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.app.ui.common.SharePending
import com.ninonime.app.ui.common.SharePicker
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.type
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Sticker
import com.ninonime.desktop.social.ChatDraft
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.talk.PhotoIntake
import com.ninonime.desktop.ui.talk.TalkBar

/** Kolom tulis chat beserta saran, balasan, dan kotak stikernya. */
@Composable
internal fun ChatComposer(d: ChatDraft, focus: FocusRequester, tray: Boolean, onTray: (Boolean) -> Unit, owner: StickerOwner?, onOwner: (StickerOwner?) -> Unit, onDetail: (String) -> Unit, intake: PhotoIntake? = null, onSend: (Sticker?) -> Unit) {
    val token = d.token; val hints = rememberHints(token)
    var at by remember(hints) { mutableIntStateOf(0) }; var picking by remember { mutableStateOf(false) }
    fun pick(h: Hint) { token?.let { d.accept(h, it) } }
    fun keys(e: KeyEvent): Boolean {
        if (hints.isEmpty() || e.type != KeyEventType.KeyDown) return false
        when (e.key) { Key.DirectionDown -> at = (at + 1) % hints.size; Key.DirectionUp -> at = (at + hints.size - 1) % hints.size; Key.Enter, Key.Tab -> pick(hints[at]); else -> return false }
        return true
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        if (tray) StickerTray(owner, onOwner, onDetail, { onTray(false); onSend(it) }, Modifier.fillMaxWidth().height(330.dp))
        if (picking) Column(Modifier.fillMaxWidth().height(430.dp).background(Nn.S2, RoundedCornerShape(18.dp)).border(1.dp, Nn.Line, RoundedCornerShape(18.dp)).padding(14.dp)) {
            SharePicker({ url, title, m -> Cover(url, title, 42f, m) }, Modifier.weight(1f).fillMaxWidth()) { d.share = it; picking = false; runCatching { focus.requestFocus() } }
        }
        if (hints.isNotEmpty() && token != null) HintList(hints, at, ::pick)
        d.reply?.let { ReplyStrip(it) { d.reply = null } }
        TalkBar(d.input, { d.input = it }, if (d.photo != null || d.share != null) "Tambah keterangan" else if (d.reply != null) "Tulis balasan" else "Tulis pesan", d.photo, { d.photo = it }, d.sending, { onSend(null) }, focus = focus, keys = ::keys, intake = intake, armed = d.share != null,
            above = { d.share?.let { s -> SharePending(s, { url, title, m -> Cover(url, title, 36f, m) }, Modifier.padding(start = 12.dp, end = 6.dp, top = 11.dp)) { d.share = null } } }) {
            IconBtn(if (picking) "x" else "film", if (picking) "Tutup pilihan anime" else "Kirim rekomendasi anime", tint = if (d.share != null) Nn.Gold else Nn.Soft, size = 40.dp) { picking = !picking; if (picking) onTray(false) }
            IconBtn(if (tray) "x" else "smile", if (tray) "Tutup stiker" else "Stiker", tint = Nn.Soft, size = 40.dp) { onTray(!tray); picking = false }
        }
    }
}
