package com.ninonime.app.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.ninonime.app.data.Anime
import com.ninonime.app.ui.common.CoverImage
import com.ninonime.app.ui.cover.uprightCover
import com.ninonime.app.ui.theme.Nn
import com.ninonime.app.ui.theme.NnIcons
import kotlin.math.roundToInt

/**
 * Meringkas blok tambahan New Update dalam satu gerakan: bloknya memudar dan mengecil, dan Beranda digeser persis sebanyak tinggi yang hilang.
 * Hasilnya tombolnya diam di tempat jarimu mengetuk, sementara kartu pertama turun dari atas. Tidak ada lompatan dan tidak ada ruang kosong.
 */
@Stable
internal class FoldAway {
    var active by mutableStateOf(false); private set
    internal var height by mutableIntStateOf(0); private set
    internal var fade by mutableFloatStateOf(1f); private set
    /** Tinggi blok utuh dan letak atasnya di layar; diisi saat tata letak. */
    internal var full = 0
    internal var top = 0f
    internal var start = 0; private set

    suspend fun run(shift: (Float) -> Unit, done: () -> Unit) {
        val whole = full
        if (active) return
        if (whole <= 0) { done(); return }
        // bagian yang sudah lewat di atas layar tidak terlihat, jadi langsung dilepas; yang dianimasikan hanya yang tampak
        start = (whole + top).roundToInt().coerceIn(1, whole); height = start; fade = 1f; active = true
        try {
            if (start < whole) shift(-(whole - start).toFloat())
            animate(start.toFloat(), 0f, animationSpec = tween((420 + start / 8).coerceAtMost(680), easing = FastOutSlowInEasing)) { v, _ ->
                val n = v.roundToInt(); val d = height - n
                fade = (v / start * 1.35f - .2f).coerceIn(0f, 1f)
                if (d != 0) { height = n; shift(-d.toFloat()) }
            }
        } finally { done(); active = false }
    }
}

/** Dipasang di blok tambahan yang akan diringkas [f]. */
internal fun Modifier.foldAway(f: FoldAway): Modifier = this
    .onGloballyPositioned { if (!f.active) f.top = it.positionInWindow().y }
    .then(if (f.active) Modifier.clipToBounds() else Modifier)
    .graphicsLayer { alpha = if (f.active) f.fade else 1f }
    .layout { m, c ->
        val p = m.measure(c); f.full = p.height
        if (!f.active) layout(p.width, p.height) { p.place(0, 0) } else layout(p.width, f.height.coerceAtMost(p.height)) { p.place(0, f.start - p.height) }
    }

/**
 * Tombol di bawah kartu New Update. "Lihat 9 lainnya" memperlihatkan sampul yang akan muncul ([next]); begitu daftarnya terbuka, "Ringkas"
 * muncul di kirinya. Sampulnya kosong = belum dimuat, jadi tulisannya tanpa angka.
 */
@Composable
internal fun MoreBar(next: List<Anime>, more: Boolean, fewer: Boolean, modifier: Modifier, onMore: () -> Unit, onFewer: () -> Unit) {
    val shape = RoundedCornerShape(18.dp)
    Row(modifier.fillMaxWidth().height(54.dp), verticalAlignment = Alignment.CenterVertically) {
        AnimatedVisibility(
            fewer, if (more) Modifier else Modifier.weight(1f),
            enter = fadeIn(tween(260)) + expandHorizontally(tween(320, easing = FastOutSlowInEasing)), exit = fadeOut(tween(160)) + shrinkHorizontally(tween(320, easing = FastOutSlowInEasing)),
        ) {
            Row(
                Modifier.padding(end = if (more) 10.dp else 0.dp).then(if (more) Modifier else Modifier.fillMaxWidth()).height(54.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape)
                    .clickable(onClick = onFewer).padding(horizontal = 16.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
            ) {
                Icon(NnIcons.get("down", 2.2f), null, Modifier.size(16.dp).graphicsLayer { rotationZ = 180f }, Nn.Soft)
                Text("Ringkas", fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, softWrap = false)
            }
        }
        if (more) Row(
            Modifier.weight(1f).height(54.dp).clip(shape).background(Nn.S1).border(1.dp, Nn.Line, shape).clickable(onClick = onMore).padding(start = 10.dp, end = 10.dp),
            Arrangement.spacedBy(11.dp), Alignment.CenterVertically,
        ) {
            val pics = next.take(if (fewer) 2 else 3)
            if (pics.isNotEmpty()) Box(Modifier.width((26 + (pics.size - 1) * 15).dp).height(36.dp)) {
                for (i in pics.indices.reversed()) {
                    val a = pics[i]; val s = RoundedCornerShape(7.dp)
                    CoverImage(
                        uprightCover(a), a.title,
                        Modifier.offset(x = (i * 15).dp).size(26.dp, 36.dp).clip(s).background(Nn.S2).drawWithContent { drawContent(); drawRect(Nn.S1, alpha = i * .24f) }.border(1.5.dp, Nn.S1, s),
                    )
                }
            }
            val n = next.size
            Text(
                if (fewer) (if (n > 0) "$n lainnya" else "Lainnya") else if (n > 0) "Lihat $n lainnya" else "Lihat lainnya",
                Modifier.weight(1f), fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, color = Nn.Tx, maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
            Box(Modifier.size(34.dp).clip(CircleShape).background(Nn.Red.copy(alpha = .16f)), Alignment.Center) { Icon(NnIcons.get("down", 2.2f), null, Modifier.size(17.dp), Nn.RedT) }
        }
    }
}
