package com.ninonime.desktop.ui.soon

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.ninonime.desktop.ui.common.Notice

/** Halaman yang belum dipindahkan dari HP. */
@Composable
fun SoonScreen(icon: String, name: String) = Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
    Notice("$name segera hadir di PC", "Untuk sekarang, buka $name dari aplikasi NinoNime di HP.", icon = icon)
}
