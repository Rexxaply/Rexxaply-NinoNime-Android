package com.ninonime.desktop.ui.account

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import com.ninonime.desktop.ui.common.SettingsPage
import com.ninonime.desktop.ui.download.DownloadAsks
import com.ninonime.desktop.ui.download.DownloadList

/** Halaman Unduhan: antrean aktif, batch offline, dan episode tersimpan (bisa diputar tanpa internet). */
@Composable
internal fun UnduhanPage() {
    val asks = remember { DownloadAsks() }
    Box(Modifier.fillMaxSize()) {
        SettingsPage("Unduhan", "Episode yang tersimpan di PC ini, bisa diputar tanpa internet.", 860) { DownloadList(asks) }
        asks.Asks()
    }
}
