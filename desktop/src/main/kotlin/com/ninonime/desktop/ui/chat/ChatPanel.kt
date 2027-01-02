package com.ninonime.desktop.ui.chat

import com.ninonime.desktop.player.Player
import com.ninonime.app.data.ChatShare
import com.ninonime.desktop.platform.WallPhoto
import com.ninonime.app.ui.common.ChatBackdrop
import com.ninonime.desktop.ui.party.RoundFace
import com.ninonime.desktop.account.Looks
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.EnterHost
import com.ninonime.app.data.Enters
import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.TitleFind
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.BotTitles
import com.ninonime.app.data.AnimeAsk
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.DayItem
import com.ninonime.app.data.MsgItem
import com.ninonime.app.data.NewItem
import com.ninonime.app.data.Sticker
import com.ninonime.app.ui.common.ChatWallpaper
import com.ninonime.app.ui.common.ChatWalls
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.platform.Idle
import com.ninonime.desktop.social.ChatDraft
import com.ninonime.desktop.social.ChatRoom
import com.ninonime.desktop.social.Talk
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ask
import com.ninonime.desktop.ui.common.IconBtn
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.talk.DropHint
import com.ninonime.desktop.ui.talk.photoDrop
import com.ninonime.desktop.ui.talk.rememberPhotoIntake
import kotlinx.coroutines.launch

/** Chat Publik yang hidup: isinya dijaga tetap baru selama panelnya terbuka. */
@Composable
internal fun ChatPanel(onClose: () -> Unit) {
    val scroll = rememberChatScroll(Talk.room)
    ChatLive(Talk.room, Talk.draft, scroll)
    ChatContent(Talk.room, Talk.draft, scroll, Chat.online, onClose)
}

@Composable
internal fun rememberChatScroll(room: ChatRoom): ChatScroll { val list = rememberLazyListState(); return remember(room, list) { ChatScroll(room, list) } }

/** Susunan panel chat. */
@Composable
internal fun ChatContent(room: ChatRoom, draft: ChatDraft, scroll: ChatScroll, online: Int, onClose: () -> Unit) {
    val nav = LocalNavigator.current; val clip = LocalClipboardManager.current; val scope = rememberCoroutineScope()
    val focus = remember { FocusRequester() }
    remember { ChatWalls.load() }
    LaunchedEffect(Unit) { WallPhoto.load() }
    var tray by remember { mutableStateOf(false) }; var owner by remember { mutableStateOf<StickerOwner?>(null) }
    var detail by remember { mutableStateOf<String?>(null) }; var asking by remember { mutableStateOf<ChatMsg?>(null) }
    fun send(s: Sticker?) { scope.launch { if (draft.send(s)) { room.newFrom = null; room.poll(); scroll.toEnd() } } }
    // judul dari NinoBot: dicari dulu di sumber; yang tidak ada persis dibuka di pencarian
    val finding = remember { booleanArrayOf(false) }
    fun named(title: String) {
        if (finding[0]) return
        finding[0] = true; Toasts.show("Membuka $title…")
        scope.launch { try { val a = TitleFind.of(title); if (Talk.covering) Talk.chat = false; if (a != null) nav.open(a) else nav.findAnime(AnimeAsk(BotTitles.names(title), ContentCategory.ANIME)) } finally { finding[0] = false } }
    }
    val events = remember(room, draft, scroll) {
        object : BubbleEvents {
            override fun reply(m: ChatMsg) { draft.reply = m; runCatching { focus.requestFocus() } }
            override fun copy(m: ChatMsg) { clip.setText(AnnotatedString(m.text.ifEmpty { m.share?.title.orEmpty() })); Toasts.show("Pesan disalin") }
            override fun delete(m: ChatMsg) { asking = m }
            override fun jump(id: Long) { scope.launch { scroll.jump(id) } }
            override fun sticker(key: String) { detail = key }
            override fun tag(t: AnimeTag) { if (t.named) { named(t.title); return }; if (Talk.covering) Talk.chat = false; nav.open(Anime(id = t.id, title = t.title)) }
            override fun share(s: ChatShare, play: Boolean) { if (Talk.covering) Talk.chat = false; if (play) Player.watch(s.anime, s.episode) else nav.open(s.anime) }
        }
    }
    // seluruh panelnya tempat melepas foto; setelah itu tinggal menulis keterangan dan Enter
    val intake = rememberPhotoIntake { draft.photo = it; runCatching { focus.requestFocus() } }; var over by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize().photoDrop(intake) { over = it }) {
        Column(Modifier.fillMaxSize()) {
            ChatTop(online, onClose)
            ChatPin()
            // latarnya sampai ke balik baris yang sedang mengetik
            Box(Modifier.weight(1f).fillMaxWidth()) { ChatBackdrop(true, Modifier.matchParentSize(), awake = { Idle.awake() }); Column(Modifier.fillMaxSize()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    room.loading -> Text("Memuat pesan…", Modifier.align(Alignment.Center), fontSize = 14.sp, color = Nn.Mu)
                    room.error != null -> Notice("Chat belum bisa dimuat", room.error.orEmpty(), Modifier.align(Alignment.Center), "refresh", "Coba lagi") { room.kick++ }
                    room.msgs.isEmpty() -> Notice("Belum ada pesan", "Belum ada pesan. Sapa duluan, yuk.", Modifier.align(Alignment.Center), "msg")
                    else -> Messages(room, scroll, events)
                }
                EnterHost(Enters.line, !Looks.moving, Enters::shown, Modifier.align(Alignment.TopCenter).padding(12.dp), { RoundFace(it.name, it.avatar, 36f) }, { PlateArt(it, Looks.moving) }) { e -> NameText(e.name, lookOf("user", e.key, Enters.own(e)), 16f, Color.White) }
            }
            TypingLine(Chat.typers)
            } }
            ChatComposer(draft, focus, tray, { tray = it; if (!it) owner = null }, owner, { owner = it }, { detail = it }, intake, ::send)
        }
        DropHint(over)
        detail?.let { key -> StickerDetail(key, { detail = null }, { detail = null; owner = it; tray = true }, room.msgs.lastOrNull { it.sticker == key }?.stickerRatio ?: 1f) { detail = null; tray = false; send(it) } }
        asking?.let { m ->
            Ask("Hapus pesan ini?", "Pesannya hilang untuk semua orang.", "Hapus", { asking = null }) { asking = null; scope.launch { runCatching { room.delete(m.id) }.onFailure { Toasts.show(it.message ?: "Pesan belum terhapus.") } } }
        }
    }
}

@Composable
private fun BoxScope.Messages(room: ChatRoom, scroll: ChatScroll, on: BubbleEvents) {
    val rows = room.items; val me = Account.username?.lowercase(); val scope = rememberCoroutineScope()
    LazyColumn(Modifier.fillMaxSize(), scroll.list, PaddingValues(top = 10.dp, bottom = 10.dp, end = 6.dp), reverseLayout = true) {
        items(rows.size, key = { rows[it].key }, contentType = { rows[it]::class }) { i ->
            when (val row = rows[i]) {
                is DayItem -> DayLine(row.label)
                NewItem -> NewLine(room.unread)
                is MsgItem -> ChatBubble(row.m, row.head, me, scroll.lit == row.m.id, row.m.id in room.fresh, on)
            }
        }
        if (room.fetching) item("lama") { Box(Modifier.fillMaxWidth().padding(10.dp), Alignment.Center) { Text("Memuat pesan lama…", fontSize = 12.5.sp, color = Nn.Mu) } }
    }
    VerticalScrollbar(rememberScrollbarAdapter(scroll.list), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp), reverseLayout = true)
    val away by remember(scroll) { derivedStateOf { scroll.list.firstVisibleItemIndex > 3 } }
    if (away) Box(Modifier.align(Alignment.BottomEnd).padding(14.dp)) {
        IconBtn("down", "Ke pesan terbaru", Modifier.background(Nn.S2, CircleShape).border(1.dp, Nn.Line, CircleShape)) { scope.launch { scroll.toEnd() } }
        if (room.pending > 0) Text(if (room.pending > 99) "99+" else "${room.pending}", Modifier.align(Alignment.TopEnd).offset(5.dp, (-5).dp).background(Nn.Red, CircleShape).padding(horizontal = 7.dp, vertical = 1.dp), Color.White, 11.5.sp, fontWeight = FontWeight.Bold)
    }
}
