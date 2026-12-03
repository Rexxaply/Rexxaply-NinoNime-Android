package com.ninonime.app.ui.screens

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.repeatOnLifecycle
import com.ninonime.app.data.Account
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.app.ui.common.NnAlert
import com.ninonime.app.ui.common.NnTextButton
import com.ninonime.app.ui.player.PlayerHost
import kotlinx.coroutines.delay

/**
 * Pantau top up Trakteer di tingkat aplikasi (bukan di halaman Store): setelah pengguna dibawa ke Trakteer, saldo dicek tiap 5 detik
 * (maks. 2 menit per kunjungan) HANYA selagi aplikasi terlihat. Titik awal disimpan di HP, jadi kembali ke aplikasi nanti tetap terdeteksi
 * (batas 30 menit). Saat koin bertambah muncul popup "Top up berhasil".
 */
object TopUpWatch {
    private const val MAX_AGE = 30 * 60_000L
    var gained by mutableStateOf<Int?>(null)      // koin yang baru masuk; non-null = popup tampil
    var pending by mutableStateOf(false)
    var doneCount by mutableIntStateOf(0)         // naik tiap top up terdeteksi (kartu top up memakainya untuk membuang kode lama)
    private var premiumBefore = ""

    private fun p() = Supa.prefs()
    private fun uid() = Supa.session?.userId ?: "-"

    fun start() {
        val now = System.currentTimeMillis()
        p().edit().putLong("topup_since:" + uid(), now).putInt("topup_base:" + uid(), Wallet.coins).apply()
        premiumBefore = Wallet.premiumUntil
        pending = true
    }

    private fun alive() = System.currentTimeMillis() - p().getLong("topup_since:" + uid(), 0L) < MAX_AGE

    fun restore() { pending = alive() }

    /** Cek saldo sekali. Mengembalikan true bila ada koin baru. */
    suspend fun check(): Boolean {
        runCatching { Wallet.refresh() }
        if (!alive()) { pending = false; return false }
        val base = p().getInt("topup_base:" + uid(), Wallet.coins)
        if (Wallet.coins > base) {
            gained = Wallet.coins - base
            p().edit().remove("topup_since:" + uid()).apply()
            pending = false
            doneCount++
            return true
        }
        return false
    }

    fun premiumNew(): String = Wallet.premiumUntil.takeIf { it.isNotEmpty() && it != premiumBefore }.orEmpty()
}

@Composable
fun TopUpWatchHost(ready: Boolean) {
    val owner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    val uid = Supa.session?.userId
    LaunchedEffect(uid) { if (uid != null) TopUpWatch.restore() }
    LaunchedEffect(owner, uid, TopUpWatch.pending) {
        if (uid == null || !TopUpWatch.pending) return@LaunchedEffect
        owner.lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            repeat(24) {
                if (TopUpWatch.check()) return@repeatOnLifecycle
                delay(5_000)
            }
        }
    }
    val n = TopUpWatch.gained
    if (n != null && ready && Account.access == true && PlayerHost.mode != PlayerHost.Mode.FULL) {
        val prem = TopUpWatch.premiumNew()
        NnAlert(
            onDismissRequest = { TopUpWatch.gained = null },
            kicker = "Top up",
            title = { Text("Top up berhasil") },
            text = { Text("+$n koin masuk. Saldo sekarang ${Wallet.coins} koin." + if (prem.isNotEmpty()) "\nBingkai Trakteer aktif sampai $prem." else "") },
            confirmButton = { NnTextButton({ TopUpWatch.gained = null }) { Text("OK") } },
        )
    }
}
