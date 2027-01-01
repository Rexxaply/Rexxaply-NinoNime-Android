package com.ninonime.desktop.ui.search

import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.toComposeImageBitmap
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import com.ninonime.app.ui.common.SceneFind
import com.ninonime.app.ui.common.ScenePhoto
import com.ninonime.desktop.social.Photos
import com.ninonime.desktop.ui.common.Panel
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.favorites.ListArt
import kotlin.math.max
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.FilterMipmap
import org.jetbrains.skia.FilterMode
import org.jetbrains.skia.Image
import org.jetbrains.skia.MipmapMode
import org.jetbrains.skia.Rect
import org.jetbrains.skia.Surface

/** Mencari anime dari tangkapan layar: berkas di komputer atau gambar yang sedang disalin. */
@Composable
internal fun ScenePanel(onClose: () -> Unit, onOpen: (Anime) -> Unit) {
    var photo by remember { mutableStateOf<ScenePhoto?>(null) }; val scope = rememberCoroutineScope()
    fun use(read: () -> ByteArray?) { scope.launch { val p = withContext(Dispatchers.IO) { runCatching { read()?.let(::ready) }.getOrNull() }; if (p != null) photo = p else Toasts.show("Gambarnya tidak bisa dibuka. Coba gambar lain.") } }
    Panel("Cari dari gambar", onClose, 560.dp) {
        SceneFind(
            photo, ListArt, Modifier.heightIn(max = 580.dp),
            onPaste = { val b = Photos.copied(); if (b == null) Toasts.show("Belum ada gambar yang disalin.") else use { b } },
            onChoose = { Photos.choose()?.let { f -> use { f.takeIf { it.length() <= 30L * 1024 * 1024 }?.readBytes() } } },
            onOpen = { onClose(); onOpen(it) }, onType = { onClose(); SearchQuery.text = it.take(60) },
        )
    }
}

/** Dikecilkan ke 960 piksel dan dijadikan JPEG. */
private fun ready(b: ByteArray): ScenePhoto = Image.makeFromEncoded(b).use { src ->
    val k = minOf(1f, 960f / max(src.width, src.height)); val w = max(1, (src.width * k).toInt()); val h = max(1, (src.height * k).toInt())
    Surface.makeRasterN32Premul(w, h).use { s ->
        s.canvas.drawImageRect(src, Rect.makeWH(src.width.toFloat(), src.height.toFloat()), Rect.makeWH(w.toFloat(), h.toFloat()), FilterMipmap(FilterMode.LINEAR, MipmapMode.LINEAR), null, true)
        val img = s.makeImageSnapshot(); ScenePhoto(img.toComposeImageBitmap(), img.encodeToData(EncodedImageFormat.JPEG, 86)!!.use { it.bytes })
    }
}
