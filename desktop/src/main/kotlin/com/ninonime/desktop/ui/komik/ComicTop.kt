package com.ninonime.desktop.ui.komik

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.komik.ComicTab
import com.ninonime.desktop.komik.Comics
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.theme.Art
import com.ninonime.desktop.ui.common.PickMenu
import com.ninonime.desktop.ui.common.SlideTabs

/** Lambang Ninokuu, bagian-bagiannya, dan sumber yang dipakai Beranda serta Jelajah. */
@Composable
internal fun ComicTop() {
    val m = LocalMetrics.current
    val tabs: @Composable (Modifier) -> Unit = { mod -> SlideTabs(ComicTab.entries.map { it.label }, Comics.tab.ordinal, mod) { Comics.tab = ComicTab.entries[it] } }
    val word: @Composable () -> Unit = { Image(Art.comicsWord, "Ninokuu", Modifier.height((m.h2 * 2f).coerceAtMost(54f).dp), filterQuality = FilterQuality.High) }
    val source: @Composable () -> Unit = { PickMenu("layers", Comics.query.src, Comics.sources.map { it.id to it.name }, end = true, onPick = Comics::chooseSource) }
    val sourced = Comics.tab == ComicTab.HOME || Comics.tab == ComicTab.FIND
    Column(Modifier.fillMaxWidth().padding(horizontal = m.pad.dp).padding(top = 8.dp, bottom = 12.dp), Arrangement.spacedBy(12.dp)) {
        if (m.width < 900) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) { word(); if (sourced) source() }
            tabs(Modifier.fillMaxWidth())
        } else Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(28.dp), Alignment.CenterVertically) {
            word()
            tabs(Modifier.width((m.content * .4f).coerceIn(420f, 640f).dp))
            Box(Modifier.weight(1f), Alignment.CenterEnd) { if (sourced) source() }
        }
    }
}
