package com.ninonime.desktop.ui.common

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.animateScrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.data.Title
import com.ninonime.desktop.theme.NinoColors
import kotlinx.coroutines.launch

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(text, style = MaterialTheme.typography.titleLarge, color = NinoColors.TextPrimary, modifier = modifier)
}

/** Chip pilihan (genre, server, kualitas). */
@Composable
fun Chip(label: String, selected: Boolean, onClick: () -> Unit) {
    val shape = RoundedCornerShape(50)
    Text(
        label,
        color = if (selected) Color10 else NinoColors.TextPrimary,
        style = MaterialTheme.typography.labelLarge,
        modifier = Modifier.clip(shape).background(if (selected) NinoColors.Accent else NinoColors.SurfaceHigh, shape)
            .border(1.dp, if (selected) NinoColors.Accent else NinoColors.Outline, shape)
            .clickable(onClick = onClick).padding(horizontal = 14.dp, vertical = 7.dp),
    )
}
private val Color10 = androidx.compose.ui.graphics.Color(0xFF10101A)

/** Baris poster horizontal dengan tombol ‹ › (roda mouse tidak menggulir horizontal di desktop). */
@Composable
fun PosterRow(title: String, items: List<Title>, onOpen: (Title) -> Unit) {
    val state = rememberLazyListState()
    val scope = rememberCoroutineScope()
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(title, Modifier.weight(1f))
        IconButton({ scope.launch { state.animateScrollBy(-640f) } }) { Icon(Icons.Rounded.ChevronLeft, "Geser kiri", tint = NinoColors.TextMuted) }
        IconButton({ scope.launch { state.animateScrollBy(640f) } }) { Icon(Icons.Rounded.ChevronRight, "Geser kanan", tint = NinoColors.TextMuted) }
    }
    LazyRow(state = state, horizontalArrangement = Arrangement.spacedBy(16.dp), contentPadding = PaddingValues(vertical = 12.dp, horizontal = 6.dp)) {
        items(items, key = { it.id }) { PosterCard(it, { onOpen(it) }, Modifier.width(150.dp)) }
    }
}

/** Scrollbar vertikal rapi di tepi kanan sebuah [LazyListState]. */
@Composable
fun androidx.compose.foundation.layout.BoxScope.ListScrollbar(state: LazyListState) {
    VerticalScrollbar(rememberScrollbarAdapter(state), Modifier.align(Alignment.CenterEnd).padding(end = 2.dp))
}
