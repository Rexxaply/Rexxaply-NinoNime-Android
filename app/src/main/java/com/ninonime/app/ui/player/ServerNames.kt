package com.ninonime.app.ui.player

import com.ninonime.app.data.ContentCategory

/*
 * Aturan tampilan daftar server (murni, diuji di jvm-tests). Nama asli di VideoStream.serverName TIDAK diubah: urutan server,
 * pilihan bawaan, dan unduhan masih mencocokkan nama asli; yang berganti hanya teks yang dibaca pengguna.
 */

private val SERVER_ALIAS = mapOf("filedon" to "NinoNime 1", "pixeldrain" to "NinoNime 2")
private val SERVER_ALIAS_RE = Regex("""\b(?:filedon|pixeldrain)\b""", RegexOption.IGNORE_CASE)

/** Nama server untuk ditampilkan: Filedon → NinoNime 1, PixelDrain → NinoNime 2; akhiran seperti "(HLS)" tetap. */
fun serverDisplayName(raw: String): String = SERVER_ALIAS_RE.replace(raw) { SERVER_ALIAS.getValue(it.value.lowercase()) }

/** Server WEB disembunyikan hanya di Anime & Donghua; Drama (dan 18+) tampil apa adanya. */
fun hidesWebServers(category: ContentCategory?): Boolean = category == ContentCategory.ANIME || category == ContentCategory.DONGHUA

/**
 * Indeks stream yang tampil di lembar Server. [web] = status embed tiap stream. Server WEB tetap ada di daftar stream sebagai
 * cadangan otomatis; ia baru ditampilkan bila tak ada satu pun Direct yang hidup, atau sedang diputar.
 */
fun listedServers(web: List<Boolean>, category: ContentCategory?, current: Int, failed: Set<Int>, hiddenWeb: Set<Int>): List<Int> {
    val alive = web.indices.filter { it !in failed && (it !in hiddenWeb || it == current) }
    if (!hidesWebServers(category) || alive.none { !web[it] }) return alive
    return alive.filter { !web[it] || it == current }
}

/** Server awal episode: pilihan tersimpan [pref], kecuali ia WEB yang disembunyikan padahal ada Direct; selain itu yang pertama. */
fun startServer(names: List<String>, web: List<Boolean>, category: ContentCategory?, pref: String?): Int {
    val i = names.indexOf(pref)
    if (i < 0 || (hidesWebServers(category) && web[i] && web.any { !it })) return 0
    return i
}
