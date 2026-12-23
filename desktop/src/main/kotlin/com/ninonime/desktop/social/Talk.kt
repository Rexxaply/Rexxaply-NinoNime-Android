package com.ninonime.desktop.social

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Chat

/** Panel yang sedang dibuka di atas halaman: Chat Publik, notifikasi, dan foto yang diperbesar. */
internal object Talk {
    val room = ChatRoom()
    val draft = ChatDraft()
    var chat by mutableStateOf(false)
    var notices by mutableStateOf(false)
    /** Panel chat menutupi halaman (jendela sempit); Esc menutupnya. */
    var covering = false
    /** Alamat foto yang sedang dilihat utuh. */
    var photo by mutableStateOf<String?>(null)

    /** Membuka chat tepat di pesan [id]. */
    fun jump(id: Long?) { notices = false; Chat.jumpTo = id; if (chat) room.kick++ else chat = true }

    /** true bila ada yang ditutup. */
    fun escape(): Boolean = when { photo != null -> { photo = null; true }; notices -> { notices = false; true }; chat && covering -> { chat = false; true }; else -> false }

    fun clear() { room.clear(); draft.clear(); chat = false; notices = false; photo = null }
}
