package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.lifecycle.repeatOnLifecycle
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Account
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.BotTrigger
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.ChatPresence
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.Level
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Social
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.UserHit
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.theme.Jakarta
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val WIB = TimeZone.getTimeZone("Asia/Jakarta")
private fun fmt(p: String, ms: Long, loc: Locale = Locale.US) = SimpleDateFormat(p, loc).apply { timeZone = WIB }.format(ms)
private fun dayKey(ms: Long?): String = if (ms == null) "" else fmt("yyyyMMdd", ms)
private fun dayLabel(ms: Long): String {
    val now = System.currentTimeMillis()
    return when (dayKey(ms)) {
        dayKey(now) -> "Hari ini"
        dayKey(now - 86_400_000L) -> "Kemarin"
        else -> fmt("EEEE, d MMMM yyyy", ms, Locale.forLanguageTag("id-ID"))
    }
}
internal fun clock(ms: Long?): String = if (ms == null) "" else fmt("HH:mm", ms)

/** Baris daftar chat: pemisah hari, garis belum dibaca, atau pesan. */
private sealed interface ChatItem { val key: Any }
private class DayItem(val label: String, override val key: String) : ChatItem
private object NewItem : ChatItem { override val key = "unread" }
private class MsgItem(val m: ChatMsg, val head: Boolean) : ChatItem { override val key: Any = m.id }

/** Urutan lama → baru; [newFrom] = pesan belum dibaca pertama (garis "N pesan belum dibaca" di atasnya). */
private fun buildItems(msgs: List<ChatMsg>, newFrom: Long?): List<ChatItem> {
    val out = ArrayList<ChatItem>(msgs.size + 8)
    var prev: ChatMsg? = null
    for (m in msgs) {
        val newDay = prev == null || dayKey(prev.at) != dayKey(m.at)
        if (newDay && m.at != null) out += DayItem(dayLabel(m.at), "d" + dayKey(m.at))
        val isNew = m.id == newFrom
        if (isNew) out += NewItem
        val p = prev
        val head = p == null || newDay || isNew || p.mine != m.mine || p.name != m.name || m.replyTo != null ||
            (m.at != null && p.at != null && m.at - p.at > 10 * 60_000L)
        out += MsgItem(m, head)
        prev = m
    }
    return out
}

/** "@kata" atau "#kata" yang sedang diketik tepat sebelum kursor. [range] = dari tanda @/# sampai kursor. */
private class Token(val kind: Char, val query: String, val range: IntRange)

private val AT_RE = Regex("(?:^|[\\s(])@([A-Za-z0-9_.]{0,20})$")

private fun tokenAt(v: TextFieldValue, tags: List<AnimeTag>): Token? {
    if (!v.selection.collapsed) return null
    val cur = v.selection.end
    val before = v.text.substring(0, cur.coerceIn(0, v.text.length))
    AT_RE.find(before)?.let { m ->
        val g = m.groups[1] ?: return null
        return Token('@', g.value, (g.range.first - 1) until cur)
    }
    BotTrigger.slashQuery(before)?.let { q -> return Token('/', q, (cur - q.length - 1) until cur) }     // perintah "/tanya", "/rek"
    val h = before.lastIndexOf('#')
    if (h < 0 || (h > 0 && !before[h - 1].isWhitespace())) return null
    val q = before.substring(h + 1)
    if (q.length !in 2..40 || q.first().isWhitespace() || '\n' in q || q.count { it == ' ' } > 5) return null
    if (tags.any { before.substring(h).startsWith("#" + it.title) }) return null     // tag yang sudah dipilih
    return Token('#', q.trim(), h until cur)
}

/**
 * Chat publik NinoNime v2 (seperti chat global Ninokuu): satu ruang untuk semua pengguna, pesan disimpan 30 hari.
 * - Level, rank, DEV/MOD & centang di tiap pengirim.
 * - Geser pesan ke kanan untuk membalas; ketuk kutipan untuk melompat ke pesan aslinya.
 * - Dibagi per hari; garis "N pesan belum dibaca" + langsung dibuka di pesan belum dibaca pertama; tombol turun ke bawah.
 * - @username (saran + notifikasi ke orangnya) dan #judul anime (saran dari MyAnimeList, ketuk → Info anime).
 * - Stiker (Semua / Favorit / Buatanku, buat sendiri) — gambar di Cloudflare R2.
 * Pesan baru diambil tiap 4 detik; tanda online tiap 1 menit.
 */
@Composable
fun ChatScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val clip = LocalClipboardManager.current
    val openAnime = LocalOpenAnime.current
    val me = Account.username?.lowercase()
    val list = rememberLazyListState()
    val focus = remember { FocusRequester() }

    val msgs = remember { mutableStateListOf<ChatMsg>() }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var older by remember { mutableStateOf(true) }
    var loadingOld by remember { mutableStateOf(false) }
    var kick by remember { mutableIntStateOf(0) }
    var newFrom by remember { mutableStateOf<Long?>(null) }
    var unreadAtOpen by remember { mutableIntStateOf(0) }
    var seen by remember { mutableLongStateOf(0L) }
    var pendingNew by remember { mutableIntStateOf(0) }
    var flash by remember { mutableStateOf<Long?>(null) }
    var picked by remember { mutableStateOf<Long?>(null) }

    var input by remember { mutableStateOf(TextFieldValue("")) }
    val tags = remember { mutableStateListOf<AnimeTag>() }
    var reply by remember { mutableStateOf<ChatMsg?>(null) }
    var sending by remember { mutableStateOf(false) }
    var photo by remember { mutableStateOf<PendingPhoto?>(null) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val picker = rememberPhotoPicker { photo = it }
    var stickers by remember { mutableStateOf(false) }
    var stickerOpt by remember { mutableStateOf<String?>(null) }
    var userStickers by remember { mutableStateOf<Pair<String, String>?>(null) }

    val items by remember { derivedStateOf { buildItems(msgs.toList(), newFrom).asReversed() } }   // terbalik: indeks 0 = paling bawah
    fun indexOf(id: Long) = items.indexOfFirst { it is MsgItem && it.m.id == id }
    fun newIndex() = items.indexOfFirst { it is NewItem }

    // pesan yang baru masuk (setelah daftar awal): muncul dengan animasi, bukan tiba-tiba
    val fresh = remember { HashSet<Long>() }
    fun merge(new: List<ChatMsg>): List<ChatMsg> {
        val have = msgs.mapTo(HashSet()) { it.id }
        val add = new.filter { it.id !in have }
        val lastId = msgs.lastOrNull()?.id
        if (lastId != null) add.filter { it.id > lastId }.forEach { fresh.add(it.id) }
        if (add.isNotEmpty()) { msgs.addAll(add); msgs.sortBy { it.id } }
        return add
    }

    /** Tunggu daftar selesai disusun ulang (setelah isi berubah) sebelum menggulir. */
    suspend fun settle() { snapshotFlow { list.layoutInfo.totalItemsCount }.first { it >= items.size } }

    /** Gulir supaya item [idx] berada di sekitar [frac] tinggi layar dari atas (daftar terbalik: dihitung dari bawah). */
    suspend fun reveal(idx: Int, frac: Float) {
        settle()
        list.scrollToItem(idx)
        val h = list.layoutInfo.viewportSize.height
        list.scrollBy(-(h * (1f - frac) - 160f).coerceAtLeast(0f))
    }

    suspend fun loadOlder(): Boolean {
        if (!older || loadingOld || msgs.isEmpty()) return false
        loadingOld = true
        val ok = runCatching { Chat.list(before = msgs.first().id, limit = 50) }.onSuccess { old ->
            older = old.size >= 50
            merge(old)
        }.isSuccess
        loadingOld = false
        return ok
    }

    suspend fun jump(id: Long) {
        var idx = indexOf(id)
        var tries = 0
        while (idx < 0 && older && tries < 6 && (msgs.firstOrNull()?.id ?: 0L) > id) {
            if (!loadOlder()) break
            idx = indexOf(id); tries++
        }
        if (idx < 0) { com.ninonime.app.ui.common.NnToast.show("Pesan itu sudah tidak tersedia"); return }
        reveal(idx, 0.45f)
        flash = id
    }

    // ---- buka: penanda baca, pesan terakhir (ditambah pesan lama sampai pesan belum dibaca / tujuan notifikasi ikut termuat) ----
    LaunchedEffect(kick) {
        loading = msgs.isEmpty(); err = null
        val target = Chat.jumpTo.also { Chat.jumpTo = null }
        try {
            if (Social.myAvatar.isEmpty()) launch { Social.refreshMyAvatar() }
            val st = runCatching { Chat.open() }.getOrNull()
            var l = Chat.list(limit = 50)
            older = l.size >= 50
            val anchor = target ?: st?.takeIf { it.unread > 0 }?.let { it.lastRead + 1 }
            var pages = 0
            while (anchor != null && older && l.isNotEmpty() && l.first().id > anchor && pages < 4) {
                val more = Chat.list(before = l.first().id, limit = 100)
                older = more.size >= 100; l = more + l; pages++
            }
            msgs.clear(); msgs.addAll(l)
            seen = st?.lastRead ?: (l.lastOrNull()?.id ?: 0L)
            unreadAtOpen = st?.unread ?: 0
            newFrom = st?.takeIf { it.unread > 0 }?.let { s -> l.firstOrNull { it.id > s.lastRead && !it.mine }?.id }
        } catch (e: Exception) { err = e.message ?: "Chat belum bisa dimuat." }
        // matikan loading DULU: daftar baru dipasang setelah ini, baru bisa digulir
        loading = false
        if (err != null) return@LaunchedEffect
        when {
            target != null -> jump(target)
            newFrom != null -> newIndex().takeIf { it >= 0 }?.let { reveal(it, 0.12f) }
        }
        // pesan baru tiap 4 detik
        while (true) {
            delay(4_000)
            val atBottom = list.firstVisibleItemIndex <= 1
            val fresh = runCatching { Chat.list(after = msgs.lastOrNull()?.id, limit = 100) }.getOrNull()?.let(::merge).orEmpty()
            if (fresh.isEmpty()) continue
            if (atBottom) { settle(); list.animateScrollToItem(0) } else pendingNew += fresh.count { !it.mine }
        }
    }

    // tanda online tiap menit (angka cadangan bila presence realtime belum tersambung)
    LaunchedEffect(Unit) { com.ninonime.app.data.Style.sync() }
    // bingkai kosmetik v2 pengirim: muat item yang belum dikenal (hanya id baru; sekali per id selama aplikasi hidup)
    LaunchedEffect(Unit) {
        snapshotFlow { msgs.mapNotNullTo(HashSet()) { it.cf } }.collect { ids -> runCatching { com.ninonime.app.data.Cosmetics.ensureItems(ids) } }
    }
    LaunchedEffect(Unit) { while (true) { delay(60_000); Chat.ping() } }
    // kabari yang lain bahwa kamu sedang mengetik (berhenti otomatis 4 detik setelah ketikan terakhir / saat kolom kosong)
    var typingSent by remember { mutableStateOf(false) }
    LaunchedEffect(input.text) {
        if (input.text.isBlank()) { if (typingSent) { ChatPresence.setTyping(false); typingSent = false }; return@LaunchedEffect }
        if (!typingSent) { ChatPresence.setTyping(true, com.ninonime.app.data.Account.displayName, com.ninonime.app.data.Social.myAvatar); typingSent = true }
        delay(4_000)
        ChatPresence.setTyping(false); typingSent = false
    }
    DisposableEffect(Unit) { onDispose { ChatPresence.setTyping(false) } }
    // jumlah online realtime: sesi presence dijalankan di level aplikasi (App di MainActivity); layar ini hanya menampilkan Chat.online

    // gulir ke atas → muat pesan lama (daftar terbalik: ujung atas = indeks terakhir)
    val nearTop by remember {
        derivedStateOf {
            val info = list.layoutInfo
            info.totalItemsCount > 0 && (info.visibleItemsInfo.lastOrNull()?.index ?: 0) >= info.totalItemsCount - 3
        }
    }
    LaunchedEffect(Unit) { snapshotFlow { nearTop && !loading }.collect { if (it) loadOlder() } }

    // tandai sudah dibaca sampai pesan terbaru yang terlihat
    LaunchedEffect(Unit) {
        snapshotFlow {
            list.layoutInfo.visibleItemsInfo.mapNotNull { (items.getOrNull(it.index) as? MsgItem)?.m?.id }.maxOrNull()
        }.collectLatest { id ->
            if (list.firstVisibleItemIndex == 0) pendingNew = 0
            if (id == null || id <= seen) return@collectLatest
            delay(600)
            seen = id
            Chat.unread = msgs.count { it.id > id && !it.mine }
            Chat.mark(id)
        }
    }
    DisposableEffect(Unit) { onDispose { Chat.unread = msgs.count { it.id > seen && !it.mine } } }

    fun send(sticker: Sticker? = null) {
        val body = if (sticker == null) input.text.trim() else ""
        val pic = if (sticker == null) photo else null
        if (sending || (sticker == null && body.isEmpty() && pic == null)) return
        sending = true
        scope.launch {
            try {
                val t = if (sticker == null) tags.filter { body.contains("#" + it.title) }.distinctBy { it.id }.take(3) else emptyList()
                val e = Chat.send(body, reply?.id, sticker?.key, t, pic)
                if (e != null) com.ninonime.app.ui.common.NnToast.show(e)
                else {
                    if (sticker == null) { input = TextFieldValue(""); tags.clear(); photo = null }
                    reply = null; newFrom = null; picked = null
                    runCatching { Chat.list(after = msgs.lastOrNull()?.id, limit = 100) }.onSuccess { merge(it) }
                    settle(); list.animateScrollToItem(0)
                }
            } catch (e: Exception) { com.ninonime.app.ui.common.NnToast.show(e.message ?: "Pesan gagal dikirim.") }
            sending = false
        }
    }

    fun insert(range: IntRange, text: String) {
        val t = input.text
        val s = range.first.coerceIn(0, t.length); val e = (range.last + 1).coerceIn(s, t.length)
        val next = t.substring(0, s) + text + t.substring(e)
        if (next.length <= 300) input = TextFieldValue(next, TextRange(s + text.length))
    }

    fun startReply(m: ChatMsg) { reply = m; picked = null; runCatching { focus.requestFocus() } }

    Column(Modifier.fillMaxSize().background(Nn.Bg).imePadding()) {
        // ---- kepala ----
        Row(
            Modifier.fillMaxWidth().background(Nn.Bg).statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Chat Publik", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (Chat.online > 0) {
                        Box(Modifier.size(7.dp).clip(CircleShape).background(Nn.Ok))
                        Text("${Chat.online} online", fontSize = 11.5.sp, color = Nn.Ok, fontWeight = FontWeight.SemiBold)
                        Text("· pesan disimpan 30 hari", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    } else Text("Ngobrol bareng semua pengguna NinoNime", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
        ChatPinBanner()

        // ---- daftar pesan ----
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                loading -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.align(Alignment.Center).size(28.dp))
                err != null -> Text(
                    err.orEmpty() + "\nKetuk untuk coba lagi.", color = Nn.RedT, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).clickable { kick++ },
                )
                msgs.isEmpty() -> Column(Modifier.align(Alignment.Center).padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(NnIcons.get("msg", 2f), null, tint = Nn.Mu, modifier = Modifier.size(30.dp))
                    Text("Belum ada pesan", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                    Text("Sapa teman-teman NinoNime duluan.", fontSize = 12.5.sp, color = Nn.Mu)
                }
                else -> LazyColumn(state = list, reverseLayout = true, modifier = Modifier.fillMaxSize(), contentPadding = PaddingValues(top = 8.dp, bottom = 12.dp)) {
                    items(items.size, key = { i -> "${items[i].key}_$i" }, contentType = { i -> items[i]::class }) { idx ->
                        val row = items[idx]
                        when (row) {
                            is DayItem -> DayChip(row.label)
                            is NewItem -> UnreadDivider(unreadAtOpen)
                            is MsgItem -> {
                                val m = row.m
                                val prog = remember(m.id) { androidx.compose.animation.core.Animatable(if (m.id in fresh) 0f else 1f) }
                                LaunchedEffect(m.id) {
                                    if (prog.value < 1f) { prog.animateTo(1f, androidx.compose.animation.core.tween(340, easing = androidx.compose.animation.core.FastOutSlowInEasing)); fresh.remove(m.id) }
                                }
                                Box(Modifier.animateItem(fadeInSpec = null).graphicsLayer {
                                    val p = prog.value
                                    alpha = p; translationY = (1f - p) * 36.dp.toPx(); scaleX = .94f + .06f * p; scaleY = .94f + .06f * p
                                    transformOrigin = androidx.compose.ui.graphics.TransformOrigin(if (m.mine) 1f else 0f, 1f)
                                }) { ChatBubble(
                                    m, row.head, me, picked == m.id, flash == m.id,
                                    onTap = { picked = if (picked == m.id) null else m.id },
                                    onSticker = { picked = null; stickerOpt = m.sticker },
                                    onPhoto = { picked = null; viewing = m.photo?.url },
                                    onReply = { startReply(m) },
                                    onCopy = { clip.setText(AnnotatedString(m.body)); picked = null; com.ninonime.app.ui.common.NnToast.show("Disalin") },
                                    onDelete = {
                                        picked = null
                                        scope.launch {
                                            runCatching { Chat.delete(m.id) }
                                                .onSuccess { msgs.removeAll { x -> x.id == m.id } }
                                                .onFailure { e -> com.ninonime.app.ui.common.NnToast.show(e.message ?: "Gagal menghapus.") }
                                        }
                                    },
                                    onQuote = { m.replyTo?.let { id -> scope.launch { jump(id) } } },
                                    onName = {
                                        // ketuk nama → sebut orang itu di kolom tulis
                                        val at = input.selection.end.coerceIn(0, input.text.length)
                                        val gap = if (at > 0 && !input.text[at - 1].isWhitespace()) " " else ""
                                        insert(at until at, "$gap@${m.username} ")
                                        runCatching { focus.requestFocus() }
                                    },
                                    onTag = { t -> openAnime(Anime(id = t.id, title = t.title), "rel") },
                                ) }
                            }
                        }
                    }
                    if (loadingOld) item(key = "old") {
                        Box(Modifier.fillMaxWidth().padding(10.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        }
                    }
                }
            }

            // tombol turun ke bawah (muncul saat menggulir ke atas), dengan jumlah pesan baru
            val away by remember { derivedStateOf { list.firstVisibleItemIndex > 3 } }
            if (away && !loading) Box(Modifier.align(Alignment.BottomEnd).padding(end = 14.dp, bottom = 14.dp)) {
                Box {
                    Box(
                        Modifier.size(44.dp).clip(CircleShape).background(Nn.S2).border(1.dp, Nn.Line, CircleShape)
                            .clickable {
                                pendingNew = 0
                                scope.launch { if (list.firstVisibleItemIndex > 30) list.scrollToItem(0) else list.animateScrollToItem(0) }
                            },
                        contentAlignment = Alignment.Center,
                    ) { Icon(NnIcons.get("down", 2.2f), "Ke pesan terbaru", tint = Nn.Tx, modifier = Modifier.size(20.dp)) }
                    if (pendingNew > 0) Text(
                        if (pendingNew > 99) "99+" else "$pendingNew", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Color.White,
                        modifier = Modifier.align(Alignment.TopEnd).offset(x = 6.dp, y = (-6).dp).clip(CircleShape).background(Nn.Red).padding(horizontal = 6.dp, vertical = 1.dp),
                    )
                }
            }
        }

        TypingBar(Chat.typers)

        // ---- saran @username / #anime ----
        val token = remember(input, tags.toList()) { tokenAt(input, tags) }
        var users by remember { mutableStateOf<List<UserHit>>(emptyList()) }
        var animes by remember { mutableStateOf<List<Anime>>(emptyList()) }
        LaunchedEffect(token?.kind, token?.query) {
            users = emptyList(); animes = emptyList()
            val t = token ?: return@LaunchedEffect
            if (t.kind == '@') {
                delay(200)
                val found = runCatching { Chat.suggest(t.query) }.getOrDefault(emptyList())
                // NinoBot bukan akun biasa (tidak ada di daftar username), jadi ditawarkan dari sini
                val q = t.query.trim().lowercase()
                users = if ("ninobot".startsWith(q) && found.none { it.username.equals("NinoBot", true) })
                    listOf(UserHit("NinoBot", "NinoBot · asisten anime", "", true, 0L, "user")) + found else found
            }
            else if (t.kind == '#' && t.query.trim().length >= 2) {
                delay(450)
                animes = runCatching {
                    SourceRegistry.searchIn(ContentCategory.ANIME, t.query, "", 1).items.take(6).onEach(AnimeCache::put)
                }.getOrDefault(emptyList())
            }
        }
        val showUsers = token?.kind == '@' && users.isNotEmpty()
        val showAnime = token?.kind == '#' && animes.isNotEmpty()
        val cmds = token?.takeIf { it.kind == '/' }?.let { BotTrigger.suggest(it.query) } ?: emptyList()
        if (cmds.isNotEmpty()) Column(
            Modifier.fillMaxWidth().background(Color(0xFF0E141F)).padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            val t = token ?: return@Column
            cmds.forEach { c ->
                SuggestRow(onClick = { insert(t.range, c.name + " ") }) {
                    Text(c.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Gold)
                    Text(c.hint, fontSize = 12.sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                }
            }
        }
        if (showUsers || showAnime) Column(
            Modifier.fillMaxWidth().heightIn(max = 236.dp).background(Color(0xFF0E141F)).verticalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 6.dp),
        ) {
            val t = token ?: return@Column
            if (showUsers) users.forEach { u ->
                SuggestRow(onClick = { insert(t.range, "@${u.username} ") }) {
                    RankAvatar(u.name, u.avatar, Level.of(u.exp, u.role), 30)
                    Column(Modifier.weight(1f)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                            Text(u.name, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                            if (u.verified) VerifiedDot(12)
                            RolePill(u.role)
                        }
                        Text("@${u.username}", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1)
                    }
                    RankBadge(Level.of(u.exp, u.role))
                }
            }
            if (showAnime) animes.forEach { a ->
                SuggestRow(onClick = {
                    insert(t.range, "#${a.title} ")
                    if (tags.none { it.id == a.id }) tags += AnimeTag(a.id, a.title)
                }) {
                    CoverImage(a.cover, a.title, Modifier.size(width = 30.dp, height = 42.dp).clip(RoundedCornerShape(7.dp)))
                    Column(Modifier.weight(1f)) {
                        Text(a.title, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(listOfNotNull(a.type.ifEmpty { null }, a.year?.toString()).joinToString(" · ").ifEmpty { "Anime" }, fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1)
                    }
                    Text("#", fontSize = 16.sp, fontWeight = FontWeight.Bold, color = TagBlue)
                }
            }
        }

        // ---- kolom tulis ----
        Column(
            Modifier.fillMaxWidth().background(Color(0xFF0E141F)).navigationBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            reply?.let { r -> ChatReplyBar(r) { reply = null } }
            photo?.let { p -> PendingPhotoChip(p) { photo = null } }
            Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(Nn.S1).border(1.dp, Nn.Line, RoundedCornerShape(15.dp)).clickable { stickers = true },
                    contentAlignment = Alignment.Center,
                ) { Icon(NnIcons.get("smile", 2f), "Stiker", tint = Nn.Gold, modifier = Modifier.size(22.dp)) }
                // multi-baris: tumbuh sampai 5 baris, lalu isinya bisa digeser dari awal sampai akhir teks
                val shape = RoundedCornerShape(18.dp)
                Box(
                    Modifier.weight(1f).heightIn(min = 46.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(horizontal = 14.dp, vertical = 12.dp),
                    contentAlignment = Alignment.CenterStart,
                ) {
                    if (input.text.isEmpty()) Text(
                        when { photo != null -> "Tambah keterangan…"; reply != null -> "Tulis balasan…"; else -> "Tulis pesan… (@ sebut, # anime)" },
                        fontSize = 15.sp, color = Nn.Mu.copy(alpha = 0.8f), maxLines = 1, overflow = TextOverflow.Ellipsis,
                    )
                    BasicTextField(
                        value = input, onValueChange = { if (it.text.length <= 300) input = it },
                        textStyle = TextStyle(fontFamily = Jakarta, fontSize = 15.sp, lineHeight = 21.sp, color = Nn.Tx),
                        cursorBrush = SolidColor(Nn.Gold), maxLines = 5,
                        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
                        modifier = Modifier.fillMaxWidth().focusRequester(focus),
                    )
                }
                PhotoButton(picker)
                val ok = (input.text.isNotBlank() || photo != null) && !sending
                Box(
                    Modifier.size(46.dp).clip(RoundedCornerShape(15.dp)).background(if (ok) Nn.Red else Nn.S2).clickable(enabled = ok) { send() },
                    contentAlignment = Alignment.Center,
                ) {
                    if (sending) CircularProgressIndicator(color = Color.White, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                    else Icon(NnIcons.get("send", 2f), "Kirim", tint = if (ok) Color.White else Nn.Mu, modifier = Modifier.size(20.dp))
                }
            }
            if (input.text.length >= 250) Text(
                "${input.text.length}/300", fontSize = 11.sp, color = if (input.text.length >= 300) Nn.RedT else Nn.Mu,
                modifier = Modifier.align(Alignment.End).padding(end = 60.dp),
            )
        }
    }

    // ---- stiker ----
    if (stickers) StickerPanel(onPick = { s -> stickers = false; send(s) }, onClose = { stickers = false })
    userStickers?.let { u -> StickerPanel(onPick = { s -> userStickers = null; send(s) }, onClose = { userStickers = null }, only = u) }
    viewing?.let { u -> PhotoViewer(u) { viewing = null } }
    stickerOpt?.let { key ->
        StickerOptions(
            key,
            onSend = { s -> stickerOpt = null; send(s) },
            onViewUser = { uid, name -> stickerOpt = null; userStickers = uid to name },
            onClose = { stickerOpt = null },
        )
    }
}

@Composable
private fun SuggestRow(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(horizontal = 8.dp, vertical = 7.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) { content() }
}

/** "[foto][foto] typing…": foto bertambah (membal masuk) tiap ada yang ikut mengetik; titik bergantian naik-turun. */
@Composable
private fun TypingBar(typers: List<com.ninonime.app.data.PresenceBook.Typer>) {
    var shown by remember { mutableStateOf(typers) }
    if (typers.isNotEmpty()) shown = typers
    androidx.compose.animation.AnimatedVisibility(
        visible = typers.isNotEmpty(),
        enter = androidx.compose.animation.expandVertically(androidx.compose.animation.core.tween(180)) + androidx.compose.animation.fadeIn(androidx.compose.animation.core.tween(180)),
        exit = androidx.compose.animation.shrinkVertically(androidx.compose.animation.core.tween(160)) + androidx.compose.animation.fadeOut(androidx.compose.animation.core.tween(160)),
    ) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
            Row(horizontalArrangement = Arrangement.spacedBy((-6).dp)) {
                for (t in shown.take(4)) androidx.compose.runtime.key(t.key) { TypingAvatar(t) }
            }
            if (shown.size > 4) Text("+${shown.size - 4}", fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.padding(start = 10.dp))
            Spacer(Modifier.width(8.dp))
            var phase by remember { mutableStateOf(0) }
            LaunchedEffect(Unit) { while (true) { delay(260); phase = (phase + 1) % 4 } }
            Text("typing", fontSize = 12.sp, color = Nn.Mu, fontWeight = FontWeight.SemiBold)
            for (i in 0..2) {
                val up by androidx.compose.animation.core.animateDpAsState(if (phase == i + 1) (-3).dp else 0.dp, androidx.compose.animation.core.tween(180), label = "dot")
                Text(".", fontSize = 14.sp, color = Nn.Mu, fontWeight = FontWeight.ExtraBold, modifier = Modifier.offset(y = up))
            }
        }
    }
}

@Composable
private fun TypingAvatar(t: com.ninonime.app.data.PresenceBook.Typer) {
    val sc = remember { androidx.compose.animation.core.Animatable(0f) }
    LaunchedEffect(Unit) { sc.animateTo(1f, androidx.compose.animation.core.spring(dampingRatio = 0.45f, stiffness = 420f)) }
    Box(
        Modifier.size(24.dp).graphicsLayer { scaleX = sc.value; scaleY = sc.value }.clip(CircleShape).background(Nn.S2).border(1.5.dp, Nn.Bg, CircleShape),
        contentAlignment = Alignment.Center,
    ) {
        if (t.avatar.isNotBlank()) coil.compose.AsyncImage(t.avatar, null, Modifier.fillMaxSize(), contentScale = androidx.compose.ui.layout.ContentScale.Crop)
        else Text(t.name.trim().take(1).uppercase().ifEmpty { "?" }, fontSize = 11.sp, fontWeight = FontWeight.Bold, color = Nn.Tx)
    }
}
