package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.desktop.theme.Nn
import com.ninonime.desktop.ui.common.SectionTitle
import com.ninonime.desktop.ui.home.PosterRow

@Composable
fun SimilarRow(items: List<Anime>, onOpen: (Anime) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionTitle("Mungkin kamu suka", "favorite", Nn.RedT)
        PosterRow("Mungkin kamu suka", items.distinctBy { it.id }, onOpen)
    }
}
