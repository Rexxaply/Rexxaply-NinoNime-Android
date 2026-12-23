package com.ninonime.desktop.ui.drama

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.Pill
import com.ninonime.desktop.ui.common.SectionTitle

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun GenreCloud(genres: List<String>, accent: Color, onPick: (String) -> Unit) = Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
    SectionTitle("Genre", "genre", accent)
    FlowRow(Modifier.padding(horizontal = LocalMetrics.current.pad.dp), Arrangement.spacedBy(8.dp), Arrangement.spacedBy(8.dp)) { genres.forEach { g -> Pill(g, false, accent) { onPick(g) } } }
}
