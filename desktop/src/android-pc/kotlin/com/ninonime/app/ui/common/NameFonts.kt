package com.ninonime.app.ui.common

import androidx.compose.runtime.Composable
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.platform.Font
import com.ninonime.app.data.NameFont
import com.ninonime.desktop.account.Looks

/** Huruf untuk gaya nama; berkasnya sama dengan di HP (app/src/main/res/font). */
internal object NameFonts {
    private val all = HashMap<NameFont, FontFamily>()

    /** null = huruf aplikasi. */
    fun of(f: NameFont): FontFamily? {
        val file = when (f) {
            NameFont.PLAIN -> return null
            NameFont.BOLD -> "anton_regular"; NameFont.COMIC -> "bangers"; NameFont.SWEET -> "lobster"; NameFont.BRUSH -> "pacifico"
            NameFont.MARKER -> "permanent_marker"; NameFont.CODE -> "space_mono_bold"; NameFont.CLASSIC -> "abril_fatface"; NameFont.POSTER -> "bebas_neue"
        }
        return all.getOrPut(f) { FontFamily(Font("font/$file.ttf")) }
    }

    /** Sakelar "Animasi dekorasi" dimatikan. */
    @Composable
    fun still() = !Looks.moving
}
