package com.ninonime.desktop.ui.browse

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.common.Pill

/** Urutan, jenis, dan genre. Yang tidak berlaku untuk halaman ini tidak ditampilkan. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BrowseFilters(key: BrowseKey, accent: Color, onSort: (String) -> Unit, onGenre: (String) -> Unit, onCat: (String) -> Unit) {
    val sorts = BrowseRules.sorts(key.kind)
    val genres = BrowseRules.genres(key.kind)
    if (sorts.isEmpty() && genres.isEmpty()) return
    Column(Modifier.padding(horizontal = LocalMetrics.current.pad.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            sorts.forEach { (v, label) -> Pill(label, key.sort == v, accent) { onSort(v) } }
            if (BrowseRules.mixed(key.kind)) {
                Box(Modifier.width(12.dp))
                for ((v, label) in listOf("" to "Semua", "anime" to "Anime", "donghua" to "Donghua")) Pill(label, key.cat == v, accent) { onCat(v) }
            }
        }
        if (genres.isNotEmpty()) FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { genres.forEach { g -> Pill(g, key.genre == g, accent) { onGenre(g) } } }
    }
}
