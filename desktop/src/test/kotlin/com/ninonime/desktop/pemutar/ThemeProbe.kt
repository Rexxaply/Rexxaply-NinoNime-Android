package com.ninonime.desktop.pemutar

import android.content.Context
import com.ninonime.app.data.Supa
import com.ninonime.app.data.ThemeKind
import com.ninonime.app.data.ThemeSong
import com.ninonime.app.data.YouTubeAudio
import com.ninonime.desktop.music.LiveDeck
import com.ninonime.desktop.music.ThemePlayer
import com.ninonime.desktop.music.key
import com.ninonime.desktop.player.PlayerFiles
import com.ninonime.desktop.ui.common.Toasts
import java.nio.file.Files
import javax.swing.SwingUtilities
import kotlin.test.Test

/** Lagu asli dari internet lewat mpv sungguhan, dicatat di log. Tidak menggagalkan build: YouTube sering menolak alamat server CI. */
class ThemeProbe {
    @Test fun `lagu asli`() {
        if (System.getenv("CI") == null || PlayerFiles.mpv == null) return
        val d = Files.createTempDirectory("lagu").toFile(); Supa.init(Context(d, d)); ThemePlayer.extraArgs = listOf("--ao=null")
        YouTubeAudio.report = { println("LAGU|jejak|$it") }
        fun ui(block: () -> Unit) = SwingUtilities.invokeAndWait(block)
        fun wait(sec: Int, ok: () -> Boolean): Boolean { val end = System.nanoTime() + sec * 1_000_000_000L; while (!ok()) { if (System.nanoTime() > end) return false; Thread.sleep(50) }; return true }
        try {
            for ((name, from) in listOf("semua sumber" to 0, "cuplikan iTunes" to 2)) {
                val t = ThemeSong(ThemeKind.ED, 2, "Everlasting", "krage", ""); Toasts.last = ""; val start = System.nanoTime()
                ui { ThemePlayer.press(t.key + from, t.title, LiveDeck.sources(t).drop(from)) }
                val ok = wait(60) { ThemePlayer.playing && ThemePlayer.posMs > 500 || ThemePlayer.key == null } && ThemePlayer.key != null
                if (!ok) { println("LAGU|$name|gagal: ${Toasts.last}"); continue }
                val took = (System.nanoTime() - start) / 1_000_000; val to = ThemePlayer.durMs * 7 / 10
                ui { ThemePlayer.seek(to) }; val moved = wait(12) { ThemePlayer.playing && ThemePlayer.posMs > to + 600 }
                println("LAGU|$name|berbunyi setelah $took ms, panjang ${ThemePlayer.durMs} ms, keterangan '${ThemePlayer.note}', digeser ke $to: ${if (moved) "jalan" else "tidak jalan (${ThemePlayer.posMs}, ${Toasts.last})"}")
                ui { ThemePlayer.stop() }
            }
        } catch (e: Throwable) { println("LAGU|galat|$e") } finally { ui { ThemePlayer.stop() }; ThemePlayer.shutdown(); ThemePlayer.extraArgs = emptyList(); YouTubeAudio.report = null }
    }
}
