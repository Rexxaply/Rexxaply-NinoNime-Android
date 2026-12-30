package com.ninonime.desktop.social

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Comment
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Social
import com.ninonime.app.data.Sticker
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.CancellationException

/** Komentar satu judul. [room] 0 = ruang judulnya, selain itu kode episode; ruangnya sama dengan di HP. */
@Stable
internal class CommentRoom(anime: Anime, start: Int) {
    var anime by mutableStateOf(anime)
    var room by mutableIntStateOf(start); private set
    var items by mutableStateOf<List<Comment>?>(null); internal set
    var more by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    var counts by mutableStateOf<Map<Int, Int>>(emptyMap()); internal set
    /** Balasan yang sudah dimuat per komentar utama, dan yang sedang dibuka. */
    var threads by mutableStateOf<Map<Long, List<Comment>>>(emptyMap()); internal set
    var opened by mutableStateOf<Set<Long>>(emptySet())
    /** Komentar yang sedang dibalas; kolomnya muncul tepat di bawahnya. */
    var replying by mutableStateOf<Comment?>(null)

    fun pick(r: Int) { if (r != room) { room = r; items = null; more = false; error = null; threads = emptyMap(); opened = emptySet(); replying = null } }

    suspend fun load() {
        error = null
        try { val l = Social.comments(anime.id, room); items = l; more = l.size >= PAGE; counts = Social.commentCounts(anime.id) }
        catch (e: CancellationException) { throw e } catch (e: Exception) { if (items == null) error = e.message ?: "Komentar belum bisa dimuat." }
    }
    suspend fun older() {
        val now = items ?: return; val last = now.lastOrNull() ?: return
        safely("Komentar lama belum bisa dimuat.") { val l = Social.comments(anime.id, room, before = last.id); items = now + l; more = l.size >= PAGE }
    }

    /** Halaman satu diskusi: hanya komentar [c], dengan balasannya langsung terbuka. */
    fun seed(c: Comment) { items = listOf(c); alone = true }
    suspend fun openThread(root: Long) = thread(root)
    private var alone = false

    suspend fun toggle(root: Long) { if (root in opened) opened = opened - root else if (threads[root] != null) opened = opened + root else thread(root) }
    private suspend fun thread(root: Long, open: Boolean = true) = safely("Balasannya belum bisa dimuat.") {
        val r = Social.commentReplies(root)
        threads = threads + (root to r); items = items?.map { if (it.id == root) it.copy(replies = r.size) else it }
        if (open) opened = opened + root
    }

    /** [to] null = komentar utama. true = terkirim. */
    suspend fun post(text: String, photo: PendingPhoto?, to: Comment?, sticker: Sticker? = null): Boolean {
        val trouble = try { Social.addComment(anime, room, text, to?.id, photo, sticker) } catch (e: CancellationException) { throw e } catch (e: Exception) { e.message ?: "Komentar belum terkirim. Coba lagi." }
        if (trouble != null) { Toasts.show(trouble); return false }
        Social.discussCache = null
        val root = to?.rootId ?: to?.id
        if (root == null) load() else { replying = null; thread(root); counts = counts + (room to (counts[room] ?: 0) + 1) }
        return true
    }
    suspend fun delete(c: Comment) = safely("Komentar belum terhapus.") {
        Social.deleteComment(c.id); Social.discussCache = null
        val root = c.rootId
        if (root == null && alone) items = emptyList() else if (root == null) load() else { thread(root, root in opened); counts = counts + (room to ((counts[room] ?: 1) - 1).coerceAtLeast(0)) }
    }

    private suspend fun safely(fail: String, work: suspend () -> Unit) { try { work() } catch (e: CancellationException) { throw e } catch (e: Exception) { Toasts.show(e.message ?: fail) } }
    private companion object { const val PAGE = 30 }
}
