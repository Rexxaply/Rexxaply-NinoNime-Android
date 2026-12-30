package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Comment
import com.ninonime.app.data.CommentJump
import com.ninonime.app.data.Discussion
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Social
import com.ninonime.app.data.Sticker
import com.ninonime.app.data.agoText
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.common.LocalOpenAnime
import com.ninonime.app.ui.common.LocalOpenTab
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.launch

/*
 * Diskusi (seperti "Obrolan pembaca" di Ninokuu, isi tetap gaya Instagram tapi lebih ringkas):
 * - Beranda: satu kartu diskusi terbaru + "Lihat semua".
 * - "Lihat semua" → daftar semua diskusi (route "discuss").
 * - Kartu diketuk → halaman utas (route "thread/<id>"): kiriman utama, tombol Buka info anime, balasan, kolom balas di bawah.
 * Data dari supabase/nn-discuss.sql; bila belum dijalankan, kartu memakai komentar terbaru dan ketukan membuka Info anime.
 */

private fun dAgo(ms: Long?): String = if (ms == null) "" else agoText(((System.currentTimeMillis() - ms) / 3_600_000L).coerceAtLeast(0))

/** Buka diskusi: halaman utas, atau (data cadangan) Info anime langsung di ruang komentarnya. */
@Composable
private fun rememberOpenDiscussion(): (Discussion) -> Unit {
    val openTab = LocalOpenTab.current
    val openAnime = LocalOpenAnime.current
    return remember(openTab, openAnime) {
        { d: Discussion ->
            if (d.threaded) { Social.keep(d); openTab("thread/${d.c.id}") }
            else { CommentJump.set(d.animeId, d.episode); openAnime(d.anime, "rel") }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Beranda: satu diskusi terbaru
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun DiscussHomeSection(modifier: Modifier = Modifier) {
    val openTab = LocalOpenTab.current
    val openD = rememberOpenDiscussion()
    var list by remember { mutableStateOf(Social.discussCache) }
    var failed by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        runCatching { Social.discussions(limit = 20) }
            .onSuccess { list = it; Social.discussCache = it; failed = false }
            .onFailure { if (list == null) failed = true }
    }
    Column(modifier.fillMaxWidth().padding(top = 26.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(NnIcons.get("msg", 2f), null, tint = Nn.Tx, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(8.dp))
            Text("Diskusi", style = MaterialTheme.typography.headlineSmall.copy(fontSize = 20.sp, lineHeight = 24.sp), modifier = Modifier.weight(1f))
            Text(
                "Lihat semua", color = Nn.RedT, fontSize = 13.sp, fontWeight = FontWeight.SemiBold,
                modifier = Modifier.clip(RoundedCornerShape(10.dp)).clickable { openTab("discuss") }.padding(horizontal = 6.dp, vertical = 4.dp),
            )
        }
        val first = list?.firstOrNull()
        when {
            list == null && !failed -> Text("Memuat diskusi…", style = MaterialTheme.typography.bodySmall)
            first == null -> EmptyBox("Belum ada diskusi. Tulis komentar di halaman Info anime untuk memulai.")
            else -> DiscussCard(first, bodyLines = 3, onOpen = { openD(first) })
        }
    }
}

@Composable
private fun EmptyBox(text: String) {
    val shape = RoundedCornerShape(16.dp)
    Row(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(16.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(NnIcons.get("msg", 2f), null, tint = Nn.Mu, modifier = Modifier.size(18.dp))
        Text(text, fontSize = 13.sp, color = Nn.Mu)
    }
}

/** Baris kecil "sampul · judul · Eps N" di atas kiriman. */
@Composable
private fun AnimeLabel(d: Discussion) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        CoverImage(d.cover, d.title, Modifier.size(width = 22.dp, height = 30.dp).clip(RoundedCornerShape(5.dp)).background(Nn.S2))
        Text(
            d.title.ifEmpty { "Anime" }, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
            maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false),
        )
        Text(
            d.room, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = Nn.RedT,
            modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(Nn.Red.copy(alpha = 0.14f)).padding(horizontal = 6.dp, vertical = 2.dp),
        )
    }
}

/** Kepala kiriman: foto profil, nama (+ centang), waktu. */
@Composable
private fun AuthorRow(c: Comment, avatar: Int = 34) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CommentAvatar(c, avatar)
        Column(Modifier.weight(1f)) {
            NameLine(c, 13.5f)
            Text(dAgo(c.at), fontSize = 11.sp, color = Nn.Mu)
        }
    }
}

/** Kartu diskusi (Beranda & daftar): label anime, penulis, isi terpotong, foto kecil, tombol "N balasan". */
@Composable
private fun DiscussCard(d: Discussion, bodyLines: Int, onOpen: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(
        Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onOpen).padding(14.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AnimeLabel(d)
        AuthorRow(d.c)
        if (d.c.body.isNotBlank()) Text(
            d.c.body, fontSize = 14.sp, lineHeight = 20.sp, color = Nn.Soft, maxLines = bodyLines, overflow = TextOverflow.Ellipsis,
        )
        d.c.photo?.let { p -> PhotoBox(p, 180.dp, onOpen) }
        d.c.sticker?.let { StickerImage(it, 104, ratio = d.c.stickerRatio) }
        val btn = RoundedCornerShape(12.dp)
        Row(
            Modifier.fillMaxWidth().clip(btn).background(Nn.S2).border(1.dp, Nn.Line, btn).clickable(onClick = onOpen).padding(vertical = 11.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                if (d.c.replies > 0) "${d.c.replies} balasan" else "Balas diskusi", fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx,
            )
            Spacer(Modifier.width(6.dp))
            Icon(NnIcons.get("chev", 2.2f), null, tint = Nn.Tx, modifier = Modifier.size(15.dp))
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Kepala halaman dalam (Diskusi & utas)
// ---------------------------------------------------------------------------------------------------------------------

@Composable
private fun PageHead(title: String, sub: String, onBack: () -> Unit, onRefresh: (() -> Unit)? = null) {
    Row(
        Modifier.fillMaxWidth().background(Nn.Bg).statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp))
        }
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (sub.isNotEmpty()) Text(sub, fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (onRefresh != null) Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onRefresh), contentAlignment = Alignment.Center) {
            Icon(NnIcons.get("refresh", 2f), "Muat ulang", tint = Nn.Tx, modifier = Modifier.size(20.dp))
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))
}

// ---------------------------------------------------------------------------------------------------------------------
// "Lihat semua": daftar semua diskusi, dimuat bertahap saat digulir
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun DiscussListScreen(onBack: () -> Unit) {
    val openD = rememberOpenDiscussion()
    var list by remember { mutableStateOf(Social.discussCache.orEmpty()) }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var more by remember { mutableStateOf(false) }
    var paging by remember { mutableStateOf(false) }
    var kick by remember { mutableIntStateOf(0) }
    val state = rememberLazyListState()

    LaunchedEffect(kick) {
        loading = true; err = null
        runCatching { Social.discussions(limit = 20) }
            .onSuccess { list = it; Social.discussCache = it; more = it.size >= 20 && it.all { d -> d.threaded } }
            .onFailure { err = it.message ?: "Diskusi belum bisa dimuat." }
        loading = false
    }
    // hampir di ujung bawah → muat diskusi yang lebih lama
    val nearEnd by remember { derivedStateOf { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) >= state.layoutInfo.totalItemsCount - 3 } }
    LaunchedEffect(nearEnd, more) {
        if (!nearEnd || !more || paging || list.isEmpty()) return@LaunchedEffect
        paging = true
        runCatching { Social.discussions(before = list.last().c.id, limit = 20) }
            .onSuccess { n -> list = (list + n).distinctBy { it.c.id }; more = n.size >= 20 }
            .onFailure { more = false }
        paging = false
    }

    Column(Modifier.fillMaxSize().background(Nn.Bg)) {
        PageHead("Diskusi", "Obrolan terbaru dari semua anime", onBack, onRefresh = { kick++ })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                list.isEmpty() && loading -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.align(Alignment.Center).size(28.dp))
                list.isEmpty() && err != null -> Text(
                    err.orEmpty() + "\nKetuk untuk coba lagi.", color = Nn.RedT, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).clickable { kick++ },
                )
                list.isEmpty() -> Text(
                    "Belum ada diskusi.\nTulis komentar di halaman Info anime untuk memulai.", color = Nn.Mu, textAlign = TextAlign.Center,
                    style = MaterialTheme.typography.bodySmall, modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                else -> LazyColumn(
                    state = state, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 40.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    items(list.size, key = { i -> "${list[i].c.id}_$i" }) { idx -> val d = list[idx]; DiscussCard(d, bodyLines = 4) { openD(d) } }
                    if (paging) item(key = "paging") {
                        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(20.dp))
                        }
                    }
                    item(key = "nav") { Spacer(Modifier.navigationBarsPadding()) }
                }
            }
        }
    }
}

// ---------------------------------------------------------------------------------------------------------------------
// Halaman utas: kiriman utama, Buka info anime, balasan (gaya Instagram ringkas), kolom balas menempel di bawah
// ---------------------------------------------------------------------------------------------------------------------

@Composable
fun ThreadScreen(id: Long, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val openAnime = LocalOpenAnime.current
    var d by remember(id) { mutableStateOf(Social.cached(id)) }
    var replies by remember(id) { mutableStateOf<List<Comment>?>(null) }
    var err by remember(id) { mutableStateOf<String?>(null) }
    var gone by remember(id) { mutableStateOf(false) }
    var kick by remember(id) { mutableIntStateOf(0) }
    // balasan yang sedang dibalas (null = membalas kiriman utama)
    var target by remember(id) { mutableStateOf<Comment?>(null) }
    var focusTick by remember(id) { mutableIntStateOf(0) }
    var viewing by remember { mutableStateOf<String?>(null) }
    val state = rememberLazyListState()

    LaunchedEffect(id, kick) {
        err = null
        runCatching { Social.discussion(id) }
            .onSuccess { if (it == null) gone = true else d = it }
            .onFailure { if (d == null) err = it.message ?: "Diskusi belum bisa dimuat." }
        runCatching { Social.commentReplies(id) }.onSuccess { replies = it }.onFailure { if (replies == null) replies = emptyList() }
    }

    fun reload(scrollEnd: Boolean) {
        scope.launch {
            runCatching { Social.commentReplies(id) }.onSuccess { r ->
                replies = r
                d = d?.let { it.copy(c = it.c.copy(replies = r.size)) }?.also(Social::keep)
                if (scrollEnd) runCatching { state.animateScrollToItem((state.layoutInfo.totalItemsCount - 1).coerceAtLeast(0)) }
            }
        }
    }

    fun delete(c: Comment) {
        scope.launch {
            runCatching { Social.deleteComment(c.id) }
                .onSuccess {
                    Social.discussCache = null
                    if (c.id == id) { com.ninonime.app.ui.common.NnToast.show("Diskusi dihapus"); onBack() } else reload(false)
                }
                .onFailure { com.ninonime.app.ui.common.NnToast.show(it.message ?: "Gagal menghapus.") }
        }
    }

    Column(Modifier.fillMaxSize().background(Nn.Bg).imePadding()) {
        val cur = d
        PageHead("Diskusi", cur?.let { "${it.title.ifEmpty { "Anime" }} · ${it.room}" }.orEmpty(), onBack, onRefresh = { kick++ })
        Box(Modifier.weight(1f).fillMaxWidth()) {
            when {
                gone -> Text(
                    "Diskusi ini sudah dihapus.", color = Nn.Mu, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                )
                cur == null && err != null -> Text(
                    err.orEmpty() + "\nKetuk untuk coba lagi.", color = Nn.RedT, textAlign = TextAlign.Center, style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).clickable { kick++ },
                )
                cur == null -> CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.5.dp, modifier = Modifier.align(Alignment.Center).size(28.dp))
                else -> LazyColumn(
                    state = state, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 14.dp, bottom = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    item(key = "post") {
                        MainPost(
                            cur,
                            onAnime = { openAnime(cur.anime, "rel") },
                            onReply = { target = null; focusTick++ },
                            onDelete = { delete(cur.c) },
                            onPhoto = { viewing = cur.c.photo?.url },
                        )
                    }
                    item(key = "rh") {
                        Row(Modifier.padding(top = 6.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text("Balasan", style = MaterialTheme.typography.titleLarge.copy(fontSize = 17.sp))
                            val n = replies?.size ?: cur.c.replies
                            if (n > 0) Text("($n)", color = Nn.Mu, fontWeight = FontWeight.SemiBold, fontSize = 14.sp)
                        }
                    }
                    val r = replies
                    when {
                        r == null -> item(key = "rl") { Text("Memuat balasan…", style = MaterialTheme.typography.bodySmall) }
                        r.isEmpty() -> item(key = "re") { Text("Belum ada balasan.", style = MaterialTheme.typography.bodySmall) }
                        else -> items(r.size, key = { i -> "${r[i].id}_$i" }) { idx ->
                            val c = r[idx]
                            ReplyRow(
                                c, replyingHere = target?.id == c.id,
                                onReply = { target = c; focusTick++ }, onDelete = { delete(c) }, onPhoto = { viewing = c.photo?.url },
                            )
                        }
                    }
                }
            }
        }
        // ---- kolom balas menempel di bawah, naik bersama keyboard ----
        if (cur != null && !gone) Column(
            Modifier.fillMaxWidth().background(Color(0xFF0E141F)).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            val t = target
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    buildAnnotatedString {
                        append("Membalas ")
                        withStyle(SpanStyle(color = Nn.Tx, fontWeight = FontWeight.SemiBold)) { append(t?.name ?: cur.c.name) }
                    },
                    fontSize = 12.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f),
                )
                if (t != null) Text(
                    "Batal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
                    modifier = Modifier.clip(RoundedCornerShape(8.dp)).clickable { target = null }.padding(horizontal = 8.dp, vertical = 2.dp),
                )
            }
            // membalas sebuah balasan → hasilnya diawali @nama; awalan yang sama tampil di kolom sejak mengetik
            key(t?.id, focusTick) {
                suspend fun post(text: String, photo: PendingPhoto?, sticker: Sticker?): Boolean = try {
                    val e = Social.addComment(cur.anime, cur.episode, text, t?.id ?: cur.c.id, photo, sticker)
                    if (e != null) { com.ninonime.app.ui.common.NnToast.show(e); false }
                    else { target = null; Social.discussCache = null; reload(true); true }
                } catch (ex: Exception) { com.ninonime.app.ui.common.NnToast.show(ex.message ?: "Balasan gagal dikirim."); false }
                CommentComposer(
                    placeholder = if (t != null) "Tulis balasan…" else "Balas diskusi ini…",
                    onSend = { text, photo -> post(text, photo, null) }, onSticker = { s -> post("", null, s) },
                    autoFocus = focusTick > 0, prefix = t?.let { "@${it.name}" },
                )
            }
        }
    }
    viewing?.let { u -> PhotoViewer(u) { viewing = null } }
}

/** Kiriman utama di halaman utas: isi lengkap, foto, lalu tombol Buka info anime & Tulis balasan. */
@Composable
private fun MainPost(d: Discussion, onAnime: () -> Unit, onReply: () -> Unit, onDelete: () -> Unit, onPhoto: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Column(
            Modifier.fillMaxWidth().clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AnimeLabel(d)
            AuthorRow(d.c, 38)
            if (d.c.body.isNotBlank()) Text(d.c.body, fontSize = 15.sp, lineHeight = 22.sp, color = Nn.Soft)
            d.c.photo?.let { p -> PhotoBox(p, 260.dp, onPhoto) }
            d.c.sticker?.let { CommentSticker(it, d.c.stickerRatio, 132) }
            if (d.c.mine) Text(
                "Hapus diskusi", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
                modifier = Modifier.align(Alignment.End).clip(RoundedCornerShape(8.dp)).clickable(onClick = onDelete).padding(horizontal = 8.dp, vertical = 4.dp),
            )
        }
        val btn = RoundedCornerShape(14.dp)
        Row(
            Modifier.fillMaxWidth().clip(btn).background(Nn.S1).border(1.dp, Nn.Line, btn).clickable(onClick = onAnime).padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(NnIcons.get("info", 2f), null, tint = Nn.Tx, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Buka info anime", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx)
        }
        Row(
            Modifier.fillMaxWidth().clip(btn).background(Nn.Red).clickable(onClick = onReply).padding(vertical = 13.dp),
            horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(NnIcons.get("reply", 2f), null, tint = Color.White, modifier = Modifier.size(17.dp))
            Spacer(Modifier.width(8.dp))
            Text("Tulis balasan", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Color.White)
        }
    }
}

/** Satu balasan: foto profil, nama · waktu, isi (diawali @nama bila membalas balasan lain), foto, Balas / Hapus. */
@Composable
private fun ReplyRow(c: Comment, replyingHere: Boolean, onReply: () -> Unit, onDelete: () -> Unit, onPhoto: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        CommentAvatar(c, 32)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NameLine(c, 13f, modifier = Modifier.weight(1f, fill = false))
                Text(dAgo(c.at), fontSize = 11.5.sp, color = Nn.Mu)
            }
            val tag = c.replyTo != null && c.replyTo != c.rootId && c.replyName.isNotEmpty()
            if (tag || c.body.isNotBlank()) Text(
                buildAnnotatedString {
                    if (tag) withStyle(SpanStyle(color = Nn.Gold, fontWeight = FontWeight.SemiBold)) { append("@${c.replyName} ") }
                    append(c.body)
                },
                fontSize = 14.sp, lineHeight = 20.sp, color = Nn.Soft,
            )
            c.photo?.let { p -> PhotoBox(p, 220.dp, onPhoto, Modifier.padding(top = 4.dp)) }
            c.sticker?.let { CommentSticker(it, c.stickerRatio, 104, Modifier.padding(top = 4.dp)) }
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
