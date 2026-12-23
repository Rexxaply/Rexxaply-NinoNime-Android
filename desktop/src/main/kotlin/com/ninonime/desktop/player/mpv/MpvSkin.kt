package com.ninonime.desktop.player.mpv

import java.io.File

/** Tampilan pemutar (skrip Lua di `resources/mpv/pemutar`) ditulis ke [install]`(dir)`, lalu opsi mpv-nya dikembalikan. */
internal object MpvSkin {
    private val fonts = listOf("PlusJakartaSans-Regular.ttf", "PlusJakartaSans-Bold.ttf")
    private val parts = listOf("main", "gaya", "ikon", "gambar", "keadaan", "zona", "waktu", "menu", "kontrol", "layang", "isyarat", "masukan")

    fun install(dir: File): List<String> {
        val huruf = File(dir, "huruf").apply { mkdirs() }
        val script = File(dir, "pemutar").apply { mkdirs() }
        parts.forEach { put(File(script, "$it.lua"), read("/mpv/pemutar/$it.lua")) }
        fonts.forEach { put(File(huruf, it), read("/font/$it")) }
        return listOf("--script=${script.path}", "--osd-font=Plus Jakarta Sans", "--osd-fonts-dir=${huruf.path}", "--sub-fonts-dir=${huruf.path}")
    }

    private fun read(name: String) = MpvSkin::class.java.getResourceAsStream(name)?.readBytes() ?: error("$name tidak ada di dalam aplikasi")
    private fun put(f: File, b: ByteArray) { if (!f.isFile || !f.readBytes().contentEquals(b)) f.writeBytes(b) }
}
