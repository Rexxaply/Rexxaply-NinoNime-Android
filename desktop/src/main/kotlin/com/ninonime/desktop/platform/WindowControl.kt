package com.ninonime.desktop.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Keadaan jendela yang bisa diminta dari mana saja (F11, tombol di pemutar, HP); MainWindow yang menjalankannya. */
object WindowControl {
    var full by mutableStateOf(false)
    /** Selalu di atas aplikasi lain; di layar penuh tidak berpengaruh. */
    var pinned by mutableStateOf(false)
    /** false = aplikasinya tinggal ikon di dekat jam. */
    var visible by mutableStateOf(true)
    /** Jendelanya sedang dipakai, bukan tertutup aplikasi lain. */
    var focused by mutableStateOf(true)
    /** Naik tiap jendelanya diminta ke depan. */
    var raise by mutableIntStateOf(0)
        private set

    fun show() { visible = true; raise++ }
}
