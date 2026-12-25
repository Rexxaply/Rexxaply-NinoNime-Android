package com.ninonime.desktop.ui.chat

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
    var at by remember(hints) { mutableIntStateOf(0) }
    fun pick(h: Hint) { token?.let { d.accept(h, it) } }
    fun keys(e: KeyEvent): Boolean {
        if (hints.isEmpty() || e.type != KeyEventType.KeyDown) return false
        when (e.key) { Key.DirectionDown -> at = (at + 1) % hints.size; Key.DirectionUp -> at = (at + hints.size - 1) % hints.size; Key.Enter, Key.Tab -> pick(hints[at]); else -> return false }
        return true
    }
    Column(Modifier.fillMaxWidth().padding(horizontal = 10.dp).padding(bottom = 10.dp), Arrangement.spacedBy(8.dp)) {
        if (tray) StickerTray(owner, onOwner, onDetail, { onTray(false); onSend(it) }, Modifier.fillMaxWidth().height(330.dp))
        if (hints.isNotEmpty() && token != null) HintList(hints, at, ::pick)
        d.reply?.let { ReplyStrip(it) { d.reply = null } }
        TalkBar(d.input, { d.input = it }, if (d.photo != null) "Tambah keterangan" else if (d.reply != null) "Tulis balasan" else "Tulis pesan, @ sebut, # judul", d.photo, { d.photo = it }, d.sending, { onSend(null) }, focus = focus, keys = ::keys, intake = intake) {
            IconBtn(if (tray) "x" else "smile", if (tray) "Tutup stiker" else "Stiker", tint = Nn.Gold, size = 40.dp) { onTray(!tray) }
        }
    }
}
