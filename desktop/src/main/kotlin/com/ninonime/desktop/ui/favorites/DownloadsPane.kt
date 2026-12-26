package com.ninonime.desktop.ui.favorites

import androidx.compose.foundation.VerticalScrollbar
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.rememberScrollbarAdapter
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.desktop.layout.LocalMetrics
import com.ninonime.desktop.ui.download.DownloadAsks
import com.ninonime.desktop.ui.download.DownloadList

/** Tab Unduhan di Favorit: daftar yang sama dengan Akun > Unduhan, dengan pencarian judul. */
@Composable
internal fun DownloadsPane(asks: DownloadAsks) {
    val m = LocalMetrics.current
    val scroll = rememberScrollState()
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = m.pad.dp).padding(bottom = 40.dp)) {
            Column(Modifier.widthIn(max = 1100.dp).fillMaxWidth(), Arrangement.spacedBy(16.dp)) { DownloadList(asks, FavoritesView.findDownloads) }
        }
        VerticalScrollbar(rememberScrollbarAdapter(scroll), Modifier.align(Alignment.CenterEnd).fillMaxHeight().padding(2.dp))
    }
}
