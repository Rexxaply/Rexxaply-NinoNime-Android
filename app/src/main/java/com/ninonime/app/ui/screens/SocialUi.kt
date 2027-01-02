package com.ninonime.app.ui.screens

import android.widget.Toast
import com.ninonime.app.ui.common.IosSmooth
import com.ninonime.app.data.Account
import coil.compose.AsyncImage
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.key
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
import androidx.compose.animation.core.animateFloat
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Chat
import com.ninonime.app.data.Comment
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.Notif
import com.ninonime.app.data.NotifLogic
import com.ninonime.app.data.NotifTap
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.SavedState
import com.ninonime.app.data.Social
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.agoText
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.common.NameText
import com.ninonime.app.ui.common.lookOf
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ime
import kotlinx.coroutines.launch

private fun ago(ms: Long?): String = if (ms == null) "" else agoText(((System.currentTimeMillis() - ms) / 3_600_000L).coerceAtLeast(0))

// ---------------------------------------------------------------------------------------------------------------------
// Simpan (♡) + lonceng episode baru di halaman Info anime
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun SaveBar(a: Anime, modifier: Modifier = Modifier, extra: (@Composable RowScope.() -> Unit)? = null) {
    val save = rememberSaveState(a.id)
    val st = save.st

    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        PillBtn(
            icon = if (st.saved) "heartF" else "heart", label = if (st.saved) "Tersimpan" else "Simpan", on = st.saved, modifier = Modifier.weight(1f), fx = com.ninonime.app.ui.common.ReactKind.HEART,
        ) { save.toggleSave(a) }
        extra?.invoke(this)   // tombol tambahan sebaris (Drama: Unduh Batch)
        // lonceng episode baru hanya untuk Anime/Donghua; Drama tidak punya pengecek episode, jadi tombolnya tidak ditampilkan
        if (com.ninonime.app.data.notifyAllowed(a.category)) PillBtn(
            icon = "bell", label = if (st.notify) "Notifikasi aktif" else "Beri tahu saya", on = st.notify, modifier = Modifier.weight(1f), fx = com.ninonime.app.ui.common.ReactKind.BELL,
        ) { save.toggleBell(a) }
    }
}

/** Tombol Koleksi di layar lebar; di HP bentuknya ikon kecil di baris aksi. */
@Composable
internal fun ListButton(on: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) = PillBtn("layers", if (on) "Ada di koleksimu" else "Masukkan ke koleksi", on, modifier.fillMaxWidth(), onClick = onClick)

@Composable
private fun PillBtn(icon: String, label: String, on: Boolean, modifier: Modifier = Modifier, fx: com.ninonime.app.ui.common.ReactKind? = null, onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    Row(
        modifier.clip(shape).background(if (on) Nn.Red.copy(alpha = 0.16f) else Nn.S1)
            .border(1.dp, if (on) Nn.RedT.copy(alpha = 0.5f) else Nn.Line, shape).clickable(onClick = onClick).padding(vertical = 12.dp),
        horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
    ) {
        if (fx != null) com.ninonime.app.ui.common.ReactIcon(fx, on, NnIcons.get(icon, 2f), null, Nn.RedT, Nn.Tx, 17.dp)
        else Icon(NnIcons.get(icon, 2f), null, tint = if (on) Nn.RedT else Nn.Tx, modifier = Modifier.size(17.dp))
        Spacer(Modifier.width(8.dp))
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1)
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Komentar: satu ruang untuk anime ("Anime") dan satu ruang per episode ("Eps N")
// ---------------------------------------------------------------------------------------------------------------------

/** Isi satu ruang komentar yang terakhir dilihat, supaya tidak dimuat ulang dari kosong tiap kali bagiannya digulir keluar lalu kembali. */
private class KeptComments(val items: List<Comment>, val more: Boolean, val counts: Map<Int, Int>, val threads: Map<Long, List<Comment>>, val opened: Set<Long>, val at: Long)
private const val COMMENT_FRESH_MS = 60_000L
private val keptComments = object : LinkedHashMap<String, KeptComments>(16, .75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, KeptComments>?) = size > 12
}
private fun commentKey(anime: Int, room: Int) = "${com.ninonime.app.data.Supa.session?.userId}:$anime:$room"

@OptIn(ExperimentalFoundationApi::class)
@Composable
/** [roomCodes] = kode episode yang punya ruang komentar (DRAMA: kode season); null = nomor 1..[totalEps] seperti Anime/Donghua. Ruang 0 = ruang judul. */
fun CommentSection(a: Anime, totalEps: Int, modifier: Modifier = Modifier, startRoom: Int = 0, lockRoom: Boolean = false, roomCodes: List<Int>? = null) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var room by androidx.compose.runtime.saveable.rememberSaveable(a.id, startRoom) { mutableIntStateOf(startRoom.coerceIn(0, maxOf(totalEps, startRoom))) }
    val kept = remember(a.id, room) { keptComments[commentKey(a.id, room)] }
    var items by remember(a.id) { mutableStateOf(kept?.items.orEmpty()) }
    var more by remember(a.id) { mutableStateOf(kept?.more == true) }
    var loading by remember(a.id) { mutableStateOf(kept == null) }
    // ruang yang isinya sedang tampil di [items], dan kapan dimuat
    var loaded by remember(a.id) { mutableIntStateOf(if (kept != null) room else -1) }
    val loadedAt = remember(a.id) { longArrayOf(kept?.at ?: 0L) }
    var err by remember(a.id) { mutableStateOf<String?>(null) }
    var counts by remember(a.id) { mutableStateOf<Map<Int, Int>>(kept?.counts.orEmpty()) }
    var kick by remember(a.id) { mutableIntStateOf(0) }
    // utas balasan ala Instagram: balasan yang sudah dimuat per komentar utama, dan utas yang sedang dibuka
    var threads by remember(a.id, room) { mutableStateOf<Map<Long, List<Comment>>>(kept?.threads.orEmpty()) }
    var opened by remember(a.id, room) { mutableStateOf<Set<Long>>(kept?.opened.orEmpty()) }
    // balasan di tempat: kolom tulis muncul tepat di bawah komentar yang dibalas
    var replying by remember(a.id, room) { mutableStateOf<Comment?>(null) }
    var viewing by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(Unit) { if (Social.myAvatar.isEmpty()) Social.refreshMyAvatar() }
    LaunchedEffect(a.id, room, kick) {
        err = null
        if (kick == 0 && kept != null) {
            if (loaded != room) { items = kept.items; more = kept.more; loaded = room; loadedAt[0] = kept.at }
            loading = false
            if (System.currentTimeMillis() - kept.at < COMMENT_FRESH_MS) return@LaunchedEffect
        } else loading = true
        try {
            val l = Social.comments(a.id, room)
            // isi yang diperbarui diam-diam: komentar lama yang sudah dimuat lewat "Muat komentar lama" tetap ada
            val older = if (loaded == room && kick == 0 && l.isNotEmpty()) items.filter { it.id < l.last().id } else emptyList()
            items = l + older; if (older.isEmpty()) more = l.size >= 30
            loaded = room; loadedAt[0] = System.currentTimeMillis()
            counts = runCatching { Social.commentCounts(a.id) }.getOrDefault(counts)
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: Exception) { if (loaded != room || kick != 0) { items = emptyList(); more = false; loaded = -1; err = e.message ?: "Komentar belum bisa dimuat." } }
        loading = false
    }
    androidx.compose.runtime.DisposableEffect(a.id, room) {
        val r = room; val key = commentKey(a.id, r)
        onDispose { if (loaded == r && err == null) keptComments[key] = KeptComments(items, more, counts, threads, opened, loadedAt[0]) }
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

    /** Kirim komentar utama ([to] null) atau balasan. true = terkirim. */
    suspend fun post(text: String, photo: PendingPhoto?, to: Comment?, sticker: Sticker? = null): Boolean = try {
        val e = Social.addComment(a, room, text, to?.id, photo, sticker)
        if (e != null) { com.ninonime.app.ui.common.NnToast.show(e); false }
        else {
            val root = to?.rootId ?: to?.id
            if (root != null) {
                replying = null
                loadThread(root)
                counts = counts + (room to (counts[room] ?: 0) + 1)
            } else kick++
            true
        }
    } catch (e: Exception) { com.ninonime.app.ui.common.NnToast.show(e.message ?: "Komentar gagal dikirim."); false }

    fun delete(c: Comment) {
        scope.launch {
            runCatching { Social.deleteComment(c.id) }
                .onSuccess {
                    val root = c.rootId
                    if (root != null) loadThread(root, open = root in opened) else kick++
                }
                .onFailure { com.ninonime.app.ui.common.NnToast.show(it.message ?: "Gagal menghapus.") }
        }
    }

    /** Kolom balasan di bawah komentar [c] (bila sedang dibalas). */
    @Composable
    fun InlineReply(c: Comment, indent: Int) {
        if (replying?.id != c.id) return
        val bring = remember { BringIntoViewRequester() }
        val density = LocalDensity.current
        val ime = WindowInsets.ime
        // halaman Info menyusut mengikuti keyboard (imePadding di DetailScreen); tiap tinggi keyboard berubah, kolom ini digulir
        // ke area yang terlihat, jadi tidak lagi tertutup keyboard
        LaunchedEffect(c.id) {
            snapshotFlow { ime.getBottom(density) }.collectLatest { delay(80); runCatching { bring.bringIntoView() } }
        }
        // membalas sebuah balasan → hasilnya diawali @nama, jadi @nama sudah tampil di kolom sejak mengetik
        val tag = if (c.rootId != null) "@${c.name}" else null
        key(c.id) {
            CommentComposer(
                placeholder = when { tag != null -> "Tulis balasan…"; c.mine -> "Balas komentarmu…"; else -> "Balas ${c.name}…" },
                onSend = { t, p -> post(t, p, c) },
                onCancel = { replying = null }, autoFocus = true, prefix = tag, onSticker = { s -> post("", null, c, s) },
                modifier = Modifier.padding(start = indent.dp).bringIntoViewRequester(bring).padding(bottom = 10.dp),
            )
        }
    }

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Komentar", style = MaterialTheme.typography.titleLarge.copy(fontSize = 18.sp))
            val n = if (lockRoom) counts[room] ?: 0 else counts.values.sum()
            if (n > 0) Text("($n)", color = Nn.Mu, fontWeight = FontWeight.SemiBold, fontSize = 15.sp)
        }
        val rooms = remember(totalEps, startRoom, roomCodes) { roomCodes?.let { c -> (listOf(0) + c).distinct() } ?: (0..maxOf(totalEps, startRoom)).toList() }
        // lockRoom: ruang dikunci ke satu episode (pemutar) → deretan "Anime / Eps N" disembunyikan
        if (!lockRoom) LazyRow(state = rememberLazyListState((rooms.indexOf(room) - 1).coerceAtLeast(0)), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            items(rooms.size, key = { i -> "${rooms[i]}_$i" }) { idx ->
                val r = rooms[idx]
                val on = r == room
                val shape = RoundedCornerShape(12.dp)
                val c = counts[r] ?: 0
                Text(
                    (if (r == 0) (if (a.category == ContentCategory.DRAMA) "Drama" else "Anime") else com.ninonime.app.data.EpCode.eps(a.category, r)) + if (c > 0) " · $c" else "", fontSize = 12.sp, fontWeight = FontWeight.SemiBold,
                    color = if (on) Color.White else Nn.Mu,
                    modifier = Modifier.clip(shape).background(if (on) Nn.Red else Nn.S1).border(1.dp, if (on) Nn.Red else Nn.Line, shape)
                        .clickable { room = r }.padding(horizontal = 12.dp, vertical = 8.dp),
                )
            }
        }
        // kolom komentar utama (tetap di atas): saat difokus, digulir ke area terlihat dan berjarak 10dp di atas keyboard
        val mainBring = remember { BringIntoViewRequester() }
        var mainFocus by remember { mutableStateOf(false) }
        val mainDensity = LocalDensity.current
        val mainIme = WindowInsets.ime
        LaunchedEffect(mainFocus) {
            if (mainFocus) snapshotFlow { mainIme.getBottom(mainDensity) }.collectLatest { delay(80); runCatching { mainBring.bringIntoView() } }
        }
        key(room) {
            CommentComposer(
                placeholder = if (room == 0) "Tambahkan komentar…" else if (a.category == ContentCategory.DRAMA) "Komentar untuk ${com.ninonime.app.data.EpCode.short(a.category, room)}…" else "Komentar untuk episode $room…",
                onSend = { t, p -> post(t, p, null) }, onSticker = { s -> post("", null, null, s) },
                leading = { Avatar(Account.displayName, Social.myAvatar, 36) },
                modifier = Modifier.onFocusChanged { mainFocus = it.hasFocus }.bringIntoViewRequester(mainBring).padding(bottom = 10.dp),
            )
        }
        when {
            loading && items.isEmpty() -> Text("Memuat komentar…", style = MaterialTheme.typography.bodySmall)
            err != null -> Text(err.orEmpty() + " Ketuk untuk coba lagi.", color = Nn.RedT, style = MaterialTheme.typography.bodySmall, modifier = Modifier.clickable { kick++ })
            items.isEmpty() -> Text("Belum ada komentar.", style = MaterialTheme.typography.bodySmall)
            else -> Column(Modifier.animateContentSize(IosSmooth), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                items.forEach { c ->
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        CommentItem(
                            c, small = false, replyingHere = replying?.id == c.id,
                            onReply = { replying = if (replying?.id == c.id) null else c },
                            onDelete = { delete(c) }, onPhoto = { viewing = c.photo?.url },
                        )
                        InlineReply(c, 48)
                        val isOpen = c.id in opened
                        if (isOpen) threads[c.id].orEmpty().forEach { r ->
                            Box(Modifier.padding(start = 48.dp)) {
                                CommentItem(
                                    r, small = true, replyingHere = replying?.id == r.id,
                                    onReply = { replying = if (replying?.id == r.id) null else r },
                                    onDelete = { delete(r) }, onPhoto = { viewing = r.photo?.url },
                                )
                            }
                            InlineReply(r, 88)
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
    viewing?.let { u -> PhotoViewer(u) { viewing = null } }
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

/** Nama + centang (bila terverifikasi). [kind] = jenis komentarnya, untuk mencari gaya namanya: "comment" atau "komik". */
@Composable
internal fun NameLine(c: Comment, fs: Float = 13f, color: Color = Nn.Tx, modifier: Modifier = Modifier, kind: String = "comment") {
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        NameText(c.name, lookOf(kind, "${c.id}", c.mine), fs, color, Modifier.weight(1f, fill = false))
        if (c.verified) VerifiedBadge((fs + 1).dp)
    }
}

/** Satu komentar gaya Instagram: foto, nama · waktu, isi (balasan diawali @nama), lalu "Balas". */
@Composable
private fun CommentItem(c: Comment, small: Boolean, replyingHere: Boolean, onReply: () -> Unit, onDelete: () -> Unit, onPhoto: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Box(Modifier.openAuthor("comment", c.id)) { Avatar(c.name, c.avatar, if (small) 28 else 36) }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NameLine(c, 13f, modifier = Modifier.weight(1f, fill = false).openAuthor("comment", c.id))
                Text(ago(c.at), fontSize = 12.sp, color = Nn.Mu)
            }
            // @nama hanya saat membalas sebuah balasan (membalas komentar utama tidak perlu, seperti Instagram)
            val tag = c.replyTo != null && c.replyTo != c.rootId && c.replyName.isNotEmpty()
            if (tag || c.body.isNotBlank()) Text(
                buildAnnotatedString {
                    if (tag) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.SemiBold)) { append("@${c.replyName} ") }
                    append(c.body)
                },
                fontSize = 14.sp, lineHeight = 20.sp, color = Nn.Soft,
            )
            c.photo?.let { p -> PhotoBox(p, if (small) 200.dp else 240.dp, onPhoto, Modifier.padding(top = 4.dp)) }
            c.sticker?.let { CommentSticker(it, c.stickerRatio, if (small) 96 else 116, Modifier.padding(top = 4.dp)) }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.padding(top = 2.dp)) {
                Text(
                    "Balas", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = if (replyingHere) Nn.Gold else Nn.Mu,
                    modifier = Modifier.clickable(onClick = onReply),
                )
                if (c.mine) Text("Hapus", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu, modifier = Modifier.clickable(onClick = onDelete))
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
            Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(10.dp).clip(CircleShape).background(Nn.Red).border(1.5.dp, Nn.S1, CircleShape),
        )
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Lonceng notifikasi di dekat logo Beranda + lembar daftar notifikasi
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun NotifBell(modifier: Modifier = Modifier) {
    var open by remember { mutableStateOf(false) }
    // titik merah lonceng & chat: diperbarui saat Beranda tampil lalu tiap 30 detik, hanya selagi aplikasi terlihat (berhenti di latar belakang)
    val lifecycle = androidx.lifecycle.compose.LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(lifecycle) {
        lifecycle.repeatOnLifecycle(androidx.lifecycle.Lifecycle.State.STARTED) { while (true) { Social.refreshUnread(); delay(30_000) } }
    }
    // komik di pop-up Ninokuu tidak ditemukan → buka kotak lonceng
    LaunchedEffect(com.ninonime.app.data.PushOpen.notifs.value) { if (com.ninonime.app.data.PushOpen.notifs.value) { com.ninonime.app.data.PushOpen.notifs.value = false; open = true } }
    val shape = RoundedCornerShape(14.dp)
    Box(modifier.size(42.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable { open = true }, contentAlignment = Alignment.Center) {
        Icon(NnIcons.get("bell", 2f), "Notifikasi", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        if (Social.unread > 0) Box(
            Modifier.align(Alignment.TopEnd).padding(top = 6.dp, end = 6.dp).size(10.dp).clip(CircleShape).background(Nn.Red).border(1.5.dp, Nn.S1, CircleShape),
        )
    }
    val scope = rememberCoroutineScope()
    if (open) NotifSheet { open = false; scope.launch { Social.refreshUnread() } }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NotifSheet(onClose: () -> Unit) {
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
                    "Belum ada notifikasi. Nyalakan \"Beri tahu saya\" di halaman Info anime untuk dapat kabar episode baru. Isinya dihapus setelah 2 minggu.",
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(vertical = 12.dp),
                )
                else -> LazyColumn(Modifier.height((l.size.coerceAtMost(5) * 74).dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(l.size, key = { i -> "${l[i].id}_$i" }) { idx ->
                        val n = l[idx]
                        val shape = RoundedCornerShape(16.dp)
                        Row(
                            Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)
                                .clickable {
                                    // semua notifikasi yang diketuk ditandai terbaca (di server & di daftar); lalu aksi sesuai jenisnya
                                    if (!n.read) { scope.launch { runCatching { Social.markAllRead() } }; list = list?.map { if (it.id == n.id) it.copy(read = true) else it } }
                                    when (NotifLogic.tap(n)) {
                                        // sebutan/balasan di chat publik → buka chat tepat di pesan itu
                                        NotifTap.CHAT -> { Chat.jumpTo = n.refId; onClose(); openTab("chat") }
                                        // halaman anime, donghua, atau komiknya; jalurnya sama dengan pop-up HP (dibuka App)
                                        NotifTap.ANIME, NotifTap.NINOKUU -> {
                                            val link = NotifLogic.link(n)
                                            if (link != null && (link !is com.ninonime.app.data.NotifLink.Comic || com.ninonime.app.data.komik.KomikConfig.open)) { onClose(); com.ninonime.app.data.PushOpen.link.value = link }
                                            else if (n.fromNinokuu) com.ninonime.app.ui.common.NnToast.show(NotifLogic.ninokuuHint(n, com.ninonime.app.data.komik.KomikConfig.open))
                                        }
                                        NotifTap.NONE -> Unit
                                    }
                                }.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically,
                        ) {
                            if (n.kind == "chat" || n.kind == "topup" || (n.fromNinokuu && n.cover.isEmpty())) Box(
                                Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp)).background(Nn.Gold.copy(alpha = 0.12f)),
                                contentAlignment = Alignment.Center,
                            ) { Icon(com.ninonime.app.ui.komik.KomikIcons.get(if (n.kind == "topup") "star" else if (n.fromNinokuu) com.ninonime.app.ui.komik.KomikIcons.READ else "msg", 2f), null, tint = Nn.Gold, modifier = Modifier.size(20.dp)) }
                            else CoverImage(n.cover, n.title, Modifier.size(width = 44.dp, height = 62.dp).clip(RoundedCornerShape(10.dp)).background(Nn.S2))
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    if (n.fromNinokuu) Text(
                                        "Ninokuu", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.Gold, maxLines = 1, softWrap = false,
                                        modifier = Modifier.clip(CircleShape).background(Nn.Gold.copy(alpha = 0.14f)).padding(horizontal = 7.dp, vertical = 2.dp),
                                    )
                                    Text(n.title, Modifier.weight(1f, fill = false), fontSize = 14.sp, fontWeight = if (n.read) FontWeight.Medium else FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    if (!n.read) Box(Modifier.size(7.dp).clip(CircleShape).background(Nn.Red))
                                }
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


/** Avatar komentar: cincin rank sederhana dengan kilau yang berputar mengelilingi foto (seperti .nk2-sheen di Ninokuu). */
@Composable
internal fun CommentAvatar(c: Comment, sz: Int) {
    val col = com.ninonime.app.data.Level.of(c.exp, c.role).color
    val tick = rememberFxTick()
    val fxOn = LocalFxOn.current
    val ring = 2.2f
    Box(
        Modifier.size(sz.dp).then(Modifier.drawBehind {
            val w = ring.dp.toPx(); val r = size.minDimension / 2 - w / 2
            drawCircle(col.copy(alpha = .55f), r, style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            rotate((fxTick(tick, fxOn) * 3.2f) % 360f, center) {
                drawCircle(
                    androidx.compose.ui.graphics.Brush.sweepGradient(listOf(Color.Transparent, Color.Transparent, col, Color.White.copy(alpha = .95f), Color.Transparent), center),
                    r, style = androidx.compose.ui.graphics.drawscope.Stroke(w),
                )
            }
        }).padding((ring + 1.5f).dp),
    ) { Avatar(c.name, c.avatar, sz - 6) }
}
