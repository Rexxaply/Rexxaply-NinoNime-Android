package com.ninonime.desktop.ui.profile

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.ninonime.app.data.ProfilePalette
import com.ninonime.app.data.ProfileThemeMath

/** Warna kartu profil; hitungannya sama dengan di HP ([ProfilePalette]). */
@Immutable
internal class ProfileSkin(
    val light: Boolean, val top: Color, val mid: Color, val bottom: Color, val panel: Color, val line: Color,
    val text: Color, val soft: Color, val mute: Color, val button: Color, val onButton: Color, val tint: Color,
) {
    val page: Brush get() = Brush.verticalGradient(0f to top, .2f to top, .6f to mid, 1f to bottom)

    companion object {
        private fun c(rgb: Int) = Color(0xFF000000.toInt() or rgb)
        fun of(seed: ProfilePalette.Seed): ProfileSkin {
            val s = ProfilePalette.skin(seed)
            return ProfileSkin(s.light, c(s.top), c(s.mid), c(s.bottom), c(s.panel).copy(alpha = s.panelAlpha), c(s.text).copy(alpha = .12f), c(s.text), c(s.soft), c(s.mute), c(s.button), c(s.onButton), c(s.tint))
        }
        val Default = of(ProfilePalette.DEFAULT)
    }
}

internal val LocalSkin = compositionLocalOf { ProfileSkin.Default }

/** Warna pilihan bila ada, selain itu dari banner lalu foto. Pergantiannya memudar. */
@Composable
internal fun rememberSkin(primary: String?, accent: String?, banner: String, avatar: String): ProfileSkin {
    val picked = remember(primary, accent) { ProfilePalette.picked(ProfileThemeMath.parse(primary), ProfileThemeMath.parse(accent)) }
    val found = rememberSeed(banner, avatar)
    val seed = picked ?: found
    val s = remember(seed) { ProfileSkin.of(seed) }
    @Composable fun a(to: Color): Color { val v by animateColorAsState(to, tween(420)); return v }
    return ProfileSkin(s.light, a(s.top), a(s.mid), a(s.bottom), a(s.panel), a(s.line), a(s.text), a(s.soft), a(s.mute), a(s.button), a(s.onButton), a(s.tint))
}
