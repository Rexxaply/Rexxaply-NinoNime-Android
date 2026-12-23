package com.ninonime.app.ui.screens.profile

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Activity
import com.ninonime.app.data.ApiError
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.Exp
import com.ninonime.app.data.Level
import com.ninonime.app.data.PublicProfile
import com.ninonime.app.data.PublicProfiles
import com.ninonime.app.data.ReadItem
import com.ninonime.app.data.Supa
import com.ninonime.app.data.UserComment
import com.ninonime.app.data.Wallet
import com.ninonime.app.data.WatchItem
import kotlinx.coroutines.CancellationException

/** Daftar di halaman profil; masing-masing baru dimuat saat dibuka (hemat egress). */
internal enum class ProfileList(val label: String) { WATCH("Tontonan"), READ("Bacaan"), SUMMARY("Ringkasan"), LIKED("Disukai"), COMMENTS("Komentar") }

/** Isi halaman profil. [uid] null = milik sendiri. */
@Stable
internal class ProfileData(private val uid: String?) {
    var me by mutableStateOf<PublicProfile?>(null); private set
    var error by mutableStateOf<String?>(null); private set
    var activity by mutableStateOf<Activity?>(null); private set
    var activityFailed by mutableStateOf(false); private set
    var comments by mutableStateOf<List<UserComment>?>(null); private set
    var watched by mutableStateOf<List<WatchItem>?>(null); private set
    var reads by mutableStateOf<List<ReadItem>?>(null); private set
    var equipped by mutableStateOf(Cosmetics.peek(uid ?: Supa.session?.userId.orEmpty()) ?: Equipped()); private set
    var dressed by mutableStateOf(Cosmetics.peek(uid ?: Supa.session?.userId.orEmpty()) != null); private set

    val frame get() = me?.let { if (it.mine) Wallet.frame else it.frame }.orEmpty()
    val level get() = Level.of(me?.exp ?: 0L, me?.role ?: "user")
    val streak get() = me?.let { it.streak ?: if (it.mine) Exp.daily?.streak else null }
    /** Riwayat disembunyikan pemiliknya. */
    val hidden get() = me?.let { !it.mine && !it.historyPublic } == true

    suspend fun load() {
        error = null
        try { me = PublicProfiles.load(uid) } catch (e: CancellationException) { throw e } catch (e: Exception) { error = (e as? ApiError)?.message ?: "Profil belum bisa dimuat."; return }
        me?.uid?.let { equipped = Cosmetics.equippedOf(it) }; dressed = true
    }

    suspend fun need(list: ProfileList) {
        val p = me ?: return; val id = p.uid
        when (list) {
            ProfileList.WATCH -> if (watched == null && !hidden) watched = quiet { PublicProfiles.recent(id) }
            ProfileList.READ -> if (reads == null && !hidden) reads = quiet { PublicProfiles.recentRead(id, p.mine) }
            ProfileList.COMMENTS -> if (comments == null) comments = quiet { PublicProfiles.comments(id) }
            ProfileList.SUMMARY, ProfileList.LIKED -> if (activity == null) try { activity = PublicProfiles.activity(id); activityFailed = false } catch (e: CancellationException) { throw e } catch (e: Exception) { activityFailed = true }
        }
    }

    private suspend fun <T> quiet(get: suspend () -> List<T>): List<T> = try { get() } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
}

@Composable
internal fun rememberProfileData(uid: String?): ProfileData {
    val d = remember(uid) { ProfileData(uid) }
    LaunchedEffect(d) { d.load() }
    return d
}
