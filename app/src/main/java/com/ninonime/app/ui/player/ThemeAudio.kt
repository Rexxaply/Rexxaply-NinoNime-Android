package com.ninonime.app.ui.player

import android.content.Context
import android.util.Log
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.audio.TeeAudioProcessor
import androidx.media3.exoplayer.hls.HlsMediaSource
import androidx.media3.exoplayer.source.ProgressiveMediaSource
import com.ninonime.app.data.SpectrumTap
import com.ninonime.app.ui.common.NnToast
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Pemutar audio mini untuk lagu OP/ED di tab Soundtrack. Satu lagu sekali putar, terpisah dari pemutar episode:
 * dihentikan saat episode dibuka ([PlayerHost.open]), saat tab/halaman ditinggalkan, dan dijeda saat aplikasi ke latar belakang.
 * Sumber audio per lagu berurutan (dicari malas saat Play): (1) lagu penuh dari YouTube (InnerTube, [YouTubeAudio]),
 * (2) audio AnimeThemes bila ada, (3) cuplikan 30 dtk resmi dari iTunes. Sumber YouTube diputar dengan User-Agent yang
 * sama dengan klien InnerTube-nya (lewat [com.ninonime.app.data.YouTubeAudio.media]) agar tidak kena 403.
 * Bila jalur langsung ditolak, video yang sama diputar dengan pemutar resmi YouTube yang tampil di kartunya ([embed], [YtFrame]).
 * Bila sumber gagal diputar: sumber yang sama dicoba sekali lagi dengan tautan baru (bila punya [Audio.onFail]), lalu sumber berikutnya. Semua dipanggil dari thread utama.
 */
@androidx.annotation.OptIn(androidx.media3.common.util.UnstableApi::class)
object ThemeAudio {
    private const val TAG = "ThemeAudio"

    /**
     * Hasil resolusi sumber: URL audio + User-Agent opsional (wajib sama dengan klien InnerTube untuk URL YouTube) + [isHls].
     * [id] = penanda rekaman: tautan pengganti dengan id yang sama melanjutkan dari posisi terakhir. [onFail] = tautannya gagal diputar.
     */
    class Audio(val url: String, val userAgent: String? = null, val isHls: Boolean = false, val id: String = "", val embed: Boolean = false, val onFail: (() -> Unit)? = null)

    /** Sumber tidak punya audionya; [message] = kalimat untuk pengguna bila sumber lain juga tidak punya. */
    class NoAudio(message: String) : Exception(message)

    /** Satu calon sumber audio untuk tombol Play: [resolve] dipanggil berurutan; [note] = keterangan bila bukan lagu penuh. */
    class TrackSource(val note: String = "", val resolve: suspend () -> Audio?) { internal var again = true }

    /** Kunci lagu yang sedang dimuat/diputar/dijeda; null = tidak ada. */
    var key by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    /** Menyiapkan sumber (mencari lagu/URL / buffering). */
    var loading by mutableStateOf(false); private set
    /** Keterangan di bawah bilah progres, mis. "Cuplikan 30 dtk"; kosong = lagu penuh. */
    var note by mutableStateOf(""); private set
    /** Id video yang harus ditampilkan kartu lagu dengan pemutar resmi YouTube; null = diputar ExoPlayer. */
    var embed by mutableStateOf<String?>(null); private set

    /** Penyadap spektrum lagu yang sedang diputar (untuk equalizer di kartu); null bila tidak ada pemutar. */
    var tap by mutableStateOf<SpectrumTap?>(null); private set

    init { com.ninonime.app.data.YouTubeAudio.report = { com.ninonime.app.data.ErrorLog.report("player", "lagu", it) } }

    private var appCtx: Context? = null
    private var player: ExoPlayer? = null
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var job: Job? = null
    private val queue = ArrayDeque<TrackSource>()
    /** Sedang mencari tautan (pemutar boleh sudah ada atau belum). */
    private var searching = false
    private var source: TrackSource? = null
    private var audio: Audio? = null
    private var resumeMs = 0L
    private var why = ""

    /** Satu-satunya tempat [playing] dan [loading] diisi: selalu dari keadaan pemutar yang sebenarnya, jadi tombolnya tidak bisa tertinggal. */
    private fun sync() {
        if (embed != null) { playing = ytNow == 1; loading = searching || ytNow != 1 && ytNow != 2; return }
        val p = player
        playing = p?.isPlaying == true
        loading = searching || p != null && p.playWhenReady && p.playbackState == Player.STATE_BUFFERING
    }

    // ---- pemutar resmi YouTube: keadaannya datang dari [YtFrame] ----
    private var yt: YtControl? = null
    private var ytNow = -1            // -1 belum mulai, 1 putar, 2 jeda, 3 buffering
    private var ytAt = 0L
    private var ytTotal = 0L
    private var ytWatch: Job? = null
    private fun mine(c: YtControl) = c.id == embed && (yt == null || yt === c)
    internal fun ytReady(c: YtControl) { if (mine(c)) { yt = c; sync() } }
    internal fun ytState(c: YtControl, s: Int) {
        if (!mine(c)) return
        yt = c
        if (s == 0) { stop(); return }
        if (s == 1) { ytWatch?.cancel(); ytWatch = null }
        ytNow = s; sync()
    }
    internal fun ytTime(c: YtControl, at: Long, total: Long) { if (mine(c)) { ytAt = at; ytTotal = total } }
    /** 100 = dihapus, 101/150 = pemilik melarang diputar di luar YouTube, 153 = ditolak, -1/-2 = tidak bisa dimuat: lanjut ke sumber berikutnya. */
    internal fun ytError(id: String, code: Int) {
        if (id != embed) return
        Log.w(TAG, "pemutar YouTube $id: galat $code")
        com.ninonime.app.data.ErrorLog.report("player", "lagu", "pemutar resmi $id galat $code")
        if (why.isEmpty()) why = "Video lagu ini tidak bisa diputar di aplikasi."
        clearEmbed(); next()
    }
    /** Kartunya hilang dari layar (digulir jauh, tab ditutup). */
    internal fun ytGone(c: YtControl) { if (c.id == embed && (yt == null || yt === c)) stop() }
    private fun clearEmbed() { ytWatch?.cancel(); ytWatch = null; embed = null; yt = null; ytNow = -1; ytAt = 0L; ytTotal = 0L }

    private val listener = object : Player.Listener {
        override fun onEvents(p: Player, events: Player.Events) = sync()
        override fun onPlaybackStateChanged(state: Int) { if (state == Player.STATE_ENDED) stop() }
        override fun onPlayerError(error: PlaybackException) {
            val c = error.cause
            val http = if (c is androidx.media3.datasource.HttpDataSource.InvalidResponseCodeException) " HTTP=${c.responseCode}" else ""
            val a = audio; val s = source
            Log.w(TAG, "gagal diputar: ${error.errorCodeName}$http $note posisi=${positionMs()} ${c?.javaClass?.simpleName}: ${c?.message ?: error.message}")
            why = if (http.isNotEmpty()) "Server menolak audio lagu ini. Coba lagi sebentar lagi." else "Audio lagu terputus. Periksa internet, lalu coba lagi."
            resumeMs = positionMs()
            a?.onFail?.invoke()
            if (a?.onFail != null && s != null && s.again) { s.again = false; queue.addFirst(s) }
            next()
        }
    }

    /**
     * Ketuk tombol di kartu lagu: putar, jeda, atau lanjutkan; lagu lain menggantikan yang sedang berjalan.
     * [sources] = calon sumber berurutan (YouTube → AnimeThemes → cuplikan iTunes); yang pertama menghasilkan URL diputar.
     */
    fun toggle(ctx: Context, k: String, vararg sources: TrackSource) {
        val p = player
        if (key == k) {
            if (searching) { stop(); return }                       // ketuk lagi selagi mencari = batal
            if (embed != null) { val c = yt; if (c == null) stop() else if (ytNow == 1 || ytNow == 3) c.pause() else c.play(); return }
            if (p != null) {
                if (p.isPlaying || p.playWhenReady && p.playbackState == Player.STATE_BUFFERING) p.pause()
                else { if (p.playWhenReady) p.pause(); p.play() }     // tertahan aplikasi lain: minta giliran suara lagi
                return
            }
        }
        stop()
        appCtx = ctx.applicationContext
        key = k
        queue.clear(); queue.addAll(sources)
        next()
    }

    private fun fail() { val m = why.ifEmpty { "Audio lagu ini tidak tersedia." }; Log.w(TAG, "$key: semua sumber habis: $m"); stop(); NnToast.show(m) }

    /** Coba sumber berikutnya dalam antrean (dicari malas); habis → gagal. */
    private fun next() {
        val k = key ?: return
        job?.cancel()
        searching = true; sync()
        job = scope.launch {
            while (true) {
                val src = queue.removeFirstOrNull() ?: run { fail(); return@launch }
                Log.d(TAG, "mencoba sumber '${src.note}' sisa=${queue.size}")
                val found = try { src.resolve() }
                    catch (e: kotlin.coroutines.cancellation.CancellationException) { throw e }
                    catch (e: NoAudio) { Log.d(TAG, "tidak ada: ${e.message}"); if (why.isEmpty()) why = e.message.orEmpty(); null }
                    catch (e: Exception) { Log.d(TAG, "resolve error: ${e.javaClass.simpleName}: ${e.message}"); null }
                if (key != k) return@launch                                  // sudah diganti/dihentikan selagi mencari
                if (found == null || found.url.isEmpty()) continue
                source = src; if (found.embed) show(found, src.note) else start(found, src.note); return@launch
            }
        }
    }

    /** Serahkan ke pemutar resmi YouTube di kartu lagu; tidak juga mulai dalam 15 detik → sumber berikutnya. */
    private fun show(a: Audio, label: String) {
        player?.let { it.removeListener(listener); it.release() }; player = null; tap = null
        clearEmbed(); audio = a; note = label; resumeMs = 0L; searching = false; embed = a.id
        ytWatch = scope.launch { kotlinx.coroutines.delay(15_000); if (embed == a.id && ytNow != 1 && ytNow != 2) ytError(a.id, -2) }
        sync()
    }

    private fun start(a: Audio, label: String) {
        val ctx = appCtx ?: return
        val exo = player ?: run {
            val t = SpectrumTap()
            // jalur audio disadap (TeeAudioProcessor) supaya FFT-nya bisa menggerakkan equalizer, sama seperti Musik Profil
            val factory = object : DefaultRenderersFactory(ctx) {
                override fun buildAudioSink(context: Context, enableFloatOutput: Boolean, enableAudioTrackPlaybackParams: Boolean): AudioSink =
                    DefaultAudioSink.Builder(context)
                        .setEnableFloatOutput(false).setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                        .setAudioProcessors(arrayOf<androidx.media3.common.audio.AudioProcessor>(TeeAudioProcessor(t.sink))).build()
            }
            ExoPlayer.Builder(ctx, factory)
                .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
                .setHandleAudioBecomingNoisy(true).build().also { it.addListener(listener); player = it; tap = t }
        }
        val from = if (a.id.isNotEmpty() && a.id == audio?.id) resumeMs else 0L
        clearEmbed(); note = label; audio = a; resumeMs = 0L
        val ua = a.userAgent?.takeIf { it.isNotBlank() }
        Log.d(TAG, "start '$label' customUa=${ua != null} hls=${a.isHls} url=${a.url.take(64)}")
        if (a.isHls || ua != null) {
            // googlevideo menolak (403) bila User-Agent beda dengan klien InnerTube yang menerbitkan URL
            val http = androidx.media3.datasource.okhttp.OkHttpDataSource.Factory(com.ninonime.app.data.YouTubeAudio.media)
            if (ua != null) http.setUserAgent(ua)
            val item = MediaItem.fromUri(a.url)
            val source = if (a.isHls) HlsMediaSource.Factory(http).createMediaSource(item)
            else ProgressiveMediaSource.Factory(http).createMediaSource(item)
            exo.setMediaSource(source, from)
        } else {
            exo.setMediaItem(MediaItem.fromUri(a.url), from)
        }
        exo.prepare(); exo.playWhenReady = true
        searching = false; sync()
    }

    /** Posisi & durasi (ms) untuk seekbar; 0 bila belum diketahui. */
    fun positionMs(): Long = if (embed != null) ytAt else player?.currentPosition?.coerceAtLeast(0L) ?: 0L
    fun durationMs(): Long = if (embed != null) ytTotal else player?.duration?.takeIf { it > 0 && it != C.TIME_UNSET } ?: 0L
    fun seekTo(ms: Long) { if (embed != null) yt?.seek(ms.coerceAtLeast(0L)) else player?.seekTo(ms.coerceAtLeast(0L)) }

    fun pause() { if (embed != null) yt?.pause() else player?.pause() }

    fun stop() {
        job?.cancel(); job = null; queue.clear()
        player?.let { it.removeListener(listener); it.release() }
        player = null; tap = null; key = null; note = ""; clearEmbed()
        searching = false; source = null; audio = null; resumeMs = 0L; why = ""
        sync()
    }
}
