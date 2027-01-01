package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ThemeKind
import com.ninonime.app.data.ThemeMeta
import com.ninonime.app.data.ThemeSong
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.music.SongDeck
import com.ninonime.desktop.music.key
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.music.PlayDot
import com.ninonime.desktop.ui.music.SongArt

/** Panel pemutar di atas, lalu semua lagu pembuka dan penutup. [cover] = sampul animenya, dipakai lagu yang foto albumnya tidak diketahui. */
internal fun LazyListScope.songTab(more: DetailMore, pane: DetailPane, cover: String, deck: SongDeck, onRetry: () -> Unit) {
    val all = more.songs.items
    if (pieceState("lagu", more.songs, "Daftar lagu pembuka dan penutupnya belum tersedia.", all.isEmpty(), pane, onRetry)) return
    item("lagu-panel") { pane.Room { SongPanel(all, cover, deck) } }
    for (kind in ThemeKind.entries) {
        val list = all.filter { it.kind == kind }
        if (list.isEmpty()) continue
        item("lagu-judul-$kind") { pane.Room { GroupHead(if (kind == ThemeKind.OP) "Lagu pembuka" else "Lagu penutup", list.size) } }
        grid("lagu-$kind", list, columns(pane.m, 340f), pane) { t, m -> SongRow(t, cover, deck, m) }
    }
}

@Composable
private fun GroupHead(title: String, count: Int) {
    val m = LocalMetrics.current
    Row(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(10.dp), Alignment.Bottom) {
        Text(title, fontSize = (m.h2 * .86f).sp, fontWeight = FontWeight.Bold)
        Text("$count", fontSize = m.small.sp, color = Nn.Mu, modifier = Modifier.padding(bottom = 2.dp))
    }
}

/** Foto album dan cuplikannya dari iTunes; dicari hanya untuk lagu yang tampil. */
@Composable
internal fun rememberMeta(t: ThemeSong, deck: SongDeck): ThemeMeta? {
    var meta by remember(t.key) { mutableStateOf<ThemeMeta?>(null) }
    LaunchedEffect(t.key) { meta = deck.meta(t) }
    return meta
}

/** "OP 1", dan episode yang memakainya bila diketahui. */
internal fun songUse(t: ThemeSong): String {
    val eps = t.eps.trim().replaceFirst(Regex("^eps?\\.?\\s*", RegexOption.IGNORE_CASE), "")
    return "${t.kind.name} ${t.no}" + if (eps.isEmpty()) "" else " · Ep $eps"
}

@Composable
private fun SongRow(t: ThemeSong, cover: String, deck: SongDeck, modifier: Modifier) {
    val m = LocalMetrics.current
    val on = deck.key == t.key
    val src = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(m.radius.dp)
    val bg by animateColorAsState(if (src.hovered()) Nn.S2 else LocalPageTone.current.card)
    val edge by animateColorAsState(if (on) Nn.Red.copy(alpha = .7f) else Nn.Line)
    val meta = rememberMeta(t, deck)
    Row(modifier.press(src, shape) { deck.press(t) }.background(bg).border(1.dp, edge, shape).padding(12.dp), Arrangement.spacedBy(13.dp), Alignment.CenterVertically) {
        SongArt(meta?.cover?.ifEmpty { null } ?: cover, 58.dp)
        Column(Modifier.weight(1f), Arrangement.spacedBy(2.dp)) {
            Text(songUse(t), fontSize = (m.small - 1.5f).sp, fontWeight = FontWeight.Bold, color = Nn.RedT, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(t.title.ifEmpty { "Tanpa judul" }, fontSize = (m.small + .5f).sp, lineHeight = (m.small * 1.35f).sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (t.artist.isNotEmpty()) Text(t.artist, fontSize = (m.small - 1).sp, color = Nn.Mu, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        if (on && deck.playing) LevelBars(deck, 5, 26.dp, 24.dp)
        Box { PlayDot(on && deck.playing, on && deck.loading, 40.dp, if (on) Nn.Red else Nn.S2, if (on) Color.White else Nn.Tx) { deck.press(t) } }
    }
}
