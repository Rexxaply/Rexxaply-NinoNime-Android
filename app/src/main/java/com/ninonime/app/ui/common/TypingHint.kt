package com.ninonime.app.ui.common

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.ninonime.app.data.SearchHints
import kotlinx.coroutines.delay

/**
 * Tulisan bayangan kolom Cari yang mengetik judul sungguhan: "Cari Black Clover", terhapus jadi "Cari", lalu judul berikutnya. [rest] = tulisan
 * diamnya, dipakai saat kolomnya sedang aktif ([typing] = false), belum ada judul, atau animasi HP dimatikan. Hanya tulisan ini yang digambar ulang.
 */
@Composable
fun TypingHint(titles: List<String>, rest: String, typing: Boolean, style: TextStyle, modifier: Modifier = Modifier) {
    val still = reduceMotion()
    var text by remember(rest) { mutableStateOf(rest) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(titles, rest, typing, still) {
        text = rest
        if (!typing || still || titles.isEmpty()) return@LaunchedEffect
        // aplikasi di latar atau halaman lain di atasnya: berhenti, dan mulai lagi saat terlihat
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            text = rest
            delay(1_400)
            var i = titles.indices.random()
            var now = rest.removePrefix(SearchHints.LEAD)
            while (true) {
                for (n in SearchHints.length(now) - 1 downTo 0) { text = SearchHints.LEAD + SearchHints.part(now, n); delay(32) }
                delay(320)
                now = titles[i++ % titles.size]
                for (n in 1..SearchHints.length(now)) { text = SearchHints.LEAD + SearchHints.part(now, n); delay(78) }
                delay(1_700)
            }
        }
    }
    // pembaca layar cukup mendengar keterangan tetapnya
    Text(text, modifier.clearAndSetSemantics { contentDescription = rest }, style = style, maxLines = 1, softWrap = false, overflow = TextOverflow.Clip)
}

/** Keyboard ditutup (tombol Kembali atau panah bawah) = selesai mengetik: kolomnya ikut melepas fokus, jadi kursornya tidak terus berkedip. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ReleaseFocusWithKeyboard(focused: Boolean) {
    val fm = LocalFocusManager.current
    val shown = WindowInsets.isImeVisible
    var was by remember { mutableStateOf(false) }
    LaunchedEffect(shown, focused) {
        if (!focused) { was = false; return@LaunchedEffect }
        if (was && !shown) fm.clearFocus()
        was = shown
    }
}
