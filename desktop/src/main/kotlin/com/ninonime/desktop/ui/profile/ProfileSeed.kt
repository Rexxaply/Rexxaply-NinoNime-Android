package com.ninonime.desktop.ui.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.graphics.ImageBitmap
import com.ninonime.app.data.ProfilePalette
import com.ninonime.desktop.images.ImageStore
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Warna yang sudah pernah dibaca dari sebuah gambar. */
private val memo = ConcurrentHashMap<String, ProfilePalette.Seed>()
private val WAITING = ProfilePalette.Seed(0x2A3446, 0x1C2533, 0x8A94A8, false)

internal fun seedOf(img: ImageBitmap): ProfilePalette.Seed? {
    val all = IntArray(img.width * img.height).also { img.readPixels(it) }
    val step = (all.size / 2_000).coerceAtLeast(1) or 1       // ganjil, supaya tidak selalu jatuh di kolom yang sama
    return ProfilePalette.fromPixels(IntArray(all.size / step) { all[it * step] })
}

@Composable
internal fun rememberSeed(banner: String, avatar: String): ProfilePalette.Seed {
    val urls = listOf(banner, avatar).filter { it.isNotBlank() }
    val seed by produceState(urls.firstOrNull()?.let { memo[it] ?: WAITING } ?: ProfilePalette.DEFAULT, banner, avatar) {
        value = urls.firstNotNullOfOrNull { u -> memo[u] ?: ImageStore.load(u, 120)?.let { withContext(Dispatchers.Default) { seedOf(it) } }?.also { memo[u] = it } } ?: ProfilePalette.DEFAULT
    }
    return seed
}
