package com.ninonime.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Supa
import com.ninonime.app.data.str
import com.ninonime.app.data.bool
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.longOrNull

/** Profil yang sedang dibuka di jendela profil. [uid] kosong = akun ini, yang isinya selalu mengikuti data terbaru. */
class ProfileVisit(uid: String) {
    val mine = uid.isEmpty() || uid == Supa.session?.userId
    private val target = uid
    private var other by mutableStateOf<Pair<Person, ProfileInfo>?>(null)
    var error by mutableStateOf<String?>(null); private set
    val feed = ProfileFeed(uid.takeIf { !mine })

    val who: Person? get() = if (mine) Person.me() else other?.first
    val info: ProfileInfo get() = if (mine) Profiles.me ?: ProfileInfo() else other?.second ?: ProfileInfo()

    suspend fun load() {
        error = null
        try {
            if (mine) Profiles.load()
            else {
                val o = Profiles.fetch(target)
                other = person(target, o) to Profiles.read(o)
                other = other?.let { (p, i) -> p.copy(worn = Cosmetics.equippedOf(target)) to i }
            }
        } catch (e: CancellationException) { throw e } catch (e: Exception) { if (!mine) error = e.message ?: "Profil belum bisa dimuat." }
    }

    internal companion object {
        fun person(uid: String, o: JsonObject) = Person(
            uid, false, o.str("name").orEmpty().ifBlank { "pengguna" }, o.str("username").orEmpty(), o.str("avatar")?.takeIf { it.isNotBlank() }?.let { Supa.publicUrl("avatars", it) }.orEmpty(),
            o.str("frame") ?: "rank", (o["exp"] as? JsonPrimitive)?.longOrNull ?: 0, o.str("role") ?: "user", Cosmetics.peek(uid) ?: com.ninonime.app.data.Equipped(), o.bool("verified"),
        )
    }
}
