package com.ninonime.app.ui.screens

import android.widget.Toast
import com.ninonime.app.ui.common.IosSmooth
import com.ninonime.app.data.Account
import coil.compose.AsyncImage
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Chat
import com.ninonime.app.data.Comment
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.Notif
import com.ninonime.app.data.SavedState
import com.ninonime.app.data.Social
import com.ninonime.app.data.agoText
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private fun ago(ms: Long?): String = if (ms == null) "" else agoText(((System.currentTimeMillis() - ms) / 3_600_000L).coerceAtLeast(0))

// ---------------------------------------------------------------------------------------------------------------------
// Simpan (♡) + lonceng episode baru di halaman Info anime
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun SaveBar(a: Anime, modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var st by remember(a.id) { mutableStateOf(SavedState()) }
    var busy by remember(a.id) { mutableStateOf(false) }
    LaunchedEffect(a.id) { runCatching { st = Social.savedState(a.id) } }

    fun act(block: suspend () -> SavedState, done: (SavedState) -> String) {
        if (busy) return
        busy = true
        scope.launch {
            try { val s = block(); st = s; Toast.makeText(ctx, done(s), Toast.LENGTH_SHORT).show() }
            catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Gagal menyimpan. Coba lagi.", Toast.LENGTH_LONG).show() }
            busy = false
        }
    }

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillBtn(
            icon = if (st.saved) "heartF" else "heart", label = if (st.saved) "Tersimpan" else "Simpan", on = st.saved, modifier = Modifier.weight(1f),
        ) { act({ if (st.saved) Social.unsave(a.id) else Social.save(a) }) { if (it.saved) "Disimpan di Favorit" else "Dihapus dari Favorit" } }
        PillBtn(
            icon = "bell", label = if (st.notify) "Notifikasi aktif" else "Beri tahu saya", on = st.notify, modifier = Modifier.weight(1f),
        ) { act({ Social.save(a, notify = !st.notify) }) { if (it.notify) "Kamu akan diberi tahu saat episode baru tayang" else "Notifikasi dimatikan" } }
    }
}

@Composable
private fun PillBtn(icon: String, label: String, on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(shape).background(if (on) Nn.Red.copy(alpha = 0.16f) else Nn.S1)
            .border(1.dp, if (on) Nn.RedT.copy(alpha = 0.5f) else Nn.Line, shape).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Komentar: satu ruang untuk anime ("Anime") dan satu ruang per episode ("Eps N")
// ---------------------------------------------------------------------------------------------------------------------

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CommentSection(a: Anime, totalEps: Int, modifier: Modifier = Modifier, startRoom: Int = 0) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var room by remember(a.id) { mutableIntStateOf(startRoom.coerceIn(0, maxOf(totalEps, startRoom))) }
    var reply by remember(a.id) { mutableStateOf<Comment?>(null) }
    var items by remember(a.id) { mutableStateOf<List<Comment>>(emptyList()) }
    var more by remember(a.id) { mutableStateOf(false) }
    var loading by remember(a.id) { mutableStateOf(true) }
    var err by remember(a.id) { mutableStateOf<String?>(null) }
    var counts by remember(a.id) { mutableStateOf<Map<Int, Int>>(emptyMap()) }
    var text by remember(a.id) { mutableStateOf("") }
    var sending by remember(a.id) { mutableStateOf(false) }
    var kick by remember(a.id) { mutableIntStateOf(0) }
    // utas balasan ala Instagram: balasan yang sudah dimuat per komentar utama, dan utas yang sedang dibuka
    var threads by remember(a.id, room) { mutableStateOf<Map<Long, List<Comment>>>(emptyMap()) }
    var opened by remember(a.id, room) { mutableStateOf<Set<Long>>(emptySet()) }
    val composer = remember { BringIntoViewRequester() }

    LaunchedEffect(Unit) { if (Social.myAvatar.isEmpty()) Social.refreshMyAvatar() }
    LaunchedEffect(a.id, room, kick) {
        loading = true; err = null
        try {
            val l = Social.comments(a.id, room); items = l; more = l.size >= 30
            counts = runCatching { Social.commentCounts(a.id) }.getOrDefault(counts)
        } catch (e: Exception) { items = emptyList(); more = false; err = e.message ?: "Komentar belum bisa dimuat." }
        loading = false
    }

    fun loadThread(root: Long, open: Boolean = true) {
        scope.launch {
            runCatching { Social.commentReplies(root) }.onSuccess { r ->
                threads = threads + (root to r)
                items = items.map { if (it.id == root) it.copy(replies = r.size) else it }
                if (open) opened = opened + root
            }
        }
    }

    fun startReply(c: Comment) {
        reply = c
        text = "@${c.name} "
        scope.launch { composer.bringIntoView() }
    }

    fun send() {
        if (sending || text.isBlank()) return
        val r = reply
        // "@nama " di depan hanya penanda; nama yang dibalas sudah tersimpan lewat reply_to
        val body = if (r != null && text.startsWith("@${r.name}")) text.removePrefix("@${r.name}").trim() else text.trim()
        if (body.isEmpty()) return
        sending = true
        scope.launch {
            try {
                val e = Social.addComment(a, room, body, r?.id)
                if (e != null) Toast.makeText(ctx, e, Toast.LENGTH_SHORT).show()
                else {
                    text = ""; reply = null
                    val root = r?.rootId ?: r?.id
                    if (root != null) { loadThread(root); counts = counts + (room to (counts[room] ?: 0) + 1) } else kick++
                }
            } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Komentar gagal dikirim.", Toast.LENGTH_LONG).show() }
            sending = false
        }
    }

    fun delete(c: Comment) {
        scope.launch {
            runCatching { Social.deleteComment(c.id) }
                .onSuccess {
                    val root = c.rootId
                    if (root != null) loadThread(root, open = root in opened) else kick++
                }
                .onFailure { Toast.makeText(ctx, it.message ?: "Gagal menghapus.", Toast.LENGTH_SHORT).show() }
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Komentar", style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp))
            val n = counts.values.sum()
            if (n > 0) Text("($n)", color = Nn.Mu, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
        val rooms = remember(totalEps, startRoom) { (0..maxOf(totalEps, startRoom)).toList() }
        LazyRow(state = rememberLazyListState((room - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rooms, key = { it }) { r ->
                val on = r == room
                val shape = RoundedCornerShape(12.dp)
                val c = counts[r] ?: 0
                Text(
                    (if (r == 0) "Anime" else "Eps $r") + if (c > 0) " · $c" else "", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) Color.White else Nn.Mu,
                    modifier = Modifier.clip(shape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, shape)
                        .clickable { room = r; reply = null; text = "" }.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        Column(Modifier.bringIntoViewRequester(composer), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            reply?.let { r -> ReplyBar(r) { reply = null; text = "" } }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Avatar(Account.displayName, Social.myAvatar, 36)
                NnField(
                    "", text, { if (it.length <= 330) text = it }, Modifier.weight(1f),
                    placeholder = if (room == 0) "Tambahkan komentar…" else "Komentar untuk episode $room…",
                    keyboard = KeyboardOptions(imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { send() }),
                )
                val ok = text.isNotBlank() && !sending
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (ok) Nn.Red else Nn.S2).clickable(enabled = ok) { send() },
                    contentAlignment = Alignment.Center,
                ) { Icon(NnIcons.get("send", 2f), "Kirim", tint = if (ok) Color.White else Nn.Mu, modifier = Modifier.size(20.dp)) }
            }
        }
        when {
            loading && items.isEmpty() -> Text("Memuat komentar…", style = MaterialTheme.typography.bodySmall)
            err != null -> Text(err.orEmpty() + " Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { kick++ })
            items.isEmpty() -> Text("Belum ada komentar. Jadilah yang pertama.", style = MaterialTheme.typography.bodySmall)
            else -> Column(Modifier.animateContentSize(IosSmooth), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items.forEach { c ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CommentItem(c, small = false, onReply = { startReply(c) }, onDelete = { delete(c) })
                        val isOpen = c.id in opened
                        if (isOpen) threads[c.id].orEmpty().forEach { r ->
                            Box(Modifier.padding(start = 48.dp)) { CommentItem(r, small = true, onReply = { startReply(r) }, onDelete = { delete(r) }) }
                        }
                        if (c.replies > 0) Row(
                            Modifier.padding(start = 48.dp).clip(RoundedCornerShape(8.dp))
                                .clickable { if (isOpen) opened = opened - c.id else if (threads[c.id] != null) opened = opened + c.id else loadThread(c.id) }
                                .padding(vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(Modifier.width(26.dp).height(1.dp).background(Nn.Mu.copy(alpha = 0.5f)))
                            Text(
                                if (isOpen) "Sembunyikan balasan" else "Lihat ${c.replies} balasan",
                                fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
                            )
                        }
                    }
                }
                if (more) Text(
                    "Muat komentar lama", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable {
                        scope.launch {
                            runCatching { Social.comments(a.id, room, before = items.last().id) }.onSuccess { items = items + it; more = it.size >= 30 }
                        }
                    }.padding(vertical = 4.dp),
                )
            }
        }
    }
}

/** Foto profil bulat; tanpa foto → huruf awal nama di atas gradasi merah. */
@Composable
internal fun Avatar(name: String, url: String = "", sz: Int = 34) {
    Box(
        Modifier.size(sz.dp).clip(CircleShape).background(Brush.linearGradient(listOf(Nn.Red, Color(0xFF7A1A20)))),
        contentAlignment = Alignment.Center,
    ) {
        Text(name.take(1).uppercase(), fontSize = (sz * 0.41f).sp, fontWeight = FontWeight.Bold, color = Color.White)
        if (url.isNotEmpty()) AsyncImage(url, contentDescription = null, modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop)
    }
}

/** Nama + centang (bila terverifikasi). */
@Composable
internal fun NameLine(c: Comment, fs: Float = 13f, color: Color = Nn.Tx, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(c.name, fontSize = fs.sp, fontWeight = FontWeight.Bold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
        if (c.verified) Box(Modifier.size((fs - 1).dp).clip(CircleShape).background(Color(0xFF3B82F6)), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("check", 3.2f), "Terverifikasi", tint = Color.White, modifier = Modifier.size((fs - 5).dp))
        }
    }
}

/** Bilah "Membalas @nama" di atas kolom tulis, dengan tombol batal. */
@Composable
internal fun ReplyBar(c: Comment, onCancel: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).background(Nn.S1).padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            buildAnnotatedString { append("Membalas "); withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.SemiBold)) { append(if (c.mine) "dirimu sendiri" else "@${c.name}") } },
            fontSize = 12.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
        )
        Box(Modifier.size(30.dp).clip(CircleShape).clickable(onClick = onCancel), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("x", 2.2f), "Batal membalas", tint = Nn.Mu, modifier = Modifier.size(15.dp))
        }
    }
}

/** Satu komentar gaya Instagram: foto, nama · waktu, isi (balasan diawali @nama), lalu "Balas". */
@Composable
private fun CommentItem(c: Comment, small: Boolean, onReply: () -> Unit, onDelete: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(c.name, c.avatar, if (small) 28 else 36)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NameLine(c, 13f, modifier = Modifier.weight(1f, fill = false))
                Text(ago(c.at), fontSize = 12.sp, color = Nn.Mu)
            }
            Text(
                buildAnnotatedString {
                    // @nama hanya saat membalas sebuah balasan (membalas komentar utama tidak perlu, seperti Instagram)
                    if (c.replyTo != null && c.replyTo != c.rootId && c.replyName.isNotEmpty())
                        withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.SemiBold)) { append("@${c.replyName} ") }
                    append(c.body)
                },
                fontSize = 14.sp, lineHeight = 20.sp, color = Nn.Soft,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 2.dp)) {
                Text("Balas", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, modifier = Modifier.clickable(onClick = onReply))
                if (c.mine) Text("Hapus", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, modifier = Modifier.clickable(onClick = onDelete))
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Komentar terbaru di paling bawah Beranda: ketuk → Info anime, langsung ke ruang komentarnya
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun RecentCommentsSection(modifier: Modifier = Modifier) {
    val open = LocalOpenAnime.current
    var list by remember { mutableStateOf(Social.recentCache) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { Social.recentComments() }.onSuccess { list = it; Social.recentCache = it; failed = false }.onFailure { if (list == null) failed = true }
    }
    Column(modifier.fillMaxWidth().padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Text("Komentar", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, lineHeight = 24.sp))
        val l = list
        when {
            l == null && !failed -> Text("Memuat komentar…", style = MaterialTheme.typography.bodySmall)
            l.isNullOrEmpty() -> {
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(NnIcons.get("msg", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
                    Text("Tidak ada komentar", fontSize = 13.sp, color = Nn.Mu)
                }
            }
            else -> l.orEmpty().forEach { c ->
                val shape = RoundedCornerShape(16.dp)
                Row(
                    Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)
                        .clickable { CommentJump.set(c.animeId, c.episode); open(Anime(id = c.animeId, title = c.title, cover = c.cover), "rel") }
                        .padding(10.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    CoverImage(c.cover, c.title, Modifier.size(width = 46.dp, height = 64.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(c.title.ifEmpty { "Anime" }, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            Text(
                                if (c.episode > 0) "Eps ${c.episode}" else "Anime", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.RedT,
                                modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Red.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp),
                            )
                        }
                        Text(
                            buildAnnotatedString { withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.SemiBold)) { append(c.name) }; append(": "); append(c.body) },
                            fontSize = 12.5.sp, lineHeight = 17.sp, color = Nn.Soft, maxLines = 2, overflow = TextOverflow.Ellipsis,
                        )
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(ago(c.at), fontSize = 11.sp, color = Nn.Mu)
                            Text("·", fontSize = 11.sp, color = Nn.Mu)
                            Icon(NnIcons.get("msg", 2f), null, tint = Nn.Gold, modifier = Modifier.size(12.dp))
                            Text("${c.total} komentar · Ikut diskusi", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Nn.Gold)
                        }
                    }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Tombol chat publik di samping lonceng
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun ChatButton(modifier: Modifier = Modifier) {
    val openTab = LocalOpenTab.current
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.size(42.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { openTab("chat") }, contentAlignment = Alignment.Center) {
        Icon(NnIcons.get("msg", 2f), if (Chat.unread > 0) "Chat publik, ${Chat.unread} pesan belum dibaca" else "Chat publik", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        // titik merah: ada pesan chat belum dibaca (diperbarui bersama lonceng, lihat NotifBell)
        if (Chat.unread > 0) Box(
            Modifier.align(Alignment.TopEnd).padding(7.dp).size(if (Chat.unread > 9) 14.dp else 10.dp).clip(CircleShape).background(Nn.Red).border(1.5.dp, Nn.S1, CircleShape),
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Lonceng notifikasi di dekat logo Beranda + lembar daftar notifikasi
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun NotifBell(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    // titik merah lonceng & chat: diperbarui saat Beranda tampil lalu tiap 30 detik selama Beranda terbuka
    LaunchedEffect(Unit) { while (true) { Social.refreshUnread(); delay(30_000) } }
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.size(42.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { open = true }, contentAlignment = Alignment.Center) {
        Icon(NnIcons.get("bell", 2f), "Notifikasi", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        if (Social.unread > 0) Box(
            Modifier.align(Alignment.TopEnd).padding(7.dp).size(if (Social.unread > 9) 14.dp else 10.dp).clip(CircleShape).background(Nn.Red).border(1.5.dp, Nn.S1, CircleShape),
        )
    }
    if (open) NotifSheet { open = false }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotifSheet(onClose: () -> Unit) {
    val open = LocalOpenAnime.current
    val openTab = LocalOpenTab.current
    val scope = rememberCoroutineScope()
    var list by remember { mutableStateOf<List<Notif>?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(Unit) {
        try { list = Social.notifs(); if (list.orEmpty().any { !it.read }) Social.markAllRead() }
        catch (e: Exception) { err = e.message ?: "Notifikasi belum bisa dimuat." }
    }
    ModalBottomSheet(
        onDismissRequest = onClose, containerColor = Color(0xFF121826), scrimColor = Color(0x9E03050A), dragHandle = null,
        shape = RoundedCornerShape(topStart = 26.dp, topEnd = 26.dp),
    ) {
        Column(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 16.dp).padding(top = 14.dp, bottom = 20.dp)) {
            Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("Notifikasi", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                if (!list.isNullOrEmpty()) Text(
                    "Hapus semua", color = Nn.Gold, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.clickable { scope.launch { runCatching { Social.deleteNotif(null) }; list = emptyList() } },
                )
            }
            val l = list
            when {
                err != null -> Text(err.orEmpty(), color = Nn.RedT, style = MaterialTheme.typography.bodySmall)
                l == null -> Text("Memuat…", style = MaterialTheme.typography.bodySmall)
                l.isEmpty() -> Text(
                    "Belum ada notifikasi. Nyalakan \"Beri tahu saya\" di halaman Info anime untuk dapat kabar episode baru.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 12.dp),
                )
                else -> LazyColumn(Modifier.height((l.size.coerceAtMost(5) * 74).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(l, key = { it.id }) { n ->
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)
                                .clickable(enabled = n.animeId != null || n.kind == "chat") {
                                    when {
                                        // sebutan/balasan di chat publik → buka chat tepat di pesan itu
                                        n.kind == "chat" -> { Chat.jumpTo = n.refId; onClose(); openTab("chat") }
                                        n.animeId != null -> { onClose(); open(Anime(id = n.animeId, title = n.title, cover = n.cover), "rel") }
                                    }
                                }.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (n.kind == "chat") Box(
                                Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp)).background(Nn.Gold.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(NnIcons.get("msg", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp)) }
                            else CoverImage(n.cover, n.title, Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(n.title, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(n.body, fontSize = 12.sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                Text(ago(n.at), fontSize = 11.sp, color = Nn.Mu.copy(alpha = 0.8f))
                            }
                            Icon(
                                NnIcons.get("trash", 2f), "Hapus", tint = Nn.Mu,
                                modifier = Modifier.size(18.dp).clickable { scope.launch { runCatching { Social.deleteNotif(n.id) }; list = list?.filter { it.id != n.id } } },
                            )
                        }
                    }
                }
            }
        }
    }
}
