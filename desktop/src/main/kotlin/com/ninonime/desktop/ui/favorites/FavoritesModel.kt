package com.ninonime.desktop.ui.favorites

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.SavedItem
import com.ninonime.app.data.Social
import com.ninonime.app.data.Supa
import kotlinx.coroutines.CancellationException

/** Favorit yang sama dengan HP. Daftar terakhir tetap tampil selama yang baru diambil. */
object FavoritesModel {
    private var owner: String? = null
    private var list by mutableStateOf<List<SavedItem>?>(null)
    var failed by mutableStateOf(false); private set

    /** null = masih dimuat; milik akun lain tidak pernah ditampilkan. */
    val items: List<SavedItem>? get() = list.takeIf { owner == Supa.session?.userId }

    suspend fun load() {
        val me = Supa.session?.userId ?: return
        failed = false
        try { val got = Social.savedList(); owner = me; list = got } catch (e: CancellationException) { throw e } catch (e: Exception) { failed = true }
    }
}
