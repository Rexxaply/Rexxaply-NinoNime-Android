package com.ninonime.desktop.player.mpv

/** Tempat mpv menggambar. Tidak bisa diganti selama prosesnya berjalan: pindah tempat berarti membuka mpv baru. */
sealed interface MpvPlace {
    val args: List<String>

    /** Di dalam jendela aplikasi; [handle] = HWND permukaannya. */
    data class Inside(val handle: Long) : MpvPlace {
        override val args get() = listOf("--window-dragging=no") + if (handle != 0L) listOf("--wid=$handle") else emptyList()
    }

    /** Hanya suara, tanpa jendela dan tanpa tampilan pemutar (lagu di tab Soundtrack). */
    data object Sound : MpvPlace {
        override val args get() = listOf("--vid=no", "--sid=no", "--force-window=no", "--audio-display=no", "--gapless-audio=no")
    }

    /** Jendela kecil sendiri tanpa bilah judul, di sudut kanan bawah layar. [width] dalam piksel layar. */
    data class Floating(val width: Int, val pinned: Boolean, val margin: Int = 24) : MpvPlace {
        override val args get() = listOf(
            "--border=no", "--ontop=${if (pinned) "yes" else "no"}", "--geometry=${width}x${width * 9 / 16}-$margin-${margin * 3}", "--window-dragging=yes", "--snap-window=yes",
            "--auto-window-resize=no", "--script-opts=ninonime-layang=ya",
        )
    }
}
