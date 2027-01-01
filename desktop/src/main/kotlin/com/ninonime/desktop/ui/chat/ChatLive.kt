package com.ninonime.desktop.ui.chat

import com.ninonime.app.data.Testers
import com.ninonime.app.data.Enters
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.ninonime.app.data.Account
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChatPresence
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Style
import com.ninonime.desktop.account.Person
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.social.ChatDraft
import com.ninonime.desktop.social.ChatRoom
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Menjaga chat tetap baru selama panelnya terbuka. Jedanya sama dengan HP saat jendelanya dipakai, dan lebih jarang saat ditinggal ke aplikasi lain. */
@Composable
internal fun ChatLive(room: ChatRoom, draft: ChatDraft, scroll: ChatScroll) {
    LaunchedEffect(room, room.kick) {
        val target = room.open()
        if (room.error != null) return@LaunchedEffect
        if (target != null) scroll.jump(target) else if (room.newFrom != null) scroll.toNew()
        while (true) {
            if (WindowControl.focused) delay(4_000) else withTimeoutOrNull(30_000) { snapshotFlow { WindowControl.focused }.first { it } }
            val end = scroll.atEnd; val got = room.poll()
            if (got.isNotEmpty()) { if (end) scroll.toEnd() else room.pending += got.count { !it.mine } }
        }
    }
    LaunchedEffect(Unit) { Style.sync() }
    LaunchedEffect(Unit) { while (true) { delay(60_000); Chat.ping() } }
    LaunchedEffect(room) { snapshotFlow { room.msgs.mapNotNullTo(HashSet()) { it.cf } }.collect { runCatching { Cosmetics.ensureItems(it) } } }
    LaunchedEffect(room, scroll) { snapshotFlow { scroll.nearTop && !room.loading }.collect { if (it) room.more() } }
    // hanya dianggap dibaca bila jendelanya memang sedang dipakai
    LaunchedEffect(room, scroll) {
        snapshotFlow { if (WindowControl.focused && !room.loading) scroll.newest() else null }.collectLatest { id ->
            if (scroll.list.firstVisibleItemIndex == 0) room.pending = 0
            if (id == null || room.isRead(id)) return@collectLatest
            delay(600); room.read(id)
        }
    }
    // tanda sedang mengetik; berhenti empat detik setelah ketikan terakhir
    var typing by remember { mutableStateOf(false) }
    LaunchedEffect(draft.input.text) {
        if (draft.input.text.isBlank()) { if (typing) { ChatPresence.setTyping(false); typing = false }; return@LaunchedEffect }
        if (!typing) { ChatPresence.setTyping(true, Account.displayName, Person.me().avatar); typing = true }
        delay(4_000); ChatPresence.setTyping(false); typing = false
    }
    DisposableEffect(Unit) { onDispose { ChatPresence.setTyping(false) } }
    // efek masuk: kabari yang sedang di chat, dan tampilkan yang baru masuk selama panelnya terbuka
    LaunchedEffect(Unit) { Enters.enter(Account.displayName, Person.me().avatar); Testers.load() }
    DisposableEffect(Unit) { onDispose { Enters.leave() } }
}
