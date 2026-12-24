package com.ninonime.desktop.link

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.player.Player
import com.ninonime.desktop.ui.common.Toasts
import java.net.InetAddress
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeout
import kotlinx.serialization.json.JsonObject

/**
 * Sambungan ke NinoNime di HP pada WiFi yang sama. Berjalan diam-diam selama aplikasinya hidup, juga saat jendelanya ditutup ke dekat jam.
 * HP dengan akun yang sama tersambung sendiri ([LinkAccount]); selain itu lewat kode 6 angka.
 */
object Link {
    sealed interface State { data object Off : State; data object On : State; data class Broken(val why: String) : State }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private fun prefs() = Boot.context.getSharedPreferences("hubung", 0)
    private var server: LinkServer? = null
    private var retry: Job? = null
    private var codes: Job? = null
    private val store by lazy { LinkStore({ prefs().getString("data", null) }, { prefs().edit().putString("data", it).commit().also { ok -> if (ok) phones = null } }) }

    var state by mutableStateOf<State>(State.Off); private set
    /** Nama komputer ini yang tampil di HP. */
    val name: String by lazy { (System.getenv("COMPUTERNAME") ?: runCatching { InetAddress.getLocalHost().hostName }.getOrNull())?.takeIf { it.isNotBlank() } ?: "PC" }

    private var phones by mutableStateOf<List<LinkPhone>?>(null)
    val known: List<LinkPhone> get() = phones ?: store.phones.also { phones = it }
    private var seenAt by mutableLongStateOf(0L)
    /** Terakhir kali ada HP yang memakai komputer ini (diingat antar pemakaian; 0 = belum pernah). */
    val lastSeen: Long get() = maxOf(seenAt, prefs().getLong("hp_terakhir", 0L))
    /** Ada HP yang sedang mengendalikan (membaca keadaan dalam beberapa detik terakhir). */
    fun active(now: Long = System.currentTimeMillis()) = now - seenAt < 6_000

    /** Kode yang sedang tampil di halaman Hubungkan HP, dan kapan ia berganti. */
    var code by mutableStateOf(""); private set
    var codeEnd by mutableLongStateOf(0L); private set

    val enabled: Boolean get() = on
    private var on by mutableStateOf(true)
    /** Video dari HP langsung memenuhi layar. */
    var full by mutableStateOf(true); private set

    fun start() {
        on = prefs().getBoolean("on", true); full = prefs().getBoolean("full", true)
        if (on) open()
    }

    fun enable(yes: Boolean) { on = yes; prefs().edit().putBoolean("on", yes).apply(); if (yes) open() else { retry?.cancel(); server?.close(); server = null; state = State.Off } }
    fun chooseFull(yes: Boolean) { full = yes; prefs().edit().putBoolean("full", yes).apply() }

    private fun open() {
        retry?.cancel()
        retry = scope.launch {
            while (isActive && server == null) {
                val got = withContext(Dispatchers.IO) { runCatching { System.setProperty("sun.net.httpserver.maxReqTime", "20"); LinkServer(store, name, Bridge) } }
                got.onSuccess { server = it; state = State.On; LinkAccount.publish(store) }
                    .onFailure { state = State.Broken(if (it is LinkServer.Taken) "NinoNime PC (Cast) sedang berjalan. Tutup dari ikon di dekat jam, karena fungsinya sudah ada di aplikasi ini." else "Jaringan komputer ini belum bisa dipakai. Dicoba lagi sebentar lagi.") }
                if (server == null) delay(10_000)
            }
        }
    }

    /** Dipanggil saat akun berganti: HP dari akun sebelumnya tidak lagi punya akses. */
    fun onAccount() { scope.launch(Dispatchers.IO) { store.forgetAccounts(Supa.session?.userId.orEmpty()); phones = null; if (server != null) LinkAccount.publish(store) } }

    fun forget(p: LinkPhone) { scope.launch(Dispatchers.IO) { store.forget(p.hash); if (p.account.isNotEmpty()) LinkAccount.withdraw(store) } }
    fun stop() { retry?.cancel(); server?.close(); server = null }

    /** Selama halamannya terbuka kodenya berganti sendiri tiap tiga menit; ditutup = tidak bisa dipasangkan. */
    fun showCode(show: Boolean) {
        codes?.cancel(); store.cancelCode(); code = ""
        if (show) codes = scope.launch { while (isActive) { code = store.newCode(); codeEnd = System.currentTimeMillis() + LinkStore.CODE_MS; delay(LinkStore.CODE_MS) } }
    }

    // ---------------------------------------------------------------- lanjut di HP

    private var handoffAt by mutableLongStateOf(0L)
    /** Menunggu HP mengambil alih tontonan ini. */
    val handing: Boolean get() = handoffAt > 0
    private var waiting: Job? = null
    private fun say(text: String) { if (Player.open) Player.tell(text) else Toasts.show(text) }
    private fun mark(at: Long) { if (handoffAt == at) return; handoffAt = at; Player.pushPhone() }

    /** Tombol "Lanjutkan di HP": videonya dijeda, lalu diambil HP begitu NinoNime di sana terbuka. */
    fun handoff() {
        if (handing) { cancelHandoff(); return }
        if (known.isEmpty()) { Toasts.show("Belum ada HP yang terhubung. Buka Akun, lalu Hubungkan HP."); return }
        mark(System.currentTimeMillis()); Player.remote("pause", 0.0)
        say("Buka NinoNime di HP, tontonannya lanjut di sana dari menit ini.")
        waiting = scope.launch { delay(HANDOFF_MS); if (handing) { cancelHandoff(); say("HP belum mengambil alih. Pastikan satu WiFi dan NinoNime di HP terbuka.") } }
    }
    fun cancelHandoff() { mark(0); waiting?.cancel() }

    // ---------------------------------------------------------------- jawaban untuk HP

    private fun <T> ui(block: () -> T): T = runBlocking { withTimeout(8_000) { withContext(Dispatchers.Main) { block() } } }

    private object Bridge : LinkHandler {
        override fun play(p: LinkPayload): Long = ui { cancelHandoff(); Player.receive(p, full) }
        override fun episodes(e: LinkEpisodes) = ui { Player.guestEpisodes(e) }
        override fun status(): JsonObject = ui { Player.report(handing) }
        override fun control(action: String, value: Double) = ui { if (action != "volume") cancelHandoff(); Player.remote(action, value) }
        override fun paired(phone: String) { phones = null; Toasts.show("${phone.ifBlank { "HP" }} terhubung") }
        override fun seen(phone: LinkPhone) { val now = System.currentTimeMillis(); if (now - seenAt > 60_000) prefs().edit().putLong("hp_terakhir", now).apply(); if (now - seenAt > 2_000) seenAt = now }
    }

    private const val HANDOFF_MS = 120_000L
}
