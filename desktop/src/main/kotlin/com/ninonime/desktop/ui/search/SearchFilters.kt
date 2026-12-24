package com.ninonime.desktop.ui.search

import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.ContentCategory
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.Chip
import com.ninonime.desktop.ui.common.hovered
import com.ninonime.desktop.ui.common.press

/** Kategori (Anime, Donghua, Drama & Film) dan jenis di dalamnya; turun ke baris baru bila jendelanya sempit. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SearchFilters(categories: List<ContentCategory>) = FlowRow(
    Modifier.padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp),
) {
    Row(Modifier.background(Nn.S1, RoundedCornerShape(16.dp)).padding(4.dp), horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        categories.forEach { c -> CategoryTab(categoryName(c), SearchQuery.category == c) { SearchQuery.category = c } }
    }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchQuery.typesOf(SearchQuery.category).forEach { (value, label) -> Chip(label, SearchQuery.type == value) { SearchQuery.type = value } }
    }
    if (SearchQuery.hints.size > 1) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SearchQuery.hints.forEach { w -> Chip(w, SearchQuery.text.trim() == w) { SearchQuery.text = w } }
    }
}

@Composable
private fun CategoryTab(text: String, on: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val bg by animateColorAsState(if (on || src.hovered()) Nn.S2 else Nn.S1)
    Box(
        Modifier.height(36.dp).semantics { selected = on }.press(src, RoundedCornerShape(12.dp), role = Role.Tab, onClick = onClick).background(bg).padding(horizontal = 14.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, fontSize = 13.5.sp, fontWeight = FontWeight.Bold, color = if (on) Nn.Tx else Nn.Mu, maxLines = 1) }
}
