package com.ninonime.desktop.ui.komik

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.komik.KomikFilterData
import com.ninonime.app.data.komik.KomikFilters
import com.ninonime.desktop.komik.ComicQuery
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Ic
import com.ninonime.desktop.ui.common.LinkText
import com.ninonime.desktop.ui.common.PickMenu
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press
import com.ninonime.desktop.ui.favorites.FindField

/** Jenis, status, urutan, dan genre. Pilihannya mengikuti yang didukung sumbernya. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FindFilters(q: ComicQuery, filters: KomikFilterData?) {
    val m = LocalMetrics.current
    var genres by rememberSaveable { mutableStateOf(false) }
    fun set(n: ComicQuery) { Comics.query = n }
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp), Arrangement.spacedBy(14.dp)) {
        if (m.compact) FindField(q.q, "Cari manga, manhwa, atau manhua", Modifier.fillMaxWidth()) { set(Comics.query.copy(q = it)) }
        if (Comics.hints.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Comics.hints.forEach { w -> GenreChip(w, q.q.trim() == w) { set(Comics.query.copy(q = w)) } }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Comics.types.forEach { (id, name) -> Pill(name, q.type == id, Nn.RedT) { set(q.copy(type = id)) } }
            PickMenu("sort", q.sort, Comics.sortsOf(q.src).map { it to (Comics.sorts[it] ?: it) }) { set(q.copy(sort = it)) }
            PickMenu("clock", q.status, (listOf("") + filters?.status.orEmpty()).map { it to (Comics.statuses[it] ?: Comics.typeName(it)) }) { set(q.copy(status = it)) }
            if (!filters?.genres.isNullOrEmpty()) GhostChip(if (q.genres.isEmpty()) "Genre" else "Genre (${q.genres.size})", "filter", genres || q.genres.isNotEmpty()) { genres = !genres }
            if (q.type.isNotEmpty() || q.status.isNotEmpty() || q.genres.isNotEmpty()) LinkText("Reset filter", icon = "x") { set(q.copy(type = "", status = "", genres = emptyList())) }
        }
        AnimatedVisibility(genres && filters != null) { if (filters != null) GenrePicker(filters, q.genres) { id -> set(q.copy(genres = if (id in q.genres) q.genres - id else (q.genres + id).takeLast(filters.maxGenres))) } }
    }
}

private val GROUPS = listOf("genre" to "Genre", "demo" to "Demografis", "tema" to "Tema", "konten" to "Konten")

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GenrePicker(f: KomikFilterData, picked: List<String>, onPick: (String) -> Unit) {
    val groups = remember(f) { KomikFilters.group(f.genres) }
    Column(Modifier.fillMaxWidth().background(Nn.S1, RoundedCornerShape(20.dp)).padding(20.dp), Arrangement.spacedBy(16.dp)) {
        for ((key, title) in GROUPS) {
            val l = groups[key].orEmpty(); if (l.isEmpty()) continue
            Column(verticalArrangement = Arrangement.spacedBy(9.dp)) {
                Text(title, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = Nn.Mu)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(7.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) { l.forEach { g -> GenreChip(g.name, g.id in picked) { onPick(g.id) } } }
            }
        }
    }
}

@Composable
private fun GenreChip(text: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Box(Modifier.height(34.dp).semantics { selected = on }.press(src, RoundedCornerShape(11.dp), onClick = onClick).background(if (on) Nn.Red else if (src.hovered()) Nn.Line else Nn.S2).padding(horizontal = 13.dp), Alignment.Center) {
        Text(text, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (on) Color.White else Nn.Soft, maxLines = 1)
    }
}

@Composable
private fun GhostChip(text: String, icon: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    Row(Modifier.height(42.dp).press(src, RoundedCornerShape(14.dp), onClick = onClick).background(if (on || src.hovered()) Nn.S2 else Nn.S1).padding(horizontal = 14.dp), Arrangement.spacedBy(9.dp), Alignment.CenterVertically) {
        Ic(icon, size = 17.dp, tint = if (on) Nn.RedT else Nn.Mu)
        Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.RedT else Nn.Tx, maxLines = 1)
    }
}
