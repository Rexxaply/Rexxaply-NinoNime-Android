package com.ninonime.app.ui.player

import android.content.Context
import android.os.Build
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Supa
import com.ninonime.app.data.cast.CastError
import com.ninonime.app.data.cast.CastErrors
import com.ninonime.app.data.cast.CastFound
import com.ninonime.app.data.cast.CastLink
import com.ninonime.app.data.cast.CastPc
import com.ninonime.app.data.cast.CastSession
import com.ninonime.app.data.cast.CastState
import com.ninonime.app.data.cast.CastStore
import com.ninonime.app.ui.common.NnToast
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.JsonObject

/**
 * Cast ke PC: memilih PC, mengirim video, dan membaca keadaannya tiap detik. Keadaan pemutar tetap milik [PlayerHost]
 * (posisi, putar/jeda, episode), jadi kendali yang sama menjadi remote. Semua fungsi dipanggil di utas utama.
 */
object CastHost {
    /** PC yang sedang dipakai; null = tidak sedang cast. */
    var pc by mutableStateOf<CastPc?>(null); private set
    /** Keterangan selagi menghubungi PC (null = tidak sedang menghubungi). */
    var busy by mutableStateOf<String?>(null); private set
    var volume by mutableIntStateOf(100); private set
    /** Lembar pilih / pasangkan PC. */
    var sheet by mutableStateOf(false)

    private const val POLL_MS = 1_000L
    /** Gagal membaca keadaan berturut-turut: cari alamat baru, lalu menyerah. Dihitung kali (bukan detik) karena HP bisa membekukan aplikasi. */
    private const val FAIL_SEARCH = 3
    private const val FAIL_GIVE_UP = 10

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val order = Mutex()
    private var link: CastLink? = null
    private var job: Job? = null
    private var poll: Job? = null
    private var restoring: Job? = null
    /** Id pemutaran milik HP ini di PC; -1 = belum ada (video sedang dikirim / episode sedang dicari), keadaan PC diabaikan. */
    private var castId = -1L
    /** Video episode ini sudah diterima PC (bukan sedang dikirim atau dicari). */
    internal val attached: Boolean get() = pc != null && castId >= 0
    private var gen = 0
    private var quietUntil = 0L

    fun init(ctx: Context) { if (link == null) link = CastLink(ctx.applicationContext) }

    /** Tombol Cast: PC terakhir yang menyala langsung dipakai; selain itu lembar pilih PC dibuka. */
    fun start() {
        if (busy != null || pc != null) return
        PlayerHost.castBlock()?.let { NnToast.show(it); return }
        val last = CastStore.last() ?: run { sheet = true; return }
        connect(last)
    }

    fun connect(target: CastPc) {
        val l = link ?: return
        if (busy != null) return
        restoring?.cancel()
        busy = "Menghubungi ${target.name}…"
        job = scope.launch {
            try {
                val now = l.reach(target)
                if (now == null) { sheet = true; NnToast.show("${target.name} tidak ditemukan.") } else use(now)
            } catch (e: CancellationException) { throw e } catch (e: CastError) {
                if (e.unpaired) CastStore.remove(target.id)
                sheet = true
                NnToast.show(if (e.unpaired) "PC meminta dipasangkan ulang." else e.message.orEmpty())
            } catch (e: Exception) { NnToast.show(CastErrors.text(e, target.name)) } finally { busy = null }
        }
    }

    private suspend fun use(p: CastPc) {
        CastStore.save(p)
        // episode ini masih diputar di PC (aplikasi sempat ditutup / WiFi sempat putus): sambung saja, jangan diulang
        val old = CastStore.session()?.takeIf { it.pcId == p.id && it.uid == uid() }
        val s = old?.let { try { link?.status(p) } catch (e: CancellationException) { throw e } catch (e: Exception) { null } }
        sheet = false
        pc = p
        if (old != null && s != null && s.live && old.same(s) && PlayerHost.castAdopt(old, s)) { attach(s); return }
        if (!PlayerHost.castStart()) pc = null
    }

    private fun uid() = Supa.session?.userId.orEmpty()

    private fun attach(s: CastState) {
        hold()
        castId = s.castId; volume = s.volume
        PlayerHost.castState(s, quiet = false)
        startPoll()
    }

    /**
     * Aplikasi dibuka lagi: kalau video dari HP ini masih diputar di PC, pemutar kecil muncul kembali sebagai remote. Kalau sudah selesai
     * atau ditutup di PC, posisi terakhirnya dicatat ke riwayat. PC tidak menjawab = sesi disimpan, dicoba lagi saat aplikasi dibuka berikutnya.
     */
    fun restore() {
        val l = link ?: return
        if (pc != null || busy != null || restoring?.isActive == true) return
        val old = CastStore.session() ?: return
        if (!old.fresh(System.currentTimeMillis())) { CastStore.saveSession(null); return }
        if (old.uid != uid() || !PlayerHost.castCanResume(old)) return
        val saved = CastStore.all().firstOrNull { it.id == old.pcId } ?: run { CastStore.saveSession(null); return }
        restoring = scope.launch {
            for (wait in listOf(0L, 3_000L, 6_000L)) {      // WiFi sering belum siap tepat saat aplikasi dibuka
                delay(wait)
                try {
                    val p = l.reach(saved) ?: continue
                    val s = l.status(p)
                    if (pc != null || busy != null || old.uid != uid() || CastStore.session() != old) return@launch
                    if (p != saved) CastStore.save(p)
                    if (!old.same(s) || !s.live) { if (old.same(s)) PlayerHost.castLeft(old, s); CastStore.saveSession(null); return@launch }
                    if (!PlayerHost.castCanResume(old)) return@launch
                    pc = p
                    if (!PlayerHost.castResume(old, s)) { pc = null; CastStore.saveSession(null); return@launch }
                    attach(s)
                    NnToast.show("Tersambung lagi ke ${p.name}.")
                    return@launch
                } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    if (e is CastError && e.unpaired) { CastStore.saveSession(null); return@launch }
                }
            }
        }
    }

    suspend fun discover(): List<CastFound> = link?.discover().orEmpty()

    /** null = berhasil (langsung mulai cast), selain itu pesan galat untuk ditampilkan. */
    suspend fun pair(f: CastFound, code: String): String? {
        val l = link ?: return "Pemutar belum siap."
        return try {
            val p = l.pair(f, code, "${Build.MANUFACTURER} ${Build.MODEL}")
            CastStore.save(p)
            val why = PlayerHost.castBlock()
            if (why == null) use(p) else { sheet = false; NnToast.show(why) }
            null
        } catch (e: CancellationException) { throw e } catch (e: CastError) { e.message.orEmpty().replaceFirstChar { it.uppercase() } + "." } catch (e: Exception) { CastErrors.text(e, "${f.host}:${f.port}") }
    }

    fun forget(p: CastPc) {
        CastStore.remove(p.id)
        scope.launch { runCatching { link?.forget(p) } }      // PC mati: cukup dilupakan di HP
    }

    /** Episode/server sedang dicari: keadaan video lama di PC tidak boleh menimpa yang baru. */
    internal fun hold() { gen++; castId = -1 }

    internal fun play(payload: JsonObject, session: CastSession) {
        val p = pc ?: return; val l = link ?: return
        hold()
        val g = gen
        scope.launch {
            try {
                val id = order.withLock { if (g != gen) return@launch; l.play(p, payload) }
                if (g != gen) return@launch
                castId = id
                CastStore.saveSession(session.copy(pcId = p.id, castId = id, uid = uid(), at = System.currentTimeMillis()))
                startPoll()
            } catch (e: CancellationException) { throw e } catch (e: Exception) {
                if (g != gen) return@launch
                NnToast.show(if (e is CastError) e.message.orEmpty() else "Sambungan ke PC terputus.")
                PlayerHost.castEnd(play = false)
            }
        }
    }

    private fun startPoll() {
        if (poll?.isActive == true) return
        poll = scope.launch {
            var fails = 0
            while (isActive) {
                delay(POLL_MS)
                val p = pc ?: return@launch; val l = link ?: return@launch
                val id = castId
                if (id < 0) { fails = 0; continue }
                val s = try { l.status(p) } catch (e: CancellationException) { throw e } catch (e: Exception) {
                    if (pc !== p || castId != id) continue
                    fails++
                    val unpaired = e is CastError && e.unpaired
                    // PC mungkin masih memutar: sesinya disimpan supaya menekan Cast lagi menyambung, bukan mengulang
                    if (unpaired || fails >= FAIL_GIVE_UP) { NnToast.show("Sambungan ke PC terputus."); PlayerHost.castEnd(play = false, stopPc = false, keep = !unpaired); return@launch }
                    if (fails == FAIL_SEARCH) runCatching { l.reach(p) }.getOrNull()?.takeIf { it != p && pc === p }?.let { pc = it; CastStore.save(it) }
                    continue
                }
                fails = 0
                if (castId != id || pc !== p) continue
                if (s.castId != id) { NnToast.show("PC sedang dipakai perangkat lain."); PlayerHost.castEnd(play = false, stopPc = false); return@launch }
                // sesaat setelah perintah, posisi & volume lama dari PC tidak boleh menarik balik tampilan
                val quiet = SystemClock.elapsedRealtime() < quietUntil
                if (!quiet) volume = s.volume
                PlayerHost.castState(s, quiet)
            }
        }
    }

    internal fun send(action: String, value: Double = 0.0) {
        val p = pc ?: return; val l = link ?: return
        if (castId < 0) return
        quietUntil = SystemClock.elapsedRealtime() + 1_300
        scope.launch {
            try { order.withLock { l.control(p, action, value) } } catch (e: CancellationException) { throw e } catch (e: CastError) { /* video baru saja selesai */ } catch (e: Exception) { NnToast.show("Perintah tidak sampai ke PC.") }
        }
    }

    fun chooseVolume(v: Int) { volume = v.coerceIn(0, 100); send("volume", volume.toDouble()) }
    /** Hanya tampilan selagi penggeser digeser; dikirim lewat [chooseVolume] saat dilepas. */
    fun previewVolume(v: Int) { quietUntil = SystemClock.elapsedRealtime() + 1_300; volume = v.coerceIn(0, 100) }

    /** Lepas PC; [stopPc] = pemutaran di PC ikut dihentikan, [keep] = sesinya disimpan untuk disambung lagi. */
    internal fun release(stopPc: Boolean, keep: Boolean = false) {
        val p = pc; val l = link
        if (!keep) CastStore.saveSession(null)
        hold(); poll?.cancel(); poll = null; pc = null
        if (stopPc && p != null && l != null) scope.launch { runCatching { order.withLock { l.control(p, "stop") } } }
    }
}
