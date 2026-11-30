package com.ninonime.app.ui.screens

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Comment
import com.ninonime.app.data.Social
import com.ninonime.app.data.agoText
import com.ninonime.app.ui.common.NnField
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

private val WIB = TimeZone.getTimeZone("Asia/Jakarta")
private fun dayKey(ms: Long?): String = if (ms == null) "" else SimpleDateFormat("yyyyMMdd", Locale.US).apply { timeZone = WIB }.format(ms)
private fun dayLabel(ms: Long): String = SimpleDateFormat("d MMMM yyyy", Locale.forLanguageTag("id-ID")).apply { timeZone = WIB }.format(ms)
private fun clock(ms: Long?): String = if (ms == null) "" else SimpleDateFormat("HH:mm", Locale.US).apply { timeZone = WIB }.format(ms)
private fun agoShort(ms: Long?): String = if (ms == null) "" else agoText(((System.currentTimeMillis() - ms) / 3_600_000L).coerceAtLeast(0))

/**
 * Chat publik NinoNime (seperti chat publik Ninokuu): satu ruang untuk semua pengguna, pesan disimpan 30 hari.
 * Pesan baru diambil tiap 4 detik selama layar terbuka. Ketuk pesan → Balas / Hapus (pesan sendiri).
 */
@Composable
fun ChatScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val msgs = remember { mutableStateListOf<Comment>() }
    var loading by remember { mutableStateOf(true) }
    var err by remember { mutableStateOf<String?>(null) }
    var older by remember { mutableStateOf(true) }
    var loadingOld by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    var sending by remember { mutableStateOf(false) }
    var reply by remember { mutableStateOf<Comment?>(null) }
    var picked by remember { mutableStateOf<Long?>(null) }
    var kick by remember { mutableStateOf(0) }
    val list = rememberLazyListState()

    fun merge(new: List<Comment>) {
        val have = msgs.mapTo(HashSet()) { it.id }
        new.filter { it.id !in have }.takeIf { it.isNotEmpty() }?.let { msgs.addAll(it); msgs.sortBy { m -> m.id } }
    }

    // muat awal + ambil pesan baru berkala
    LaunchedEffect(Unit) { if (Social.myAvatar.isEmpty()) Social.refreshMyAvatar() }
    LaunchedEffect(kick) {
        loading = msgs.isEmpty(); err = null
        try {
            val l = Social.chat(); msgs.clear(); msgs.addAll(l); older = l.size >= 50
        } catch (e: Exception) { err = e.message ?: "Chat belum bisa dimuat." }
        // matikan loading DULU: daftar pesan baru dipasang setelah ini, dan scrollToItem menunggu daftar itu tampil
        // (sebelumnya urutannya terbalik → layar tertahan di loading saat chat sudah berisi pesan)
        loading = false
        if (err != null) return@LaunchedEffect
        if (msgs.isNotEmpty()) list.scrollToItem(msgs.lastIndex)
        while (true) {
            delay(4_000)
            val atEnd = list.layoutInfo.visibleItemsInfo.lastOrNull()?.index?.let { it >= msgs.lastIndex - 1 } ?: true
            val before = msgs.size
            runCatching { Social.chat(after = msgs.lastOrNull()?.id) }.onSuccess { merge(it) }
            if (msgs.size > before && atEnd) list.animateScrollToItem(msgs.lastIndex)
        }
    }

    // gulir ke atas → muat pesan lama
    val nearTop by remember { derivedStateOf { list.firstVisibleItemIndex <= 1 } }
    LaunchedEffect(Unit) {
        snapshotFlow { nearTop }.collect { top ->
            if (top && older && !loadingOld && msgs.isNotEmpty() && !loading) {
                loadingOld = true
                runCatching { Social.chat(before = msgs.first().id) }.onSuccess { old ->
                    older = old.size >= 50
                    val keep = list.firstVisibleItemIndex
                    msgs.addAll(0, old.filter { o -> msgs.none { it.id == o.id } })
                    list.scrollToItem(keep + old.size)
                }
                loadingOld = false
            }
        }
    }

    fun send() {
        if (sending || text.isBlank()) return
        sending = true
        scope.launch {
            try {
                val e = Social.sendChat(text, reply?.id)
                if (e != null) Toast.makeText(ctx, e, Toast.LENGTH_SHORT).show()
                else {
                    text = ""; reply = null
                    runCatching { Social.chat(after = msgs.lastOrNull()?.id) }.onSuccess { merge(it) }
                    if (msgs.isNotEmpty()) list.animateScrollToItem(msgs.lastIndex)
                }
            } catch (e: Exception) { Toast.makeText(ctx, e.message ?: "Pesan gagal dikirim.", Toast.LENGTH_LONG).show() }
            sending = false
        }
    }

    Column(Modifier.fillMaxSize().background(Nn.Bg).imePadding()) {
        // kepala
        Row(
            Modifier.fillMaxWidth().background(Nn.Bg).statusBarsPadding().padding(horizontal = 10.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).clickable(onClick = onBack), contentAlignment = Alignment.Center) {
                Icon(NnIcons.get("back", 2f), "Kembali", tint = Nn.Tx, modifier = Modifier.size(22.dp))
            }
            Column(Modifier.weight(1f)) {
                Text("Chat Publik", fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text("Ngobrol bareng semua pengguna NinoNime", fontSize = 11.5.sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Nn.Line))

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
                else -> LazyColumn(
                    state = list, modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (loadingOld) item(key = "old") {
                        Box(Modifier.fillMaxWidth().padding(8.dp), contentAlignment = Alignment.Center) {
                            CircularProgressIndicator(color = Nn.Gold, strokeWidth = 2.dp, modifier = Modifier.size(18.dp))
                        }
                    }
                    itemsIndexed(msgs, key = { _, m -> m.id }) { i, m ->
                        val prev = msgs.getOrNull(i - 1)
                        val newDay = prev == null || dayKey(prev.at) != dayKey(m.at)
                        val head = prev == null || newDay || prev.name != m.name || prev.mine != m.mine || m.replyTo != null
                        Column {
                            if (newDay && m.at != null) Text(
                                dayLabel(m.at), fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = Nn.Mu,
                                modifier = Modifier.align(Alignment.CenterHorizontally).padding(vertical = 10.dp)
                                    .clip(CircleShape).background(Nn.S1).padding(horizontal = 12.dp, vertical = 4.dp),
                            )
                            Bubble(
                                m, head, picked == m.id,
                                onTap = { picked = if (picked == m.id) null else m.id },
                                onReply = { reply = m; picked = null },
                                onDelete = {
                                    picked = null
                                    scope.launch {
                                        runCatching { Social.deleteChat(m.id) }
                                            .onSuccess { msgs.removeAll { it.id == m.id } }
                                            .onFailure { Toast.makeText(ctx, it.message ?: "Gagal menghapus.", Toast.LENGTH_SHORT).show() }
                                    }
                                },
                            )
                        }
                    }
                }
            }
        }

        // kolom tulis
        Column(
            Modifier.fillMaxWidth().background(Color(0xFF0E141F)).navigationBarsPadding().padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            reply?.let { r -> ReplyBar(r) { reply = null } }
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                NnField(
                    "", text, { if (it.length <= 300) text = it }, Modifier.weight(1f),
                    placeholder = if (reply != null) "Tulis balasan…" else "Tulis pesan untuk semua…",
                    keyboard = KeyboardOptions(imeAction = ImeAction.Send), actions = KeyboardActions(onSend = { send() }),
                )
                val ok = text.isNotBlank() && !sending
                Box(
                    Modifier.size(52.dp).clip(RoundedCornerShape(16.dp)).background(if (ok) Nn.Red else Nn.S2).clickable(enabled = ok) { send() },
                    contentAlignment = Alignment.Center,
                ) { Icon(NnIcons.get("send", 2f), "Kirim", tint = if (ok) Color.White else Nn.Mu, modifier = Modifier.size(20.dp)) }
            }
        }
    }
}

@Composable
private fun Bubble(m: Comment, head: Boolean, picked: Boolean, onTap: () -> Unit, onReply: () -> Unit, onDelete: () -> Unit) {
    val mine = m.mine
    val shape = RoundedCornerShape(
        topStart = if (!mine && head) 6.dp else 18.dp, topEnd = if (mine && head) 6.dp else 18.dp, bottomStart = 18.dp, bottomEnd = 18.dp,
    )
    Row(
        Modifier.fillMaxWidth().padding(top = if (head) 8.dp else 0.dp),
        horizontalArrangement = if (mine) Arrangement.End else Arrangement.Start, verticalAlignment = Alignment.Top,
    ) {
        if (!mine) {
            if (head) Avatar(m.name, m.avatar, 30) else Spacer(Modifier.size(30.dp, 1.dp))
            Spacer(Modifier.size(8.dp))
        }
        Column(horizontalAlignment = if (mine) Alignment.End else Alignment.Start) {
            if (head) NameLine(m, 12f, if (mine) Nn.Tx else Nn.Gold, Modifier.padding(start = 4.dp, end = 4.dp, bottom = 3.dp))
            Column(
                Modifier.widthIn(max = 280.dp).clip(shape)
                    .background(if (mine) Nn.Red.copy(alpha = 0.22f) else Nn.S1)
                    .border(1.dp, if (picked) Nn.Gold.copy(alpha = 0.6f) else if (mine) Nn.RedT.copy(alpha = 0.28f) else Nn.Line, shape)
                    .clickable(onClick = onTap).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                ReplyQuote(m)
                Text(m.body, fontSize = 14.sp, lineHeight = 20.sp, color = Nn.Tx)
                Text(clock(m.at), fontSize = 10.sp, color = Nn.Mu, modifier = Modifier.align(Alignment.End))
            }
            AnimatedVisibility(picked, enter = fadeIn() + expandVertically(), exit = fadeOut() + shrinkVertically()) {
                Row(Modifier.padding(top = 5.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    MiniAction("reply", "Balas", Nn.Tx, onReply)
                    if (mine) MiniAction("trash", "Hapus", Nn.RedT, onDelete)
                    Text(agoShort(m.at), fontSize = 11.sp, color = Nn.Mu, modifier = Modifier.align(Alignment.CenterVertically).padding(start = 4.dp))
                }
            }
        }
        if (mine) {
            Spacer(Modifier.size(8.dp))
            if (head) Avatar(m.name, m.avatar.ifEmpty { Social.myAvatar }, 30) else Spacer(Modifier.size(30.dp, 1.dp))
        }
    }
}

@Composable
private fun MiniAction(icon: String, label: String, tint: Color, onClick: () -> Unit) {
    val shape = RoundedCornerShape(10.dp)
    Row(
        Modifier.clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onClick).padding(horizontal = 10.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Icon(NnIcons.get(icon, 2f), null, tint = tint, modifier = Modifier.size(14.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tint)
    }
}
