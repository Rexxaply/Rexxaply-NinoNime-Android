package com.ninonime.desktop.social

import androidx.compose.runtime.staticCompositionLocalOf
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.nav.Navigator
import com.ninonime.desktop.ui.common.Toasts
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.launch
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** Membuka profil penulis pesan ("chat") atau komentar ("comment"): (jenis, nomor, milik sendiri). null = di halaman ini tidak bisa. */
internal val LocalAuthor = staticCompositionLocalOf<((String, Long, Boolean) -> Unit)?> { null }

/** Pesan dan komentar tidak membawa nomor akun penulisnya; ditanyakan ke server saat diklik. */
internal object Authors {
    private val known = ConcurrentHashMap<String, String>()

    fun open(kind: String, id: Long, mine: Boolean, nav: Navigator) {
        if (mine) { nav.profile = Navigator.ME; return }
        Boot.scope.launch {
            val key = "$kind$id"
            val uid = known[key] ?: runCatching { (Supa.rpc("nn_author_uid", buildJsonObject { put("p_kind", kind); put("p_id", id) }) as? JsonPrimitive)?.takeIf { it.isString }?.content }.getOrNull()?.also { known[key] = it }
            if (uid == null) Toasts.show("Profilnya tidak ditemukan.") else nav.profile = uid
        }
    }
}
