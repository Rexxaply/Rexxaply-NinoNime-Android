package com.ninonime.desktop.platform

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/** Keadaan jendela yang bisa diminta dari mana saja (F11, tombol di pemutar); MainWindow yang menjalankannya. */
object WindowControl {
    var full by mutableStateOf(false)
    /** Selalu di atas aplikasi lain; di layar penuh tidak berpengaruh. */
    var pinned by mutableStateOf(false)
}
