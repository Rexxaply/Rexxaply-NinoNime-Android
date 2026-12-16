package com.ninonime.app.ui.player

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import com.ninonime.app.ui.common.NnToast

/**
 * Pemutar audio mini untuk lagu OP/ED di tab Soundtrack (stream dari AnimeThemes). Satu lagu sekali putar, terpisah dari pemutar episode:
 * dihentikan saat episode dibuka ([PlayerHost.open]), saat tab ditinggalkan, dan dijeda saat aplikasi ke latar belakang.
 * Semua dipanggil dari thread utama.
 */
object ThemeAudio {
    /** URL lagu yang sedang dimuat/diputar/dijeda; null = tidak ada. */
    var url by mutableStateOf<String?>(null); private set
    var playing by mutableStateOf(false); private set
    var loading by mutableStateOf(false); private set

    private var player: ExoPlayer? = null

    private val listener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) { playing = isPlaying }
        override fun onPlaybackStateChanged(state: Int) {
            loading = state == Player.STATE_BUFFERING
            if (state == Player.STATE_ENDED) stop()
        }
        override fun onPlayerError(error: PlaybackException) { stop(); NnToast.show("Audio lagu tidak bisa diputar.") }
    }

    /** Ketuk tombol di kartu lagu: putar, jeda, atau lanjutkan; lagu lain menggantikan yang sedang berjalan. */
    fun toggle(ctx: Context, u: String) {
        val p = player
        if (url == u && p != null) { if (p.isPlaying || p.playWhenReady) p.pause() else p.play(); return }
        val exo = p ?: ExoPlayer.Builder(ctx.applicationContext)
            .setAudioAttributes(AudioAttributes.Builder().setUsage(C.USAGE_MEDIA).setContentType(C.AUDIO_CONTENT_TYPE_MUSIC).build(), true)
            .setHandleAudioBecomingNoisy(true).build().also { it.addListener(listener); player = it }
        url = u; loading = true; playing = false
        exo.setMediaItem(MediaItem.fromUri(u)); exo.prepare(); exo.playWhenReady = true
    }

    fun pause() { player?.pause() }

    fun stop() {
        player?.let { it.removeListener(listener); it.release() }
        player = null; url = null; playing = false; loading = false
    }
}
