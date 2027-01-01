package com.ninonime.desktop.music

import com.ninonime.app.data.Chime
import com.ninonime.app.data.Chimes
import com.ninonime.desktop.player.Phase
import com.ninonime.desktop.player.Player
import java.io.ByteArrayInputStream
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import javax.sound.sampled.AudioSystem
import javax.sound.sampled.DataLine
import javax.sound.sampled.SourceDataLine

/** Membunyikan suara aplikasi di PC lewat pengeras suara bawaan. Diam selama video diputar. */
internal object ChimeBox {
    private val files = ConcurrentHashMap<Chime, ByteArray>()
    private val line = Executors.newSingleThreadExecutor { Thread(it, "suara").apply { isDaemon = true } }

    fun install() {
        Chimes.load()
        Chimes.busy = { Player.phase is Phase.Playing }
        Chimes.player = { c -> line.execute { runCatching { sound(c) } } }
    }

    private fun sound(c: Chime) {
        val b = files.getOrPut(c) { ChimeBox::class.java.getResourceAsStream("/nada/${c.file}.wav")?.use { it.readBytes() } ?: return }
        AudioSystem.getAudioInputStream(ByteArrayInputStream(b)).use { s ->
            (AudioSystem.getLine(DataLine.Info(SourceDataLine::class.java, s.format)) as SourceDataLine).use { out ->
                out.open(s.format); out.start(); val pcm = s.readBytes(); out.write(pcm, 0, pcm.size); out.drain()
            }
        }
    }
}
