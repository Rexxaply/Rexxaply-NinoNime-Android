package com.ninonime.desktop.platform

import java.io.File
import java.time.LocalDateTime

/** Catatan galat di PC pengguna (tidak dikirim ke mana pun); bisa disalin dari halaman Akun. */
object Crash {
    /** true sejak aplikasi mulai ditutup: galat setelah itu cukup dicatat, tidak perlu ditampilkan. */
    @Volatile var closing = false
    private val file by lazy { File(Dirs.cache, "galat.txt") }

    fun install(version: String) {
        Thread.setDefaultUncaughtExceptionHandler { t, e -> note("$version, ${t.name}", e) }
    }

    fun note(where: String, e: Throwable) = runCatching {
        val old = file.takeIf { it.isFile }?.readText().orEmpty()
        file.writeText(("${LocalDateTime.now().withNano(0)} $where\n${e.stackTraceToString().take(4_000)}\n" + old).take(40_000))
    }.let {}

    fun text(): String = runCatching { file.takeIf { it.isFile }?.readText() }.getOrNull().orEmpty()
    fun clear() { runCatching { file.delete() } }
}
