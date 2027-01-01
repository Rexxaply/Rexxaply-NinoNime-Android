package com.ninonime.desktop.player

import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.FinishParty
import com.ninonime.app.data.FinishRules
import com.ninonime.app.data.SkipAction
import com.ninonime.app.data.SkipLabel
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.WatchSync
import com.ninonime.app.data.download.Downloads
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.ui.player.SubStyle
import com.ninonime.app.ui.player.VideoRes
import com.ninonime.app.ui.player.serverDisplayName
import com.ninonime.app.ui.player.serverPrefKey
import com.ninonime.desktop.link.Link
import com.ninonime.desktop.link.LinkEpisodes
import com.ninonime.desktop.link.LinkPayload
import com.ninonime.desktop.music.ThemePlayer
import com.ninonime.desktop.platform.WindowControl
import com.ninonime.desktop.player.mpv.MpvEngine
import com.ninonime.desktop.player.mpv.MpvEvent
import com.ninonime.desktop.player.mpv.MpvPlace
import com.ninonime.desktop.player.net.DnsProxy
import com.ninonime.desktop.ui.common.Toasts
import com.ninonime.desktop.ui.detail.DetailModel
import com.ninonime.desktop.ui.detail.EpisodeList
import java.awt.GraphicsEnvironment
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.asCoroutineDispatcher
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put

sealed interface Phase {
    data object Idle : Phase
    data class Preparing(val note: String) : Phase
    data object Playing : Phase
    /** Episode selesai dan tidak dilanjutkan otomatis. */
    data object Finished : Phase
    data class Failed(val why: String) : Phase
}

/**
 * Tontonan yang sedang dibuka: episode, server, posisi, dan riwayatnya. Satu untuk seluruh aplikasi, dijalankan di utas tampilan;
 * hanya pembicaraan dengan mpv ([MpvEngine]) yang memakai utas [worker].
 */
object Player {
    internal var source: StreamSource = LiveStreams
    internal var extraArgs: List<String> = emptyList()      // hanya untuk uji

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private val worker = Executors.newSingleThreadExecutor { r -> Thread(r, "pemutar").apply { isDaemon = true } }.asCoroutineDispatcher()

    var model by mutableStateOf<DetailModel?>(null); private set
    var episode by mutableIntStateOf(0); private set
    /** Server yang bisa diputar di PC. [hidden] = jumlah server lain yang hanya bisa di HP. */
    var streams by mutableStateOf<List<VideoStream>>(emptyList()); private set
    var hidden by mutableIntStateOf(0); private set
    private var found: List<VideoStream> = emptyList()      // semua server episode ini, termasuk yang hanya bisa di HP
    /** Resolusi yang terbaca dari videonya, per server dan pilihan resolusinya. */
    private var seen by mutableStateOf<Map<Pick, Int>>(emptyMap())
    var server by mutableIntStateOf(-1); private set
    var variant by mutableIntStateOf(-1); private set
    var failed by mutableStateOf<Set<Int>>(emptySet()); private set
    var phase by mutableStateOf<Phase>(Phase.Idle); private set
    var posMs by mutableLongStateOf(0L); private set
    var durMs by mutableLongStateOf(0L); private set
    var autoNext by mutableStateOf(true); private set
    var subs by mutableStateOf(SubStyle()); private set
    var panel by mutableStateOf(true); private set
    /** Videonya di jendela kecil sendiri; aplikasinya bisa dipakai menjelajah. */
    var floating by mutableStateOf(false); private set
    /** false = kontrol di video sudah hilang, kursornya ikut disembunyikan. */
    var cursor by mutableStateOf(true); private set

    val open get() = model != null
    /** Video kiriman HP yang judulnya tidak dikenal di sini; null = tontonan biasa. */
    var guest by mutableStateOf<Guest?>(null); private set
    /** Nomor pemutaran, unik juga setelah aplikasi dibuka ulang: HP memakainya untuk mengenali video yang sama. */
    var castId = 0L; private set
    private var paused = false
    private var buffering = false
    private var muted = false
    private var tracks: JsonElement? = null
    private var shape: JsonObject? = null       // video-params terakhir dari mpv
    private var last: JsonObject? = null        // keadaan terakhir setelah ditutup, supaya HP tahu harus lanjut dari mana
    val episodes: EpisodeList? by derivedStateOf { model?.let { EpisodeList(it.anime, it.episodes.orEmpty()) } }
    val nextEpisode: Int? get() = episodes?.all?.let { l -> l.getOrNull(l.indexOf(episode).takeIf { it >= 0 }?.plus(1) ?: -1) }

    val groups: List<ServerGroup> by derivedStateOf { ServerGroups.of(streams, failed, Servers.order(streams, model?.anime?.category), seen) }
    val group: ServerGroup? by derivedStateOf { ServerGroups.current(groups, server) }
    val quality: ServerQuality? by derivedStateOf { group?.let { ServerGroups.playing(it, server, variant) } }

    private var window = CompletableDeferred<Long>()
    private var engine: MpvEngine? = null
    @Volatile private var turn = 0          // kejadian dari mpv yang sudah diganti diabaikan
    private var proxy: DnsProxy? = null
    private var job: Job? = null            // menyiapkan episode
    private var guard: Job? = null          // server yang tidak menjawab
    private var after: Job? = null          // lanjut otomatis
    private var skip: SkipButton? = null
    private var skipShown: SkipLabel? = null
    private var tried = HashSet<Int>()
    private var chosen: String? = null      // server pilihan pengguna; disimpan setelah terbukti jalan
    private var speed = 1f
    private var volume = 100
    private var subOff = false
    private var savedAt = 0L
    private var floatWidth = 0

    private fun prefs() = Supa.prefs()

    // ---------------------------------------------------------------- buka dan tutup

    /** [n] null = lanjutkan episode terakhir, atau mulai dari yang pertama. */
    fun watch(a: Anime, n: Int? = null) { if (a.category != ContentCategory.MATURE) open(DetailModel.of(a).also { it.load() }, n) }

    private fun open(m: DetailModel, n: Int?, at: Long? = null, sent: VideoStream? = null, from: Guest? = null) {
        save()
        ThemePlayer.stop()
        Link.cancelHandoff()
        prefs().let { p ->
            loadPrefs(); speed = p.getFloat("player_speed", 1f); subOff = p.getBoolean("player_sub_off", false)
            volume = p.getInt("pc_volume", 100).coerceIn(5, 100); panel = p.getBoolean("pc_panel", true)
        }
        model = m; guest = from
        begin(n, at, sent)
    }

    fun openEpisode(n: Int) { if (open && (n != episode || phase !is Phase.Playing)) { save(); begin(n) } }

    /** [at] = mulai dari menit ini; [sent] = server yang sedang dipakai HP, langsung diputar sementara server lain dicari. */
    private fun begin(n: Int?, at: Long? = null, sent: VideoStream? = null) {
        val m = model ?: return
        listOf(job, guard, after).forEach { it?.cancel() }
        talk { stop() }
        streams = emptyList(); found = emptyList(); seen = emptyMap(); hidden = 0; server = -1; variant = -1; failed = emptySet(); tried = HashSet(); chosen = null; posMs = 0; durMs = 0; skip = null; setSkip(null); talk { set("user-data/ninonime/babak", emptyList<Any>()) }
        shape = null; episode = n ?: 0; castId = maxOf(castId + 1, System.currentTimeMillis()); paused = false; buffering = false; tracks = null
        stage(Phase.Preparing("Mencari video…"))
        if (floating) scope.launch { runCatching { engine() } }      // jendelanya langsung muncul, tidak menunggu alamat videonya
        if (guest != null) { sent?.let { streams = listOf(it); play(0, at ?: 0) }; return }
        job = scope.launch {
            val ep = n ?: startEpisode(m) ?: run { stage(Phase.Failed("Belum ada episode yang bisa ditonton.")); return@launch }
            episode = ep
            // dibuka dari HP: daftar episode drama belum tentu ada di sini, padahal sumbernya membutuhkannya
            if (sent == null && at != null && m.anime.category == ContentCategory.DRAMA) for (i in 0 until 40) { if (m.episodes != null || m.error != null) break; delay(200) }
            val a = m.anime; val info = m.episodes?.firstOrNull { it.n == ep }
            val start = at ?: resumeAt(a.id, ep)
            WatchHistory.record(a, ep, start, WatchHistory.entries.firstOrNull { it.animeId == a.id && it.episode == ep }?.durMs ?: 0)
            if (sent == null) {
                val local = withContext(Dispatchers.IO) { Downloads.fileFor(a.id, ep) }
                if (local != null) {
                    val (file, rec) = local
                    val localSubs = rec.subs.filter { File(it.path).exists() }.map { VideoSubtitle(it.label, it.path, it.language, it.default) }
                    streams = listOf(VideoStream("Unduhan", rec.resolution.ifBlank { "Lokal" }, file.absolutePath, subtitles = localSubs))
                    hidden = 0; play(0, start)
                    return@launch
                }
            }
            if (sent != null) { streams = listOf(sent); play(0, start) }
            val all = try { withContext(Dispatchers.IO) { source.streams(a, ep, info) } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            val mine = all.filter(Servers::playable)
            found = all; hidden = Servers.hidden(found, a.category)
            streams = listOfNotNull(sent) + mine.filter { it.url != sent?.url }
            if (sent != null) { pushChoices(); if (phase is Phase.Failed && mine.isNotEmpty()) play(1.coerceAtMost(streams.lastIndex), start) }
            else if (streams.isNotEmpty()) play(Servers.first(streams, a, prefs().getString(serverPrefKey(a.category), null)), start)
            val more = try { withContext(Dispatchers.IO) { source.more(a, ep, info) } } catch (e: CancellationException) { throw e } catch (e: Exception) { emptyList() }
            val known = streams.mapTo(HashSet()) { it.url }; val from = streams.size
            val extra = more.filter { it.url !in known }
            streams = streams + extra.filter(Servers::playable); found = found + extra; hidden = Servers.hidden(found, a.category)
            pushChoices()
            if (streams.size > from && (phase is Phase.Failed || server < 0)) play(Servers.order(streams, a.category).first { it >= from }, start)
            if (streams.isEmpty()) stage(Phase.Failed(if (hidden > 0) "Episode ini hanya punya server WEB. Untuk sekarang, tonton di HP dulu." else "Belum ada server untuk episode ini. Coba lagi sebentar lagi."))
        }
    }

    /** Episode terakhir di riwayat (atau sesudahnya bila sudah tamat ditonton), selain itu yang pertama. */
    private suspend fun startEpisode(m: DetailModel): Int? {
        val last = WatchHistory.entries.firstOrNull { it.animeId == m.anime.id }
        if (last != null && (last.durMs <= 0 || last.posMs < last.durMs * .95)) return last.episode
        for (i in 0 until 80) { if (m.episodes != null || m.error != null) break; delay(200) }
        val all = EpisodeList(m.anime, m.episodes.orEmpty()).all
        return last?.let { l -> all.firstOrNull { it > l.episode } ?: l.episode } ?: all.firstOrNull() ?: 1.takeIf { m.anime.category != ContentCategory.DRAMA }
    }

    private fun resumeAt(id: Int, ep: Int): Long {
        val e = WatchHistory.entries.firstOrNull { it.animeId == id && it.episode == ep } ?: return 0
        return if (e.posMs > 3_000 && (e.durMs <= 0 || e.posMs < e.durMs * .95)) e.posMs else 0
    }

    fun close() {
        if (!open) return
        save(); WatchSync.flushNow(); last = report(false, "closed"); Link.cancelHandoff()
        // ditutup saat lagu penutup episode terakhir: dianggap tamat juga
        if (nextEpisode == null && durMs > 0 && posMs >= durMs * FinishRules.ENDING) party()
        listOf(job, guard, after).forEach { it?.cancel() }
        prefs().edit().putInt("pc_volume", volume).apply()
        model = null; guest = null; phase = Phase.Idle; streams = emptyList(); server = -1
        WindowControl.full = false; WindowControl.pinned = false; floating = false
        drop(); window = CompletableDeferred()
    }

    /** Aplikasi ditutup: posisi terakhir disimpan dan mpv dihentikan sebelum jendelanya hilang. */
    fun shutdown() { save(); engine?.close(); engine = null }

    private fun drop() {
        if (floatWidth > 0) { prefs().edit().putInt("pc_float_w", floatWidth).apply(); floatWidth = 0 }
        val e = engine; val p = proxy
        engine = null; proxy = null; turn++
        scope.launch(worker) { e?.close(); p?.close() }
    }

    // ---------------------------------------------------------------- server

    /** Dipilih pengguna di panel; posisinya dibawa. */
    fun openServer(i: Int) {
        val s = streams.getOrNull(i) ?: return
        if (i == server && phase is Phase.Playing) return
        tried = HashSet(); failed = failed - i; chosen = s.serverName
        play(i, here())
    }

    fun openGroup(g: ServerGroup) { if (g != group || phase !is Phase.Playing) openQuality(ServerGroups.pick(g, quality)) }

    /** Resolusi di server yang sama, atau server lain sekaligus; posisinya dibawa. */
    fun openQuality(q: ServerQuality) {
        if (q == quality && phase is Phase.Playing) return
        if (q.stream != server || q.stream in failed) { val s = streams.getOrNull(q.stream) ?: return; tried = HashSet(); failed = failed - q.stream; chosen = s.serverName; play(q.stream, here(), q.variant); return }
        val at = here(); variant = q.variant; load(at)
    }

    fun retry() { if (streams.isEmpty() || server < 0) begin(episode.takeIf { it > 0 }) else { tried = HashSet(); failed = emptySet(); play(server, here()) } }

    fun replay() { posMs = 0; play(server.coerceAtLeast(0), 0) }

    private fun here() = if (posMs > 0) posMs else resumeAt(model?.anime?.id ?: 0, episode)

    private fun play(i: Int, from: Long, pick: Int = -1) { server = i; tried.add(i); variant = if (pick >= 0) pick else Servers.firstVariant(streams[i]); load(from) }

    private fun load(from: Long) {
        val m = model ?: return; val s = streams.getOrNull(server) ?: return; val ep = episode; val i = server
        listOf(guard, after).forEach { it?.cancel() }
        stage(Phase.Preparing("Menyiapkan ${PlayerNotes.source(group, quality).ifEmpty { serverDisplayName(s.serverName) }}…"))
        pushChoices()
        durMs = 0; savedAt = 0
        val media = Servers.media(s, variant, if (guest != null) guest!!.payload.title else if (episodes?.single == true) m.anime.title else "${m.anime.title} · ${episodes?.label(ep) ?: EpCode.label(m.anime.category, ep)}", from)
        guard = scope.launch {
            try {
                val e = engine()
                withContext(worker) { e.load(media, speed, subOff) }
                delay(ANSWER_MS)
                if (server == i) failover("tidak merespons")
            } catch (e: CancellationException) { throw e } catch (e: Exception) { System.err.println("pemutar tidak bisa dibuka: $e"); floating = false; stage(Phase.Failed(if (PlayerFiles.mpv == null) "File player-nya tidak ditemukan. Pasang ulang NinoNime." else "Player-nya tidak bisa dibuka. Coba lagi.")) }
        }
    }

    private fun failover(why: String) {
        failed = failed + server
        val next = Servers.next(streams, server, tried, model?.anime?.category)
        if (next == null) { talk { stop() }; stage(Phase.Failed("Semua server episode ini $why. Coba lagi, atau pilih server lain.")); return }
        Toasts.show("${nameOf(server)} $why, pindah ke ${nameOf(next)}")
        play(next, here())
    }

    /** "NinoNime 1 720p": resolusinya ikut disebut karena bisa pindah di dalam server yang sama. */
    private fun nameOf(i: Int) = streams[i].let { s -> listOfNotNull(ServerGroups.current(groups, i)?.name ?: serverDisplayName(s.serverName), s.quality.takeIf { it.any(Char::isDigit) }).joinToString(" ") }

    // ---------------------------------------------------------------- mpv

    /** Permukaan video siap ([handle] = HWND). Berganti = pemutarnya dibuka ulang di tempat baru. */
    internal fun attach(handle: Long) {
        if (window.isCompleted) { val again = open && phase !is Phase.Idle && server >= 0; val at = here(); drop(); window = CompletableDeferred(handle); if (again) load(at) } else window.complete(handle)
    }

    private val opening = Mutex()
    /** Satu mpv saja walau diminta dari dua tempat sekaligus (jendela melayang dibuka sebelum alamat videonya ada). */
    private suspend fun engine(): MpvEngine = engine ?: opening.withLock { engine ?: create() }

    private suspend fun create(): MpvEngine {
        val place = if (floating) floatingPlace() else MpvPlace.Inside(window.await())
        val vol = volume; val id = turn
        val (e, net) = withContext(worker) {
            val bin = PlayerFiles.mpv ?: error("mpv tidak ada")
            val net = DnsProxy { SourceHttp.client.dns.lookup(it) }
            try { MpvEngine(bin, place, PlayerFiles.work, net.address, vol, extraArgs) { if (id == turn) event(id, it) } to net } catch (x: Exception) { net.close(); throw x }
        }
        if (id != turn) { scope.launch(worker) { e.close(); net.close() }; throw CancellationException("tempatnya sudah berganti") }
        engine = e; proxy = net
        val s = skipShown; talk { set("user-data/ninonime/lewati", PlayerNotes.skip(s)) }
        pushWindow(); pushEpisodes(); pushChoices(); pushStage(); pushPhone(); pushSubs()
        return e
    }

    private fun floatingPlace(): MpvPlace.Floating {
        val screen = GraphicsEnvironment.getLocalGraphicsEnvironment().defaultScreenDevice.defaultConfiguration
        val k = screen.defaultTransform.scaleX; val wide = (screen.bounds.width * k).toInt(); val least = (320 * k).toInt()
        return MpvPlace.Floating(prefs().getInt("pc_float_w", (wide * .27).toInt()).coerceIn(least, maxOf(least, wide * 3 / 4)), prefs().getBoolean("pc_float_pin", true), (22 * k).toInt())
    }

    /** Memindahkan video ke jendela melayang, atau kembali ke dalam aplikasi, dari posisi yang sama. mpv-nya dibuka ulang di tempat barunya. */
    fun toggleFloat() {
        if (!open) return
        val at = here(); val again = server >= 0 && phase !is Phase.Failed
        save()
        WindowControl.full = false
        guard?.cancel(); drop(); window = CompletableDeferred()
        floating = !floating; locked = false; floatPinned = prefs().getBoolean("pc_float_pin", true)
        if (again) load(at) else if (floating) scope.launch { runCatching { engine() } }
        if (!floating) WindowControl.show()
    }

    /** Mengirim perintah tanpa menunggu; diabaikan bila mpv belum atau tidak lagi berjalan. */
    private fun talk(block: MpvEngine.() -> Unit) { val e = engine ?: return; scope.launch(worker) { runCatching { e.block() } } }

    @Volatile private var lastPos = 0L
    private fun event(id: Int, e: MpvEvent) {
        if (e is MpvEvent.Prop && e.name == "time-pos") {      // puluhan kali per detik: diteruskan tiap setengah detik saja
            val ms = ((e.value.jsonPrimitive.doubleOrNull ?: return) * 1000).toLong()
            if (kotlin.math.abs(ms - lastPos) < 500) return
            lastPos = ms
        }
        scope.launch { if (id == turn) handle(e) }
    }

    private fun handle(e: MpvEvent) {
        if (!open) return
        when (e) {
            is MpvEvent.Prop -> property(e)
            MpvEvent.Opened -> guard?.cancel()
            MpvEvent.Picture -> started()
            MpvEvent.Ended -> ended()
            is MpvEvent.Failed -> failover(if (e.http > 0) "menolak videonya" else "gagal diputar")
            is MpvEvent.Message -> message(e.args)
            MpvEvent.Gone -> { drop(); if (floating) { floating = false; window = CompletableDeferred() }; phase = Phase.Failed("Player-nya tertutup. Coba lagi.") }
        }
    }

    private fun started() {
        phase = Phase.Playing; cursor = true
        measure()
        chosen?.let { prefs().edit().putString(serverPrefKey(model?.anime?.category), it).apply(); chosen = null }
        pushEpisodes()
        val a = model?.anime ?: return
        val s = skip?.takeIf { it.episode == episode } ?: SkipButton(a, episode, episodes?.info?.get(episode)?.noText.orEmpty(), known = guest == null).also { skip = it }
        scope.launch {
            s.load(durMs) { withContext(worker) { runCatching { engine?.run("get_property", "chapter-list") }.getOrNull() } }
            if (skip === s) talk { set("user-data/ninonime/babak", PlayerNotes.chapters(s.segments)) }
        }
    }

    private fun property(e: MpvEvent.Prop) {
        if (e.name == "track-list") { tracks = e.value; return }
        if (e.name == "video-params") { shape = e.value as? JsonObject; if (phase is Phase.Playing) measure(); return }
        val v = e.value.jsonPrimitive
        when (e.name) {
            "time-pos" -> if (phase is Phase.Playing) { posMs = lastPos; setSkip(skip?.button(posMs, durMs, nextEpisode != null)); if (kotlin.math.abs(posMs - savedAt) >= 5_000) save() }
            "duration" -> v.doubleOrNull?.let { durMs = (it * 1000).toLong() }
            "pause" -> { paused = v.booleanOrNull == true; if (paused && phase is Phase.Playing) save() }
            "paused-for-cache" -> buffering = v.booleanOrNull == true
            "mute" -> muted = v.booleanOrNull == true
            "osd-width" -> if (floating) v.doubleOrNull?.toInt()?.takeIf { it > 100 }?.let { floatWidth = it }
            "volume" -> v.doubleOrNull?.let { volume = it.toInt() }
            "speed" -> if (phase is Phase.Playing) v.doubleOrNull?.toFloat()?.let { if (it != speed) { speed = it; prefs().edit().putFloat("player_speed", it).apply() } }
        }
    }

    /** Ukuran gambar yang benar-benar diputar; server "Otomatis" baru ketahuan resolusinya di sini. */
    private fun measure() {
        val o = shape ?: return
        fun size(k: String) = (o[k] as? JsonPrimitive)?.doubleOrNull?.toInt() ?: 0
        val res = VideoRes.of(size("w"), size("h")); val now = Pick(server, variant)
        if (res <= 0 || server < 0 || seen[now] == res) return
        seen = seen + (now to res)
        pushChoices()
    }

    private fun ended() {
        save(finished = true)
        stage(Phase.Finished)
        val next = nextEpisode ?: return party()
        if (autoNext) after = scope.launch { delay(1_500); openEpisode(next) }
    }

    /** Episode terakhirnya selesai: dirayakan sekali bila judulnya memang sudah tamat. Video yang dikirim HP dirayakan di HP. */
    private fun party() { if (guest == null) model?.anime?.let { FinishParty.check(it, episode, episodes?.all.orEmpty()) } }

    private fun message(args: List<String>) {
        if (args.firstOrNull() == "ninonime-episode" && guest != null) { guest?.ask = args.getOrNull(1)?.toIntOrNull() ?: 0; return }      // HP yang mencari episodenya
        if (args.firstOrNull() == "ninonime-episode") { args.getOrNull(1)?.toIntOrNull()?.takeIf { it in episodes?.all.orEmpty() }?.let(::openEpisode); return }
        if (args.firstOrNull() != "ninonime-app") return
        when (args.getOrNull(1)) {
            "penuh" -> toggleFull()
            "keluar", "kembali" -> back()
            "layang" -> toggleFloat()
            "hp" -> Link.handoff()
            "tutup" -> close()
            "terkunci" -> locked = args.getOrNull(2) == "ya"
            "sematlayang" -> { floatPinned = args.getOrNull(2) == "ya"; prefs().edit().putBoolean("pc_float_pin", floatPinned).apply() }
            "server" -> args.getOrNull(2)?.toIntOrNull()?.let { groups.getOrNull(it - 1) }?.let(::openGroup)
            "resolusi" -> args.getOrNull(2)?.toIntOrNull()?.let { n -> group?.qualities?.filter { it.label.isNotEmpty() }?.getOrNull(n - 1) }?.let(::openQuality)
            "semat" -> { WindowControl.pinned = !WindowControl.pinned; pushWindow() }
            "panel" -> togglePanel()
            "lewati" -> skipNow()
            "kursor" -> cursor = args.getOrNull(2) != "hilang"
            "subtitle" -> { subOff = args.getOrNull(2) == "mati"; prefs().edit().putBoolean("player_sub_off", subOff).apply() }
        }
    }

    // ---------------------------------------------------------------- kendali

    /** Keluar dari layar penuh dulu, baru menutup pemutar. */
    fun back(): Boolean { if (WindowControl.full) toggleFull() else close(); return true }
    fun toggleFull() { WindowControl.full = !WindowControl.full; pushWindow() }
    fun togglePanel() { panel = !panel; prefs().edit().putBoolean("pc_panel", panel).apply(); pushWindow() }
    /** Pilihan yang datang dari akun langsung berlaku; kecepatan video yang sedang diputar tidak diubah di tengah jalan. */
    fun loadPrefs() {
        autoNext = prefs().getBoolean("player_autonext", true)
        val s = SubStyle.decode(prefs().getString("player_sub_style", null)); if (s != subs) { subs = s; pushSubs() }
    }
    fun chooseSubs(s: SubStyle) { subs = s; prefs().edit().putString("player_sub_style", s.encode()).apply(); pushSubs() }
    /** Ukuran, warna, latar, dan letak subtitle dengan pilihan yang sama seperti di HP. */
    private fun pushSubs() { val props = PlayerNotes.subtitles(subs); talk { props.forEach { (k, v) -> tryRun("set_property", k, v) } } }
    fun chooseAuto(on: Boolean) { autoNext = on; prefs().edit().putBoolean("player_autonext", on).apply() }
    /** Tombol papan ketik diteruskan apa adanya; artinya ditentukan di resources/mpv/pemutar/masukan.lua. */
    fun key(name: String) = talk { tryRun("keypress", name) }

    @Volatile private var spot = 0 to 0
    private val moving = AtomicBoolean()
    /** Gerakan yang datang beruntun digabung: hanya letak terakhir yang dikirim. */
    fun point(x: Int, y: Int) { spot = x to y; if (moving.compareAndSet(false, true)) { val e = engine; if (e == null) moving.set(false) else scope.launch(worker) { moving.set(false); val (a, b) = spot; e.tryRun("mouse", a, b) } } }
    fun click(x: Int, y: Int, down: Boolean) = talk { tryRun("mouse", x, y); tryRun(if (down) "keydown" else "keyup", "MBTN_LEFT") }

    /** Tombol lewati atau tombol S. Pindah episode tidak bergantung pada Lanjut Otomatis; episode ini dicatat selesai ditonton. */
    private fun skipNow() {
        if (phase !is Phase.Playing) return
        val next = nextEpisode
        when (val to = skip?.click(posMs, durMs, next != null)) {
            is SkipAction.Seek -> { setSkip(null); posMs = to.ms; talk { tryRun("seek", to.ms / 1000.0, "absolute+exact") } }
            SkipAction.Next -> { setSkip(null); if (next != null) { save(finished = true); openEpisode(next) } }
            null -> Unit
        }
    }

    private fun setSkip(b: SkipLabel?) { if (b != skipShown) { skipShown = b; talk { set("user-data/ninonime/lewati", PlayerNotes.skip(b)) } } }

    /** Pesan kecil di atas video; pesan aplikasi biasa tertutup permukaannya. */
    internal fun tell(text: String) = talk { run("script-message", "pesan", text) }
    /** Tombol "Lanjutkan di HP" hanya ada bila ada HP yang terhubung; "tunggu" = sedang menunggu diambil. */
    internal fun pushPhone() { val v: Any = if (guest != null || Link.known.isEmpty()) false else if (Link.handing) "tunggu" else "ada"; talk { set("user-data/ninonime/hp", v) } }
    private fun pushWindow() { val f = WindowControl.full; val p = WindowControl.pinned; val s = panel; talk { set("user-data/ninonime/penuh", f); set("user-data/ninonime/disematkan", p); set("user-data/ninonime/panel", s) } }

    /** Daftar episode untuk tombol berikutnya dan menu di dalam video. */
    internal fun pushEpisodes() {
        val a = model?.anime ?: return; val l = episodes ?: return; val now = episode; val g = guest?.let { it.episodes?.let(PlayerNotes::episodes) ?: emptyMap() }
        talk { set("user-data/ninonime/episode", g ?: PlayerNotes.episodes(a, l, now)) }
    }

    private fun pushChoices() {
        val all = groups; val g = group; val q = quality
        talk { set("user-data/ninonime/server", PlayerNotes.servers(all, g)); set("user-data/ninonime/resolusi", PlayerNotes.qualities(g, q)); set("user-data/ninonime/sumber", PlayerNotes.source(g, q)) }
    }

    /** Berganti keadaan sambil memberi tahu jendela melayang, yang tidak bisa menampilkan halaman tunggu milik aplikasi. */
    private fun stage(p: Phase) { phase = p; pushStage() }
    private fun pushStage() { if (floating) { val t = PlayerNotes.waiting(model?.anime?.title.orEmpty(), phase); talk { set("user-data/ninonime/tunggu", t) } } }

    private fun save(finished: Boolean = false) {
        val a = model?.anime ?: return
        if (guest != null || durMs <= 0 || episode <= 0 || !finished && phase !is Phase.Playing) return
        savedAt = posMs
        WatchHistory.record(a, episode, if (finished) durMs else posMs, durMs, finished)
    }

    // ---------------------------------------------------------------- kendali dari HP

    /** Video dari HP: tontonan yang dikenal dibuka seperti biasa di sini, selebihnya diputar apa adanya. Mengembalikan [castId]. */
    fun receive(p: LinkPayload, full: Boolean): Long {
        val w = p.watch; val s = PlayerRemote.stream(p)
        val busy = open
        prefs().edit().putFloat("player_speed", p.speed).putBoolean("player_sub_off", p.subOff).apply()
        if (w != null) open(DetailModel.of(PlayerRemote.anime(w)).also { it.load() }, w.episode, p.startMs, s)
        else Guest(p).let { g -> open(DetailModel(Anime(id = 0, title = p.title)), 1, p.startMs, s, g) }
        PlayerRemote.reveal(full && !busy, floating)
        return castId
    }

    fun guestEpisodes(e: LinkEpisodes) { val g = guest ?: return; check(e.castId == castId) { "videonya sudah berganti" }; g.episodes = e; pushEpisodes() }

    /** Keadaan untuk HP, lihat GET /v1/status di pc/PROTOKOL.md. */
    fun report(handoff: Boolean, state: String? = null): JsonObject {
        val a = model?.anime ?: return last ?: buildJsonObject { put("state", "idle"); put("cast_id", 0) }
        val p = phase
        return buildJsonObject {
            put("state", state ?: PlayerRemote.state(p, paused, buffering, after?.isActive == true)); put("cast_id", castId); put("title", a.title)
            put("pos_ms", if (posMs > 0) posMs else here()); put("dur_ms", durMs); put("volume", volume); put("speed", speed); put("muted", muted)
            put("fullscreen", WindowControl.full); put("locked", locked); put("pinned", if (floating) floatPinned else WindowControl.pinned); put("floating", floating); put("app", "desktop")
            with(PlayerRemote) { putTracks(tracks, !subOff) }
            if (p is Phase.Failed) put("error", p.why)
            guest?.let { put("ask", it.ask) } ?: PlayerRemote.watch(a, episode, episodes?.all?.size ?: 0, group, quality)?.let { put("watch", it.json()) }
            if (handoff) put("handoff", true)
        }
    }

    private var locked = false
    private var floatPinned = true

    /** Perintah dari HP. Yang tidak bisa dikerjakan ditolak dengan alasannya. */
    fun remote(action: String, value: Double) {
        if (action == "stop") { close(); return }
        check(open) { "tidak ada video" }
        val yes = value > 0
        when (action) {
            "pause", "resume" -> { paused = action == "pause"; if (phase is Phase.Finished) { if (!paused) replay() } else talk { set("pause", action == "pause") } }
            "seek" -> { val to = value.toLong().coerceIn(0, maxOf(0, durMs)); if (phase is Phase.Finished) { posMs = to; play(server.coerceAtLeast(0), to) } else { posMs = to; talk { tryRun("seek", to / 1000.0, "absolute+exact") } } }
            "volume" -> { volume = value.toInt().coerceIn(0, 100); talk { set("volume", volume) } }
            "mute" -> talk { set("mute", yes) }
            "speed" -> { val s = value.toFloat().coerceIn(.25f, 4f); speed = s; prefs().edit().putFloat("player_speed", s).apply(); talk { set("speed", s) } }
            "sub" -> { subOff = !yes; talk { if (yes) { set("sid", value.toLong()); set("sub-visibility", true) } else set("sub-visibility", false) } }
            "audio" -> talk { set("aid", value.toLong()) }
            "fullscreen" -> { if (floating && yes) toggleFloat(); if (WindowControl.full != yes) toggleFull() }
            "pin" -> if (floating) { floatPinned = yes; talk { run("script-message", "semat", if (yes) "ya" else "tidak") } } else { WindowControl.pinned = yes; pushWindow() }
            "lock" -> { check(floating || !yes) { "Kunci hanya untuk mini player" }; locked = yes; talk { run("script-message", "kunci", if (yes) "ya" else "tidak") } }
            "float" -> if (floating != yes) toggleFloat()
            "next" -> nextEpisode?.let(::openEpisode)
            "episode" -> value.toInt().takeIf { it in episodes?.all.orEmpty() }?.let(::openEpisode)
            else -> error("perintah tidak dikenal")
        }
    }

    private const val ANSWER_MS = 20_000L
}
