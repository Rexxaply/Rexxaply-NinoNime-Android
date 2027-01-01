package com.ninonime.app.ui.common

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.RawRes
import com.ninonime.app.R
import com.ninonime.app.data.Chime
import com.ninonime.app.data.Chimes
import com.ninonime.app.ui.player.PlayerHost

/** Membunyikan suara aplikasi di HP. Mengikuti volume pilihan pengguna ([Chimes.gain]), volume dan mode senyap HP, dan diam selama video diputar. */
object ChimePlayer {
    private var pool: SoundPool? = null
    private val loaded = HashMap<Chime, Int>()

    @RawRes
    private fun res(c: Chime): Int? = when (c) {
        Chime.OFF -> null
        Chime.BELL -> R.raw.nada_lonceng
        Chime.GONG -> R.raw.nada_genta
        Chime.BOX -> R.raw.nada_kotak_musik
        Chime.SPARK -> R.raw.nada_kilau
        Chime.DROP -> R.raw.nada_tetes
        Chime.WOOD -> R.raw.nada_kayu
    }

    fun install(ctx: Context) {
        val app = ctx.applicationContext
        Chimes.load()
        Chimes.busy = { PlayerHost.playing }
        Chimes.player = { c -> play(app, c) }
    }

    @Synchronized
    private fun play(ctx: Context, c: Chime) {
        val file = res(c) ?: return
        if (ctx.getSystemService(AudioManager::class.java)?.ringerMode != AudioManager.RINGER_MODE_NORMAL) return
        val p = pool ?: SoundPool.Builder().setMaxStreams(2).setAudioAttributes(
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build(),
        ).build().also { new ->
            // pertama kali dipakai: dibunyikan begitu selesai dimuat
            new.setOnLoadCompleteListener { s, id, status -> if (status == 0) s.ring(id) }
            pool = new
        }
        val id = loaded[c]
        if (id == null) loaded[c] = p.load(ctx, file, 1) else p.ring(id)
    }

    private fun SoundPool.ring(id: Int) { val v = Chimes.gain; play(id, v, v, 1, 0, 1f) }
}
