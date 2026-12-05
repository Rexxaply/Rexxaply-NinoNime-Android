package com.ninonime.app.data

import androidx.compose.runtime.mutableStateMapOf
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.add
import kotlinx.serialization.json.put

/**
 * Teks pengganti untuk "@username" di pesan: nama tampilan orang itu. [raw] = username tanpa "@" (huruf besar/kecil bebas, boleh berakhir titik
 * karena tanda baca kalimat, mis. "@rexxa." → "Nama."). null = belum diketahui / bukan pengguna → teks asli dipertahankan.
 */
internal fun mentionShown(raw: String, lookup: (String) -> String?): String? {
    val key = raw.lowercase()
    lookup(key)?.let { return it }
    val trimmed = key.trimEnd('.')
    if (trimmed == key || trimmed.length < 3) return null
    return lookup(trimmed)?.let { it + key.substring(trimmed.length) }
}

/** Kunci yang perlu ditanyakan ke server untuk satu sebutan: username utuh dan versi tanpa titik penutup. */
internal fun mentionKeys(raw: String): List<String> {
    val key = raw.lowercase()
    val trimmed = key.trimEnd('.')
    return if (trimmed != key && trimmed.length >= 3) listOf(key, trimmed) else listOf(key)
}

/**
 * Cache username → nama tampilan (RPC nn_user_names, supabase/nn-username-display.sql). Pesan menyimpan "@username" (tetap unik & dipakai
 * server untuk notifikasi), tampilannya diganti nama tampilan terbaru orang itu. Pengguna yang tak ada ditandai supaya tidak ditanya ulang.
 */
object MentionNames {
    private val names = mutableStateMapOf<String, String>()
    private val asked = HashSet<String>()

    /** Dibaca saat menyusun teks (state Compose → teks ikut berubah begitu nama tiba). */
    fun shown(raw: String): String? = mentionShown(raw) { names[it] }

    suspend fun ensure(raws: Collection<String>) {
        val need = raws.flatMap(::mentionKeys).distinct().filter { it !in asked }
        if (need.isEmpty()) return
        asked.addAll(need)
        try {
            for (chunk in need.chunked(30)) {
                val r = Supa.rpc("nn_user_names", buildJsonObject { put("p_usernames", buildJsonArray { chunk.forEach { add(it) } }) }) as? JsonObject ?: continue
                for ((u, n) in r) (n as? JsonPrimitive)?.takeIf { it.isString }?.content?.takeIf { it.isNotBlank() }?.let { names[u] = it }
            }
        } catch (e: Exception) {
            asked.removeAll(need.toSet())   // gagal (offline / fungsi belum terpasang): boleh dicoba lagi nanti
        }
    }

    fun clear() { names.clear(); asked.clear() }
}
