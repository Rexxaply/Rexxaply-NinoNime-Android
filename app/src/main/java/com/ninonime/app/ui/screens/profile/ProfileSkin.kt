package com.ninonime.app.ui.screens.profile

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
import com.ninonime.app.ui.theme.Nn

/** Warna kartu profil yang siap dipakai tampilan; hitungannya di [ProfilePalette]. */
@Immutable
internal class ProfileSkin(
    val light: Boolean, val top: Color, val mid: Color, val bottom: Color, val panel: Color, val line: Color,
    val text: Color, val soft: Color, val mute: Color, val button: Color, val onButton: Color, val tint: Color,
) {
    /** Latar halaman: rata dulu di belakang foto, lalu bergradasi ke bawah. */
    val page: Brush get() = Brush.verticalGradient(0f to top, .22f to top, .62f to mid, 1f to bottom)

    companion object {
        private fun c(rgb: Int) = Color(0xFF000000.toInt() or rgb)
        fun of(seed: ProfilePalette.Seed): ProfileSkin {
            val s = ProfilePalette.skin(seed)
            return ProfileSkin(s.light, c(s.top), c(s.mid), c(s.bottom), c(s.panel).copy(alpha = s.panelAlpha), c(s.text).copy(alpha = .12f), c(s.text), c(s.soft), c(s.mute), c(s.button), c(s.onButton), c(s.tint))
        }

        /** Warna NinoNime biasa, untuk komponen yang juga dipakai di luar halaman profil. */
        val Plain = ProfileSkin(false, Nn.Bg, Nn.Bg, Nn.Bg, Nn.S1, Nn.Line, Nn.Tx, Nn.Soft, Nn.Mu, Nn.Gold, Color(0xFF0B1018), Nn.Gold)
    }
}

internal val LocalProfileSkin = compositionLocalOf { ProfileSkin.Plain }

/**
 * Warna profil: pilihan pemiliknya bila ada, selain itu diambil dari video banner, gambar banner, lalu foto.
 * Selagi gambarnya dibaca dipakai warna netral, dan pergantiannya memudar.
 */
@Composable
internal fun rememberProfileSkin(primary: String?, accent: String?, banner: String, video: String, avatar: String): ProfileSkin {
    val picked = remember(primary, accent) { ProfilePalette.picked(ProfileThemeMath.parse(primary), ProfileThemeMath.parse(accent)) }
    val found = rememberImageSeed(video, banner, avatar)
    val seed = picked ?: found
    val skin = remember(seed) { ProfileSkin.of(seed) }
    @Composable fun a(to: Color): Color { val v by animateColorAsState(to, tween(420), label = "skin"); return v }
    return ProfileSkin(skin.light, a(skin.top), a(skin.mid), a(skin.bottom), a(skin.panel), a(skin.line), a(skin.text), a(skin.soft), a(skin.mute), a(skin.button), a(skin.onButton), a(skin.tint))
}
