package com.ninonime.desktop.ui.chat

import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import com.ninonime.app.data.MsgItem
import com.ninonime.desktop.social.ChatRoom
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/** Letak gulir daftar chat. Daftarnya terbalik: baris ke-0 paling bawah. */
@Stable
internal class ChatScroll(private val room: ChatRoom, val list: LazyListState) {
    /** Pesan yang baru dituju, disorot sebentar. */
    var lit by mutableStateOf<Long?>(null); private set
    val atEnd get() = list.firstVisibleItemIndex <= 1

    /** Menunggu daftarnya selesai disusun dengan isi yang baru. */
    private suspend fun settle() { withTimeoutOrNull(2_000) { snapshotFlow { list.layoutInfo.totalItemsCount }.first { it >= room.items.size } } }
    /** Baris [i] ditaruh sekitar [part] tinggi layar dari atas. */
    private suspend fun reveal(i: Int, part: Float) { settle(); list.scrollToItem(i); list.scrollBy(-(list.layoutInfo.viewportSize.height * (1f - part) - 160f).coerceAtLeast(0f)) }

    suspend fun toEnd(glide: Boolean = true) { settle(); room.pending = 0; if (glide && list.firstVisibleItemIndex < 30) list.animateScrollToItem(0) else list.scrollToItem(0) }
    suspend fun toNew() { room.newIndex().takeIf { it >= 0 }?.let { reveal(it, .12f) } }

    suspend fun jump(id: Long) {
        var i = room.indexOf(id); var tries = 0
        while (i < 0 && room.older && tries++ < 6 && (room.msgs.firstOrNull()?.id ?: 0L) > id) { if (!room.more()) break; i = room.indexOf(id) }
        if (i < 0) { Toasts.show("Pesan itu sudah tidak tersedia"); return }
        lit = null; reveal(i, .45f); lit = id
    }

    /** Pesan terbaru yang sedang terlihat. */
    fun newest(): Long? = list.layoutInfo.visibleItemsInfo.mapNotNull { (room.items.getOrNull(it.index) as? MsgItem)?.m?.id }.maxOrNull()
    val nearTop get() = list.layoutInfo.let { it.totalItemsCount > 0 && (it.visibleItemsInfo.lastOrNull()?.index ?: 0) >= it.totalItemsCount - 3 }
}
