package com.ninonime.app.ui.screens

import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/**
 * Satu jam efek untuk SEMUA bingkai/bubble/label/nameplate (bukan satu animasi per elemen).
 * - Berdetak ~25x per detik dan hanya berjalan selama ada efek yang tampil.
 * - Nilainya WAJIB dibaca di dalam lambda gambar (drawBehind/drawWithContent): yang terjadi hanya gambar ulang,
 *   tidak menyusun ulang (recompose) pesan/kartu — inilah yang dulu membuat chat publik & Store terasa berat.
 */
internal object FxClock {
    val frame = mutableIntStateOf(0)
    private var users = 0
    private var job: Job? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    fun acquire() {
        users++
        if (job == null) job = scope.launch { while (isActive) { delay(40); frame.intValue++ } }
    }
    fun release() {
        users = (users - 1).coerceAtLeast(0)
        if (users == 0) { job?.cancel(); job = null }
    }
}

/** Efek boleh bergerak? false = digambar diam (satu frame), misalnya kartu yang sedang di luar layar. */
internal val LocalFxOn = staticCompositionLocalOf<State<Boolean>> { mutableStateOf(true) }

/** Detak efek bersama. Baca `.value` hanya di dalam lambda gambar, dan hanya bila [LocalFxOn] menyala (lihat [fxTick]). */
@Composable
internal fun rememberFxTick(): State<Int> {
    DisposableEffect(Unit) { FxClock.acquire(); onDispose { FxClock.release() } }
    return FxClock.frame
}

/** Dipanggil di dalam lambda gambar: mendaftarkan gambar ulang tiap detak hanya bila efek sedang terlihat. */
internal fun fxTick(t: State<Int>, on: State<Boolean>): Int = if (on.value) t.value else 0

/** Bungkus kartu dalam daftar yang bisa digulir: efek di dalamnya berhenti bergerak saat kartu keluar layar. */
@Composable
internal fun FxWhenVisible(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val vis = remember { mutableStateOf(true) }
    Box(modifier.onGloballyPositioned { val b = it.boundsInWindow(); val v = b.height > 1f && b.width > 1f; if (vis.value != v) vis.value = v }) {
        CompositionLocalProvider(LocalFxOn provides vis) { content() }
    }
}
