package com.ninonime.app.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.EnterExitState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.keyframes
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.runtime.remember
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime
import kotlinx.coroutines.delay

/** Lingkup transisi bersama (dipasang di MainActivity). Null di luar NavHost → sampul tampil biasa tanpa animasi. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Dipanggil kartu anime saat diketuk: buka halaman Info. [from] = asal kartu ("hot", "grid", "list", "rel"), bagian dari kunci animasi. */
val LocalOpenAnime = compositionLocalOf<(Anime, String) -> Unit> { { _, _ -> } }

/** Buka halaman kategori: (kind, genreId, judul). kind = "genre" | "movie" | "end" | "season" | "anime" | "donghua". */
val LocalOpenCategory = compositionLocalOf<(String, Int, String) -> Unit> { { _, _, _ -> } }

/** Pindah ke tab bilah bawah lewat rutenya (mis. "jadwal" untuk tombol Lihat Jadwal di Beranda). */
val LocalOpenTab = compositionLocalOf<(String) -> Unit> { { } }

/** Kunci sampul bersama: satu anime bisa tampil di beberapa tempat sekaligus, jadi kunci memuat asal kartunya. */
fun coverKey(id: Int, from: String) = "cover/$from/$id"

/**
 * Kunci sampul kartu Beranda yang terakhir dibuka (null bila tidak ada). Kartu itu menahan dekorasinya (garis, glow, teks) selama
 * sampul terbang keluar/masuk, lalu memunculkannya perlahan setelah poster mendarat. Hanya diisi dari kartu Beranda, bukan dari "rel".
 */
object OpenedFrom { var key by mutableStateOf<String?>(null) }

/** Gerak sampul ala morph iPhone: 480 ms, kurva cubic-bezier(.32,.72,0,1) — lepas landas cepat, mendarat sangat lembut. */
val FlyEase = CubicBezierEasing(0.32f, 0.72f, 0f, 1f)
const val FLY_MS = 480
@OptIn(ExperimentalSharedTransitionApi::class)
private val coverBounds = BoundsTransform { _, _ -> tween(FLY_MS, easing = FlyEase) }

/**
 * Kekuatan dekorasi kartu (0…1): garis, glow, lencana, judul, dll. Seperti versi web: kartu yang barusan dibuka melepas dekorasinya
 * cepat saat poster terbang keluar; saat kembali dekorasi MENUNGGU poster mendarat, lalu muncul perlahan. Kartu lain selalu 1.
 */
@Composable
fun rememberCardDecor(key: String): State<Float> {
    val anim = LocalAnimScope.current
    if (anim == null) return remember { mutableStateOf(1f) }
    // digerakkan oleh transisi halaman yang sama dengan gerak sampul: saat pergi dekorasi langsung lepas; saat kembali bingkai,
    // glow & lencana mulai muncul di paruh akhir penerbangan dan PENUH tepat saat sampul mendarat — tidak ada bingkai yang telat muncul
    val d = anim.transition.animateFloat(
        transitionSpec = {
            if (targetState == EnterExitState.Visible) keyframes {
                durationMillis = FLY_MS
                0f at 0; 0f at FLY_MS * 70 / 100 using FlyEase; 1f at FLY_MS
            } else snap()
        },
        label = "cardDecor",
    ) { st -> if (st == EnterExitState.Visible || OpenedFrom.key != key) 1f else 0f }
    LaunchedEffect(anim.transition.currentState) {
        if (anim.transition.currentState == EnterExitState.Visible && OpenedFrom.key == key) { delay(FLY_MS.toLong()); if (OpenedFrom.key == key) OpenedFrom.key = null }
    }
    return d
}

/**
 * Tandai sebuah sampul sebagai elemen bersama antara kartu (Beranda) dan poster (Info anime).
 * Pasang pada pembungkus sampul yang TIDAK ikut diskalakan/digeser, bukan pada gambar yang sedang di-zoom.
 */
@OptIn(ExperimentalSharedTransitionApi::class)
@Composable
fun Modifier.sharedCover(key: String, corner: Dp = 18.dp): Modifier {
    val shared = LocalSharedScope.current ?: return this
    val anim = LocalAnimScope.current ?: return this
    return with(shared) {
        this@sharedCover.sharedElement(
            rememberSharedContentState(key), anim, boundsTransform = coverBounds,
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(corner)),
        )
    }
}


/**
 * Zoom gambar sampul di dalam kartu yang ikut terbang, supaya ukuran gambar menyambung (tidak "membesar sendiri" setelah mendarat):
 * kartu yang zoom-nya [cardZoom] (mis. 1,24 di 10 Hot Anime) → poster Info 1,0 saat masuk, dan 1,0 → [cardZoom] saat kembali,
 * dengan kurva & durasi yang sama dengan gerak sampul. Dipakai kartu ([onCard] = true) dan poster Info ([onCard] = false).
 */
@Composable
fun rememberFlyZoom(key: String, cardZoom: Float, onCard: Boolean): State<Float> {
    val anim = LocalAnimScope.current
    if (anim == null || cardZoom == 1f) return remember { mutableStateOf(if (onCard) cardZoom else 1f) }
    // digerakkan langsung oleh transisi halaman (jam yang sama dengan gerak sampul), jadi zoom & posisi sampul selalu serempak
    return anim.transition.animateFloat(transitionSpec = { tween(FLY_MS, easing = FlyEase) }, label = "flyZoom") { st ->
        if (onCard) { if (st == EnterExitState.Visible || OpenedFrom.key != key) cardZoom else 1f }
        else { if (st == EnterExitState.Visible) 1f else cardZoom }
    }
}
