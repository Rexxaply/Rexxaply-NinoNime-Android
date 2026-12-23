package com.ninonime.desktop.update

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.platform.Browser
import com.ninonime.desktop.platform.Dirs
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.common.Toasts
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.File

sealed interface UpdateStep {
    data object Offer : UpdateStep
    data class Downloading(val part: Float) : UpdateStep
    data object Installing : UpdateStep
    data class Failed(val why: String) : UpdateStep
}

/** Pembaruan otomatis: mengecek saat dibuka lalu tiap 15 menit, dan menawarkan versi baru lewat pop-up. */
object Updates {
    private const val EVERY = 15 * 60_000L
    private const val RETRY = 60_000L                  // internet belum tersambung
    internal const val REMIND = 4 * 3_600_000L         // setelah "Nanti"

    private val updater by lazy { Updater(BuildConfig.UPDATE_BASE, BuildConfig.VERSION_NAME, File(Dirs.cache, "pembaruan"), Supa.http) { v -> if (tried() == v) "" else Installer.base } }
    /** Versi yang terakhir dipasang lewat pemasang kecil. Masih ditawarkan lagi = pemasangannya gagal, jadi berikutnya pemasang penuh. */
    private val trace get() = File(Dirs.data, "update-kecil.txt")
    private fun tried() = runCatching { trace.readText().trim() }.getOrDefault("")
    fun size(r: Release): Long = updater.size(r)
    /** Diisi Main: menutup aplikasi seperti menekan X. */
    var quit: () -> Unit = {}
    val available get() = BuildConfig.UPDATE_BASE.isNotEmpty()

    /** Versi baru yang sudah diketahui, tetap diingat setelah "Nanti" (untuk halaman Akun). */
    var found by mutableStateOf<Release?>(null); private set
    var step by mutableStateOf<UpdateStep>(UpdateStep.Offer); private set
    var shown by mutableStateOf(false); private set
    var checking by mutableStateOf(false); private set
    private var later: String? = null
    private var laterAt = 0L
    private var job: Job? = null

    fun start() {
        welcome()
        if (available) Boot.scope.launch {
            delay(5_000)
            updater.clean()
            while (true) {
                val ok = check()
                found?.let { if (!shown && !Player.open && due(it.version, later, laterAt, System.currentTimeMillis())) offer() }
                delay(if (ok) EVERY else RETRY)
            }
        }
    }

    /** Versi yang ditunda baru ditawarkan lagi setelah [REMIND]; versi yang lebih baru langsung. */
    internal fun due(version: String, later: String?, laterAt: Long, now: Long) = version != later || now - laterAt !in 0 until REMIND

    private suspend fun check(): Boolean = try {
        val r = runInterruptible { updater.check() }
        if (step is UpdateStep.Offer || step is UpdateStep.Failed) found = r       // jangan mengganti versi yang sedang diunduh
        true
    } catch (e: CancellationException) { throw e } catch (e: Exception) { false }

    /** Tombol "Periksa pembaruan" di halaman Akun. */
    fun checkNow() {
        if (checking) return
        if (found != null) { offer(); return }
        checking = true
        Boot.scope.launch {
            val ok = try { check() } finally { checking = false }
            when { !ok -> Toasts.show("Update belum bisa dicek. Cek koneksi internetmu."); found != null -> offer(); else -> Toasts.show("Kamu sudah pakai versi paling baru.") }
        }
    }

    private fun offer() { if (step !is UpdateStep.Downloading && step !is UpdateStep.Installing) step = UpdateStep.Offer; shown = true }

    fun install() {
        val r = found ?: return
        if (!Installer.installed) { Browser.open(BuildConfig.UPDATE_BASE.replace("/download/", "/tag/").trimEnd('/')); postpone(); return }
        if (!Installer.roomy()) { step = UpdateStep.Failed("Ruang di disk tempat NinoNime terpasang kurang dari 500 MB. Kosongkan sedikit, lalu coba lagi."); return }
        step = UpdateStep.Downloading(0f)
        job = Boot.scope.launch {
            val end = try {
                val setup = updater.fetch(r, changed = { found = it }) { p -> if (step is UpdateStep.Downloading) step = UpdateStep.Downloading(p) }
                step = UpdateStep.Installing
                Boot.context.flush()
                if (setup.name == Updater.SMALL) runCatching { trace.writeText(found?.version ?: r.version) }
                val p = Installer.start(setup)
                // pemasangnya sudah berjalan: aplikasi ini menutup diri sendiri dengan rapi, dan pemasangnya menunggu sampai benar-benar tertutup
                if (!runInterruptible { p.waitFor(1_500, TimeUnit.MILLISECONDS) }) { quit(); runInterruptible { p.waitFor() } }
                UpdateStep.Failed("Pemasangnya berhenti sebelum selesai. Coba sekali lagi.")
            } catch (e: CancellationException) { throw e
            } catch (e: Updater.Mismatch) { UpdateStep.Failed("File download-nya tidak utuh, jadi tidak di-install. Coba lagi sebentar lagi.")
            } catch (e: Exception) { UpdateStep.Failed("Download-nya terputus. Periksa koneksi internetmu, lalu coba lagi.") }
            if (isActive) step = end          // dibatalkan pengguna: bukan kegagalan
        }
    }

    /** "Nanti", Esc, atau Batalkan. Selama memasang tidak bisa ditutup. */
    fun postpone() {
        if (step is UpdateStep.Installing) return
        job?.cancel(); updater.cancel(); job = null
        later = found?.version; laterAt = System.currentTimeMillis()
        shown = false; step = UpdateStep.Offer
    }

    /** Pertama kali dibuka setelah diperbarui: beri tahu versinya. */
    private fun welcome() = runCatching {
        val file = File(Dirs.data, "versi.txt")
        val old = file.takeIf { it.isFile }?.readText()?.trim()
        if (old != BuildConfig.VERSION_NAME) file.writeText(BuildConfig.VERSION_NAME)
        if (old != null && newer(BuildConfig.VERSION_NAME, old)) Boot.scope.launch { delay(1_500); Toasts.show("NinoNime sudah di-update ke versi ${BuildConfig.VERSION_NAME}") }
    }
}
