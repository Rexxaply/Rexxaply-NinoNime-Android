package com.ninonime.app.ui.common

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.BoundsTransform
import androidx.compose.animation.ExperimentalSharedTransitionApi
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp
import com.ninonime.app.data.Anime

/** Lingkup transisi bersama (dipasang di MainActivity). Null di luar NavHost → sampul tampil biasa tanpa animasi. */
@OptIn(ExperimentalSharedTransitionApi::class)
val LocalSharedScope = compositionLocalOf<SharedTransitionScope?> { null }
val LocalAnimScope = compositionLocalOf<AnimatedVisibilityScope?> { null }

/** Dipanggil kartu anime saat diketuk: buka halaman Info. [from] = asal kartu ("hot", "grid", "list", "rel"), bagian dari kunci animasi. */
val LocalOpenAnime = compositionLocalOf<(Anime, String) -> Unit> { { _, _ -> } }

/** Kunci sampul bersama: satu anime bisa tampil di beberapa tempat sekaligus, jadi kunci memuat asal kartunya. */
fun coverKey(id: Int, from: String) = "cover/$from/$id"

/**
 * Kunci sampul kartu Beranda yang terakhir dibuka (null bila tidak ada). Kartu itu menahan dekorasinya (garis, glow, teks) selama
 * sampul terbang keluar/masuk, lalu memunculkannya perlahan setelah poster mendarat. Hanya diisi dari kartu Beranda, bukan dari "rel".
 */
object OpenedFrom { var key by mutableStateOf<String?>(null) }

/** Gerak sampul: pegas teredam kritis (damping 1,0), sama dengan bilah bawah, jadi tidak memantul dan bisa dibalik di tengah jalan. */
@OptIn(ExperimentalSharedTransitionApi::class)
private val coverBounds = BoundsTransform { _, _ -> spring(dampingRatio = 1f, stiffness = 250f, visibilityThreshold = Rect.VisibilityThreshold) }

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
            clipInOverlayDuringTransition = OverlayClip(RoundedCornerShape(16.dp)),
        )
    }
}
