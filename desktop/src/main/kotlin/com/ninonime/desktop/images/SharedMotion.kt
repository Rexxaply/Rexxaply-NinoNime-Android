package com.ninonime.desktop.images

import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.State
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.ImageBitmap
import com.ninonime.desktop.boot.Boot
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Bingkai avatar dan bubble yang sama dipakai banyak baris sekaligus. Berkasnya diurai satu kali untuk semuanya, dan berhenti begitu tidak ada yang memakai. */
internal object SharedMotion {
    private class Feed(val now: MutableState<ImageBitmap?>) { var users = 0; var job: Job? = null }
    private val feeds = HashMap<String, Feed>()
    private fun id(key: String, move: Boolean) = if (move) "$key*" else key

    fun state(key: String, move: Boolean): State<ImageBitmap?> = synchronized(feeds) { feed(key, move).now }
    private fun feed(key: String, move: Boolean) = feeds.getOrPut(id(key, move)) { Feed(mutableStateOf(Motion.still(key))) }

    fun take(key: String, move: Boolean) { synchronized(feeds) {
        val f = feed(key, move)
        if (f.now.value == null) f.now.value = Motion.still(key)
        if (++f.users == 1) f.job = Boot.scope.launch { runCatching { Motion.play(key, move, once = false) { f.now.value = it } } }
    } }
    fun drop(key: String, move: Boolean) { synchronized(feeds) {
        val f = feed(key, move)
        // wadahnya tetap disimpan: baris yang baru disusun mungkin sudah memegangnya
        if (--f.users <= 0) { f.users = 0; f.job?.cancel(); f.now.value = Motion.still(key) }
    } }

    /** Gambar dari baris yang sudah tidak tampil dilepas. */
    fun forget() { synchronized(feeds) { feeds.values.forEach { if (it.users == 0) it.now.value = null } } }
}

/** Seperti [rememberMotion] tanpa akhir, untuk gambar yang dipakai berulang di layar yang sama. [key] kosong = tidak ada gambar. */
@Composable
internal fun rememberShared(key: String, move: Boolean): State<ImageBitmap?> {
    val s = remember(key, move) { if (key.isEmpty()) mutableStateOf(null) else SharedMotion.state(key, move) }
    DisposableEffect(key, move) { if (key.isNotEmpty()) SharedMotion.take(key, move); onDispose { if (key.isNotEmpty()) SharedMotion.drop(key, move) } }
    return s
}
