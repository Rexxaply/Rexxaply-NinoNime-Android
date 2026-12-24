package com.ninonime.desktop.ui.detail

import androidx.compose.foundation.lazy.LazyListScope
import com.ninonime.app.data.Load
import com.ninonime.desktop.ui.common.Notice
import com.ninonime.desktop.ui.komik.Spinner

/** Memuat, gagal, atau kosong. true = sudah digambar, jadi tabnya tidak perlu menggambar isinya. */
internal fun LazyListScope.pieceState(key: String, p: Piece<*>, none: String, empty: Boolean, pane: DetailPane, onRetry: () -> Unit): Boolean {
    when (p.state) {
        Load.IDLE, Load.LOADING -> if (empty) item("$key-tunggu") { pane.Room { Spinner(260) } } else return false
        Load.ERROR -> item("$key-galat") { pane.Room { Notice("Belum bisa dimuat", p.error, action = "Coba lagi", onAction = onRetry) } }
        Load.OK -> if (empty) item("$key-kosong") { pane.Room { Notice("Belum ada isinya", none, action = "Muat ulang", onAction = onRetry) } } else return false
    }
    return true
}
