package com.ninonime.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import com.ninonime.app.R
import com.ninonime.app.data.NameFont

/** Huruf untuk gaya nama. PC punya berkas sendiri dengan nama yang sama (desktop/src/android-pc). */
internal object NameFonts {
    private val all = HashMap<NameFont, FontFamily>()

    /** null = huruf aplikasi. */
    fun of(f: NameFont): FontFamily? {
        val id = when (f) {
            NameFont.PLAIN -> return null
            NameFont.TEMPO -> R.font.zilla_slab; NameFont.SAKURA -> R.font.cherry_bomb_one; NameFont.JELLY -> R.font.chicle; NameFont.MODERN -> R.font.museo_moderno
            NameFont.MEDIEVAL -> R.font.kastil_piksel; NameFont.PIXEL -> R.font.pixelify_sans; NameFont.VAMPIRE -> R.font.sinistre; NameFont.MONKEY -> R.font.playpen_sans
            NameFont.MAINFRAME -> R.font.orbitron; NameFont.HEADBANG -> R.font.new_rocker; NameFont.JOURNAL -> R.font.kalam
            NameFont.BOLD -> R.font.anton_regular; NameFont.COMIC -> R.font.bangers; NameFont.SWEET -> R.font.lobster; NameFont.BRUSH -> R.font.pacifico
            NameFont.MARKER -> R.font.permanent_marker; NameFont.CODE -> R.font.space_mono_bold; NameFont.CLASSIC -> R.font.abril_fatface; NameFont.POSTER -> R.font.bebas_neue
        }
        return all.getOrPut(f) { FontFamily(Font(id)) }
    }

    /** Pengguna meminta gerakan dikurangi. */
    @Composable
    fun still() = reduceMotion()
}
