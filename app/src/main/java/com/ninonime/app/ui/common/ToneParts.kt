package com.ninonime.app.ui.common

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import com.ninonime.app.data.CoverTone

/** Warna halaman Info yang sedang tampil (lihat [CoverTone]). Dipakai juga oleh PC (bersama.txt). */
internal class PageTone(val back: Color, val card: Color, val glow: Color, val button: Color, val onButton: Color, val mark: Color) {
    /** Kotak di atas kartu, dan garis tepinya; untuk warna NinoNime hampir sama dengan `Nn.S2` dan `Nn.Line`. */
    val soft = lerp(card, Color.White, .045f)
    val line = lerp(card, Color.White, .095f)
    /** Latar kepala halaman: sampul buram di baliknya meredup ke warna sampul, lalu menyatu dengan latar halaman. */
    val fade = Brush.verticalGradient(
        0f to back.copy(alpha = .62f), .35f to lerp(back, glow, .55f).copy(alpha = .70f), .58f to lerp(back, glow, .5f).copy(alpha = .80f),
        .78f to lerp(back, glow, .22f).copy(alpha = .93f), .90f to back.copy(alpha = .985f), 1f to back,
    )

    companion object {
        private fun c(rgb: Int) = Color(0xFF000000.toInt() or rgb)
        fun of(t: CoverTone) = PageTone(c(t.back), c(t.card), c(t.glow), c(t.button), c(t.onButton), c(t.mark))
        val PLAIN = of(CoverTone.PLAIN)
    }
}

internal val LocalPageTone = compositionLocalOf { PageTone.PLAIN }

/** Berganti pelan dari warna NinoNime ke warna sampulnya begitu sampulnya terbaca. */
@Composable
internal fun softTone(t: CoverTone): PageTone {
    val to = PageTone.of(t)
    @Composable fun go(c: Color) = animateColorAsState(c, tween(900), label = "warnaSampul").value
    return PageTone(go(to.back), go(to.card), go(to.glow), go(to.button), go(to.onButton), go(to.mark))
}
