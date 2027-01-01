package com.ninonime.desktop.ui.chat

import com.ninonime.app.data.ChatShare
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.data.AnimeCache
import com.ninonime.app.data.AnimeTag
import com.ninonime.app.data.BotTrigger
import com.ninonime.app.data.Chat
import com.ninonime.app.data.ChatToken
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.UserHit
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.desktop.social.ChatDraft
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.MovingCover
import com.ninonime.desktop.ui.common.coverOf
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import kotlinx.coroutines.delay

/** Saran selagi mengetik @nama, #judul, atau /perintah. */
internal sealed interface Hint {
    data class User(val u: UserHit) : Hint
    data class Title(val a: Anime) : Hint
    data class Command(val name: String, val text: String) : Hint
}

internal fun ChatDraft.accept(h: Hint, at: ChatToken) {
    // judul menjadi kartu; bila ada tulisan lain, judulnya tetap tersebut di kalimatnya
    if (h is Hint.Title) ChatShare.of(h.a, SourceRegistry.keyOf(h.a))?.let { share = it; insert(at.range, if (input.text.removeRange(at.range.first, at.range.last + 1).isBlank()) "" else "${h.a.title} "); return }
    insert(at.range, when (h) { is Hint.User -> "@${h.u.username} "; is Hint.Command -> h.name + " "; is Hint.Title -> "#${h.a.title} " })
    if (h is Hint.Title && tags.none { it.id == h.a.id }) tags.add(AnimeTag(h.a.id, h.a.title))
}

/** Dicari setelah jeda sebentar supaya tiap huruf tidak jadi satu permintaan. */
@Composable
internal fun rememberHints(t: ChatToken?): List<Hint> {
    var found by remember { mutableStateOf<List<Hint>>(emptyList()) }
    LaunchedEffect(t?.kind, t?.query) {
        found = emptyList(); val raw = t?.query.orEmpty(); val q = raw.trim()
        found = when (t?.kind) {
            '/' -> BotTrigger.suggest(raw).map { Hint.Command(it.name, it.hint) }
            '@' -> {
                delay(200); val got = runCatching { Chat.suggest(raw) }.getOrDefault(emptyList())
                // NinoBot bukan akun biasa, jadi ditawarkan dari sini
                val bot = if ("ninobot".startsWith(q.lowercase()) && got.none { it.username.equals("NinoBot", true) }) listOf(UserHit("NinoBot", "NinoBot, asisten anime", "", true, 0L, "user")) else emptyList()
                (bot + got).map(Hint::User)
            }
            '#' -> { delay(450); runCatching { SourceRegistry.searchIn(ContentCategory.ANIME, q, "", 1).items.take(6).onEach(AnimeCache::put) }.getOrDefault(emptyList()).map(Hint::Title) }
            else -> emptyList()
        }
    }
    return found
}

@Composable
internal fun HintList(items: List<Hint>, at: Int, onPick: (Hint) -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Column(Modifier.fillMaxWidth().heightIn(max = 260.dp).background(Nn.S2, shape).border(1.dp, Nn.Line, shape).padding(5.dp).verticalScroll(rememberScrollState())) {
        items.forEachIndexed { i, h ->
            val src = remember { MutableInteractionSource() }
            Row(Modifier.fillMaxWidth().press(src, RoundedCornerShape(11.dp)) { onPick(h) }.background(if (i == at || src.hovered()) Nn.Line else Nn.S2).padding(horizontal = 9.dp, vertical = 7.dp), Arrangement.spacedBy(11.dp), Alignment.CenterVertically) {
                when (h) {
                    is Hint.User -> { Box(Modifier.size(32.dp).clip(CircleShape).background(Nn.S1), Alignment.Center) { if (h.u.avatar.isEmpty()) Text(h.u.name.take(1).uppercase(), fontSize = 14.sp, fontWeight = FontWeight.Bold, color = Nn.Gold) else MovingCover(h.u.avatar, 32f, false, Modifier.fillMaxSize()) }; Words(h.u.name, "@${h.u.username}") }
                    is Hint.Title -> { Box(Modifier.size(30.dp, 42.dp).clip(RoundedCornerShape(7.dp))) { Cover(coverOf(h.a), null, 30f, Modifier.fillMaxSize()) }; Words(h.a.title, listOfNotNull(h.a.type.ifEmpty { null }, h.a.year?.toString()).joinToString(" ").ifEmpty { "Anime" }) }
                    is Hint.Command -> Words(h.name, h.text)
                }
            }
        }
    }
}

@Composable
private fun Words(title: String, text: String) = Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
    Text(title, fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    Text(text, fontSize = 12.5.sp, color = Nn.Mu, maxLines = 2, overflow = TextOverflow.Ellipsis)
}
