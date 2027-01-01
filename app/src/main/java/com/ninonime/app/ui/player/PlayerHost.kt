package com.ninonime.app.ui.player

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.OptIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.C
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.TrackSelectionOverride
import androidx.media3.common.TrackSelectionParameters
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.HttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.analytics.AnalyticsListener
import androidx.media3.exoplayer.source.LoadEventInfo
import androidx.media3.exoplayer.source.MediaLoadData
import com.ninonime.app.BuildConfig
import com.ninonime.app.data.Anime
import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.EpCode
import com.ninonime.app.data.EpInfo
import com.ninonime.app.data.SeasonLogic
import com.ninonime.app.data.AniSkipClient
import com.ninonime.app.data.MatureMode
import com.ninonime.app.data.SkipAction
import com.ninonime.app.data.SkipPlan
import com.ninonime.app.data.SkipRules
import com.ninonime.app.data.SkipState
import com.ninonime.app.data.Supa
import com.ninonime.app.data.WatchEntry
import com.ninonime.app.data.WatchHistory
import com.ninonime.app.data.cast.CastSession
import com.ninonime.app.data.cast.CastState
import com.ninonime.app.data.download.LocalFolders
import com.ninonime.app.data.download.LocalVideo
import com.ninonime.app.ui.common.NnToast
import com.ninonime.app.data.source.EpisodeMerge
import com.ninonime.app.data.source.SourceHttp
import com.ninonime.app.data.source.SourceRegistry
import com.ninonime.app.data.source.VideoStream
import com.ninonime.app.data.source.VideoSubtitle
import com.ninonime.app.data.source.VideoVariant
import com.ninonime.app.data.source.drama.DramaPriority
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/** Satu pilihan resolusi stream adaptif (HLS): [height] = kelas resolusi ([VideoRes.of]), 0 = Otomatis. */
data class QualityOpt(val label: String, val height: Int, val group: Int, val track: Int)

/**
 * Keadaan & kendali pemutar (satu untuk seluruh aplikasi). Pemutar digambar di atas semua layar oleh [PlayerOverlay]:
 * [Mode.FULL] = halaman pemutar, [Mode.MINI] = jendela kecil melayang selagi menjelajah, [fullscreen] = layar penuh miring,
 * [inPip] = Picture-in-Picture. Stream langsung diputar ExoPlayer (OkHttp ber-DoH + header sumber); stream embed di WebView.
 */
object PlayerHost {
    /** Tag Logcat untuk galat HTTP pemutar (video/subtitle). */
    private const val TAG = "NinoPlayer"

    enum class Mode { HIDDEN, FULL, MINI }

    var mode by mutableStateOf(Mode.HIDDEN); private set
    var fullscreen by mutableStateOf(false)
    /** Kunci layar penuh: semua sentuhan & tombol Kembali diabaikan sampai gembok dibuka. */
    var locked by mutableStateOf(false)
    /** Kendali pemutar sedang tampil; di layar penuh bilah status ikut muncul/hilang bersamanya. */
    var controlsShown by mutableStateOf(true)
    /** Rangkaian ketuk ganda yang sedang berjalan (lihat [SkipFlow]); di sini supaya subtitle ikut menyesuaikan tempatnya. */
    var skipRun by mutableStateOf(SkipRun())
    /** Senyap (hanya pemutar ini; volume sistem tidak berubah). Berlaku untuk ExoPlayer; stream embed memakai kendali web sendiri. */
    var muted by mutableStateOf(false); private set
    fun mute(v: Boolean) { muted = v; exo?.volume = if (v) 0f else 1f }
    var inPip by mutableStateOf(false)
    /** Mini-player disembunyikan ke samping (-1 kiri, 1 kanan, 0 tidak): hanya gagangnya yang terlihat; video tetap berjalan. */
    var docked by mutableIntStateOf(0)

    var anime by mutableStateOf<Anime?>(null); private set
    var episode by mutableIntStateOf(0); private set
    /** Jumlah episode yang sudah tayang (untuk daftar episode & lanjut otomatis). */
    var total by mutableIntStateOf(0); private set
    var epInfos by mutableStateOf<Map<Int, EpInfo>>(emptyMap()); private set

    /**
     * Kode episode yang bisa dipilih di pemutar, terurut naik. Anime/Donghua/18+: 1..[total]. DRAMA: kode season dari [epInfos]
     * (mis. 1001..1010, 2001..2008); bila daftar belum ada, hanya episode yang sedang diputar.
     */
    val codes: List<Int> get() = if (anime?.category == ContentCategory.DRAMA) epInfos.keys.sorted().ifEmpty { listOfNotNull(episode.takeIf { it > 0 }) } else (1..total).toList()
    /** Teks tombol episode berikutnya: "Ep 6" (Anime/Donghua) atau "S2 · E1" (DRAMA bersesi). */
    val nextLabel: String get() = nextCode?.let { c -> if (anime?.category == ContentCategory.DRAMA) EpCode.short(ContentCategory.DRAMA, c) else EpisodeMerge.label(epInfos[c]?.noText.orEmpty(), "Ep $c") }.orEmpty()
    /** Kode episode berikutnya, null bila sudah terakhir. */
    val nextCode: Int? get() = if (anime?.category == ContentCategory.DRAMA) SeasonLogic.nextAfter(codes, episode) else (episode + 1).takeIf { it <= total }

    /**
     * Mode Folder Lokal: daftar video satu folder + indeks yang diputar (-1 = bukan mode lokal). Di mode ini [anime] hanyalah
     * judul sintetis (nama file); tidak ada riwayat Supabase, komentar, like, unduhan, server/resolusi online, maupun nn_watch_tick.
     */
    var localList by mutableStateOf<List<LocalVideo>>(emptyList()); private set
    var localIdx by mutableIntStateOf(-1); private set
    val isLocal get() = localIdx >= 0
    private const val LOCAL_ID = -7_000_001

    var streams by mutableStateOf<List<VideoStream>>(emptyList()); private set
    var current by mutableIntStateOf(-1); private set
    val stream: VideoStream? get() = streams.getOrNull(current)

    var loading by mutableStateOf(false); private set
    var error by mutableStateOf<String?>(null); private set
    /** Dibuka lewat [openFirst] dan episodenya belum diketahui: [episode] masih 0 dan daftar episodenya kosong. */
    var picking by mutableStateOf(false); private set
    /** Episode yang diminta selama [picking]; 0 = yang terakhir ditonton atau paling awal. */
    private var pickAt = 0
    /** Pengganti tulisan "Episode N" selama [picking]; null = episodenya sudah diketahui. */
    val pickText: String? get() = if (!picking) null else if (error == null) "Memuat episode…" else "Episode belum bisa dimuat"
    /** Keterangan singkat di bawah spinner (mis. "Menyiapkan stream…"); null = tanpa keterangan. */
    var statusText by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    /** Memuat daftar server / stream / audio (ada keterangan status): spinner penuh + tombol tengah pemutar disembunyikan. */
    val busyBlocking: Boolean get() = (loading || embedLoading || statusText != null) && error == null
    /**
     * Halaman embed (WebView) sedang dimuat / menunggu sniff HLS: WebView masih hitam, jadi overlay menampilkan spinner + teks status.
     * Mati saat halaman siap (embed biasa), stream HLS tertangkap & diserahkan ke ExoPlayer, server gagal/berganti, atau lewat batas tunggu.
     */
    var embedLoading by mutableStateOf(false); private set
    private var embedLoadJob: Job? = null
    private fun endEmbedLoading() { embedLoading = false; embedLoadJob?.cancel(); embedLoadJob = null }
    var buffering by mutableStateOf(false); private set
    var posMs by mutableLongStateOf(0L); private set
    /** Posisi yang sudah tersangga (pre-download) di depan posisi putar, ms; untuk bilah buffer putih di seekbar. */
    var bufMs by mutableLongStateOf(0L); private set
    /** Tombol lewati intro dan ending episode ini (aturannya di [SkipState]). */
    private var skips by mutableStateOf(SkipState())
    private var skipKey: Pair<Int, Int>? = null
    private var skipJob: Job? = null
    var durMs by mutableLongStateOf(0L); private set
    var qualities by mutableStateOf<List<QualityOpt>>(emptyList()); private set
    var quality by mutableIntStateOf(0); private set      // resolusi yang dikunci; 0 = Otomatis
    /**
     * Resolusi video yang benar-benar diputar menurut ExoPlayer ([VideoRes.of], 0 = belum terbaca). Label dari sumber bisa menyesatkan
     * (playcdn menamai playlist "480.m3u8" padahal isinya 1080p), jadi teks kualitas memakai angka ini selama resolusi
     * belum dikunci manual.
     */
    var detectedHeight by mutableIntStateOf(0); private set

    /** Teks resolusi untuk subjudul dan tombol Resolusi: varian terpilih → tinggi terdeteksi → label stream. */
    fun qualityText(): String {
        val s = stream ?: return "Auto"
        if (s.isEmbed) return "Web"
        variant?.quality?.takeIf { it.isNotBlank() }?.let { return it }
        if (quality > 0) qualities.firstOrNull { it.height == quality }?.let { return it.label }
        if (detectedHeight > 0) return "${detectedHeight}p"
        return s.quality.ifBlank { "Auto" }
    }

    /**
     * Varian resolusi stream yang sedang diputar (mis. MP4 360p–1080p milik satu server). Kosong = satu resolusi atau HLS
     * adaptif (pilihan resolusi lewat [qualities]). [variantIndex] = indeks varian yang sedang dimuat, -1 bila tak ada varian.
     */
    val variants: List<VideoVariant> get() = stream?.variants.orEmpty()
    var variantIndex by mutableIntStateOf(-1); private set
    val variant: VideoVariant? get() = variants.getOrNull(variantIndex)

    /**
     * Trek subtitle tanam (softsub MKV / x265 / HLS) yang dilaporkan ExoPlayer lewat onTracksChanged. Kosong = tidak ada trek
     * (mis. MP4 hardsub) → tombol CC disembunyikan. [subtitle] = indeks trek aktif di [subtitleTracks]; -1 = subtitle nonaktif.
     */
    var subtitleTracks by mutableStateOf<List<SubOpt>>(emptyList()); private set
    var subtitle by mutableIntStateOf(-1); private set
    /** Pilihan bawaan sudah dipasang untuk media yang sedang diputar (agar onTracksChanged berikutnya tidak menimpa pilihan pengguna). */
    private var subAuto = false
    /** Pengguna pernah mematikan subtitle lewat tombol CC → tetap mati di episode berikutnya sampai ia memilih trek lagi. */
    private var subOff = false
    /** Label trek yang harus dipasang lagi setelah media dimuat ulang (ganti resolusi / pilih trek yang belum terdaftar). */
    private var pendingSubLabel: String? = null

    /**
     * Pilihan audio: trek audio tanam ExoPlayer (multi-audio MKV/HLS) + varian audio dari sumber ([VideoStream.audios], entri pertama =
     * audio bawaan stream). Kurang dari dua pilihan = daftar kosong → tombol Audio disembunyikan. [selectedAudioId] = [AudioOpt.id] aktif.
     */
    var audioOptions by mutableStateOf<List<AudioOpt>>(emptyList()); private set
    var selectedAudioId by mutableStateOf(""); private set
    /** Pilihan terakhir pengguna (id), dan indeks varian sumber yang sedang dimuat (0 = bawaan). */
    private var audioPref = ""
    private var audioExt = 0
    private var audioJob: Job? = null
    /** Keadaan sebelum pindah audio sumber; dipakai mengembalikan pilihan lama bila media baru gagal dimuat (dihapus saat READY). */
    private class AudioRevert(val stream: VideoStream, val variantIndex: Int, val quality: Int, val ext: Int, val id: String, val label: String, val pos: Long, val playWhenReady: Boolean)
    private var audioRevert: AudioRevert? = null

    var speed by mutableFloatStateOf(1f); private set
    var autoNext by mutableStateOf(true); private set

    // ---- Timer tidur: menit ([sleepLeftMs] > 0) atau akhir episode. Bertahan saat ganti episode, hilang saat pemutar ditutup.
    /** Sisa waktu timer menit, diperbarui tiap detik; 0 = timer menit tidak aktif. */
    var sleepLeftMs by mutableLongStateOf(0L); private set
    var sleepAtEnd by mutableStateOf(false); private set
    /** Timer sudah berbunyi dan pengguna belum memutar lagi: jangan memutar otomatis, layar boleh mati. */
    var sleepHold by mutableStateOf(false); private set
    private var sleepEndAt = 0L
    private var sleepJob: Job? = null

    fun setSleepMinutes(min: Int) {
        clearSleep()
        sleepHold = false
        sleepEndAt = android.os.SystemClock.elapsedRealtime() + min * 60_000L
        sleepLeftMs = min * 60_000L
        sleepJob = scope.launch {
            while (isActive) {
                val left = SleepLogic.remaining(sleepEndAt, android.os.SystemClock.elapsedRealtime())
                sleepLeftMs = left
                if (left <= 0) break
                delay(minOf(1_000L, left))
            }
            if (isActive) fireSleep()
        }
    }
    fun setSleepEndOfEpisode() { clearSleep(); sleepHold = false; sleepAtEnd = true }
    fun clearSleep() { sleepJob?.cancel(); sleepJob = null; sleepLeftMs = 0; sleepAtEnd = false }
    private fun fireSleep() {
        sleepJob = null; sleepLeftMs = 0
        if (mode == Mode.HIDDEN) return
        holdSpeedEnd(); scrubAbort()
        // halaman web punya pemutar sendiri dan stream yang masih dimuat akan jalan begitu siap: satu-satunya cara pasti berhenti = tutup
        if (loading || isEmbed) close() else { sleepHold = true; if (casting) { CastHost.send("pause"); playing = false } else exo?.pause(); saveProgress() }
        com.ninonime.app.ui.common.NnToast.show("Timer tidur: pemutaran dihentikan")
    }

    // ---- Cast ke PC: ExoPlayer diam, sedangkan posisi & kendali di bawah ini diteruskan ke [CastHost]
    var casting by mutableStateOf(false); private set
    /** Server yang sudah ditolak PC pada video ini (di HP server itu belum tentu mati, jadi tidak masuk [failed]). */
    private val castTried = HashSet<Int>()
    /** Subtitle terpisah yang aktif di HP saat cast dimulai. */
    private var castSubUrl: String? = null
    /** Video di PC sudah selesai; putar/geser = kirim ulang. */
    private var castDone = false
    private fun nowPos(): Long = if (casting) posMs else exo?.currentPosition ?: 0L

    /** Alasan video ini tidak bisa di-cast, null = bisa. */
    fun castBlock(url: String? = variant?.url ?: stream?.url): String? = when {
        loading || stream == null -> "Tunggu video siap dulu."
        isEmbed -> "Server WEB belum bisa di-cast. Pilih server lain."
        isLocal || url?.startsWith("http", true) != true -> "Video di HP belum bisa di-cast."
        com.ninonime.app.data.source.drama.StreamSessions.has(url) -> "Server ini belum bisa di-cast. Pilih server lain."
        else -> null
    }

    /** NinoNime Desktop bisa mencari servernya sendiri, jadi server WEB dan bertoken pun boleh dipindahkan ke sana. */
    private val castNative: Boolean get() = !loading && stream != null && !isLocal && anime?.category != ContentCategory.MATURE
    /** Alasan video ini tidak bisa dipindahkan ke PC itu; null = bisa. */
    internal fun castWhy(desktop: Boolean): String? = if (castAlt() >= 0 || desktop && castNative) null else castBlock()

    private fun castable(i: Int): Boolean = streams.getOrNull(i)?.let {
        i !in failed && !it.isEmbed && it.url.startsWith("http", true) && !com.ninonime.app.data.source.drama.StreamSessions.has(it.url)
    } == true
    /** Server lain yang bisa di-cast saat server sekarang tidak bisa (WEB / bertoken); -1 = tidak ada, atau servernya memang tidak perlu diganti. */
    internal fun castAlt(): Int = if (loading || stream == null || isLocal || castBlock() == null) -1 else streams.indices.firstOrNull(::castable) ?: -1

    /** Pindahkan video yang sedang diputar ke PC yang sudah terhubung. */
    internal fun castStart(): Boolean {
        val s = stream ?: return false
        if (CastHost.pc?.desktop == true && castNative && castBlock() != null) {
            val pos = nowPos().takeIf { it > 0 } ?: posMs
            posMs = pos; saveProgress(); endEmbedLoading(); castTake()
            castLoad("", emptyMap(), isHls = false, keep = pos)
            return casting
        }
        castAlt().takeIf { it >= 0 }?.let { i ->
            com.ninonime.app.ui.common.NnToast.show("Server ini tidak bisa di-cast. Memakai ${serverDisplayName(streams[i].serverName)}.")
            val pos = nowPos().takeIf { it > 0 } ?: posMs
            posMs = pos; saveProgress(); endEmbedLoading(); castTake()
            playInternal(i, resume = false, saveServerPref = false)
            return casting
        }
        castBlock()?.let { com.ninonime.app.ui.common.NnToast.show(it); return false }
        val v = variant
        val pos = nowPos().takeIf { it > 0 } ?: posMs
        posMs = pos
        saveProgress()
        castTake()
        loadMedia(v?.url ?: s.url, v?.headers?.ifEmpty { s.headers } ?: s.headers, v?.isHls ?: s.isHls, s.subtitles, pos, playWhenReady = true)
        return casting
    }

    /** Pemutar HP dilepas; mulai sekarang layar ini menjadi remote. */
    private fun castTake() {
        holdSpeedEnd(); scrubAbort(); timeoutJob?.cancel()
        castSubUrl = activeSideSubtitle()?.url
        casting = true; sleepHold = false; castTried.clear()
        exo?.stop(); exo?.clearMediaItems()
        resetSubtitles(); qualities = emptyList()
        fullscreen = false; controlsShown = true
        Pip.update()
    }

    /** Header yang dikirim = header yang dipakai ExoPlayer untuk URL yang sama (lihat MediaHttp), supaya server tidak membalas 403 ke PC. */
    private fun castLoad(url: String, headers: Map<String, String>, isHls: Boolean, keep: Long) {
        val a = anime ?: return
        timeoutJob?.cancel()
        castDone = false; error = null; playing = false; buffering = false; posMs = keep
        statusText = "Mengirim ke PC…"
        val subs = stream?.subtitles.orEmpty()
        val pick = subs.indexOfFirst { it.url == castSubUrl }.takeIf { it >= 0 }
            ?: if (subs.isEmpty()) -1 else SubtitleLogic.pickDefault(subs.mapIndexed { i, x -> SubOpt(x.label, -1, i, x.language) })
        CastHost.play(com.ninonime.app.data.cast.CastPayload.build(
            // judul 18+ tidak ditampilkan di layar PC
            title = if (a.category == ContentCategory.MATURE) "NinoNime" else "${a.title} · ${com.ninonime.app.data.EpCode.label(a.category, episode)}",
            url = url, headers = headers, defaultUa = SourceHttp.UA, startMs = keep, speed = speed,
            subtitles = subs.mapIndexed { i, x -> com.ninonime.app.data.cast.CastSubtitle(x.url, x.label, x.language, i == pick) }, subOff = subOff,
            hls = com.ninonime.app.data.clip.ClipMath.kindOf(url, isHls) == com.ninonime.app.data.clip.ClipMath.Kind.HLS,
            watch = castSession(a).takeIf { it.title.isNotEmpty() }?.let { c ->
                com.ninonime.app.data.cast.CastWatch(c.animeId, c.title, c.cover, c.category, c.sourceId, c.sourceKey, c.episode, c.total, if (url.isEmpty()) "" else serverDisplayName(c.server), if (url.isEmpty()) "" else c.quality)
            },
        ), castSession(a))
    }

    private fun castSession(a: Anime): CastSession {
        val open = a.category != ContentCategory.MATURE      // judul 18+ tidak ditulis di luar penyimpanan 18+
        return CastSession(
            "", 0, "", a.id, if (open) a.title else "", if (open) a.cover else "", a.category.name, a.sourceId, if (open) a.sourceKey else "",
            episode, total, stream?.serverName.orEmpty(), (variant?.quality ?: stream?.quality).orEmpty(),
        )
    }

    /** Episode yang terbuka di HP masih diputar di PC: jadi remote tanpa mengirim ulang. */
    internal fun castAdopt(c: CastSession, s: CastState): Boolean {
        if (anime?.id != c.animeId || episode != c.episode || castBlock() != null) return false
        castTake()
        castFrom(s)
        return true
    }

    private fun castFrom(s: CastState) {
        castDone = false; error = null; playing = false; buffering = false
        statusText = "Menyambung ke PC…"
        posMs = s.posMs; bufMs = s.posMs; if (s.durMs > 0) durMs = s.durMs
    }

    private fun castEntry(c: CastSession, s: CastState): WatchEntry? {
        val cat = ContentCategory.entries.firstOrNull { it.name == c.category } ?: return null
        if (c.title.isEmpty() || cat == ContentCategory.MATURE) return null
        return WatchEntry(c.animeId, c.title, c.cover, cat, c.sourceId, c.episode, s.posMs, s.durMs, System.currentTimeMillis(), c.sourceKey)
    }

    internal fun castCanResume(c: CastSession): Boolean =
        mode == Mode.HIDDEN && anime == null && !casting && !com.ninonime.app.data.AppMode.read && c.title.isNotEmpty() &&
            c.category != ContentCategory.MATURE.name && (c.category != ContentCategory.DRAMA.name || !com.ninonime.app.data.source.drama.DramaConfig.teaser)

    /** Aplikasi dibuka lagi dan videonya masih diputar di PC: pemutar kecil kembali sebagai remote. */
    internal fun castResume(c: CastSession, s: CastState): Boolean = castShow(c, s, Mode.MINI)

    /** PC pindah episode atau judul: layar remote ikut berganti tanpa mengubah ukurannya. */
    internal fun castFollow(c: CastSession, s: CastState): Boolean {
        if (!casting) return false
        saveProgress()
        return castShow(c, s, if (mode == Mode.HIDDEN) Mode.MINI else mode)
    }

    private fun castShow(c: CastSession, s: CastState, show: Mode): Boolean {
        val full = fullscreen; val dock = docked
        val a = castEntry(c, s)?.anime ?: return false
        ThemeAudio.stop()
        localList = emptyList(); localIdx = -1
        val same = anime?.id == a.id
        anime = a; episode = c.episode; total = maxOf(c.total, if (a.category == ContentCategory.DRAMA) 0 else c.episode); if (!same) epInfos = emptyMap()
        clearMedia()
        castTried.clear(); castSubUrl = null; sleepHold = false; loading = false
        resetSkip()
        casting = true; docked = if (show == Mode.MINI) 0 else dock; fullscreen = full && show != Mode.MINI; controlsShown = true; mode = show
        castFrom(s)
        Pip.update()
        resumeMs = s.posMs
        startTicker()
        if (a.category == ContentCategory.DRAMA) loadDramaEpisodes(a)
        // daftar server dicari diam-diam: dibutuhkan untuk ganti server dan melanjutkan di HP; PC tetap memutar yang sekarang
        cancelLoad()
        loadJob = scope.launch {
            val r = runCatching { SourceRegistry.streams(a, c.episode, null) }
            if (r.exceptionOrNull() is kotlinx.coroutines.CancellationException || !isActive) return@launch
            val list = r.getOrNull().orEmpty()
            val same = { i: Int -> list[i].serverName == c.server && !list[i].isEmbed }
            val i = list.indices.firstOrNull { same(it) && (list[it].quality == c.quality || list[it].variants.any { v -> v.quality == c.quality }) }
                ?: list.indices.firstOrNull(same) ?: list.indices.firstOrNull { !list[it].isEmbed } ?: return@launch
            if (!casting || anime?.id != a.id || episode != c.episode || streams.isNotEmpty()) return@launch
            streams = list; current = i
            variantIndex = list[i].variants.indexOfFirst { it.quality == c.quality }.takeIf { it >= 0 } ?: startVariant(list[i])
        }
        return true
    }

    /** Videonya sudah selesai / ditutup di PC selagi aplikasi mati: posisi terakhir di PC masuk riwayat. */
    internal fun castLeft(c: CastSession, s: CastState) {
        val e = castEntry(c, s) ?: return
        if (s.durMs <= 0 || s.state != "ended" && s.state != "closed") return
        WatchHistory.ensure()
        val old = WatchHistory.entries.firstOrNull { it.animeId == c.animeId }
        if (old != null && (old.episode != c.episode || old.posMs >= s.posMs)) return      // sudah ditonton lebih jauh / pindah episode
        WatchHistory.record(e.anime, c.episode, s.posMs, s.durMs, finished = s.state == "ended")
    }

    /** Keadaan terbaru dari PC. [quiet] = baru saja ada perintah dari HP: posisi & putar/jeda di layar dipertahankan dulu. */
    internal fun castState(s: CastState, quiet: Boolean) {
        if (!casting) return
        when (s.state) {
            "playing", "paused", "buffering" -> {
                castDone = false; statusText = null; error = null
                if (s.durMs > 0) durMs = s.durMs
                if (!quiet) { if (seekPreview == null) posMs = s.posMs; playing = s.state != "paused" }
                bufMs = posMs; buffering = s.state == "buffering"
                commitServerPref(); loadSkipTimes()
            }
            "ended" -> if (!castDone) {
                castDone = true; statusText = null; buffering = false
                if (durMs > 0) posMs = durMs
                // NinoNime Desktop melanjutkan episodenya sendiri
                if (CastHost.native) { saveProgress(finished = true); playing = false } else onEnded()
            }
            "error" -> castFailed(s.error.ifBlank { "Video gagal diputar di PC." })
            "closed", "idle" -> { if (s.posMs > 0) posMs = s.posMs; com.ninonime.app.ui.common.NnToast.show("Pemutaran di PC dihentikan."); castEnd(play = false, stopPc = false) }
        }
    }

    /** Server ditolak PC: coba server Direct lain; habis → lanjut di HP. */
    private fun castFailed(msg: String) {
        CastHost.hold()
        pendingPref = null
        castTried += current
        val next = byPriority().firstOrNull { it !in castTried && it !in failed && !streams[it].isEmbed && !com.ninonime.app.data.source.drama.StreamSessions.has(streams[it].url) }
        if (next != null && !sleepHold) {
            com.ninonime.app.ui.common.NnToast.show("$msg Mencoba server lain…")
            playInternal(next, resume = false, saveServerPref = false)
        } else { com.ninonime.app.ui.common.NnToast.show("$msg Kembali ke HP."); castEnd(play = false) }
    }

    /** Selesai cast: video dimuat lagi di HP dari posisi terakhir di PC. */
    fun castEnd(play: Boolean, stopPc: Boolean = true, keep: Boolean = false) {
        if (!casting) return
        saveProgress()
        val pos = if (castDone) 0L else posMs
        CastHost.pauseAuto()
        castOff(stopPc, keep)
        val s = stream ?: run {
            // baru disambung lagi dan daftar servernya belum ada; saat [loading] episode berikutnya memang sedang dicari
            val a = anime
            if (!loading && a != null) { if (play) reopen(a) else close() }
            return
        }
        if (loading || s.isEmbed) return      // episode berikutnya sedang dicari: ia akan diputar di HP
        val v = variant
        error = null
        startTimeout(current)
        loadMedia(v?.url ?: s.url, v?.headers?.ifEmpty { s.headers } ?: s.headers, v?.isHls ?: s.isHls, subsForLoad(), pos, play)
    }
    private fun castOff(stopPc: Boolean, keep: Boolean = false) {
        casting = false; castDone = false; castSubUrl = null; castTried.clear()
        statusText = null; playing = false; buffering = false
        CastHost.release(stopPc, keep)
        Pip.update()
    }

    // ---- Lapor rusak
    val canReport: Boolean get() = !loading && !picking && ReportLogic.canReport(anime?.category, isLocal, stream?.serverName)
    /** Kirim laporan untuk episode & server yang sedang diputar. Hasilnya disampaikan lewat toast. */
    fun report(reason: String) {
        val a = anime ?: return
        if (!canReport) return
        val n = episode
        val server = ReportLogic.serverName(stream?.serverName, stream?.isEmbed == true)
        scope.launch {
            com.ninonime.app.ui.common.NnToast.show(com.ninonime.app.data.PlayerReport.send(a, n, server, reason))
        }
    }

    // ---- Tampilan subtitle & hemat data (disimpan di HP)
    var subStyle by mutableStateOf(SubStyle()); private set
    fun chooseSubStyle(v: SubStyle) { subStyle = v; Supa.prefs().edit().putString("player_sub_style", v.encode()).apply() }

    var dataSaver by mutableStateOf(false); private set
    /** Hemat data menyala DAN jaringan sekarang data seluler / berbayar (WiFi tidak terpengaruh). */
    private fun saverActive(): Boolean {
        if (!dataSaver || isLocal || casting) return false      // cast: yang mengunduh video adalah PC
        val cm = app.getSystemService(Context.CONNECTIVITY_SERVICE) as? android.net.ConnectivityManager ?: return false
        val wifi = cm.getNetworkCapabilities(cm.activeNetwork)?.hasTransport(android.net.NetworkCapabilities.TRANSPORT_WIFI) == true
        return !wifi && cm.isActiveNetworkMetered
    }
    /** Pilihan server otomatis: bila resolusi terpisah per stream, ambil yang pas dengan batas hemat data. */
    private fun saverPick(i: Int): Int = if (!saverActive()) i else DataSaver.sibling(
        streams.map { it.serverName }, streams.map { it.isEmbed }, streams.map { it.quality }, i,
    ) { it !in failed && it !in tried }

    /** Pengganti "resolusi tertinggi" saat ganti server: dengan hemat data, yang paling pas dengan batas. */
    internal fun preferredIndex(group: List<Int>): Int {
        if (!saverActive()) return group.first()
        val p = DataSaver.pick(group.map { DataSaver.heightOf(streams[it].quality) })
        return if (p >= 0) group[p] else group.first()
    }

    fun chooseDataSaver(on: Boolean) {
        dataSaver = on
        Supa.prefs().edit().putBoolean("player_data_saver", on).apply()
        val e = exo ?: return
        if (isEmbed || isLocal || casting || mode == Mode.HIDDEN) return
        // resolusi adaptif (Otomatis) langsung mengikuti; kunci manual dibiarkan
        if (quality == 0) e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().cap(auto = true).build()
        if (!saverActive() || loading) return
        if (variants.isNotEmpty()) {
            val v = DataSaver.pick(variants.map { it.height })
            if (v >= 0 && v != variantIndex && variants[v].height < (variant?.height ?: 0)) playVariant(v, manual = false)
        } else {
            val j = saverPick(current)
            if (j != current && DataSaver.heightOf(streams[j].quality) < DataSaver.heightOf(stream?.quality.orEmpty())) playInternal(j, resume = false, saveServerPref = false)
        }
    }

    /** Tekan-tahan 2x aktif. Kecepatan pilihan pengguna tetap di [speed]; selesai tahan = kembali ke nilai itu (tidak disimpan ke pref). */
    var holdBoost by mutableStateOf(false); private set
    fun holdSpeedStart(): Boolean {
        val e = exo ?: return false
        if (isEmbed || casting || durMs <= 0 || holdBoost) return false
        holdBoost = true; e.setPlaybackSpeed(SeekGesture.HOLD_SPEED); return true
    }

    /**
     * Geser-waktu langsung: selama jari menggeser, video dijeda sementara dan frame pratinjau diambil dengan seek CLOSEST_SYNC (keyframe terdekat,
     * cepat) paling sering sekali per [SeekGesture.SCRUB_INTERVAL_MS]. Seek akhir dilakukan saat jari dilepas. [seekPreview] = posisi tujuan (null bila tidak menggeser).
     */
    var seekPreview by mutableStateOf<Long?>(null); private set
    private var scrubWasPlaying = false
    private var scrubSeekAt = 0L
    private var scrubSeekMs = -1L
    @OptIn(UnstableApi::class)
    fun scrubStart(): Boolean {
        val e = exo ?: return false
        if (isEmbed || durMs <= 0 || seekPreview != null) return false
        if (casting) { seekPreview = posMs; return true }      // di PC hanya seek akhir yang dikirim
        scrubWasPlaying = e.playWhenReady
        e.pause(); e.setSeekParameters(androidx.media3.exoplayer.SeekParameters.CLOSEST_SYNC)
        scrubSeekAt = 0L; scrubSeekMs = -1L
        seekPreview = posMs
        return true
    }
    fun scrubTo(ms: Long) {
        if (seekPreview == null) return
        seekPreview = ms
        if (casting) return
        val now = android.os.SystemClock.uptimeMillis()
        if (SeekGesture.shouldScrubSeek(now, scrubSeekAt, ms, scrubSeekMs)) { exo?.seekTo(ms); scrubSeekAt = now; scrubSeekMs = ms }
    }
    /** Selesai menggeser: seek akhir bila [commit] (jari dilepas, bukan dibatalkan), parameter seek dipulihkan, lanjut putar bila sebelumnya memutar. */
    @OptIn(UnstableApi::class)
    fun scrubEnd(commit: Boolean) {
        val t = seekPreview ?: return
        seekPreview = null
        if (casting) { if (commit) seekTo(t); return }
        val e = exo ?: return
        e.setSeekParameters(androidx.media3.exoplayer.SeekParameters.DEFAULT)
        if (commit) { e.seekTo(t); posMs = t }
        if (scrubWasPlaying) e.play()
    }
    /** Episode/server berganti atau pemutar ditutup di tengah geseran: pulihkan parameter seek tanpa melanjutkan putar. */
    @OptIn(UnstableApi::class)
    private fun scrubAbort() {
        if (seekPreview == null) return
        seekPreview = null
        exo?.setSeekParameters(androidx.media3.exoplayer.SeekParameters.DEFAULT)
    }
    fun holdSpeedEnd() { if (!holdBoost) return; holdBoost = false; exo?.setPlaybackSpeed(speed) }

    /** Tampilan layar penuh milik halaman embed (WebChromeClient.onShowCustomView); null = tidak ada. */
    var webCustom by mutableStateOf<android.view.View?>(null)
    var webCustomHide: (() -> Unit)? = null

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var loadJob: Job? = null
    private var firstJob: Job? = null
    private fun cancelLoad() { loadJob?.cancel(); firstJob?.cancel(); picking = false }
    private var tickJob: Job? = null
    private var tried = HashSet<Int>()
    /** Indeks server (di [streams]) yang gagal / tak merespons / 404 pada episode ini: disembunyikan dari lembar Server dan dilewati failover. */
    var failed by mutableStateOf<Set<Int>>(emptySet()); private set
    /** Pasangan WEB dari stream Direct yang sedang menyala: disembunyikan dari lembar Server, tetap ada di [streams] sebagai cadangan. */
    var hiddenWeb by mutableStateOf<Set<Int>>(emptySet()); private set
    private var timeoutJob: Job? = null
    /** Server yang sedang ditunggu [timeoutJob]. */
    private var wait: ServerWait? = null
    private var probeJob: Job? = null
    /** Pencarian server susulan (Drama: NinoNime HD) di latar belakang; tidak menunda tampilnya server utama. */
    private var extraJob: Job? = null
    private val sniffDisabledEmbeds = HashSet<String>()
    private val sniffFailedUrls = HashSet<String>()
    private var sniffFallbackIdx = -1
    /** Berapa kali stream hasil sniff sudah dicoba pada episode ini (batas anti-loop ExoPlayer ↔ WebView). */
    private var promoteTries = 0
    private var resumeMs = 0L
    private var exo: ExoPlayer? = null
    private lateinit var app: Context

    val isEmbed get() = stream?.isEmbed == true

    // ---- Clip: stream Direct (MP4) atau HLS (termasuk master Pentos bertoken) dan file offline; bukan WEB/DASH, tidak untuk 18+
    var clipSrc by mutableStateOf<com.ninonime.app.data.clip.ClipSource?>(null); private set
    var clipStartMs by mutableLongStateOf(0L); private set
    var clipEndMs by mutableLongStateOf(0L); private set
    val canClip: Boolean get() {
        if (isLocal || casting) return false
        val s = stream ?: return false
        val v = variant
        val kind = com.ninonime.app.data.clip.ClipMath.kindOf(v?.url ?: s.url, v?.isHls ?: s.isHls)
        return anime?.category != ContentCategory.MATURE && !s.isEmbed && durMs > 0 && kind != com.ninonime.app.data.clip.ClipMath.Kind.DASH
    }
    /**
     * Pause, lalu buka Editor Clip mulai TEPAT di menit saat tombol ditekan (`currentPosition`), panjang awal 15 dtk.
     * Mendekati akhir video: awal digeser mundur supaya klip tidak melewati durasi. Media yang dipakai = varian yang sedang
     * diputar (URL, header, penanda HLS), sehingga jaringannya sama dengan pemutar (header, cookie per host, token sesi).
     */
    fun openClip() {
        val a = anime ?: return
        val s = stream ?: return
        if (!canClip) return
        val e = exo
        val p = (e?.currentPosition ?: posMs).coerceIn(0, durMs)
        e?.pause()
        holdVideoForClip(true)      // lepas decoder video pemutar utama: Editor Clip butuh decoder keras sendiri (chipset MediaTek terbatas)
        val len = 15_000L.coerceAtMost(durMs)
        var st = p
        val en = (st + len).coerceAtMost(durMs)
        if (en - st < len) st = (en - len).coerceAtLeast(0)
        clipStartMs = st; clipEndMs = en
        val v = variant
        clipSrc = com.ninonime.app.data.clip.ClipSource(
            v?.url ?: s.url, v?.headers?.ifEmpty { s.headers } ?: s.headers, a.title, episode, durMs, a.category.name,
            isHls = v?.isHls ?: s.isHls,
            subtitle = activeSideSubtitle()?.let { com.ninonime.app.data.clip.ClipSubtitle(it.label, it.url) },
        )
        Pip.update()      // selama editor Clip terbuka PiP otomatis dimatikan
    }
    fun closeClip() { clipSrc = null; holdVideoForClip(false); Pip.update() }

    /** Matikan/hidupkan trek video pemutar utama (decoder dilepas selama Editor Clip terbuka). Suara/posisi/pilihan kualitas tetap. */
    @OptIn(UnstableApi::class)
    private fun holdVideoForClip(hold: Boolean) {
        val e = exo ?: return
        runCatching {
            e.trackSelectionParameters = e.trackSelectionParameters.buildUpon()
                .setTrackTypeDisabled(androidx.media3.common.C.TRACK_TYPE_VIDEO, hold).build()
            if (!hold) { e.seekTo(e.currentPosition); e.pause() }      // bangunkan decoder & gambar di posisi terakhir; tetap jeda
        }
    }
    fun player(): ExoPlayer? = exo

    /** Dibaca saat aplikasi dibuka dan saat pengaturan dari akun datang. Kecepatan dan subtitle video yang sedang diputar tidak diubah di tengah jalan. */
    fun reloadPrefs() {
        val p = Supa.prefs()
        if (exo == null && !casting) { speed = p.getFloat("player_speed", 1f); subOff = p.getBoolean("player_sub_off", false) }
        autoNext = p.getBoolean("player_autonext", true)
        subStyle = SubStyle.decode(p.getString("player_sub_style", null))
        dataSaver = p.getBoolean("player_data_saver", false)
    }

    fun init(ctx: Context) {
        if (::app.isInitialized) return
        app = ctx.applicationContext
        reloadPrefs()
        WatchExp.start(app)
        CastHost.init(app)
    }

    /**
     * Perangkat kelas bawah/menengah (chip MediaTek, atau RAM rendah): resolusi otomatis dibatasi 1080p supaya tidak memilih 2160p
     * sejak awal (frame drop). Pilihan manual di sheet Resolusi tetap boleh sampai resolusi tertinggi.
     */
    private val lowTier: Boolean by lazy {
        val hw = Build.HARDWARE.orEmpty().lowercase()
        val soc = if (Build.VERSION.SDK_INT >= 31) Build.SOC_MANUFACTURER.orEmpty().lowercase() else ""
        val low = (app.getSystemService(Context.ACTIVITY_SERVICE) as? android.app.ActivityManager)?.isLowRamDevice == true
        hw.startsWith("mt") || hw.contains("mediatek") || soc.contains("mediatek") || low
    }
    /** Batas resolusi trek adaptif: [auto] = mode Otomatis (dibatasi di perangkat lowTier); false = pilihan manual, tanpa batas. */
    private fun TrackSelectionParameters.Builder.cap(auto: Boolean, saver: Boolean = auto): TrackSelectionParameters.Builder = when {
        saver && saverActive() -> setMaxVideoSize(Int.MAX_VALUE, DataSaver.CAP_HEIGHT)
        auto && lowTier -> setMaxVideoSize(1920, 1080)
        else -> setMaxVideoSize(Int.MAX_VALUE, Int.MAX_VALUE)
    }
    /**
     * Varian awal: varian yang URL-nya SAMA dengan URL stream (default pilihan sumber, mis. Abyss 720p), selain itu tertinggi
     * (perangkat lowTier: tertinggi yang ≤1080p). Daftar varian tetap terurut dari resolusi tertinggi untuk lembar Resolusi.
     */
    private fun startVariant(s: VideoStream): Int {
        val vs = s.variants
        if (vs.isEmpty()) return -1
        if (saverActive()) DataSaver.pick(vs.map { it.height }).takeIf { it >= 0 }?.let { return it }
        vs.indexOfFirst { it.url == s.url }.takeIf { it >= 0 }?.let { return it }
        return if (!lowTier) 0 else vs.indexOfFirst { it.height <= 1080 }.takeIf { it >= 0 } ?: 0
    }

    @OptIn(UnstableApi::class)
    private fun engine(): ExoPlayer = exo ?: ExoPlayer.Builder(
        app,
        // decoder hardware gagal (profil/ukuran tak didukung, umum di chip MediaTek) → otomatis coba decoder lain/perangkat lunak, bukan layar hitam
        DefaultRenderersFactory(app).setEnableDecoderFallback(true),
    ).setLoadControl(
        // pre-download di depan posisi putar 30–60 dtk (tampak sebagai bilah buffer putih); mulai tetap cepat (1,5 dtk),
        // batas ukuran bawaan DefaultLoadControl tetap berlaku sehingga RAM 3–6 GB tidak membengkak
        DefaultLoadControl.Builder().setBufferDurationsMs(30_000, 60_000, 1_500, 3_000).build(),
    ).build().also { e ->
        val screen = androidx.media3.common.util.Util.getCurrentDisplayModeSize(app)
        val (long, short) = VideoRes.autoViewport(screen.x, screen.y)
        e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().setViewportSize(long, short, true).cap(auto = true).build()
        e.addListener(object : Player.Listener {
            override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying; Pip.update() }
            override fun onPlaybackStateChanged(state: Int) {
                buffering = state == Player.STATE_BUFFERING
                if (state == Player.STATE_READY) {
                    durMs = e.duration.coerceAtLeast(0); error = null; statusText = null; timeoutJob?.cancel(); hidePairedWeb(); commitServerPref(); loadSkipTimes()
                    qualities = readQualities(e)      // manifest adaptif bisa baru lengkap setelah READY
                    detectedHeight = selectedVideoHeight(e)
                    syncSubtitles(e)                  // berkas subtitle sideload bisa baru terdaftar setelah READY
                    audioRevert = null; syncAudio(e)  // media (termasuk audio pilihan) berhasil dimuat
                }
                if (state == Player.STATE_ENDED) onEnded()
            }
            override fun onVideoSizeChanged(videoSize: androidx.media3.common.VideoSize) {
                VideoRes.of(videoSize.width, videoSize.height).takeIf { it > 0 }?.let { detectedHeight = it }
            }
            override fun onPlayerError(err: PlaybackException) { logPlayerError(err); statusText = null; failover(if (isLocal) "File ini gagal diputar (${err.errorCodeName})." else "Server ini gagal diputar (${err.errorCodeName}).") }
            // isi videonya sudah terbaca walau belum READY (mis. lompat ke posisi lanjut sedang buffering): bukan "tidak merespons"
            override fun onTimelineChanged(timeline: androidx.media3.common.Timeline, reason: Int) {
                val w = wait ?: return
                w.timeline(timeline.isEmpty, !timeline.isEmpty && timeline.getWindow(0, androidx.media3.common.Timeline.Window()).isPlaceholder)
                if (w.ready && stream?.isEmbed == false) timeoutJob?.cancel()
            }
            override fun onTracksChanged(tracks: androidx.media3.common.Tracks) { qualities = readQualities(e); detectedHeight = selectedVideoHeight(e); syncSubtitles(e); syncAudio(e) }
        })
        // Semua galat muat (video ATAU subtitle sideload) yang berupa status HTTP tercatat di Logcat: langsung ketahuan URL mana
        // (MP4 vs subtitle) dan kodenya (403/404), termasuk subtitle yang dianggap akhir stream sehingga tak memunculkan onPlayerError.
        e.addAnalyticsListener(object : AnalyticsListener {
            override fun onLoadError(
                eventTime: AnalyticsListener.EventTime,
                loadEventInfo: LoadEventInfo,
                mediaLoadData: MediaLoadData,
                error: IOException,
                canceled: Boolean,
            ) {
                val http = error as? HttpDataSource.InvalidResponseCodeException ?: return
                Log.w(TAG, "HTTP ${http.responseCode} ${http.responseMessage} → ${loadEventInfo.uri} (track=${mediaLoadData.trackType}) server=${stream?.serverName}")
            }
        })
        e.setPlaybackSpeed(speed)
        e.volume = if (muted) 0f else 1f
        exo = e
    }

    /**
     * Catat galat pemutar ke Logcat: kode ([PlaybackException.errorCodeName]) dan seluruh rantai penyebab — status HTTP + URL
     * untuk galat jaringan, atau kelas exception (mis. IllegalStateException Media3) beserta stack trace-nya.
     */
    private fun logPlayerError(err: PlaybackException) {
        if (!BuildConfig.DEV) return      // rilis: tidak memenuhi logcat dengan URL bertoken & stack trace
        Log.w(TAG, "PlayerError ${err.errorCodeName}: ${err.message} server=${stream?.serverName}", err)
        var c: Throwable? = err.cause
        var depth = 0
        while (c != null && depth < 6) {
            val what = if (c is HttpDataSource.InvalidResponseCodeException) "HTTP ${c.responseCode} ${c.responseMessage} → ${c.dataSpec.uri}"
            else "${c.javaClass.name}: ${c.message}"
            Log.w(TAG, "cause[$depth] $what", c)
            c = c.cause
            depth++
        }
    }

    // ---------------------------------------------------------------- buka / tutup
    /**
     * Putar episode [n] judul [a]. [total] = jumlah episode tayang, [eps] = daftar episode dari sumber (kunci stream).
     * Dipanggil dari Info (tombol Tonton / daftar episode) dan dari pemutar sendiri (episode lain, lanjut otomatis).
     */
    fun open(a: Anime, n: Int, total: Int = this.total, eps: Map<Int, EpInfo> = if (anime?.id == a.id) epInfos else emptyMap()) {
        if (a.category == ContentCategory.MATURE && !MatureMode.show) return
        if (a.category == ContentCategory.DRAMA && com.ninonime.app.data.source.drama.DramaConfig.teaser) return     // Drama masih "Coming Soon"
        ThemeAudio.stop()                           // lagu OP/ED dari tab Soundtrack berhenti saat episode dibuka
        // episode ini sedang diputar di PC: cukup tampilkan remotenya, jangan dikirim ulang
        if (casting && !castDone && CastHost.attached && anime?.id == a.id && episode == n) {
            if (eps.isNotEmpty()) epInfos = eps
            this.total = maxOf(this.total, total); docked = 0; mode = Mode.FULL
            return
        }
        if (casting && CastHost.native && CastHost.attached && anime?.id == a.id) {
            if (eps.isNotEmpty()) epInfos = eps
            saveProgress(); mode = Mode.FULL; docked = 0; statusText = "Membuka episode di PC…"; castDone = false
            CastHost.openEpisode(n)
            return
        }
        saveProgress()
        localList = emptyList(); localIdx = -1      // keluar dari mode Folder Lokal
        // DRAMA: n adalah kode season (mis. 2005), bukan jumlah → total = banyak episode di daftar
        anime = a; episode = n; this.total = if (a.category == ContentCategory.DRAMA) maxOf(total, eps.size) else maxOf(total, n); epInfos = eps
        mode = Mode.FULL; docked = 0
        // DRAMA dibuka dari Riwayat/"Terakhir Ditonton" tanpa daftar episode: muat diam-diam agar tombol berikutnya & daftar season bekerja
        if (a.category == ContentCategory.DRAMA && eps.isEmpty()) loadDramaEpisodes(a)
        clearMedia()
        sleepHold = false
        if (casting) CastHost.hold()      // video lama masih jalan di PC sampai server episode ini siap
        castTried.clear(); castSubUrl = null
        holdSpeedEnd(); scrubAbort()
        posMs = 0; bufMs = 0; durMs = 0; resetSkip()
        // posisi lanjut diambil SEBELUM dicatat ulang (catatan baru tidak boleh menghapus panjang episode yang tersimpan) dan SEBELUM
        // coroutine di bawah dijalankan: dispatcher-nya Main.immediate, sehingga sumber yang langsung menjawab memanggil play() seketika
        // dan akan memakai resumeMs lama (0) bila diisi belakangan.
        resumeMs = resumeAt(a, n)
        WatchHistory.record(a, n, resumeMs, WatchHistory.entries.firstOrNull { it.animeId == a.id && it.episode == n }?.durMs ?: 0)
        exo?.stop(); exo?.clearMediaItems()
        cancelLoad()
        // episode sudah diunduh: putar file lokal (offline), tanpa permintaan jaringan; tidak mengubah server bawaan
        com.ninonime.app.data.download.Downloads.fileFor(a.id, n)?.let { (f, rec) ->
            loading = false
            // subtitle eksternal yang ikut terunduh dipasang dari berkas lokal; berkas yang sudah dihapus pengguna dilewati
            // (video tetap diputar tanpa subtitle itu)
            val localSubs = rec.subs.filter { s -> s.path.isNotEmpty() && java.io.File(s.path).exists() }
                .map { s -> VideoSubtitle(s.label, android.net.Uri.fromFile(java.io.File(s.path)).toString(), s.language, s.default) }
            streams = listOf(VideoStream("Unduhan", rec.resolution.ifBlank { "Lokal" }, android.net.Uri.fromFile(f).toString(), subtitles = localSubs))
            playInternal(0, resume = true, saveServerPref = false)
            startTicker()
            return
        }
        loading = true
        if (a.category == ContentCategory.DRAMA) statusText = "Menyiapkan stream…"
        loadJob = scope.launch {
            val l = runCatching { SourceRegistry.streams(a, n, eps[n]) }
            // job ini dibatalkan (episode lain / video lokal sudah dibuka): runCatching ikut menangkap pembatalannya, jadi berhenti di sini
            // tanpa menyentuh loading/error milik pemutaran yang baru
            if (l.exceptionOrNull() is kotlinx.coroutines.CancellationException || !isActive) return@launch
            loading = false
            val list = l.getOrNull().orEmpty()
            if (list.isEmpty()) { error = l.exceptionOrNull()?.message ?: "Belum ada server untuk episode ini."; com.ninonime.app.data.ErrorLog.report("source", anime?.sourceId.orEmpty().ifBlank { "?" }, error.orEmpty()); return@launch }
            streams = list
            // Drama: satu halaman embed saja → pengecekan latar (4 detik per host, hanya embed) tak sepadan dengan waktu muat
            if (a.category != ContentCategory.DRAMA && list.size > 1) probe(list)      // pengecekan ringan di latar belakang; tidak menunda pemutaran awal
            val pref = Supa.prefs().getString(serverPrefKey(a.category), null)
            // server pilihan aplikasi tidak menjadi bawaan: episode berikutnya kembali ke server yang diutamakan
            start(saverPick(startServer(list.map { it.serverName }, list.map { it.isEmbed }, a.category, pref, ServerPolicy.rules(a.category, a.genres))), resume = true, choice = false)
            // Drama: server susulan (NinoNime HD dari BlurayUFR) menyusul di latar belakang — daftar server & pemutaran
            // sudah jalan, jadi lamanya pencarian BlurayUFR tidak lagi menunda buka episode.
            if (a.category == ContentCategory.DRAMA) loadExtraServers(a, n, eps[n], list.size)
        }
        startTicker()
    }

    /**
     * Tombol Tonton di banner Beranda: halaman pemutar tampil seketika, lalu daftar episodenya diambil di dalamnya ([picking]) dan episodenya
     * diputar lewat [open]. Yang dipilih = terakhir ditonton, atau yang paling awal ([SeasonLogic.start]), sama dengan tombol di Info.
     * Menutup pemutar atau membuka judul lain membatalkan pengambilannya.
     */
    fun openFirst(a: Anime, at: Int = 0) {
        if (a.category == ContentCategory.MATURE && !MatureMode.show) return
        if (a.category == ContentCategory.DRAMA && com.ninonime.app.data.source.drama.DramaConfig.teaser) return
        // ketukan ganda, atau judul ini masih terbuka di pemutar kecil: tampilkan yang sudah ada, jangan memuat ulang
        if (anime?.id == a.id && mode != Mode.HIDDEN && !isLocal && error == null && (at == 0 || episode == at)) { docked = 0; mode = Mode.FULL; return }
        com.ninonime.app.data.AnimeCache.put(a)
        ThemeAudio.stop()
        saveProgress()
        holdSpeedEnd(); scrubAbort()
        localList = emptyList(); localIdx = -1
        cancelLoad(); clearMedia()
        sleepHold = false
        if (casting) CastHost.hold()
        castTried.clear(); castSubUrl = null
        anime = a; episode = 0; total = 0; epInfos = emptyMap(); picking = true; pickAt = at
        posMs = 0; bufMs = 0; durMs = 0; resumeMs = 0; resetSkip()
        exo?.stop(); exo?.clearMediaItems()
        playing = false; loading = true; statusText = "Memuat episode…"
        mode = Mode.FULL; docked = 0
        firstJob = scope.launch {
            val r = runCatching { SourceRegistry.episodes(a) }
            if (r.exceptionOrNull() is kotlinx.coroutines.CancellationException || !isActive) return@launch
            val eps = r.getOrNull().orEmpty()
            WatchHistory.ensure()
            val n = eps.firstOrNull { it.n == at }?.n ?: SeasonLogic.start(eps.map { it.n }, WatchHistory.entries.firstOrNull { it.animeId == a.id }?.episode)
            if (n == null) {
                loading = false; statusText = null
                error = r.exceptionOrNull()?.let { it.message ?: "Episode belum bisa dimuat." } ?: "Belum ada episode untuk judul ini."
                return@launch
            }
            // pemutar yang sudah dikecilkan selagi menunggu tetap kecil. anime dikosongkan dulu supaya [open] memperlakukannya sebagai judul baru
            // (saat cast, judul yang sama hanya dianggap ganti episode dari video yang masih jalan di PC)
            val was = mode; val side = docked
            anime = null
            open(a, n, eps.size, eps.associateBy { it.n })
            mode = was; docked = side
        }
    }
    /** Buka lagi yang gagal dimuat. */
    private fun reopen(a: Anime) = if (picking) openFirst(a, pickAt) else open(a, episode)

    /** Kosongkan daftar server & semua keadaan milik video sebelumnya. */
    private fun clearMedia() {
        pendingPref = null; wait = null
        streams = emptyList(); current = -1; error = null; tried = HashSet(); failed = emptySet(); hiddenWeb = emptySet(); qualities = emptyList(); quality = 0; detectedHeight = 0; variantIndex = -1; resetSubtitles(); resetAudio(); endEmbedLoading()
        timeoutJob?.cancel(); probeJob?.cancel(); extraJob?.cancel()
        synchronized(this) { sniffDisabledEmbeds.clear(); sniffFailedUrls.clear() }
        sniffFallbackIdx = -1
        promoteTries = 0
        statusText = null
    }

    private fun loadDramaEpisodes(a: Anime) {
        scope.launch {
            val l = runCatching { SourceRegistry.episodes(a) }.getOrNull().orEmpty()
            if (l.isNotEmpty() && anime?.id == a.id) { epInfos = l.associateBy { it.n }; total = maxOf(total, l.size) }
        }
    }

    /**
     * Muat server susulan Drama ([SourceRegistry.extraStreams]) SETELAH server utama tampil, lalu sisipkan ke [streams] di
     * belakang (indeks server lama tidak bergeser) dengan deduplikasi URL. Bila semua server yang ada gagal sebelum ini
     * (`error` terisi), server susulan pertama langsung dicoba. Berjalan di coroutine Main; jaringan tetap suspend, bukan
     * memblokir UI.
     */
    private fun loadExtraServers(a: Anime, n: Int, info: EpInfo?, baseCount: Int) {
        extraJob?.cancel()
        extraJob = scope.launch {
            val r = runCatching { SourceRegistry.extraStreams(a, n, info) }
            if (r.exceptionOrNull() is kotlinx.coroutines.CancellationException || !isActive) return@launch
            var extra = r.getOrNull().orEmpty()
            // daftar pertama sudah punya server langsung yang hidup: server web cadangan Tap2Play tidak ikut masuk
            if (streams.indices.any { !streams[it].isEmbed && it !in failed }) extra = extra.filterNot { DramaPriority.isSpareWeb(it.serverName, it.isEmbed) }
            if (extra.isEmpty() || anime?.id != a.id || episode != n || streams.size < baseCount) return@launch
            val seen = streams.mapTo(HashSet()) { it.url }
            val add = extra.filter { seen.add(it.url) }
            if (add.isEmpty()) return@launch
            val firstNew = streams.size
            streams = streams + add
            // Bila semua server lama gagal (`error` terisi) server susulan pertama dicoba; bila pemutaran belum bergerak sama
            // sekali padahal "NinoNime HD" adalah pilihan tersimpan, server itu yang dipakai. Pemutaran yang sudah berjalan
            // tidak diganggu (tidak melompat/restart hanya karena pencarian latar selesai). Pemulihan otomatis ini TIDAK
            // menyimpan preferensi server — bawaan hanya berubah lewat pilihan eksplisit pengguna.
            val pref = Supa.prefs().getString(serverPrefKey(a.category), null)
            val prefIdx = if (pref == null) -1 else (firstNew until streams.size).firstOrNull { streams[it].serverName == pref } ?: -1
            if (error != null || (prefIdx >= 0 && !playing && posMs == 0L)) {
                error = null; tried = HashSet()
                val pick = saverPick(if (prefIdx >= 0) prefIdx else firstNew)
                // timer tidur sudah berbunyi: halaman web memutar sendiri, jangan dibuka
                if (sleepHold && streams[pick].isEmbed) error = "Pemutaran dihentikan timer tidur." else playInternal(pick, resume = true, saveServerPref = false)
            }
        }
    }

    /**
     * Putar video lokal ke-[idx] dari [list] (satu folder, sudah terurut alami) lewat ExoPlayer & overlay yang sama dengan episode online.
     * URI = content URI SAF; DefaultMediaSourceFactory membukanya lewat ContentResolver. Posisi lanjut disimpan lokal per URI.
     */
    fun openLocal(list: List<LocalVideo>, idx: Int) {
        val v = list.getOrNull(idx) ?: return
        saveProgress()
        sleepHold = false
        localList = list; localIdx = idx
        anime = Anime(id = LOCAL_ID, title = v.title, category = ContentCategory.ANIME, sourceId = "local")
        episode = idx + 1; total = list.size; epInfos = emptyMap()
        mode = Mode.FULL; docked = 0
        streams = emptyList(); current = -1; error = null; tried = HashSet(); failed = emptySet(); hiddenWeb = emptySet(); qualities = emptyList(); quality = 0; detectedHeight = 0; variantIndex = -1; resetSubtitles(); resetAudio(); endEmbedLoading()
        timeoutJob?.cancel(); probeJob?.cancel(); cancelLoad(); extraJob?.cancel()
        synchronized(this) { sniffDisabledEmbeds.clear(); sniffFailedUrls.clear() }
        sniffFallbackIdx = -1
        promoteTries = 0
        statusText = null
        posMs = 0; bufMs = 0; durMs = 0; resetSkip()
        resumeMs = LocalFolders.resumePos(app, v.uri)
        exo?.stop(); exo?.clearMediaItems()
        loading = false
        streams = listOf(VideoStream("Lokal", "File", v.uri))
        playInternal(0, resume = true, saveServerPref = false)
        startTicker()
    }

    /** Posisi lanjut tonton episode ini (0 bila belum pernah / hampir selesai). */
    fun resumeAt(a: Anime, n: Int): Long {
        WatchHistory.ensure()
        val e = WatchHistory.entries.firstOrNull { it.animeId == a.id && it.episode == n } ?: return 0
        // panjang episode bisa belum tercatat (0) bila sesi sebelumnya ditutup sebelum durasi diketahui: tetap lanjut dari posisi tersimpan
        return if (e.posMs > 3_000 && (e.durMs <= 0 || e.posMs < e.durMs * 0.95)) e.posMs else 0
    }

    @Synchronized
    internal fun canSniff(embedUrl: String, m3u8Url: String): Boolean =
        embedUrl.isNotEmpty() && embedUrl !in sniffDisabledEmbeds && m3u8Url !in sniffFailedUrls

    /** Stream ke-[i] dipilih pengguna (lembar Server & Resolusi): servernya menjadi bawaan begitu terbukti jalan. */
    fun play(i: Int, resume: Boolean = false) = start(i, resume, choice = true)

    private fun start(i: Int, resume: Boolean, choice: Boolean) {
        sniffFallbackIdx = -1
        holdSpeedEnd(); scrubAbort()
        sleepHold = false; castTried.clear()
        playInternal(i, resume = resume, saveServerPref = choice)
    }

    @OptIn(UnstableApi::class)
    private fun playInternal(i: Int, resume: Boolean, saveServerPref: Boolean) {
        if (anime == null) return
        val s = streams.getOrNull(i) ?: return
        if (i in failed) failed = failed - i      // dipilih ulang dari lembar: server yang pernah gagal boleh dicoba lagi
        val keep = startPosition(resume, fromWeb = isEmbed && !casting, resumeMs, nowPos())
        current = i; tried.add(i); error = null; statusText = null; qualities = emptyList(); quality = 0; detectedHeight = 0; resetSubtitles(); resetAudio(); endEmbedLoading(); syncAudio(null)
        variantIndex = startVariant(s)      // default = URL stream itu sendiri (mis. Abyss 720p), bukan selalu yang tertinggi
        // server baru jadi bawaan hanya setelah benar-benar siap/berjalan (lihat commitServerPref); server yang langsung gagal tidak lengket
        if (saveServerPref) pendingPref = s.serverName
        // file lokal dan unduhan bisa lambat dibuka (SD Card): tanpa batas waktu server online
        if (!isLocal && !com.ninonime.app.data.clip.ClipMath.isLocal(s.url)) startTimeout(i) else { timeoutJob?.cancel(); wait = null }
        if (s.isEmbed) {
            // NinoNime Desktop membuka judulnya dengan server miliknya sendiri
            if (casting && CastHost.pc?.desktop == true && anime?.category != ContentCategory.MATURE) { castLoad("", emptyMap(), isHls = false, keep = keep); return }
            if (casting) { castOff(stopPc = true); com.ninonime.app.ui.common.NnToast.show("Server WEB tidak bisa di-cast, diputar di HP.") }
            resumeMs = keep      // ExoPlayer dikosongkan: posisinya diingat di sini untuk server berikutnya
            exo?.stop(); exo?.clearMediaItems(); playing = false
            if (anime?.category == ContentCategory.DRAMA) statusText = "Menyiapkan stream…"
            embedLoading = true
            // batas tunggu: halaman yang tak kunjung siap / tak pernah menghasilkan HLS tidak menutupi WebView selamanya
            embedLoadJob = scope.launch { delay(EMBED_LOADING_MAX_MS); embedLoading = false }
            return
        }
        // hemat data: varian yang dipilih bisa berbeda dari URL bawaan stream, jadi URL varian itulah yang harus dimuat
        val v = variant?.takeIf { it.url != s.url && saverActive() }
        if (!casting && CastHost.autoTake()) castTake()      // PC menyala & mode otomatis: langsung ke PC
        loadMedia(v?.url ?: s.url, v?.headers?.ifEmpty { s.headers } ?: s.headers, v?.isHls ?: s.isHls, s.subtitles, keep, playWhenReady = true)
    }

    /**
     * Pindah ke varian resolusi lain dari stream yang sama (mis. 1080p → 720p). Posisi, status putar, dan trek subtitle
     * yang sedang aktif dibawa ke URL varian, lalu pemutar langsung seek ke posisi itu (tanpa mengubah server terpilih).
     */
    fun playVariant(i: Int, manual: Boolean = true) {
        val s = stream ?: return
        val v = s.variants.getOrNull(i) ?: return
        if (isEmbed || isLocal || i == variantIndex) return
        val e = exo ?: return
        variantIndex = i
        quality = v.height
        if (manual) sleepHold = false
        statusText = null
        pendingSubLabel = subtitleTracks.getOrNull(subtitle)?.label
        startTimeout(current)
        loadMedia(v.url, v.headers.ifEmpty { s.headers }, v.isHls, subsForLoad(), nowPos().coerceAtLeast(0), e.playWhenReady, manual = manual)
    }

    /**
     * Subtitle yang dipasang saat media dimuat ulang: hanya trek yang sedang aktif (bila ada) supaya ExoPlayer tidak
     * kehilangan trek di antara daftar sideload yang panjang; kosong = andalkan subtitle tanam di dalam video.
     */
    private fun subsForLoad(): List<VideoSubtitle> {
        val s = stream ?: return emptyList()
        if (s.subtitles.isEmpty()) return emptyList()
        val o = subtitleTracks.getOrNull(subtitle) ?: return s.subtitles
        val chosen = s.subtitles.getOrNull(o.track)?.takeIf { it.label.equals(o.label, true) }
            ?: s.subtitles.firstOrNull { it.label.equals(o.label, true) }
        return if (chosen != null) listOf(chosen) else s.subtitles
    }

    /**
     * Subtitle terpisah (berkas `.vtt`/`.srt` dari sumber) yang SEDANG aktif; null bila CC mati, atau trek aktifnya tanam di dalam
     * video/HLS (tidak punya URL sendiri). Dipakai Clip untuk menampilkan dan membakar subtitle ke hasil ekspor.
     */
    private fun activeSideSubtitle(): VideoSubtitle? {
        val s = stream ?: return null
        if (subtitle < 0 || s.subtitles.isEmpty()) return null
        val o = subtitleTracks.getOrNull(subtitle) ?: return null
        return s.subtitles.getOrNull(o.track)?.takeIf { it.label.equals(o.label, true) }
            ?: s.subtitles.firstOrNull { it.label.equals(o.label, true) }
    }

    /** Pasang satu media ke ExoPlayer (dipakai server baru, varian resolusi lain, dan pemasangan ulang subtitle). */
    @OptIn(UnstableApi::class)
    private fun loadMedia(
        url: String, headers: Map<String, String>, isHls: Boolean, subsIn: List<VideoSubtitle>,
        keep: Long, playWhenReady: Boolean, manual: Boolean = false,
    ) {
        if (casting) {
            val why = castBlock(url)
            if (why == null) { castLoad(url, headers, isHls, keep); return }
            castOff(stopPc = true); com.ninonime.app.ui.common.NnToast.show(why)      // diputar di HP seperti biasa
        }
        // Jaringan media lewat satu jalur bersama (juga dipakai Clip): Cookie hanya ke host yang SAMA dengan URL media ini,
        // Referer/Origin tetap, token CDN Pentos ditempel/diperbarui interceptor sesi. Lihat [com.ninonime.app.data.source.MediaHttp].
        // Subtitle sideload memakai DataSource ber-header yang sama; galat muatnya ditelan menjadi trek kosong oleh
        // TolerantTextDataSource (hanya untuk URL subtitle itu), jadi subtitle 403/404 (mis. cdn.iamcdn.net) tidak menggagalkan video.
        val e = engine()
        // subtitle: buang pilihan trek milik media sebelumnya; bila pengguna pernah mematikan CC, teks tetap nonaktif sejak awal
        e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_VIDEO).cap(auto = true, saver = !manual)
            .clearOverridesOfType(C.TRACK_TYPE_TEXT).clearOverridesOfType(C.TRACK_TYPE_AUDIO).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, subOff).build()
        val w = wait
        e.setMediaSource(com.ninonime.app.data.source.MediaHttp.playerMediaSource(app, url, headers, isHls, subsIn) { w?.answered(android.os.SystemClock.elapsedRealtime()) })
        e.prepare()
        if (keep > 0) e.seekTo(keep)
        e.playWhenReady = playWhenReady && !sleepHold
    }

    /**
     * Beralih otomatis dari [WebEmbed] ke ExoPlayer saat URL `.m3u8` asli tertangkap (harus dipanggil di utas utama).
     * Bila stream hasil sniff gagal diputar ExoPlayer, [failover] kembali sekali ke halaman WebView tanpa memicu sniff ulang.
     */
    fun promoteSniffedStream(
        url: String,
        headers: Map<String, String>,
        fromEmbedUrl: String = stream?.url.orEmpty(),
        labelSuffix: String = "HLS",
        isHls: Boolean = false,
        subtitles: List<com.ninonime.app.data.source.VideoSubtitle> = emptyList(),
    ) {
        if (mode == Mode.HIDDEN || anime == null || !isEmbed) return
        if (promoteTries >= MAX_PROMOTE_TRIES) return
        val originStream = stream ?: return
        if (fromEmbedUrl.isNotEmpty() && originStream.url != fromEmbedUrl) return
        val embedKey = originStream.url
        synchronized(this) {
            if (embedKey in sniffDisabledEmbeds || url in sniffFailedUrls) return
            sniffDisabledEmbeds.add(embedKey)
        }
        promoteTries++
        webCustomHide?.invoke(); webCustom = null
        val baseLabel = originStream.serverName.removeSuffix(" Web").removeSuffix(" (Web)").trim().ifEmpty { "Auto" }
        val direct = VideoStream(
            serverName = "$baseLabel ($labelSuffix)",
            quality = "Otomatis",
            url = url,
            headers = headers,
            isEmbed = false,
            pairUrl = embedKey,
            isHls = isHls,
            subtitles = subtitles,
        )
        val existingIdx = streams.indexOfFirst { !it.isEmbed && it.url == url }
        val targetIdx = if (existingIdx >= 0) existingIdx else {
            streams = streams + direct
            streams.lastIndex
        }
        sniffFallbackIdx = current
        playInternal(targetIdx, resume = true, saveServerPref = false)
    }

    /** Nama server yang menunggu terbukti jalan sebelum disimpan sebagai bawaan. */
    private var pendingPref: String? = null
    private fun commitServerPref() {
        val n = pendingPref ?: return
        pendingPref = null
        Supa.prefs().edit().putString(serverPrefKey(anime?.category), n).apply()
    }

    /** Halaman embed [url] selesai dimuat tanpa galat → server ini sah menjadi bawaan. */
    internal fun embedLoaded(url: String) {
        if (stream?.url == url) {
            timeoutJob?.cancel(); commitServerPref(); statusText = null      // halaman sudah tampil: keterangan tunggu tidak perlu lagi
            // situs Drama: halaman tampil tetapi masih hitam sampai HLS-nya tertangkap → spinner bertahan; embed lain langsung diserahkan ke pemutar webnya
            if (anime?.category != ContentCategory.DRAMA) endEmbedLoading()
        }
    }

    /** Halaman utama embed [url] gagal dibuka (HTTP ≥ 400 / galat jaringan) → pindah ke server berikutnya. */
    internal fun embedFailed(url: String, msg: String) { if (stream?.url == url && isEmbed) failover(msg) }

    private fun pairedWebIdx(i: Int): List<Int> {
        val u = streams.getOrNull(i)?.takeIf { !it.isEmbed }?.pairUrl?.takeIf { it.isNotEmpty() } ?: return emptyList()
        return streams.indices.filter { streams[it].isEmbed && streams[it].url == u }
    }

    /** Indeks WEB yang punya pasangan Direct (ada Direct dengan `pairUrl` = URL-nya). Dipakai [listedServers]. */
    internal fun pairedWebIndices(): Set<Int> {
        val l = streams
        return l.indices.filter { l[it].isEmbed }.filterTo(HashSet()) { w ->
            l.any { !it.isEmbed && it.pairUrl == l[w].url }
        }
    }

    private fun hidePairedWeb() { val l = pairedWebIdx(current); if (l.isNotEmpty()) hiddenWeb = hiddenWeb + l }
    private fun showPairedWeb(i: Int) { val l = pairedWebIdx(i); if (l.isNotEmpty()) hiddenWeb = hiddenWeb - l.toSet() }

    /**
     * Server [i] belum siap dalam batas waktu (ExoPlayer belum READY / halaman embed belum termuat) → dianggap tak merespons,
     * pindah ke berikutnya. Drama memakai batas lebih pendek: stream langsung 6 detik (token sudah sah), halaman embed 8 detik. Server yang
     * sudah membalas diberi waktu lebih panjang ([ServerWait]).
     */
    private fun startTimeout(i: Int) {
        timeoutJob?.cancel()
        val limit = when {
            anime?.category != ContentCategory.DRAMA -> SERVER_TIMEOUT_MS
            streams.getOrNull(i)?.isEmbed == true -> DRAMA_EMBED_TIMEOUT_MS
            else -> DRAMA_DIRECT_TIMEOUT_MS
        }
        val w = ServerWait(android.os.SystemClock.elapsedRealtime(), limit)
        wait = w
        timeoutJob = scope.launch {
            while (true) { val left = w.left(android.os.SystemClock.elapsedRealtime()); if (left <= 0) break; delay(left) }
            if (current != i || anime == null || i in failed) return@launch
            val e = exo
            // bufferedPosition ikut maju ke posisi lanjut walau belum ada yang dimuat, jadi yang dilihat hanya isi yang benar-benar tersangga
            if (e != null && !isEmbed && (e.playbackState == Player.STATE_READY || e.duration > 0 || e.totalBufferedDuration > 0)) return@launch      // sudah menjawab / siap (termasuk dijeda): jangan dibuang
            e?.stop()
            failover("Server ini tidak merespons.")
        }
    }

    private const val SERVER_TIMEOUT_MS = 12_000L
    private const val DRAMA_DIRECT_TIMEOUT_MS = 6_000L
    private const val DRAMA_EMBED_TIMEOUT_MS = 8_000L
    /** Batas paling lama spinner embed (menunggu halaman + sniff HLS). */
    private const val EMBED_LOADING_MAX_MS = 25_000L
    /** Batas menunggu stream audio pilihan dari sumber sebelum dianggap tak tersedia. */
    private const val AUDIO_FETCH_MS = 12_000L
    /** Batas promosi sniff per episode: sesudahnya pemutar menetap di WebView (tidak bolak-balik tanpa henti). */
    private const val MAX_PROMOTE_TRIES = 2

    private enum class Probe { ALIVE, DEAD, NET_FAIL, UNKNOWN }

    /**
     * Cek ringan semua server di latar belakang (±4 detik per host). Hanya yang PASTI mati yang ditandai: HTTP 404/410, atau host tak bisa
     * di-resolve / ditolak — itu pun hanya bila ada host lain yang menjawab (bukan HP yang sedang offline). 401/403/405/429/503 dianggap hidup
     * (proteksi Cloudflare / OkHttp ditolak padahal normal di WebView).
     */
    private fun probe(list: List<VideoStream>) {
        probeJob?.cancel()
        probeJob = scope.launch(Dispatchers.IO) {
            val gate = kotlinx.coroutines.sync.Semaphore(4)
            // hanya halaman embed (WEB): stream Direct bertoken sekali pakai / hasil sniff tidak boleh ditembak & dianggap mati
            val results = list.mapIndexedNotNull { i, st -> if (!st.isEmbed) null else i to st }.map { (i, st) ->
                i to async { gate.acquire(); try { probeOne(st) } finally { gate.release() } }
            }.map { (i, d) -> i to d.await() }
            val networkUp = results.any { it.second == Probe.ALIVE || it.second == Probe.DEAD }
            val dead = results.filter { it.second == Probe.DEAD || (networkUp && it.second == Probe.NET_FAIL) }.map { it.first }
            if (dead.isEmpty()) return@launch
            kotlinx.coroutines.withContext(Dispatchers.Main.immediate) {
                if (anime == null || streams.size < list.size || streams.subList(0, list.size) != list) return@withContext      // stream hasil sniff boleh ditambahkan di belakang
                val wasCurrent = current in dead && current !in failed
                failed = failed + dead
                if (wasCurrent) failover("Server ini tidak tersedia.")
            }
        }
    }

    private fun probeOne(st: VideoStream): Probe {
        val req = runCatching {
            okhttp3.Request.Builder().url(st.url).header("Range", "bytes=0-0").apply { st.headers.forEach { (k, v) -> header(k, v) } }.build()
        }.getOrNull() ?: return Probe.UNKNOWN
        return try {
            SourceHttp.client.newBuilder().callTimeout(4, java.util.concurrent.TimeUnit.SECONDS).build().newCall(req).execute().use { r ->
                if (r.code == 404 || r.code == 410) Probe.DEAD else Probe.ALIVE
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e }
        catch (e: java.net.UnknownHostException) { Probe.NET_FAIL }
        catch (e: java.net.ConnectException) { Probe.NET_FAIL }
        catch (e: Exception) { Probe.UNKNOWN }      // timeout / SSL / lainnya: tidak pasti, jangan dianggap mati
    }

    private fun byPriority(): List<Int> = serverOrder(streams.indices.toList(), streams.map { it.serverName }, streams.map { it.isEmbed }, anime?.category)

    /** Server gagal: coba server berikutnya yang belum dicoba (ExoPlayer dulu, embed terakhir); habis → tampilkan galat. */
    private fun failover(msg: String) {
        if (revertAudio()) return      // audio pilihan gagal dimuat: kembali ke audio sebelumnya, server tidak dianggap mati
        // Alasan tiap perpindahan dicatat ke logcat `NinoBackup` supaya jelas server mana yang gagal dan kenapa.
        com.ninonime.app.data.source.drama.DramaBackupLog.step("pemutar", stream?.serverName.orEmpty(), msg)
        pendingPref = null
        endEmbedLoading()
        timeoutJob?.cancel()
        if (current >= 0) { showPairedWeb(current); failed = failed + current }      // server ini mati: hilang dari pilihan & dilewati; WEB pasangannya muncul lagi
        val curUrl = stream?.url
        if (sniffFallbackIdx >= 0) {
            val fb = sniffFallbackIdx
            sniffFallbackIdx = -1
            if (curUrl != null) synchronized(this) { sniffFailedUrls.add(curUrl) }
            if (fb in streams.indices) {
                // token lama kedaluwarsa: sniffer boleh menangkap URL Direct yang segar, tetapi hanya sampai MAX_PROMOTE_TRIES
                if (promoteTries < MAX_PROMOTE_TRIES) synchronized(this) { sniffDisabledEmbeds.remove(streams[fb].url) }
                playInternal(fb, resume = false, saveServerPref = false); timeoutJob?.cancel(); return      // embed asal sudah pernah termuat: tanpa batas waktu baru
            }
        }
        val next = byPriority().firstOrNull { it !in tried && it !in failed }
        // server cadangan tidak menjadi bawaan, supaya episode berikutnya tetap mulai dari server yang diutamakan
        // perpindahan otomatis tidak menghapus [sleepHold] (timer yang sudah berbunyi tidak boleh membuat video jalan lagi)
        // halaman web memutar sendiri: jangan dibuka selagi timer tidur sudah berbunyi
        if (next != null && !(sleepHold && streams[next].isEmbed)) playInternal(saverPick(next), resume = false, saveServerPref = false) else { statusText = null; error = msg; playing = false; com.ninonime.app.data.ErrorLog.report("player", anime?.sourceId.orEmpty().ifBlank { "?" }, msg) }
    }
    fun retry() { tried = HashSet(); failed = emptySet(); hiddenWeb = emptySet(); sniffFallbackIdx = -1; val a = anime ?: return; if (streams.isEmpty()) reopen(a) else start(current.coerceAtLeast(0), resume = posMs == 0L, choice = false) }

    /** [stopPc] = video di PC ikut dihentikan; bawaannya hanya untuk video yang dikirim dari HP ini. */
    fun close(stopPc: Boolean = CastHost.mine) {
        holdSpeedEnd(); scrubAbort()
        saveProgress()
        // ditutup saat lagu penutup episode terakhir: dianggap tamat juga
        val done = anime?.takeIf { !isLocal && !isEmbed && !casting && !hasNext && durMs > 0 && posMs >= durMs * com.ninonime.app.data.FinishRules.ENDING }?.let { Triple(it, episode, codes) }
        if (casting) castOff(stopPc)
        clearSleep(); sleepHold = false
        cancelLoad(); tickJob?.cancel(); timeoutJob?.cancel(); probeJob?.cancel(); extraJob?.cancel()
        failed = emptySet(); hiddenWeb = emptySet(); if (clipSrc != null) { clipSrc = null; holdVideoForClip(false) }; variantIndex = -1; resetSubtitles(); resetAudio(); endEmbedLoading()
        exo?.stop(); exo?.clearMediaItems()
        webCustomHide?.invoke(); webCustom = null
        synchronized(this) { sniffDisabledEmbeds.clear(); sniffFailedUrls.clear() }
        sniffFallbackIdx = -1
        promoteTries = 0
        localList = emptyList(); localIdx = -1
        mode = Mode.HIDDEN; docked = 0; fullscreen = false; locked = false; anime = null; streams = emptyList(); current = -1; playing = false; error = null; statusText = null
        resetSkip()
        Pip.update()
        done?.let { (a, ep, l) -> com.ninonime.app.data.FinishParty.check(a, ep, l) }
    }
    fun minimize() { if (mode == Mode.FULL) { fullscreen = false; docked = 0; mode = Mode.MINI } }
    fun expand() { if (mode == Mode.MINI) { docked = 0; mode = Mode.FULL } }

    // ---------------------------------------------------------------- kendali
    fun toggle() {
        if (casting) {
            when { castDone -> { posMs = 0; castAgain() }; playing -> pause(); else -> { sleepHold = false; CastHost.send("resume"); playing = true } }
            return
        }
        toggleLocal()
    }
    private fun castAgain() { sleepHold = false; val a = anime ?: return; if (stream == null) reopen(a) else playInternal(current, resume = false, saveServerPref = false) }
    private fun toggleLocal() { val e = exo ?: return; if (e.isPlaying) e.pause() else { sleepHold = false; if (e.playbackState == Player.STATE_ENDED) e.seekTo(0); e.play() } }
    /** Aplikasi akan dipasang ulang: videonya dijeda dan posisinya disimpan. Halaman web dan stream yang masih dimuat tidak bisa dijeda dengan pasti, jadi ditutup. */
    fun holdForUpdate() {
        if (mode == Mode.HIDDEN) return
        if (!casting && (loading || isEmbed)) { close(); return }
        holdSpeedEnd(); scrubAbort(); pause(); saveProgress()
    }
    fun pause() { if (casting) { CastHost.send("pause"); playing = false } else exo?.pause() }
    fun seekBy(ms: Long) { if (casting) { seekTo((posMs + ms).coerceIn(0L, durMs.takeIf { it > 0 } ?: Long.MAX_VALUE)); return }; val e = exo ?: return; e.seekTo((e.currentPosition + ms).coerceIn(0, e.duration.takeIf { it > 0 } ?: Long.MAX_VALUE)); posMs = e.currentPosition }
    fun seekTo(ms: Long) { posMs = ms; if (!casting) exo?.seekTo(ms) else if (castDone) castAgain() else CastHost.send("seek", ms.toDouble()) }
    // ---------------------------------------------------------------- Lewati Intro / Ending
    private fun resetSkip() { skipJob?.cancel(); skipKey = null; skips = SkipState() }

    /** Muat letak intro dan ending di latar, sekali per episode, setelah panjang videonya diketahui. Pemutaran tidak menunggunya. */
    private fun loadSkipTimes() {
        val a = anime ?: return
        if (isLocal || durMs <= 0) return
        val key = a.id to episode
        if (skipKey == key) return
        skipKey = key
        skipJob?.cancel()
        val plan = SkipRules.plan(a.category, a.id)
        skips = SkipState(guess = plan != SkipPlan.NONE)
        if (plan != SkipPlan.LOOKUP) return      // Film & Drama tanpa tombol; Donghua langsung memakai tombol cadangan
        skips = skips.loading(android.os.SystemClock.elapsedRealtime())
        skipJob = scope.launch {
            val l = AniSkipClient.load(a, episode, epInfos[episode]?.noText.orEmpty(), durMs)
            if (skipKey == key) skips = skips.loaded(l)
        }
    }

    /** Tulisan tombol lewati, misalnya "Lewati Intro (70s)" atau "Lewati Intro (+90s)"; kosong = tidak tampil. File lokal dan halaman web tidak punya tombol ini. Kapan tampilnya: [SkipLabel.visible]. */
    val skipLabel: String get() = if (isLocal || isEmbed || error != null) "" else
        skips.button(posMs, durMs, hasNext, android.os.SystemClock.elapsedRealtime())?.takeIf { it.visible(controlsShown, locked = fullscreen && locked) }?.text.orEmpty()
    /** Tombol lewati diklik. Pindah episode tidak bergantung pada Lanjut Otomatis; episode ini dicatat selesai ditonton. */
    fun skipSegment() = when (val to = skips.click(posMs, durMs, hasNext, android.os.SystemClock.elapsedRealtime())) {
        is SkipAction.Seek -> seekTo(to.ms)
        SkipAction.Next -> { saveProgress(finished = true); next() }
        null -> Unit
    }
    fun setSpeedTo(s: Float) { speed = s; if (casting) CastHost.send("speed", s.toDouble()) else exo?.setPlaybackSpeed(s); Supa.prefs().edit().putFloat("player_speed", s).apply() }
    fun setAuto(on: Boolean) { autoNext = on; Supa.prefs().edit().putBoolean("player_autonext", on).apply() }
    val hasNext get() = if (isLocal) localIdx < localList.lastIndex else nextCode != null
    val hasPrev get() = isLocal && localIdx > 0
    /** Episode dipilih di PC: dibuka seperti biasa, tapi pemutar kecil di HP tidak ikut membesar. */
    internal fun castOpen(code: Int) {
        val a = anime ?: return
        if (isLocal || code == episode || code !in codes) return
        val mini = mode == Mode.MINI
        open(a, code)
        if (mini) minimize()
    }
    fun next() { if (isLocal) { if (hasNext) openLocal(localList, localIdx + 1); return }; val a = anime ?: return; nextCode?.let { open(a, it) } }
    fun prev() { if (hasPrev) openLocal(localList, localIdx - 1) }

    /**
     * Kunci resolusi (0 = Otomatis). Grup/trek dicari ulang lewat resolusinya bila indeks lama sudah tidak berlaku setelah
     * `currentTracks` diperbarui (mis. master HLS dimuat ulang atau daftar varian berubah).
     */
    fun setQuality(q: QualityOpt) {
        val e = exo ?: return
        val b = e.trackSelectionParameters.buildUpon()
        b.cap(auto = q.height == 0)      // pilihan manual tidak terkena batas 1080p
        if (q.height == 0) b.clearOverridesOfType(C.TRACK_TYPE_VIDEO)
        else {
            val direct = e.currentTracks.groups.getOrNull(q.group)?.takeIf { it.type == C.TRACK_TYPE_VIDEO && q.track < it.length }
            if (direct != null) b.setOverrideForType(TrackSelectionOverride(direct.mediaTrackGroup, q.track))
            else {
                for (grp in e.currentTracks.groups) {
                    if (grp.type != C.TRACK_TYPE_VIDEO) continue
                    val t = (0 until grp.length).firstOrNull { grp.isTrackSupported(it) && trackRes(grp.getTrackFormat(it)) == q.height } ?: continue
                    b.setOverrideForType(TrackSelectionOverride(grp.mediaTrackGroup, t))
                    break
                }
            }
        }
        e.trackSelectionParameters = b.build()
        quality = q.height
    }

    /** Baca ulang pilihan resolusi dari trek yang sedang tersedia (dipanggil saat lembar Resolusi dibuka). */
    fun refreshQualities() {
        if (isEmbed) return
        val e = exo ?: return
        val q = readQualities(e)
        if (q != qualities) qualities = q
    }

    // ---------------------------------------------------------------- audio
    private fun resetAudio() {
        audioJob?.cancel(); audioJob = null; audioRevert = null
        audioPref = ""; audioExt = 0; audioOptions = emptyList(); selectedAudioId = ""
    }

    /**
     * Susun ulang [audioOptions]/[selectedAudioId] dari trek audio tanam [e] (null = abaikan trek, mis. media baru belum dimuat) dan
     * varian audio sumber pada stream aktif. Dipanggil dari onTracksChanged / READY / saat server dipilih.
     */
    private fun syncAudio(e: ExoPlayer?) {
        val raw = ArrayList<Triple<Int, Int, androidx.media3.common.Format>>()
        var sel: String? = null
        e?.currentTracks?.groups?.forEachIndexed { gi, g ->
            if (g.type != C.TRACK_TYPE_AUDIO) return@forEachIndexed
            for (t in 0 until g.length) {
                if (!g.isTrackSupported(t)) continue
                raw += Triple(gi, t, g.getTrackFormat(t))
                if (g.isTrackSelected(t)) sel = AudioLogic.intId(gi, t)
            }
        }
        val il = SubtitleLogic.uniqueLabels(raw.mapIndexed { i, (_, _, f) -> AudioLogic.label(f.label, f.language, i + 1) })
        val internal = raw.mapIndexed { i, (gi, t, f) -> AudioOpt(AudioLogic.intId(gi, t), il[i], f.language.orEmpty(), group = gi, track = t) }
        val auds = if (isEmbed) emptyList() else stream?.audios.orEmpty()
        val el = SubtitleLogic.uniqueLabels(auds.mapIndexed { i, a -> AudioLogic.label(a.label, a.language, i + 1) })
        val external = auds.mapIndexed { i, a -> AudioOpt(AudioLogic.extId(i), el[i], a.language, ext = i) }
        val opts = AudioLogic.merge(internal, external)
        if (opts != audioOptions) audioOptions = opts
        val id = AudioLogic.resolve(opts, audioPref, sel, audioExt)
        if (id != selectedAudioId) selectedAudioId = id
    }

    /** Pilih audio [o] dari [audioOptions]: trek tanam lewat TrackSelectionOverride, varian sumber dengan memuat stream audio itu. */
    fun selectAudio(o: AudioOpt) {
        val e = exo ?: return
        if (isEmbed || o.id == selectedAudioId) return
        if (o.group >= 0) {
            val g = e.currentTracks.groups.getOrNull(o.group)?.takeIf { it.type == C.TRACK_TYPE_AUDIO && o.track < it.length } ?: return
            e.trackSelectionParameters = e.trackSelectionParameters.buildUpon()
                .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, o.track)).build()
            audioPref = o.id; selectedAudioId = o.id
            return
        }
        selectExternalAudio(o)
    }

    /**
     * Pindah ke varian audio sumber: minta stream khusus audio itu ([VideoAudio.key]), lalu muat dengan posisi, status putar, resolusi
     * dan subtitle aktif yang sama (pola [playVariant]). Gagal (stream tak ada / gagal diputar / terlalu lama) → kembali ke audio sebelumnya.
     */
    private fun selectExternalAudio(o: AudioOpt) {
        val a = anime ?: return
        val s = stream ?: return
        val idx = current
        val target = s.audios.getOrNull(o.ext) ?: return
        if (o.ext == audioExt) return
        val prevLabel = audioOptions.firstOrNull { it.id == selectedAudioId }?.label ?: "audio sebelumnya"
        audioJob?.cancel()
        audioJob = scope.launch {
            statusText = "Memuat audio…"
            val res = withTimeoutOrNull(AUDIO_FETCH_MS) {
                runCatching { SourceRegistry.streams(a, episode, EpInfo(episode, "", "", false, target.key), extras = false) }
            }
            if (!isActive || current != idx || anime?.id != a.id || stream !== s) return@launch      // episode/server berganti selama menunggu
            val ns = res?.getOrNull()?.firstOrNull { !it.isEmbed && it.url.isNotBlank() && it.serverName == s.serverName }
            val e = exo
            if (ns == null || e == null) {
                statusText = null
                NnToast.show("Audio ${o.label} belum tersedia, tetap memakai $prevLabel.")
                return@launch
            }
            val pos = e.currentPosition.coerceAtLeast(0)
            val pwr = e.playWhenReady
            val prevHeight = variant?.height ?: 0
            audioRevert = AudioRevert(s, variantIndex, quality, audioExt, selectedAudioId, prevLabel, pos, pwr)
            // daftar audio & subtitle tetap milik stream lama bila stream baru tak membawanya, supaya lembar Audio/CC tidak berubah isi
            val merged = ns.copy(audios = s.audios, subtitles = ns.subtitles.ifEmpty { s.subtitles })
            streams = streams.toMutableList().also { it[idx] = merged }
            variantIndex = if (merged.variants.isEmpty()) -1 else merged.variants.indexOfFirst { prevHeight > 0 && it.height == prevHeight }.takeIf { it >= 0 } ?: startVariant(merged)
            quality = variant?.height ?: 0
            audioExt = o.ext; audioPref = o.id; selectedAudioId = o.id
            pendingSubLabel = subtitleTracks.getOrNull(subtitle)?.label
            startTimeout(idx)
            val v = variant
            loadMedia(v?.url ?: merged.url, v?.headers?.ifEmpty { merged.headers } ?: merged.headers, v?.isHls ?: merged.isHls, subsForLoad(), pos, pwr)
        }
    }

    /** Media audio pilihan gagal dimuat: pulihkan stream & audio sebelumnya (posisi dibawa) dan beri tahu pengguna. true = sudah ditangani. */
    private fun revertAudio(): Boolean {
        val r = audioRevert ?: return false
        audioRevert = null
        if (exo == null || current !in streams.indices) return false
        streams = streams.toMutableList().also { it[current] = r.stream }
        variantIndex = r.variantIndex; quality = r.quality
        audioExt = r.ext; audioPref = r.id; selectedAudioId = r.id
        error = null; statusText = null
        pendingSubLabel = subtitleTracks.getOrNull(subtitle)?.label
        startTimeout(current)
        val v = variant
        loadMedia(v?.url ?: r.stream.url, v?.headers?.ifEmpty { r.stream.headers } ?: r.stream.headers, v?.isHls ?: r.stream.isHls, subsForLoad(), r.pos, r.playWhenReady)
        NnToast.show("Audio gagal dimuat, kembali ke ${r.label}.")
        return true
    }

    // ---------------------------------------------------------------- subtitle (CC)
    private fun resetSubtitles() { subtitleTracks = emptyList(); subtitle = -1; subAuto = false; pendingSubLabel = null }

    /**
     * Dipanggil dari onTracksChanged / STATE_READY: baca semua trek TEXT yang didukung. Pertama kali ada trek untuk media ini
     * (dan pengguna belum mematikan CC) trek bawaan dipasang: berbahasa Indonesia (id/in/ind) bila ada, jika tidak Inggris.
     * Setelah itu [subtitle] hanya mengikuti trek yang benar-benar terpilih di ExoPlayer, jadi pilihan pengguna tidak ditimpa.
     *
     * Sebagai jaring pengaman, bahasa subtitle yang belum dilaporkan ExoPlayer (mis. berkas sideload belum selesai dibaca)
     * tetap dimasukkan ke daftar dengan [SubOpt.group] = -1 supaya lembar CC selalu lengkap; memilihnya memuat ulang media.
     */
    private fun syncSubtitles(e: ExoPlayer) {
        val raw = ArrayList<Triple<Int, Int, androidx.media3.common.Format>>()
        var selected = -1
        e.currentTracks.groups.forEachIndexed { gi, g ->
            if (g.type != C.TRACK_TYPE_TEXT) return@forEachIndexed
            for (t in 0 until g.length) {
                if (!g.isTrackSupported(t)) continue
                val f = g.getTrackFormat(t)
                // teks siaran CEA-608/708 yang kadang muncul di HLS/TS bukan subtitle anime: jangan memunculkan tombol CC karenanya
                if (f.sampleMimeType == MimeTypes.APPLICATION_CEA608 || f.sampleMimeType == MimeTypes.APPLICATION_CEA708) continue
                raw += Triple(gi, t, f)
                if (g.isTrackSelected(t)) selected = raw.lastIndex
            }
        }
        // manifest HLS kadang melaporkan trek yang sama dua kali (grup/rendisi berbeda): satu saja yang ditampilkan; trek forced diberi tanda
        val baseLabels = raw.mapIndexed { i, (_, _, f) -> SubtitleLogic.label(f.label, f.language, i + 1) }
        val forced = raw.map { (_, _, f) -> (f.selectionFlags and C.SELECTION_FLAG_FORCED) != 0 }
        val keys = raw.indices.map { SubtitleLogic.dedupeKey(raw[it].third.language, baseLabels[it], forced[it]) }
        val keep = SubtitleLogic.firstOfEach(keys)
        if (selected >= 0) selected = keep.indexOfFirst { keys[it] == keys[selected] }
        val labels = SubtitleLogic.uniqueLabels(keep.map { i -> baseLabels[i].let { l -> if (forced[i] && !l.contains("forced", true)) "$l (Paksa)" else l } })
        val list = keep.mapIndexed { k, i -> val (gi, t, f) = raw[i]; SubOpt(labels[k], gi, t, f.language.orEmpty()) }.toMutableList()
        // lengkapi bahasa yang belum dilaporkan ExoPlayer (group -1 = belum ada trek; dipilih → media dimuat ulang)
        val known = list.map { SubtitleLogic.normLang(it.lang) + "|" + it.label.lowercase() }.toHashSet()
        stream?.subtitles.orEmpty().forEachIndexed { idx, sub ->
            val key = SubtitleLogic.normLang(sub.language) + "|" + sub.label.lowercase()
            if (key in known) return@forEachIndexed
            known += key
            list += SubOpt(sub.label, -1, idx, sub.language)
        }
        if (list != subtitleTracks) subtitleTracks = list

        // kembali dari ganti resolusi / subtitle yang belum terdaftar: pasang lagi trek yang sama begitu muncul di ExoPlayer
        pendingSubLabel?.let { want ->
            val idx = list.indexOfFirst { it.group >= 0 && it.label.equals(want, ignoreCase = true) }
            if (idx >= 0) { pendingSubLabel = null; subAuto = true; applySubtitle(e, list[idx]); selected = idx }
            else list.indexOfFirst { it.group < 0 && it.label.equals(want, ignoreCase = true) }.takeIf { it >= 0 }?.let { selected = it }
        }
        if (list.isEmpty()) { subtitle = -1; return }
        if (!subAuto) {
            subAuto = true
            if (!subOff) {
                // hanya trek yang benar-benar ada di ExoPlayer yang bisa dipasang; yang group -1 menunggu muat ulang
                val reported = list.withIndex().filter { it.value.group >= 0 }
                if (reported.isNotEmpty()) {
                    val pick = reported[SubtitleLogic.pickDefault(reported.map { it.value })]
                    applySubtitle(e, pick.value); selected = pick.index
                }
            }
        }
        subtitle = if (subOff) -1 else selected
    }

    private fun applySubtitle(e: ExoPlayer, o: SubOpt) {
        if (o.group < 0) return      // trek belum ada di ExoPlayer: tidak bisa di-override, harus muat ulang media
        val g = e.currentTracks.groups.getOrNull(o.group)?.takeIf { it.type == C.TRACK_TYPE_TEXT } ?: return
        e.trackSelectionParameters = e.trackSelectionParameters.buildUpon()
            .setTrackTypeDisabled(C.TRACK_TYPE_TEXT, false)
            .setOverrideForType(TrackSelectionOverride(g.mediaTrackGroup, o.track)).build()
    }

    /** Pilih trek subtitle [i] dari [subtitleTracks], atau -1 untuk mematikan subtitle. Pilihan "mati" diingat untuk episode berikutnya. */
    fun selectSubtitle(i: Int) {
        val e = exo ?: return
        if (i < 0) {
            subOff = true
            pendingSubLabel = null
            e.trackSelectionParameters = e.trackSelectionParameters.buildUpon().clearOverridesOfType(C.TRACK_TYPE_TEXT).setTrackTypeDisabled(C.TRACK_TYPE_TEXT, true).build()
            subtitle = -1
        } else {
            val o = subtitleTracks.getOrNull(i) ?: return
            subOff = false
            if (o.group < 0) {
                // belum terdaftar di ExoPlayer: muat ulang media dengan trek ini saja (posisi & status putar dibawa)
                val s = stream ?: return
                val v = variant
                val chosen = s.subtitles.getOrNull(o.track)?.takeIf { it.label.equals(o.label, true) }
                    ?: s.subtitles.firstOrNull { it.label.equals(o.label, true) }
                pendingSubLabel = o.label
                subAuto = true
                subtitle = i
                startTimeout(current)
                loadMedia(
                    v?.url ?: s.url, v?.headers?.ifEmpty { s.headers } ?: s.headers, v?.isHls ?: s.isHls,
                    if (chosen != null) listOf(chosen) else s.subtitles, exo?.currentPosition ?: 0L, exo?.playWhenReady ?: true,
                )
                Supa.prefs().edit().putBoolean("player_sub_off", false).apply()
                return
            }
            pendingSubLabel = null
            applySubtitle(e, o)
            subtitle = i
        }
        Supa.prefs().edit().putBoolean("player_sub_off", subOff).apply()
    }

    private fun readQualities(e: ExoPlayer): List<QualityOpt> {
        val found = ArrayList<VideoTrack>()
        e.currentTracks.groups.forEachIndexed { gi, g ->
            if (g.type != C.TRACK_TYPE_VIDEO) return@forEachIndexed
            for (t in 0 until g.length) {
                if (!g.isTrackSupported(t)) continue
                val f = g.getTrackFormat(t)
                found += VideoTrack(gi, t, trackRes(f) ?: continue, f.bitrate)
            }
        }
        if (found.isEmpty()) return emptyList()
        return listOf(QualityOpt("Otomatis", 0, -1, -1)) + VideoRes.choices(found).map { QualityOpt("${it.res}p", it.res, it.group, it.track) }
    }

    /** Resolusi trek video dari ukuran gambarnya, atau petunjuk dari id/label ("…,720p") bila master tidak mencantumkan RESOLUTION. */
    private fun trackRes(f: androidx.media3.common.Format): Int? = VideoRes.of(f.width, f.height).takeIf { it > 0 } ?: heightHint(f.id) ?: heightHint(f.label)

    private fun heightHint(raw: String?): Int? =
        Regex("""(?:^|[^\d])(\d{3,4})\s*[pP](?:$|[^\w])""").find(raw.orEmpty())?.groupValues?.get(1)?.toIntOrNull()

    /** Resolusi trek video yang SEDANG dipilih (0 = belum ada); acuan teks kualitas saat resolusi Otomatis. */
    private fun selectedVideoHeight(e: ExoPlayer): Int {
        e.currentTracks.groups.forEach { g ->
            if (g.type != C.TRACK_TYPE_VIDEO) return@forEach
            for (t in 0 until g.length) {
                if (!g.isTrackSupported(t) || !g.isTrackSelected(t)) continue
                trackRes(g.getTrackFormat(t))?.let { return it }
            }
        }
        return 0
    }

    // ---------------------------------------------------------------- riwayat & lanjut otomatis
    private fun saveProgress(finished: Boolean = false) {
        val a = anime ?: return
        val e = exo
        if (casting) { if (durMs > 0) WatchHistory.record(a, episode, posMs, durMs, finished); return }
        if (isEmbed || e == null || e.duration <= 0) return
        if (isLocal) {      // lokal: hanya posisi lanjut di HP (per URI); selesai = hapus; tanpa riwayat Supabase
            localList.getOrNull(localIdx)?.let { LocalFolders.saveResume(it.uri, if (finished) 0 else e.currentPosition, e.duration) }
            return
        }
        WatchHistory.record(a, episode, e.currentPosition, e.duration, finished)
    }

    private fun startTicker() {
        tickJob?.cancel()
        tickJob = scope.launch {
            var n = 0
            while (isActive) {
                if (!casting) exo?.let { e -> posMs = e.currentPosition.coerceAtLeast(0); bufMs = e.bufferedPosition.coerceAtLeast(0); if (e.duration > 0) durMs = e.duration }
                if (++n % 10 == 0 && playing) saveProgress()      // tiap ±5 detik selagi diputar
                delay(500)
            }
        }
    }

    private fun onEnded() {
        saveProgress(finished = true)
        playing = false
        if (!isLocal && !hasNext) anime?.let { com.ninonime.app.data.FinishParty.check(it, episode, codes) }
        // lanjut otomatis setelah jeda singkat (masih bisa dibatalkan dengan memutar ulang / menutup)
        if (sleepAtEnd) {
            sleepAtEnd = false; sleepHold = true
            com.ninonime.app.ui.common.NnToast.show("Timer tidur: episode selesai")
            return
        }
        if (autoNext && hasNext) scope.launch { delay(1500); if (!sleepHold && (if (casting) castDone else exo?.playbackState == Player.STATE_ENDED) && mode != Mode.HIDDEN) next() }
    }

    /** Aplikasi ke latar tanpa PiP (atau jendela PiP ditutup): jeda & simpan posisi. */
    fun onBackground() { saveProgress(); exo?.pause() }
    fun release() { holdSpeedEnd(); scrubAbort(); saveProgress(); exo?.release(); exo = null }
}
