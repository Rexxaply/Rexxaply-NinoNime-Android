package com.ninonime.desktop.ui.detail

import com.ninonime.app.ui.common.LocalPageTone
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.AnimeExtrasLogic
import com.ninonime.app.data.CastCharacter
import com.ninonime.app.data.PeopleLogic
import com.ninonime.app.data.StaffMember
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.layout.Metrics
import com.ninonime.desktop.nav.LocalNavigator
import com.ninonime.desktop.nav.Route
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Cover
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

private const val TALL = 96

/** Tokoh di kiri dan pengisi suaranya di kanan dalam satu kartu; staff memakai kartu yang sama tanpa sisi kanan. */
internal fun LazyListScope.castTab(more: DetailMore, pane: DetailPane, staff: Boolean, lang: String, onStaff: (Boolean) -> Unit, onLang: (String) -> Unit, onRetry: () -> Unit) {
    if (pieceState("cast", more.chars, "Belum ada data karakter untuk judul ini.", more.chars.items.isEmpty() && more.staff.isEmpty(), pane, onRetry)) return
    val langs = AnimeExtrasLogic.languages(more.chars.items)
    val voice = if (lang in langs) lang else langs.firstOrNull().orEmpty()
    item("cast-pilihan") { pane.Room { CastPicks(staff, voice, langs, onStaff, onLang) } }
    val cols = columns(pane.m, 340f)
    if (staff) grid("staff", more.staff, cols, pane) { s, m -> StaffCard(s, m) } else grid("tokoh", more.chars.items, cols, pane) { c, m -> CharCard(c, voice, m) }
}

/** Banyaknya kolom kartu selebar kira-kira [want]. */
internal fun columns(m: Metrics, want: Float): Int = ((m.content - 2 * m.pad + m.gap) / (want + m.gap)).toInt().coerceAtLeast(1)

internal fun <T> LazyListScope.grid(key: String, all: List<T>, cols: Int, pane: DetailPane, card: @Composable (T, Modifier) -> Unit) {
    // baris digabung per beberapa supaya jaraknya mengikuti kartu, bukan jarak antarseksi
    val packs = all.chunked(cols).chunked(4)
    items(packs.size, key = { "$key-$cols-$it" }) { p ->
        pane.Room {
            val m = LocalMetrics.current
            Column(pane.follow(p).fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(m.gap.dp)) {
                packs[p].forEach { row -> Row(horizontalArrangement = Arrangement.spacedBy(m.gap.dp)) { row.forEach { card(it, Modifier.weight(1f)) }; repeat(cols - row.size) { Box(Modifier.weight(1f)) } } }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CastPicks(staff: Boolean, lang: String, langs: List<String>, onStaff: (Boolean) -> Unit, onLang: (String) -> Unit) {
    val m = LocalMetrics.current
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(10.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { Pill("Karakter", !staff, Nn.RedT) { onStaff(false) }; Pill("Staff", staff, Nn.RedT) { onStaff(true) } }
        if (!staff && langs.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { langs.forEach { l -> Pill(langName(l), l == lang, Nn.Gold) { onLang(l) } } }
    }
}

private fun langName(l: String) = PeopleLogic.language(l)

/** Separuh kiri membuka halaman karakternya, separuh kanan pengisi suaranya. */
@Composable
private fun CharCard(c: CastCharacter, lang: String, modifier: Modifier) = PersonRow(modifier) {
    val nav = LocalNavigator.current
    Half({ nav.go(Route.Person(false, c.id)) }) { Face(c.image, c.name); Names(c.name, if (c.main) "Utama" else "Pendukung", if (c.main) Nn.RedT else Nn.Mu, TextAlign.Start, Modifier.weight(1f)) }
    c.voices.firstOrNull { it.language == lang }?.let { v ->
        Half({ nav.go(Route.Person(true, v.person.id)) }) { Names(v.person.name, langName(v.language), Nn.Mu, TextAlign.End, Modifier.weight(1f)); Face(v.person.image, v.person.name) }
    }
}

@Composable
private fun RowScope.Half(onClick: () -> Unit, content: @Composable RowScope.() -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(Modifier.weight(1f).fillMaxHeight().press(src, RoundedCornerShape(LocalMetrics.current.radius.dp), onClick = onClick).background(if (src.hovered()) Nn.S2 else Color.Transparent), Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content)
}

@Composable
private fun StaffCard(s: StaffMember, modifier: Modifier) = PersonRow(modifier) {
    Face(s.person.image, s.person.name)
    Names(s.person.name, s.positions.joinToString(", "), Nn.Mu, TextAlign.Start, Modifier.weight(1f))
}

@Composable
private fun PersonRow(modifier: Modifier, content: @Composable RowScope.() -> Unit) =
    Row(modifier.height(TALL.dp).clip(RoundedCornerShape(LocalMetrics.current.radius.dp)).background(LocalPageTone.current.card), Arrangement.spacedBy(12.dp), Alignment.CenterVertically, content)

@Composable
private fun Face(url: String, name: String) = Cover(url, name, 68f, Modifier.width(68.dp).fillMaxHeight())

@Composable
private fun Names(name: String, note: String, tone: androidx.compose.ui.graphics.Color, align: TextAlign, modifier: Modifier) {
    val m = LocalMetrics.current
    Column(modifier.padding(end = if (align == TextAlign.Start) 6.dp else 0.dp), Arrangement.spacedBy(4.dp)) {
        Text(name, Modifier.fillMaxWidth(), fontSize = m.small.sp, lineHeight = (m.small * 1.3f).sp, fontWeight = FontWeight.Bold, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
        Text(note, Modifier.fillMaxWidth(), fontSize = (m.small - 1).sp, lineHeight = (m.small * 1.25f).sp, color = tone, textAlign = align, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
