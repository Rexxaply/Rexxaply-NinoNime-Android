package com.ninonime.desktop.ui.comment

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.PendingPhoto
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.ui.talk.TalkBar
import kotlinx.coroutines.launch

/** Kolom tulis komentar. [onSend] mengembalikan true bila terkirim, lalu kolomnya dikosongkan. [onCancel] ada = kolom balasan, langsung siap diketik. */
@Composable
internal fun CommentField(hint: String, modifier: Modifier = Modifier, prefix: String? = null, onCancel: (() -> Unit)? = null, onSend: suspend (String, PendingPhoto?) -> Boolean) {
    var text by remember { mutableStateOf(TextFieldValue("")) }; var photo by remember { mutableStateOf<PendingPhoto?>(null) }; var sending by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope(); val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { if (onCancel != null) runCatching { focus.requestFocus() } }
    fun send() {
        if (sending || text.text.isBlank() && photo == null) return
        sending = true
        scope.launch { try { if (onSend(text.text.trim(), photo)) { text = TextFieldValue(""); photo = null } } finally { sending = false } }
    }
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.Top) {
        if (onCancel == null) { val me = Person.me(); RingFace(me.name, me.avatar, me.exp, me.role, 48f) }
        Box(Modifier.weight(1f)) { TalkBar(text, { text = it }, hint, photo, { photo = it }, sending, ::send, focus = focus, prefix = prefix) }
        if (onCancel != null) Box(Modifier.align(Alignment.CenterVertically)) { Small("Batal", onClick = onCancel) }
    }
}
