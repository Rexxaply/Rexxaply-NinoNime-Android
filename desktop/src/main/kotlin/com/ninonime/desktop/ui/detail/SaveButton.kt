package com.ninonime.desktop.ui.detail

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.Library
import com.ninonime.app.data.Social
import com.ninonime.app.data.notifyAllowed
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.ui.common.GhostButton
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

/** Favorit yang sama dengan HP. null = belum diketahui. */
@Composable
fun SaveButton(a: Anime) {
    var saved by remember(a.id) { mutableStateOf<Boolean?>(null) }
    var busy by remember(a.id) { mutableStateOf(false) }
    LaunchedEffect(a.id) { saved = runCatching { Social.savedState(a.id).saved }.getOrNull() }
    val on = saved == true
    GhostButton(if (on) "Favorit" else "Simpan", icon = if (on) "heartF" else "heart", active = on, enabled = !busy) {
        busy = true
        Boot.scope.launch {
            runCatching { if (on) Social.unsave(a.id) else Social.save(a, notifyAllowed(a.category)) }
                .onSuccess { saved = it.saved; if (!it.saved) Library.remove(a.id); Toasts.show(if (it.saved) "Disimpan ke Favorit" else "Dihapus dari Favorit") }
                .onFailure { Toasts.show("Belum tersimpan. Periksa koneksi internetmu.") }
            busy = false
        }
    }
}
