package com.ninonime.app.data

import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone

/** Baris daftar chat: pemisah hari, garis belum dibaca, atau pesan. */
sealed interface ChatItem { val key: Any }
class DayItem(val label: String, override val key: String) : ChatItem
data object NewItem : ChatItem { override val key = "unread" }
/** [head] = pesan pertama dari rentetan orang yang sama (foto dan namanya ditampilkan). */
class MsgItem(val m: ChatMsg, val head: Boolean) : ChatItem { override val key: Any = m.id }

/** "@kata", "#kata", atau "/perintah" yang sedang diketik tepat sebelum kursor. [range] = dari tandanya sampai kursor. */
class ChatToken(val kind: Char, val query: String, val range: IntRange)

/** Aturan susunan chat publik; murni, dipakai HP dan PC supaya hasilnya sama. */
object ChatFlow {
    private val WIB = TimeZone.getTimeZone("Asia/Jakarta")
    private fun fmt(p: String, ms: Long, loc: Locale = Locale.US) = SimpleDateFormat(p, loc).apply { timeZone = WIB }.format(ms)
    private fun dayKey(ms: Long?): String = if (ms == null) "" else fmt("yyyyMMdd", ms)
    fun dayLabel(ms: Long, now: Long = System.currentTimeMillis()): String = when (dayKey(ms)) {
        dayKey(now) -> "Hari ini"
        dayKey(now - 86_400_000L) -> "Kemarin"
        else -> fmt("EEEE, d MMMM yyyy", ms, Locale.forLanguageTag("id-ID"))
    }
    fun clock(ms: Long?): String = if (ms == null) "" else fmt("HH:mm", ms)

    /** Urutan lama → baru; [newFrom] = pesan belum dibaca pertama (garis "N pesan belum dibaca" di atasnya). */
    fun items(msgs: List<ChatMsg>, newFrom: Long?): List<ChatItem> {
        val out = ArrayList<ChatItem>(msgs.size + 8)
        var prev: ChatMsg? = null
        for (m in msgs) {
            val p = prev
            val newDay = p == null || dayKey(p.at) != dayKey(m.at)
            if (newDay && m.at != null) out += DayItem(dayLabel(m.at), "d${m.id}")
            val isNew = m.id == newFrom
            if (isNew) out += NewItem
            val head = p == null || newDay || isNew || p.mine != m.mine || p.name != m.name || m.replyTo != null ||
                (m.at != null && p.at != null && m.at - p.at > 10 * 60_000L)
            out += MsgItem(m, head)
            prev = m
        }
        return out
    }

    private val AT_RE = Regex("(?:^|[\\s(])@([A-Za-z0-9_.]{0,20})$")

    /** Yang sedang diketik di posisi [cursor]; [tags] = judul yang sudah dipilih (tidak ditawarkan lagi). */
    fun token(text: String, cursor: Int, tags: List<AnimeTag>): ChatToken? {
        val cur = cursor.coerceIn(0, text.length)
        val before = text.substring(0, cur)
        AT_RE.find(before)?.let { m ->
            val g = m.groups[1] ?: return null
            return ChatToken('@', g.value, (g.range.first - 1) until cur)
        }
        BotTrigger.slashQuery(before)?.let { q -> return ChatToken('/', q, (cur - q.length - 1) until cur) }     // perintah "/tanya", "/rek"
        val h = before.lastIndexOf('#')
        if (h < 0 || (h > 0 && !before[h - 1].isWhitespace())) return null
        val q = before.substring(h + 1)
        if (q.length !in 2..40 || q.first().isWhitespace() || '\n' in q || q.count { it == ' ' } > 5) return null
        if (tags.any { before.substring(h).startsWith("#" + it.title) }) return null     // tag yang sudah dipilih
        return ChatToken('#', q.trim(), h until cur)
    }

    /** "@username" di teks (tidak menempel ke huruf sebelumnya, jadi alamat email tidak ikut). Sama dengan pola di server. */
    val MENTION = Regex("(?<![A-Za-z0-9_.@])@([A-Za-z][A-Za-z0-9_.]{2,19})")

    /** true bila [body] menyebut [me] (username sendiri, huruf kecil). */
    fun mentions(body: String, me: String?): Boolean =
        me != null && MENTION.findAll(body).any { val u = it.groupValues[1].lowercase(); u == me || u.trimEnd('.') == me }
}
