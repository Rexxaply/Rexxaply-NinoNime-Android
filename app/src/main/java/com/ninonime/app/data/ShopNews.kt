package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject

/**
 * Penanda "NEW" untuk Store: item kosmetik bertanda baru dari panel admin (is_new) dan bundle yang dibuat 14 hari terakhir.
 * Yang sudah dilihat (tab-nya pernah dibuka) disimpan di HP per akun, jadi penanda di menu & tab hilang setelah dilihat.
 * Pengecekan ringan (hanya id), paling sering sekali tiap 10 menit (aturan egress).
 */
object ShopNews {
    const val BUNDLE_DAYS = 14L
    private const val GAP_MS = 10 * 60_000L

    /** Ada item/bundle baru yang belum dilihat (untuk tanda NEW di baris Store). */
    var hasNew by mutableStateOf(false)
        private set
    private var fresh: Set<String> = emptySet()
    private var at = 0L
    private var forUser: String? = null

    private fun key() = "shop_seen:" + (Supa.session?.userId ?: "-")

    fun seen(): Set<String> = Supa.prefs().getStringSet(key(), null)?.toSet().orEmpty()

    /** Tandai [ids] sudah dilihat; daftar disimpan terbatas pada id yang masih baru supaya tidak tumbuh terus. */
    fun markSeen(ids: Collection<String>) {
        if (ids.isEmpty()) return
        val all = seen() + ids
        val keep = if (fresh.isEmpty()) all else all.filter { it in fresh || it in ids }.toSet()
        Supa.prefs().edit().putStringSet(key(), keep.take(400).toSet()).apply()
        hasNew = fresh.any { it !in keep }
    }

    /** Muat ulang daftar id baru (dilewati bila baru saja dimuat untuk akun yang sama). Gagal jaringan → penanda tidak berubah. */
    suspend fun refresh(force: Boolean = false) {
        val uid = Supa.session?.userId ?: run { hasNew = false; return }
        val now = System.currentTimeMillis()
        if (!force && uid == forUser && now - at < GAP_MS) { hasNew = fresh.any { it !in seen() }; return }
        val since = java.time.Instant.ofEpochMilli(now - BUNDLE_DAYS * 86_400_000L).toString()
        val ids = runCatching {
            val a = (Supa.rest("cosmetic_items?is_active=eq.true&is_new=eq.true&obtain_method=eq.shop&price_coins=not.is.null&type=in.(${Cosmetics.FRAME},${Cosmetics.NAMEPLATE},${Cosmetics.EFFECT})&select=id&limit=100") as? JsonArray).orEmpty()
            val b = (Supa.rest("cosmetic_bundles?is_active=eq.true&created_at=gte.$since&select=id&limit=50") as? JsonArray).orEmpty()
            (a + b).mapNotNull { (it as? JsonObject)?.str("id") }.toSet()
        }.getOrNull() ?: return
        fresh = ids; at = now; forUser = uid
        hasNew = ids.any { it !in seen() }
    }

    /**
     * Dipanggil Store setelah katalog termuat: [shown] = id baru yang benar-benar tampil di tab. Id baru yang tidak tampil
     * (bundle terjadwal/kedaluwarsa/kosong, dsb.) dibuang supaya tanda NEW di menu tidak macet tanpa tab yang bisa dibuka.
     */
    fun sync(shown: Set<String>) {
        if (Supa.session == null) return
        fresh = shown; at = System.currentTimeMillis(); forUser = Supa.session?.userId
        hasNew = shown.any { it !in seen() }
    }

    fun clear() { hasNew = false; fresh = emptySet(); at = 0L; forUser = null }
}
