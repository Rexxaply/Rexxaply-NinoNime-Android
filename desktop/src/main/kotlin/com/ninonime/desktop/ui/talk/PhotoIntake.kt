package com.ninonime.desktop.ui.talk

import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import com.ninonime.app.data.PendingPhoto
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** Menerima foto yang dipilih, ditempel, atau dilepas ke kolom tulis, satu per satu. */
@Stable
internal class PhotoIntake(private val scope: CoroutineScope, private val onPhoto: (PendingPhoto) -> Unit) {
    /** Fotonya sedang dikecilkan. */
    var busy by mutableStateOf(false); private set

    fun take(work: suspend () -> PendingPhoto) {
        if (busy) return
        busy = true
        scope.launch { try { runCatching { work() }.onSuccess(onPhoto).onFailure { Toasts.show(it.message ?: "Foto tidak bisa dibuka.") } } finally { busy = false } }
    }
}

@Composable
internal fun rememberPhotoIntake(onPhoto: (PendingPhoto) -> Unit): PhotoIntake {
    val scope = rememberCoroutineScope(); val now by rememberUpdatedState(onPhoto)
    return remember(scope) { PhotoIntake(scope) { now(it) } }
}
