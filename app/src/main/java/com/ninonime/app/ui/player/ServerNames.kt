package com.ninonime.app.ui.player

import com.ninonime.app.data.ContentCategory
import com.ninonime.app.data.source.drama.DramaPriority

/*
 * Aturan tampilan daftar server (murni, diuji di jvm-tests). Nama asli di VideoStream.serverName TIDAK diubah: urutan server,
 * pilihan bawaan, dan unduhan masih mencocokkan nama asli; yang berganti hanya teks yang dibaca pengguna.
 */

private val SERVER_ALIAS = mapOf("filedon" to "NinoNime 1", "pixeldrain" to "NinoNime 2")
private val SERVER_ALIAS_RE = Regex("""\b(?:filedon|pixeldrain)\b""", RegexOption.IGNORE_CASE)

/** Nama server untuk ditampilkan: Filedon → NinoNime 1, PixelDrain → NinoNime 2; akhiran seperti "(HLS)" tetap. */
fun serverDisplayName(raw: String): String = SERVER_ALIAS_RE.replace(raw) { SERVER_ALIAS.getValue(it.value.lowercase()) }

/** Tempat menyimpan server bawaan. Drama & Film punya server sendiri, jadi pilihannya tidak menimpa pilihan untuk Anime & Donghua. */
fun serverPrefKey(category: ContentCategory?): String = if (category == ContentCategory.DRAMA) "player_server_drama" else "player_server"

/** Server WEB disembunyikan hanya di Anime & Donghua; Drama (dan 18+) tampil apa adanya. */
fun hidesWebServers(category: ContentCategory?): Boolean = category == ContentCategory.ANIME || category == ContentCategory.DONGHUA

/**
 * Indeks stream yang tampil di lembar Server. [web] = status embed tiap stream. Server WEB tetap ada di daftar stream sebagai
 * cadangan otomatis; ia baru ditampilkan bila tak ada satu pun Direct yang hidup, atau sedang diputar.
 *
 * [paired] = indeks WEB yang punya pasangan Direct (Direct membawa `pairUrl` = URL-nya). WEB **tanpa** pasangan adalah
 * satu-satunya jalan ke server itu, jadi ia tetap ditampilkan walau sudah pernah gagal — cukup ditandai di lembar — daripada
 * hilang diam-diam setelah sekali galat (mis. "NinoNime VIP Web" yang hanya memberi iframe).
 */
fun listedServers(
    web: List<Boolean>, category: ContentCategory?, current: Int, failed: Set<Int>, hiddenWeb: Set<Int>,
    paired: Set<Int> = emptySet(),
): List<Int> {
    val loneFailed = failed.filter { web.getOrNull(it) == true && it !in paired }.toSet()
    val alive = web.indices.filter { (it !in failed || it in loneFailed) && (it !in hiddenWeb || it == current) }
    if (!hidesWebServers(category) || alive.none { !web[it] }) return alive
    return alive.filter { !web[it] || it == current }
}

/**
 * Server web cadangan Tap2Play yang tidak ditampilkan karena ada server langsung yang hidup. Perlu dihitung di sini juga: server langsungnya
 * bisa menyusul setelah daftar pertama yang isinya baru server web, dan indeks daftar itu tidak boleh bergeser.
 */
fun spareWebServers(names: List<String>, web: List<Boolean>, category: ContentCategory?, failed: Set<Int>): Set<Int> =
    if (category != ContentCategory.DRAMA || web.indices.none { !web[it] && it !in failed }) emptySet()
    else names.indices.filterTo(HashSet()) { DramaPriority.isSpareWeb(names[it], web[it]) }

/**
 * Prioritas server bawaan per kategori (murni). Kunci tabel: `"drama"` | `"drama:drakor"` | `"anime"` | … ; nilai = awalan nama server
 * (tidak peka huruf, dicocokkan ke nama asli DAN nama tampil) dari yang paling diutamakan. Kategori Drakor memakai `"drama:drakor"`
 * dulu, lalu jatuh ke `"drama"`. Tabel kosong (bawaan) = perilaku lama: server pertama. Prioritas hanya memilih server AWAL; pengguna tetap
 * bebas pindah ke server mana pun di lembar Server, dan pilihan terakhir yang sah milik pengguna tetap menang.
 */
object ServerPolicy {
    /** Drama & Film (termasuk Drakor) mengikuti [DramaPriority]: NinoNime 1 pertama. Tambahkan `"drama:drakor"` bila Drakor perlu urutan sendiri. */
    val RULES: Map<String, List<String>> = mapOf("drama" to DramaPriority.SERVERS)

    /** Judul berlabel Korea (genre "Korea" / "K-Drama" / "Drakor" / "Drama Korea"), dipakai membedakan katalog Drakor dari Drama lain. */
    fun isDrakor(genres: List<String>): Boolean =
        genres.any { g -> val t = g.trim().lowercase(); t == "korea" || t == "k-drama" || t == "kdrama" || t == "drakor" || t == "drama korea" }

    /** Daftar awalan server untuk [category] (+ [genres]); kosong bila tidak ada aturan. */
    fun rules(category: ContentCategory?, genres: List<String>, table: Map<String, List<String>> = RULES): List<String> {
        val base = category?.name?.lowercase() ?: return emptyList()
        if (category == ContentCategory.DRAMA && isDrakor(genres)) table["$base:drakor"]?.let { return it }
        return table[base].orEmpty()
    }

    /** Indeks server Direct pertama yang cocok dengan aturan paling awal; null bila tak ada yang cocok. Server WEB dipilih hanya bila tak ada Direct yang cocok. */
    fun pick(names: List<String>, web: List<Boolean>, rules: List<String>): Int? {
        for (r in rules) {
            val key = r.trim().lowercase()
            if (key.isEmpty()) continue
            val hits = names.indices.filter { names[it].lowercase().startsWith(key) || serverDisplayName(names[it]).lowercase().startsWith(key) }
            hits.firstOrNull { !web[it] }?.let { return it }
            hits.firstOrNull()?.let { if (web.none { w -> !w }) return it }
        }
        return null
    }
}

/**
 * Indeks server menurut prioritas, dipakai lembar Server dan perpindahan otomatis. Server susulan Drama & Film selalu ditambahkan di ujung daftar
 * (indeks lama tidak boleh bergeser), jadi urutannya dirapikan di sini. Kategori lain tidak berubah.
 */
fun serverOrder(indices: List<Int>, names: List<String>, web: List<Boolean>, category: ContentCategory?): List<Int> =
    if (category != ContentCategory.DRAMA) indices else DramaPriority.order(indices, { names[it] }, { web[it] })

/**
 * Server awal episode: pilihan tersimpan [pref], kecuali ia WEB yang disembunyikan padahal ada Direct; bila tidak ada pilihan sah,
 * server pertama yang cocok dengan [rules] ([ServerPolicy]); selain itu yang pertama.
 */
fun startServer(names: List<String>, web: List<Boolean>, category: ContentCategory?, pref: String?, rules: List<String> = emptyList()): Int {
    val i = names.indexOf(pref)
    if (i < 0 || (hidesWebServers(category) && web[i] && web.any { !it })) return ServerPolicy.pick(names, web, rules) ?: 0
    return i
}
