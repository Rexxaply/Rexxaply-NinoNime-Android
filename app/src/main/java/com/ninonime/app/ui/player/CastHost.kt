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
import com.ninonime.app.data.cast.CastPayload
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
    /** PC yang sudah dipasangkan dan sedang menyala di WiFi ini, ditemukan sendiri selagi aplikasi tampil (lihat [visible]). */
    var ready by mutableStateOf<CastPc?>(null); private set
    /** Keadaan terakhir dari PC: trek subtitle/audio, layar penuh, kunci jendela. */
    var remote by mutableStateOf<CastState?>(null); private set
    /** Video yang dibuka langsung diputar di PC yang menyala. */
    var auto by mutableStateOf(false); private set
    /** Pemakai baru saja melepas PC: jangan ditarik lagi sampai ia sendiri menekan Cast atau PC-nya dinyalakan ulang. */
    private var autoOff = false
    /** PC yang kehadirannya sudah diberitahukan lewat pop-up; kosong lagi setelah PC itu mati. */
    private var told: String? = null
    /** Aplikasi sedang tampil di layar. */
    internal var onScreen = false; private set

    private const val POLL_MS = 1_000L
    /** Gagal membaca keadaan berturut-turut: cari alamat baru, lalu menyerah. Dihitung kali (bukan detik) karena HP bisa membekukan aplikasi. */
    private const val FAIL_SEARCH = 3
    private const val FAIL_GIVE_UP = 10
    /** Jeda mencari PC selagi aplikasi tampil; PC dianggap mati setelah dua kali tidak menjawab. */
    private const val WATCH_MS = 15_000L
    /** NinoNime Desktop yang sudah dikenal ditanyai langsung, supaya perpindahan dari PC terasa seketika. */
    private const val NEAR_MS = 3_000L
    private const val ACCOUNT_MS = 60_000L

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val order = Mutex()
    private var link: CastLink? = null
    private var job: Job? = null
    private var poll: Job? = null
    private var restoring: Job? = null
    private var watch: Job? = null
    private var app: Context? = null
    /** Id pemutaran milik HP ini di PC; -1 = belum ada (video sedang dikirim / episode sedang dicari), keadaan PC diabaikan. */
    private var castId = -1L
    /** Video episode ini sudah diterima PC (bukan sedang dikirim atau dicari). */
    internal val attached: Boolean get() = pc != null && castId >= 0
    private var gen = 0
    private var quietUntil = 0L
    private var listed: List<Any?>? = null
    /** PC mengenal judulnya sendiri (NinoNime Desktop): episode berikutnya dan server diurus di sana, HP hanya mengikuti. */
    internal val native: Boolean get() = remote?.watch != null
    /** Video ini dikirim dari HP ini. Yang mulai diputar di PC tidak ikut berhenti saat remotenya ditutup di HP. */
    internal var mine = false; private set
    /** Pemutaran di PC yang remotenya sudah ditutup pemakai: jangan dimunculkan lagi. */
    private var ignored = 0L
    private var askedAccount = 0L

    fun init(ctx: Context) {
        if (link != null) return
        app = ctx.applicationContext; link = CastLink(ctx.applicationContext); auto = Supa.prefs().getBoolean("cast_auto", false)
    }

    fun chooseAuto(on: Boolean) { auto = on; Supa.prefs().edit().putBoolean("cast_auto", on).apply() }

    /** Aplikasi tampil / disembunyikan: selagi tampil, PC yang sudah dipasangkan dicari sendiri dan pemakai diberi tahu sekali saat ketemu. */
    /**
     * Selain itu, tontonan yang sedang berjalan di NinoNime Desktop muncul di sini sebagai remote, dan diambil alih begitu "Lanjutkan di HP" ditekan di sana.
     */
    fun visible(on: Boolean) {
        onScreen = on
        if (!on) { watch?.cancel(); watch = null; return }
        if (watch?.isActive == true) return
        watch = scope.launch {
            var miss = 0
            while (isActive) {
                val l = link
                val known = CastStore.all()
                val near = ready
                if (l != null && near?.desktop == true && pc == null && busy == null && restoring?.isActive != true) {
                    val s = try { l.status(near) } catch (e: CancellationException) { throw e } catch (e: Exception) { if (e is CastError && e.unpaired) { CastStore.remove(near.id); askedAccount = 0 }; null }
                    if (s != null) { miss = 0; follow(near, s); delay(NEAR_MS); continue }
                }
                val account = Supa.session != null && SystemClock.elapsedRealtime() - askedAccount > ACCOUNT_MS
                if (l != null && pc == null && busy == null && (known.isNotEmpty() || account)) {
                    val seen = l.discover()
                    // NinoNime Desktop dengan akun yang sama: tersambung sendiri, tanpa kode
                    if (account && seen.any { f -> f.desktop && known.none { it.id == f.id } }) {
                        askedAccount = SystemClock.elapsedRealtime()
                        val p = CastStore.fromAccount(seen)
                        if (p != null) { ready = p; told = p.id; app?.let { CastService.announce(it, p) }; continue }
                    }
                    val last = CastStore.last()?.id
                    val now = seen.mapNotNull { f -> known.firstOrNull { it.id == f.id }?.copy(host = f.host, port = f.port, name = f.name, desktop = f.desktop) }
                        .let { p -> p.firstOrNull { it.id == last } ?: p.firstOrNull() }
                    if (now != null) {
                        miss = 0
                        ready = now
                        // sesi yang masih diputar di PC disambung [restore]; pop-up "terhubung" hanya kalau memang belum memutar apa-apa
                        if (told != now.id && pc == null && busy == null && restoring?.isActive != true) { told = now.id; app?.let { CastService.announce(it, now) } }
                    } else if (++miss >= 2) { ready = null; told = null; autoOff = false }
                }
                delay(if (ready?.desktop == true) 1_000 else WATCH_MS)
            }
        }
    }

    /** PC sedang memutar sesuatu yang tidak dikirim dari sini: jadikan pemutar kecil di HP sebagai remotenya, atau ambil alih bila diminta dari PC. */
    private fun follow(p: CastPc, s: CastState) {
        val w = s.watch ?: return
        if (!s.live || s.castId == ignored && !s.handoff) return
        val c = w.session(p.id, s.castId, uid(), System.currentTimeMillis())
        if (s.handoff && PlayerHost.mode != PlayerHost.Mode.HIDDEN) PlayerHost.close()
        if (!PlayerHost.castCanResume(c)) return
        pc = p; mine = false
        if (!PlayerHost.castResume(c, s)) { pc = null; return }
        attach(s)
        if (s.handoff) take() else app?.let { CastService.start(it, quiet = true) }
    }

    /** "Lanjutkan di HP" ditekan di PC: videonya pindah ke sini dari menit yang sama. */
    private fun take() { PlayerHost.castEnd(play = true); PlayerHost.expand(); NnToast.show("Melanjutkan dari PC") }

    /** Dipanggil pemutar tepat sebelum memuat video: true = PC siap dan mode otomatis menyala, jadi video ini langsung dikirim ke sana. */
    internal fun autoTake(): Boolean {
        val p = ready ?: return false
        if (!auto || autoOff || !onScreen || pc != null || busy != null || PlayerHost.castBlock() != null) return false
        CastStore.save(p)
        pc = p
        started()
        return true
    }

    /** PC mulai dipakai: kontrol di notifikasi dan layar kunci dinyalakan. */
    private fun started() { told = pc?.id; app?.let { CastService.start(it) } }
    /** Cast dihentikan pemakai, dari PC, atau gagal: mode otomatis tidak menarik video berikutnya ke PC lagi. */
    internal fun pauseAuto() { autoOff = true }

    /** Tombol Cast: PC terakhir yang menyala langsung dipakai; selain itu lembar pilih PC dibuka. */
    fun start() {
        if (busy != null || pc != null) return
        val last = ready ?: CastStore.last()
        PlayerHost.castWhy(last?.desktop == true)?.let { NnToast.show(it); return }
        if (last == null) { sheet = true; return }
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
        sheet = false; autoOff = false
        pc = p; ready = p
        if (old != null && s != null && s.live && old.same(s) && PlayerHost.castAdopt(old, s)) { mine = true; attach(s); started(); return }
        if (PlayerHost.castStart()) started() else pc = null
    }

    private fun uid() = Supa.session?.userId.orEmpty()

    private fun attach(s: CastState) {
        hold()
        castId = s.castId; volume = s.volume; remote = s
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
                    ready = p
                    mine = true
                    attach(s); started()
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
            val why = PlayerHost.castWhy(p.desktop)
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
        hold(); mine = true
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
                // episode berganti di PC, atau judul lain dibuka di sana: remotenya ikut
                val w = s.watch
                if (s.castId != id && w != null && (s.live || s.state == "ended")) {
                    val c = w.session(p.id, s.castId, uid(), System.currentTimeMillis())
                    if (!PlayerHost.castFollow(c, s)) { PlayerHost.castEnd(play = false, stopPc = false); return@launch }
                    if (w.animeId != CastStore.session()?.animeId) mine = false
                    castId = s.castId; volume = s.volume; remote = s; CastStore.saveSession(c)
                    continue
                }
                if (s.castId != id) { NnToast.show("PC sedang dipakai perangkat lain."); PlayerHost.castEnd(play = false, stopPc = false); return@launch }
                // sesaat setelah perintah, posisi & volume lama dari PC tidak boleh menarik balik tampilan
                val quiet = SystemClock.elapsedRealtime() < quietUntil
                if (!quiet) { volume = s.volume; remote = s }
                if (s.handoff) { take(); return@launch }
                PlayerHost.castState(s, quiet)
                if (castId != id || !PlayerHost.casting) continue
                if (s.ask != 0) { PlayerHost.castOpen(s.ask); continue }      // setelah ini castId = -1 sampai episode barunya terkirim
                if (!native) sendEpisodes(p, l, id)
            }
        }
    }

    /** Daftar episode untuk menu di PC; dikirim ulang hanya bila berubah (daftar drama datang belakangan). PC versi lama menolaknya: diabaikan. */
    private suspend fun sendEpisodes(p: CastPc, l: CastLink, id: Long) {
        val a = PlayerHost.anime ?: return
        val now = PlayerHost.episode
        val codes = PlayerHost.codes
        val key = listOf(id, now, codes.size, codes.firstOrNull(), codes.lastOrNull())
        if (key == listed) return
        listed = key
        try { l.episodes(p, CastPayload.episodes(id, now, codes, a.category.name)) } catch (e: CancellationException) { throw e } catch (e: CastError) { /* video baru saja diganti */ } catch (e: Exception) { listed = null }
    }

    internal fun send(action: String, value: Double = 0.0) {
        val p = pc ?: return; val l = link ?: return
        if (castId < 0) return
        quietUntil = SystemClock.elapsedRealtime() + 1_300
        scope.launch {
            try { order.withLock { l.control(p, action, value) } } catch (e: CancellationException) { throw e } catch (e: CastError) { /* video baru saja selesai */ } catch (e: Exception) { NnToast.show("Perintah tidak sampai ke PC.") }
        }
    }

    /** Episode lain di judul yang sama: NinoNime Desktop yang membukanya. */
    internal fun openEpisode(code: Int) { quietUntil = SystemClock.elapsedRealtime() + 1_300; send("episode", code.toDouble()) }
    fun chooseVolume(v: Int) { volume = v.coerceIn(0, 100); send("volume", volume.toDouble()) }
    fun chooseSub(id: Long) { remote = remote?.let { r -> r.copy(subs = r.subs.map { it.copy(selected = it.id == id) }) }; send("sub", id.toDouble()) }
    fun chooseAudio(id: Long) { remote = remote?.let { r -> r.copy(audios = r.audios.map { it.copy(selected = it.id == id) }) }; send("audio", id.toDouble()) }
    fun chooseMute(on: Boolean) { remote = remote?.copy(muted = on); send("mute", if (on) 1.0 else 0.0) }
    fun chooseFull(on: Boolean) { remote = remote?.let { it.copy(full = on, locked = it.locked && !on) }; send("fullscreen", if (on) 1.0 else 0.0) }
    fun choosePin(on: Boolean) { remote = remote?.copy(pinned = on); send("pin", if (on) 1.0 else 0.0) }
    fun chooseLock(on: Boolean) { remote = remote?.let { it.copy(locked = on, full = it.full == true && !on) }; send("lock", if (on) 1.0 else 0.0) }
    /** Hanya tampilan selagi penggeser digeser; dikirim lewat [chooseVolume] saat dilepas. */
    fun previewVolume(v: Int) { quietUntil = SystemClock.elapsedRealtime() + 1_300; volume = v.coerceIn(0, 100) }

    /** Lepas PC; [stopPc] = pemutaran di PC ikut dihentikan, [keep] = sesinya disimpan untuk disambung lagi. */
    internal fun release(stopPc: Boolean, keep: Boolean = false) {
        val p = pc; val l = link
        ignored = castId.takeIf { it > 0 } ?: ignored
        if (!keep) CastStore.saveSession(null)
        hold(); poll?.cancel(); poll = null; pc = null; remote = null
        if (stopPc && p != null && l != null) scope.launch { runCatching { order.withLock { l.control(p, "stop") } } }
    }
}
