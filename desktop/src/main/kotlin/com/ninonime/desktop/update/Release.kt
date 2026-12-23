package com.ninonime.desktop.update

import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json

/** Isi update.json di rilis. Alamat unduhan sengaja tidak ada di sini: nama berkasnya tetap (lihat [Updater]). */
@Serializable
data class Release(val version: String, val notes: List<String> = emptyList(), val setup: Setup, val small: Small? = null) {
    @Serializable
    data class Setup(val size: Long, val sha256: String) {
        internal val valid get() = size in 1..MAX_SIZE && SHA.matches(sha256)
    }

    /** Pemasang kecil: hanya berkas yang berganti, untuk pemasangan yang sidik jari dasarnya (desktop/dasar.ps1) sama dengan [base]. */
    @Serializable
    data class Small(val size: Long, val sha256: String, val base: String)

    val valid get() = setup.valid

    /** Pemasang kecil bila cocok dengan [base] milik pemasangan ini. */
    fun smallFor(base: String): Setup? = small?.takeIf { base.isNotEmpty() && it.base == base }?.let { Setup(it.size, it.sha256) }?.takeIf { it.valid }

    companion object {
        const val MAX_SIZE = 400L shl 20
        private val SHA = Regex("[0-9a-fA-F]{64}")
        private val json = Json { ignoreUnknownKeys = true }
        fun parse(text: String): Release = json.decodeFromString(serializer(), text)
    }
}

/** true bila [a] lebih baru dari [b], dibandingkan angka demi angka. Bentuk yang tidak dikenal dianggap bukan versi baru. */
fun newer(a: String, b: String): Boolean {
    fun parts(v: String): List<Int>? = v.split(".").map { it.toIntOrNull() ?: -1 }.takeIf { p -> p.all { it >= 0 } }
    val x = parts(a) ?: return false; val y = parts(b) ?: return false
    for (i in 0 until maxOf(x.size, y.size)) { val p = x.getOrElse(i) { 0 }; val q = y.getOrElse(i) { 0 }; if (p != q) return p > q }
    return false
}
