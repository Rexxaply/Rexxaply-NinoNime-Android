package com.ninonime.desktop.player.mpv

import java.io.File

/** Tampilan pemutar NinoNime (skrip Lua yang sama dengan penerima Cast, di `pc/cast/tampilan`) ditulis ke [dir], lalu opsi mpv-nya dikembalikan. */
internal object MpvSkin {
    private val fonts = listOf("PlusJakartaSans-Regular.ttf", "PlusJakartaSans-Bold.ttf")

    fun install(dir: File): List<String> {
        val huruf = File(dir, "huruf").apply { mkdirs() }
        val script = File(dir, "pemutar.lua")
        put(script, "local A = (function()\n".toByteArray() + read("/mpv/ikon.lua") + "end)()\n".toByteArray() + read("/mpv/pemutar.lua"))
        fonts.forEach { put(File(huruf, it), read("/font/$it")) }
        return listOf("--script=${script.path}", "--script-opts=ninonime-tanam=ya", "--osd-font=Plus Jakarta Sans", "--osd-fonts-dir=${huruf.path}", "--sub-fonts-dir=${huruf.path}")
    }

    private fun read(name: String) = MpvSkin::class.java.getResourceAsStream(name)?.readBytes() ?: error("$name tidak ada di dalam aplikasi")
    private fun put(f: File, b: ByteArray) { if (!f.isFile || !f.readBytes().contentEquals(b)) f.writeBytes(b) }
}
