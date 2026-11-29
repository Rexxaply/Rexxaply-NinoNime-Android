package com.ninonime.app.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import kotlinx.coroutines.delay

/** Lingkup transisi bersama (dipasang di MainActivity). Null di luar NavHost → sampul tampil biasa tanpa animasi. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Dipanggil kartu anime saat diketuk: buka halaman Info. [from] = asal kartu ("hot", "grid", "list", "rel"), bagian dari kunci animasi. */
val LocalOpenAnime = compositionLocalOf<(Anime, String) -> Unit> { { _, _ -> } }

/** Buka halaman kategori: (kind, genreId, judul). kind = "genre" | "movie" | "end" | "season". */
val LocalOpenCategory = compositionLocalOf<(String, Int, String) -> Unit> { { _, _, _ -> } }

/** Kunci sampul bersama: satu anime bisa tampil di beberapa tempat sekaligus, jadi kunci memuat asal kartunya. */
fun coverKey(id: Int, from: String) = "cover/$from/$id"

/**
 * Kunci sampul kartu Beranda yang terakhir dibuka (null bila tidak ada). Kartu itu menahan dekorasinya (garis, glow, teks) selama
 * sampul terbang keluar/masuk, lalu memunculkannya perlahan setelah poster mendarat. Hanya diisi dari kartu Beranda, bukan dari "rel".
 */
object OpenedFrom { var key by mutableStateOf<String?>(null) }

/** Gerak sampul sama dengan versi web (fly.js): 400 ms, cubic-bezier(.2,.8,.2,1) — cepat di awal, mendarat lembut. */
private val FlyEase = CubicBezierEasing(0.2f, 0.8f, 0.2f, 1f)
@OptIn(ExperimentalSharedTransitionApi::class)
private val coverBounds = BoundsTransform { _, _ -> tween(400, easing = FlyEase) }

/**
 * Kekuatan dekorasi kartu (0…1): garis, glow, lencana, judul, dll. Seperti versi web: kartu yang barusan dibuka melepas dekorasinya
 * cepat saat poster terbang keluar; saat kembali dekorasi MENUNGGU poster mendarat, lalu muncul perlahan. Kartu lain selalu 1.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun rememberCardDecor(key: String): State<Float> {
    val shared = LocalSharedScope.current
    val anim = LocalAnimScope.current
    val mine = OpenedFrom.key == key
    val pageShown = anim == null || anim.transition.targetState == EnterExitState.Visible
    val still = !mine || (pageShown && (shared == null || !shared.isTransitionActive))
    val decor = animateFloatAsState(
        if (still) 1f else 0f,
        if (still) tween<Float>(450, delayMillis = 60, easing = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)) else tween<Float>(120),
        label = "cardDecor",
    )
    LaunchedEffect(still, mine) { if (still && mine) { delay(650); if (OpenedFrom.key == key) OpenedFrom.key = null } }
    return decor
}

/**
 * Tandai sebuah sampul sebagai elemen bersama antara kartu (Beranda) dan poster (Info anime).
 * Pasang pada pembungkus sampul yang TIDAK ikut diskalakan/digeser, bukan pada gambar yang sedang di-zoom.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCover(key: String): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    return with(shared) {
        this@sharedCover.sharedElement(
            rememberSharedContentState(key), anim, boundsTransform = coverBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(14.dp)),
        )
    }
}
