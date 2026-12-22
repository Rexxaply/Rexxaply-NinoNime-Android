package com.ninonime.desktop.ui.auth.scan

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.ApiError
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** Yang sedang tampil di panel QR. */
sealed interface ScanState {
    data object Loading : ScanState
    data class Ready(val code: String) : ScanState
    /** Sudah dipindai, menunggu disetujui di HP. */
    data class Seen(val code: String) : ScanState
    data object Opening : ScanState
    /** Berhenti; [retry] = boleh dicoba lagi lewat tombol. */
    data class Stopped(val title: String, val text: String, val retry: Boolean = true) : ScanState
}

/** Alur dari QR sampai masuk. Kode berganti sendiri tiap 2 menit; setelah [ROUNDS] kali berhenti supaya tidak bertanya ke server terus. */
class ScanFlow(private val api: PcLoginApi, private val pause: Long = 2500) {
    var state by mutableStateOf<ScanState>(ScanState.Loading); private set

    suspend fun run() {
        repeat(ROUNDS) {
            if (state !is ScanState.Ready) state = ScanState.Loading
            val secret = PcSecret()
            val code = try { api.start(secret.hash) } catch (e: CancellationException) { throw e } catch (e: Exception) { state = failed(e); return }
            state = ScanState.Ready(code)
            when (wait(code, secret.value)) {
                "ok" -> { open(code, secret.value); return }
                "no" -> { state = ScanState.Stopped("Ditolak di HP", "Permintaan masuk tidak disetujui."); return }
                "used" -> return
            }
        }
        state = ScanState.Stopped("Kode sudah lewat waktu", "Buat kode baru kalau HP-mu sudah siap.")
    }

    private suspend fun wait(code: String, secret: String): String {
        var misses = 0
        while (true) {
            delay(pause)
            val now = try { api.state(code, secret).also { misses = 0 } } catch (e: CancellationException) { throw e } catch (e: Exception) { if (++misses > 40) "old" else "" }
            when (now) { "seen" -> state = ScanState.Seen(code); "ok", "no", "used", "old" -> return now }
        }
    }

    private suspend fun open(code: String, secret: String) {
        state = ScanState.Opening
        // kodenya sekali pakai: permintaan ini tidak boleh putus di tengah walau panelnya berganti
        withContext(NonCancellable) { try { api.open(code, secret) } catch (e: Exception) { state = failed(e) } }
    }

    private fun failed(e: Exception): ScanState.Stopped = when {
        // fungsi servernya belum dipasang
        e is ApiError && e.status == 404 -> ScanState.Stopped("Belum tersedia", "Masuk lewat HP belum aktif. Pakai password dulu.", retry = false)
        e is ApiError && e.status in 400..499 || e is ApiError && e.status == 0 -> ScanState.Stopped("Belum berhasil", e.message.orEmpty())
        else -> ScanState.Stopped("Belum berhasil", "Periksa koneksi internetmu, lalu coba lagi.")
    }

    companion object { const val ROUNDS = 5 }
}
