package com.ninonime.desktop.social

import com.ninonime.app.data.ChatShare
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChatFlow
import com.ninonime.app.data.ChatMsg
import com.ninonime.app.data.ChatToken
import com.ninonime.app.data.PendingPhoto
import com.ninonime.app.data.Sticker
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.CancellationException

/** Yang sedang ditulis di chat; tetap ada walau panelnya ditutup. */
@Stable
internal class ChatDraft {
    var input by mutableStateOf(TextFieldValue(""))
    val tags = mutableStateListOf<AnimeTag>()
    var reply by mutableStateOf<ChatMsg?>(null)
    var photo by mutableStateOf<PendingPhoto?>(null)
    /** Anime yang akan direkomendasikan lewat kartu. */
    var share by mutableStateOf<ChatShare?>(null)
    var sending by mutableStateOf(false); private set

    val token: ChatToken? get() = if (input.selection.collapsed) ChatFlow.token(input.text, input.selection.end, tags.toList()) else null

    /** Mengganti [range] dengan [text] dan menaruh kursor di belakangnya. */
    fun insert(range: IntRange, text: String) {
        val t = input.text; val s = range.first.coerceIn(0, t.length); val e = (range.last + 1).coerceIn(s, t.length)
        val next = t.substring(0, s) + text + t.substring(e)
        if (next.length <= MAX_TEXT) input = TextFieldValue(next, TextRange(s + text.length))
    }

    /** true = terkirim. [sticker] = stiker atau GIF GIPHY; tulisan yang sedang diketik dibiarkan. */
    suspend fun send(sticker: Sticker? = null): Boolean {
        val body = if (sticker == null) input.text.trim() else ""; val pic = if (sticker == null) photo else null; val card = if (sticker == null) share else null
        if (sending || sticker == null && body.isEmpty() && pic == null && card == null) return false
        sending = true
        return try {
            val used = if (sticker == null) tags.filter { body.contains("#" + it.title) }.distinctBy { it.id }.take(3) else emptyList()
            val trouble = Chat.send(body, reply?.id, sticker, used, pic, card, reply?.bot == true)
            if (trouble != null) Toasts.show(trouble)
            else { if (sticker == null) { input = TextFieldValue(""); tags.clear(); photo = null; share = null }; reply = null }
            trouble == null
        } catch (e: CancellationException) { throw e } catch (e: Exception) { Toasts.show(e.message ?: "Pesan belum terkirim. Coba lagi."); false } finally { sending = false }
    }

    fun clear() { input = TextFieldValue(""); tags.clear(); reply = null; photo = null; share = null }
}

/** Paling panjang satu pesan atau komentar, sama dengan server. */
internal const val MAX_TEXT = 300
