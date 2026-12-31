package com.ninonime.desktop.account

import androidx.compose.runtime.Composable
import com.ninonime.app.data.Account
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.LeaderEntry
import com.ninonime.app.data.Level
import com.ninonime.app.data.LevelInfo
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.lookOf

/** Siapa saja yang tampil di layar: akun ini atau pengguna lain. [avatar] alamat penuh, [frame] = bingkai klasik, [worn] = dekorasi terpasang. */
data class Person(
    val uid: String, val mine: Boolean, val name: String, val username: String, val avatar: String, val frame: String,
    val exp: Long, val role: String, val worn: Equipped = Equipped(), val verified: Boolean = false,
) {
    val level: LevelInfo get() = Level.of(exp, role)
    val tier: Int get() = level.lv.let { lv -> Level.ladder.indexOfFirst { lv in it.from..it.to }.coerceAtLeast(0) }

    /** Gaya namanya; lihat `NameLooks`. */
    @Composable
    internal fun look() = if (uid.isNotEmpty()) lookOf("user", uid, mine) else lookOf("name", username, mine)

    companion object {
        /** Akun yang sedang masuk; dibaca langsung dari datanya, jadi ikut berubah. */
        fun me(): Person {
            val p = Account.profile
            return Person(
                Supa.session?.userId.orEmpty(), true, Account.displayName, Account.username.orEmpty(),
                p?.avatar?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(), Wallet.frame, p?.exp ?: 0, p?.role.orEmpty(), Looks.equipped, p?.verified == true,
            )
        }
        /** Baris papan peringkat. Levelnya dari EXP semua waktu, bukan EXP periodenya. */
        fun of(e: LeaderEntry, worn: Equipped?) = Person(e.uid, e.uid == Supa.session?.userId, e.name, e.username, e.avatar, e.frame, e.total, e.role, worn ?: Equipped(), e.verified)
    }
}
