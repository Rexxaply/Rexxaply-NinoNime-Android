package com.ninonime.desktop.platform

import java.awt.Desktop
import java.net.URI

object Browser {
    /** Hanya alamat https yang dibuka. */
    fun open(url: String): Boolean = runCatching {
        val u = URI(url)
        require(u.scheme == "https")
        Desktop.getDesktop().browse(u)
    }.isSuccess
}
