package com.ninonime.app.ui.komik

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

/**
 * Penanda pilihan yang "morph" ala iOS untuk pemilih bersegmen: tepi depan (arah tujuan) melaju dengan pegas cepat, tepi belakang
 * menyusul lebih lambat → kapsul meregang lalu menyusut pas di pilihan baru. Letak tiap pilihan diukur sendiri ([track]),
 * jadi lebar pilihan boleh berbeda-beda (mis. nama sumber).
 */
class MorphTrack {
    internal val spans: SnapshotStateMap<Int, Pair<Int, Int>> = mutableStateMapOf()
    /** Tepi kiri/kanan kapsul yang sedang bergerak (diisi [MorphPill] tiap bingkai). */
    internal var pl by androidx.compose.runtime.mutableFloatStateOf(0f)
    internal var pr by androidx.compose.runtime.mutableFloatStateOf(0f)
    /** Seberapa banyak pilihan [index] tertutup kapsul (0..1): warna teks pilihan mengikutinya, jadi tidak ada teks "tiruan" saat kapsul lewat. */
    fun cover(index: Int): Float {
        val s = spans[index] ?: return 0f
        if (pr <= pl) return 0f
        val x = s.first.toFloat(); val w = s.second.toFloat().coerceAtLeast(1f)
        return ((minOf(pr, x + w) - maxOf(pl, x)) / w).coerceIn(0f, 1f)
    }
}

@Composable
fun rememberMorphTrack(): MorphTrack = remember { MorphTrack() }

/** Pasang di tiap pilihan: mencatat posisi-x & lebarnya di dalam wadah. */
fun Modifier.track(t: MorphTrack, index: Int): Modifier = onPlaced { c ->
    val v = c.positionInParent().x.roundToInt() to c.size.width
    if (t.spans[index] != v) t.spans[index] = v
}

/** Kapsul penanda di belakang pilihan [sel]. Letakkan sebagai anak pertama Box yang juga berisi Row pilihan. */
@Composable
fun MorphPill(t: MorphTrack, sel: Int, color: Color, radius: Dp, modifier: Modifier = Modifier) {
    val span = t.spans[sel]
    val l = remember { Animatable(0f) }
    val r = remember { Animatable(0f) }
    val first = remember { booleanArrayOf(true) }
    LaunchedEffect(span) {
        val (x, w) = span ?: return@LaunchedEffect
        val tl = x.toFloat(); val tr = (x + w).toFloat()
        if (first[0]) { first[0] = false; l.snapTo(tl); r.snapTo(tr); return@LaunchedEffect }
        val fwd = tl >= l.value
        val lead = spring<Float>(dampingRatio = .8f, stiffness = 520f)
        val trail = spring<Float>(dampingRatio = .8f, stiffness = 300f)
        launch { l.animateTo(tl, if (fwd) trail else lead) }
        launch { r.animateTo(tr, if (fwd) lead else trail) }
    }
    androidx.compose.runtime.LaunchedEffect(Unit) { androidx.compose.runtime.snapshotFlow { l.value to r.value }.collect { t.pl = it.first; t.pr = it.second } }
    val d = LocalDensity.current
    Box(
        modifier
            .offset { IntOffset(l.value.roundToInt(), 0) }
            .width(with(d) { (r.value - l.value).coerceAtLeast(0f).toDp() })
            .fillMaxHeight()
            .graphicsLayer { alpha = if (span == null) 0f else 1f }
            .clip(RoundedCornerShape(radius))
            .background(color),
    )
}
