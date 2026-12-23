package com.ninonime.desktop.social

import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.ChatItem
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.MsgItem
import com.ninonime.app.data.NewItem
import kotlinx.coroutines.CancellationException

/** Isi Chat Publik: pesan yang sudah dimuat dan sampai mana sudah dibaca. Aturannya sama dengan layar chat di HP. */
@Stable
internal class ChatRoom {
    val msgs = mutableStateListOf<ChatMsg>()
    var loading by mutableStateOf(true); internal set
    var error by mutableStateOf<String?>(null); private set
    var older by mutableStateOf(true); private set
    var fetching by mutableStateOf(false); private set
    /** Pesan belum dibaca pertama saat chat dibuka, dan jumlahnya. */
    var newFrom by mutableStateOf<Long?>(null); internal set
    var unread by mutableIntStateOf(0); internal set
    /** Pesan baru selagi pengguna membaca yang lama. */
    var pending by mutableIntStateOf(0)
    /** Naik = muat ulang dari awal. */
    var kick by mutableIntStateOf(0)
    private var seen = 0L
    /** Pesan yang baru masuk; muncul dengan gerakan, bukan tiba-tiba. */
    val fresh = HashSet<Long>()

    /** Terbalik: baris ke-0 paling bawah. */
    val items: List<ChatItem> by derivedStateOf { ChatFlow.items(msgs.toList(), newFrom).asReversed() }
    fun indexOf(id: Long) = items.indexOfFirst { it is MsgItem && it.m.id == id }
    fun newIndex() = items.indexOfFirst { it is NewItem }

    fun merge(got: List<ChatMsg>): List<ChatMsg> {
        val have = msgs.mapTo(HashSet()) { it.id }; val add = got.filter { it.id !in have }
        val last = msgs.lastOrNull()?.id
        if (last != null) add.filter { it.id > last }.forEach { fresh.add(it.id) }
        if (add.isNotEmpty()) { msgs.addAll(add); msgs.sortBy { it.id } }
        return add
    }

    /** Memuat pesan terakhir, ditambah yang lama sampai pesan belum dibaca atau tujuan notifikasi ikut termuat. Mengembalikan pesan tujuannya. */
    suspend fun open(): Long? {
        loading = msgs.isEmpty(); error = null
        val target = Chat.jumpTo.also { Chat.jumpTo = null }
        try {
            val st = runCatching { Chat.open() }.getOrNull()
            var l = Chat.list(limit = 50); var rest = l.size >= 50
            val anchor = target ?: st?.takeIf { it.unread > 0 }?.let { it.lastRead + 1 }
            var pages = 0
            while (anchor != null && rest && l.isNotEmpty() && l.first().id > anchor && pages < 4) { val more = Chat.list(before = l.first().id, limit = 100); rest = more.size >= 100; l = more + l; pages++ }
            older = rest; msgs.clear(); msgs.addAll(l)
            seen = st?.lastRead ?: (l.lastOrNull()?.id ?: 0L); unread = st?.unread ?: 0
            newFrom = st?.takeIf { it.unread > 0 }?.let { s -> l.firstOrNull { it.id > s.lastRead && !it.mine }?.id }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { error = e.message ?: "Chat belum bisa dimuat." }
        loading = false
        return target
    }

    /** Pesan yang lebih lama; false bila tidak ada atau gagal. */
    suspend fun more(): Boolean {
        val first = msgs.firstOrNull() ?: return false
        if (!older || fetching) return false
        fetching = true
        try { val l = Chat.list(before = first.id, limit = 50); older = l.size >= 50; merge(l); return true } catch (e: CancellationException) { throw e } catch (e: Exception) { return false } finally { fetching = false }
    }

    suspend fun poll(): List<ChatMsg> = try { merge(Chat.list(after = msgs.lastOrNull()?.id, limit = 100)) } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }

    fun isRead(id: Long) = id <= seen
    suspend fun read(id: Long) { seen = id; Chat.unread = msgs.count { it.id > id && !it.mine }; Chat.mark(id) }

    suspend fun delete(id: Long) { Chat.delete(id); msgs.removeAll { it.id == id } }

    fun clear() { msgs.clear(); fresh.clear(); loading = true; error = null; older = true; newFrom = null; unread = 0; pending = 0; seen = 0 }
}
