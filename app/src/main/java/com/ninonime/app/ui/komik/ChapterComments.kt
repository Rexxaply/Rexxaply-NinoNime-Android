package com.ninonime.app.ui.komik

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Level
import com.ninonime.app.data.Media
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Social
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.Supa
import com.ninonime.app.data.agoText
import com.ninonime.app.data.komik.ChapterComment
import com.ninonime.app.data.komik.ChapterRoom
import com.ninonime.app.data.komik.ChapterSocial
import com.ninonime.app.data.komik.shortCount
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.ui.screens.Avatar
import com.ninonime.app.ui.screens.CommentAvatar
import com.ninonime.app.ui.screens.CommentComposer
import com.ninonime.app.ui.screens.CommentSticker
import com.ninonime.app.ui.screens.NameLine
import com.ninonime.app.ui.screens.PhotoBox
import com.ninonime.app.ui.screens.PhotoViewer
import com.ninonime.app.ui.screens.leader.RankChip
import com.ninonime.app.ui.screens.openAuthor
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

/**
 * Komentar satu chapter, lapisan penuh di atas pembaca (posisi bacanya tetap). Bahan yang dipakai sama dengan komentar anime:
 * kolom tulis, foto, foto profil dan rank, centang, balasan yang bisa dibuka tutup. Tambahannya suka, spoiler, dan menu tiap komentar.
 */
@Composable
internal fun ChapterComments(room: ChapterRoom, title: String, cover: String, onClose: () -> Unit) {
    val scope = rememberCoroutineScope()
    val list = rememberLazyListState()
    var items by remember(room) { mutableStateOf<List<ChapterComment>>(emptyList()) }
    var threads by remember(room) { mutableStateOf<Map<Long, List<ChapterComment>>>(emptyMap()) }
    var opened by remember(room) { mutableStateOf<Set<Long>>(emptySet()) }
    var shown by remember(room) { mutableStateOf<Set<Long>>(emptySet()) }           // spoiler yang sudah dibuka
    var loading by remember(room) { mutableStateOf(true) }
    var err by remember(room) { mutableStateOf<String?>(null) }
    var more by remember(room) { mutableStateOf(false) }
    var moreBusy by remember(room) { mutableStateOf(false) }
    var kick by remember(room) { mutableIntStateOf(0) }
    var replying by remember(room) { mutableStateOf<ChapterComment?>(null) }
    var spoiler by remember(room) { mutableStateOf(false) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val likeBusy = remember(room) { HashSet<Long>() }

    BackHandler { if (replying != null) replying = null else onClose() }
    LaunchedEffect(Unit) { if (Social.myAvatar.isEmpty()) Social.refreshMyAvatar() }
    LaunchedEffect(room, kick) {
        loading = true; err = null
        try { val l = ChapterSocial.list(room); items = l; more = l.size >= 30 }
        catch (e: CancellationException) { throw e } catch (e: Exception) { if (items.isEmpty()) err = e.message ?: "Komentar belum bisa dimuat." else NnToast.show(e.message ?: "Komentar belum bisa dimuat.") }
        loading = false
        room.load(force = true)
    }

    fun edit(id: Long, f: (ChapterComment) -> ChapterComment) {
        items = items.map { if (it.c.id == id) f(it) else it }
        threads = threads.mapValues { (_, l) -> l.map { if (it.c.id == id) f(it) else it } }
    }
    fun loadThread(root: Long) {
        scope.launch {
            try {
                val r = ChapterSocial.replies(root)
                threads = threads + (root to r); opened = opened + root
                items = items.map { if (it.c.id == root) it.copy(c = it.c.copy(replies = r.size)) else it }
            } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Balasan belum bisa dimuat.") }
        }
    }
    suspend fun send(text: String, photo: PendingPhoto?, sticker: Sticker? = null): Boolean {
        val to = replying
        return try {
            val e = ChapterSocial.add(room, title, cover, text, spoiler, to?.c?.id, photo, sticker)
            if (e != null) { NnToast.show(e); return false }
            spoiler = false; replying = null
            val root = to?.let { it.c.rootId ?: it.c.id }
            if (root != null) { loadThread(root); scope.launch { room.load(force = true) } } else { kick++; scope.launch { list.scrollToItem(0) } }
            true
        } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Komentar gagal dikirim."); false }
    }
    fun delete(c: ChapterComment) {
        scope.launch {
            try {
                ChapterSocial.delete(c.c.id)
                if (c.c.mine) c.c.photo?.let { p -> scope.launch { Media.remove(p.key) } }      // fotonya ikut dihapus dari R2; gagal = dibereskan pembersih berkas yatim
                if (replying?.c?.id == c.c.id) replying = null
                val root = c.c.rootId
                if (root != null) { loadThread(root); room.load(force = true) } else kick++
            } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Gagal menghapus.") }
        }
    }
    fun like(c: ChapterComment) {
        val id = c.c.id
        if (!likeBusy.add(id)) return
        val on = !c.liked
        edit(id) { it.copy(liked = on, likes = (it.likes + if (on) 1 else -1).coerceAtLeast(0)) }
        scope.launch {
            try { ChapterSocial.like(id, on)?.let { n -> edit(id) { it.copy(likes = n) } } }
            catch (e: CancellationException) { throw e }
            catch (e: Exception) { edit(id) { it.copy(liked = c.liked, likes = c.likes) }; NnToast.show(e.message ?: "Gagal menyimpan suka.") }
            finally { likeBusy.remove(id) }
        }
    }

    @Composable
    fun Entry(c: ChapterComment, small: Boolean) = CommentRow(
        c, small, open = c.c.id in shown, onShow = { shown = shown + c.c.id }, onReply = { replying = c }, onLike = { like(c) }, onDelete = { delete(c) }, onPhoto = { viewing = c.c.photo?.url },
    )

    Column(Modifier.fillMaxSize().background(Nn.Bg).pointerInput(Unit) { detectTapGestures { } }.statusBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onClose), Alignment.Center) { Icon(NnIcons.get("back", 2f), "Kembali membaca", tint = Nn.Tx, modifier = Modifier.size(22.dp)) }
            Column(Modifier.weight(1f)) {
                Text("Komentar" + if (room.comments > 0) " · ${shortCount(room.comments)}" else "", color = Nn.Tx, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                Text("$title · Ch. ${room.chapter}", color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable { kick++ }, Alignment.Center) { Icon(NnIcons.get("refresh", 2f), "Muat ulang komentar", tint = Nn.Tx, modifier = Modifier.size(20.dp)) }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        Box(Modifier.weight(1f).widthIn(max = 720.dp).fillMaxWidth(), Alignment.Center) {
            when {
                loading && items.isEmpty() -> LoadingDots()
                err != null -> Column(Modifier.padding(32.dp), Arrangement.spacedBy(14.dp), Alignment.CenterHorizontally) {
                    Text(err.orEmpty(), color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center)
                    Text("Coba Lagi", color = Nn.Tx, fontSize = 13.sp, fontWeight = FontWeight.Bold, modifier = Modifier.clip(CircleShape).background(Nn.S2).clickable { kick++ }.padding(horizontal = 20.dp, vertical = 10.dp))
                }
                items.isEmpty() -> Text("Belum ada komentar. Jadilah yang pertama.", color = Nn.Mu, fontSize = 13.sp, textAlign = TextAlign.Center, modifier = Modifier.padding(32.dp))
                else -> LazyColumn(
                    Modifier.fillMaxSize(), state = list, verticalArrangement = Arrangement.spacedBy(18.dp),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 16.dp, vertical = 16.dp),
                ) {
                    items(items, key = { it.c.id }) { c ->
                        val open = c.c.id in opened
                        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Entry(c, false)
                            if (open) threads[c.c.id].orEmpty().forEach { r -> key(r.c.id) { Box(Modifier.padding(start = 48.dp)) { Entry(r, true) } } }
                            if (c.c.replies > 0) Row(
                                Modifier.padding(start = 48.dp).clip(RoundedCornerShape(8.dp)).clickable { if (open) opened = opened - c.c.id else loadThread(c.c.id) }.padding(vertical = 4.dp),
                                Arrangement.spacedBy(10.dp), Alignment.CenterVertically,
                            ) {
                                Box(Modifier.width(26.dp).height(1.dp).background(Nn.Mu.copy(alpha = .5f)))
                                Text(if (open) "Sembunyikan balasan" else "${c.c.replies} balasan", color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                            }
                        }
                    }
                    if (more) item(key = "lama") {
                        Text(
                            if (moreBusy) "Memuat…" else "Muat komentar lama", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                            modifier = Modifier.clickable(enabled = !moreBusy) {
                                moreBusy = true
                                scope.launch {
                                    try {
                                        val l = ChapterSocial.list(room, before = items.lastOrNull()?.c?.id)
                                        items = (items + l).distinctBy { it.c.id }; more = l.size >= 30
                                    } catch (e: CancellationException) { throw e } catch (e: Exception) { NnToast.show(e.message ?: "Komentar belum bisa dimuat.") } finally { moreBusy = false }
                                }
                            }.padding(vertical = 6.dp),
                        )
                    }
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        Box(Modifier.widthIn(max = 720.dp).fillMaxWidth().imePadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp)) {
            if (Supa.session == null) LoginPrompt()
            else Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
                    val to = replying
                    if (to != null) Row(Modifier.weight(1f, fill = false).clip(CircleShape).background(Nn.S2).clickable { replying = null }.padding(horizontal = 12.dp, vertical = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                        Text("Membalas ${to.c.name}", color = Nn.Gold, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        Icon(NnIcons.get("x", 2.4f), "Batal membalas", tint = Nn.Mu, modifier = Modifier.size(12.dp))
                    }
                    Row(
                        Modifier.clip(CircleShape).background(if (spoiler) Nn.Red.copy(alpha = .18f) else Nn.S1).border(1.dp, if (spoiler) Nn.RedT else Nn.Line, CircleShape).clickable { spoiler = !spoiler }.padding(horizontal = 12.dp, vertical = 6.dp),
                        Arrangement.spacedBy(6.dp), Alignment.CenterVertically,
                    ) {
                        Icon(NnIcons.get("eyeOff", 2f), null, tint = if (spoiler) Nn.RedT else Nn.Mu, modifier = Modifier.size(14.dp))
                        Text(if (spoiler) "Ditandai spoiler" else "Tandai spoiler", color = if (spoiler) Nn.RedT else Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                    }
                }
                // kolomnya dibuat ulang saat mulai membalas supaya keyboard langsung terbuka
                key(replying?.c?.id) {
                    CommentComposer(
                        placeholder = if (replying != null) "Tulis balasan…" else "Komentar untuk Ch. ${room.chapter}…", onSend = { t, p -> send(t, p) }, onSticker = { s -> send("", null, s) }, autoFocus = replying != null,
                        leading = { Avatar(Account.displayName, Social.myAvatar, 36) },
                    )
                }
            }
        }
    }
    viewing?.let { u -> PhotoViewer(u) { viewing = null } }
}

@Composable
private fun LoginPrompt() {
    val openTab = LocalOpenTab.current
    val shape = RoundedCornerShape(14.dp)
    Row(Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { openTab("akun") }.padding(horizontal = 16.dp, vertical = 14.dp), Arrangement.SpaceBetween, Alignment.CenterVertically) {
        Text("Masuk untuk ikut berdiskusi", color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold)
        Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Mu, modifier = Modifier.size(16.dp))
    }
}

/** Satu komentar: foto profil, nama, rank, waktu, isi, lalu Balas dan suka. [open] = isi spoiler sudah dibuka. */
@Composable
private fun CommentRow(x: ChapterComment, small: Boolean, open: Boolean, onShow: () -> Unit, onReply: () -> Unit, onLike: () -> Unit, onDelete: () -> Unit, onPhoto: () -> Unit) {
    val c = x.c
    val clip = LocalClipboardManager.current
    var menu by remember { mutableStateOf(false) }
    Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
        Box(Modifier.openAuthor("komik", c.id)) { CommentAvatar(c, if (small) 30 else 36) }
        Column(Modifier.weight(1f), Arrangement.spacedBy(4.dp)) {
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                Row(Modifier.weight(1f), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    NameLine(c, 13f, modifier = Modifier.weight(1f, fill = false).openAuthor("komik", c.id), kind = "komik")
                    RankChip(Level.of(c.exp, c.role), 7.5f)
                    c.at?.let { Text(agoText(((System.currentTimeMillis() - it) / 3_600_000L).coerceAtLeast(0)), color = Nn.Mu, fontSize = 11.5.sp, maxLines = 1, softWrap = false) }
                }
                Box {
                    Box(Modifier.size(28.dp).clip(CircleShape).clickable { menu = true }, Alignment.Center) { Icon(NnIcons.get("dots", 2f), "Menu komentar", tint = Nn.Mu, modifier = Modifier.size(16.dp)) }
                    DropdownMenu(menu, { menu = false }, containerColor = Nn.S2) {
                        MenuEntry("Balas", "msg") { menu = false; onReply() }
                        if (c.body.isNotBlank()) MenuEntry("Salin teks", "copy") { menu = false; clip.setText(AnnotatedString(c.body)); NnToast.show("Teks komentar disalin") }
                        if (x.canDelete) MenuEntry("Hapus", "trash") { menu = false; onDelete() }
                    }
                }
            }
            if (x.spoiler && !open) Row(
                Modifier.clip(RoundedCornerShape(10.dp)).background(Nn.S2).clickable(onClick = onShow).padding(horizontal = 12.dp, vertical = 9.dp), Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                Icon(NnIcons.get("eyeOff", 2f), null, tint = Nn.Mu, modifier = Modifier.size(15.dp))
                Text("Spoiler · ketuk untuk melihat", color = Nn.Soft, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold)
            } else {
                val tag = c.replyTo != null && c.replyTo != c.rootId && c.replyName.isNotEmpty()       // membalas sebuah balasan: diawali @nama
                if (tag || c.body.isNotBlank()) Text(
                    buildAnnotatedString {
                        if (tag) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.SemiBold)) { append("@${c.replyName} ") }
                        append(c.body)
                    },
                    color = Nn.Soft, fontSize = 14.sp, lineHeight = 20.sp,
                )
                c.photo?.let { PhotoBox(it, if (small) 200.dp else 240.dp, onPhoto, Modifier.padding(top = 4.dp)) }
                c.sticker?.let { CommentSticker(it, c.stickerRatio, if (small) 96 else 116, Modifier.padding(top = 4.dp)) }
            }
            Row(Modifier.padding(top = 2.dp), Arrangement.spacedBy(18.dp), Alignment.CenterVertically) {
                Text("Balas", color = Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onReply).padding(vertical = 3.dp))
                Row(Modifier.clip(RoundedCornerShape(6.dp)).clickable(onClick = onLike).padding(vertical = 3.dp, horizontal = 2.dp), Arrangement.spacedBy(5.dp), Alignment.CenterVertically) {
                    Icon(NnIcons.get(if (x.liked) "heartF" else "heart", 2f), if (x.liked) "Batal suka" else "Suka", tint = if (x.liked) Nn.RedT else Nn.Mu, modifier = Modifier.size(14.dp))
                    if (x.likes > 0) Text(shortCount(x.likes), color = if (x.liked) Nn.RedT else Nn.Mu, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

@Composable
private fun MenuEntry(text: String, icon: String, onClick: () -> Unit) = DropdownMenuItem(
    text = { Text(text, color = Nn.Tx, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold) }, onClick = onClick,
    leadingIcon = { Icon(NnIcons.get(icon, 2f), null, tint = Nn.Mu, modifier = Modifier.size(17.dp)) },
)
