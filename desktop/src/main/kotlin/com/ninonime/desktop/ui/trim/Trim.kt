package com.ninonime.desktop.ui.trim

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.BannerRules
import com.ninonime.desktop.images.VideoFacts

/** Bagian video dan letak kotak yang sedang dipilih. Waktunya dalam milidetik. */
@Stable
internal class Trim(val video: VideoFacts) {
    val dur = video.info.durMs.toFloat()
    var start by mutableFloatStateOf(0f); private set
    var end by mutableFloatStateOf(minOf(dur, BannerRules.MAX_MS.toFloat())); private set
    var panX by mutableFloatStateOf(.5f); private set
    var panY by mutableFloatStateOf(.5f); private set
    /** Ujung kanan yang terakhir digeser: pratinjaunya mulai di dekat ujung itu. */
    var tail = false; private set
    val length get() = end - start

    fun head(ms: Float) = set(BannerRules.range(start, end, ms.coerceIn(0f, end), end, dur), false)
    fun tail(ms: Float) = set(BannerRules.range(start, end, start, ms.coerceIn(start, dur), dur), true)
    /** Menggeser seluruh bagian tanpa mengubah panjangnya. */
    fun slide(ms: Float) { val a = (start + ms).coerceIn(0f, dur - length); set(a to a + length, false) }
    private fun set(r: Pair<Float, Float>, atTail: Boolean) { start = r.first; end = r.second; tail = atTail }

    /** Menggeser kotak; [x] dan [y] = bagian dari ruang geraknya. */
    fun pan(x: Float, y: Float) { panX = (panX + x).coerceIn(0f, 1f); panY = (panY + y).coerceIn(0f, 1f) }
}

/** 0:07.5 */
internal fun clock(ms: Float): String { val t = ms / 1000f; return "%d:%04.1f".format((t / 60).toInt(), t % 60) }
