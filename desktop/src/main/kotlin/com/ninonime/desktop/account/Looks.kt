package com.ninonime.desktop.account

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.ninonime.app.data.Account
import com.ninonime.app.data.CosmeticBundle
import com.ninonime.app.data.CosmeticItem
import com.ninonime.app.data.Cosmetics
import com.ninonime.app.data.Equipped
import com.ninonime.app.data.ShopNews
import com.ninonime.app.data.Supa
import com.ninonime.app.data.Wallet
import com.ninonime.desktop.boot.Boot
import com.ninonime.desktop.ui.common.Toasts
import kotlinx.coroutines.launch

/** Dekorasi akun ini: yang terpasang, yang dimiliki, dan isi toko. Pilihannya sama dengan di HP dan terlihat di kedua tempat. */
object Looks {
    var equipped by mutableStateOf(Equipped()); internal set
    var catalog by mutableStateOf<List<CosmeticItem>?>(null); internal set
    var owned by mutableStateOf<Set<String>>(emptySet()); internal set
    var bundles by mutableStateOf<List<CosmeticBundle>>(emptyList()); internal set
    var discount by mutableStateOf(0); internal set
    var failed by mutableStateOf(false); private set
    /** Id yang sedang dikerjakan (dibeli atau dipasang). */
    var busy by mutableStateOf<String?>(null); private set
    /** Animasi dekorasi dan label rank; bisa dimatikan di Pengaturan tampilan. */
    var moving by mutableStateOf(true); private set
    private var user: String? = null

    /** Bingkai yang terpasang, dipanggil begitu akunnya diketahui. */
    fun start() {
        val uid = Supa.session?.userId
        moving = Supa.prefs().getBoolean("pc_fx", true)
        if (uid == null) { clear(); return }
        if (uid != user) { clear(); user = uid; Cosmetics.peek(uid)?.let { equipped = it }; Wallet.loadCached() }
        Boot.scope.launch { equipped = Cosmetics.equippedOf(uid); runCatching { Wallet.refresh() }; runCatching { ShopNews.refresh() } }
    }
    private fun clear() { user = null; equipped = Equipped(); catalog = null; owned = emptySet(); bundles = emptyList(); failed = false }

    fun chooseMoving(on: Boolean) { moving = on; Supa.prefs().edit().putBoolean("pc_fx", on).apply() }

    fun loadShop() = Boot.scope.launch {
        failed = false
        try {
            owned = Cosmetics.ownedIds(); catalog = Cosmetics.catalog(); discount = Cosmetics.shopDiscount(); bundles = runCatching { Cosmetics.bundles() }.getOrDefault(emptyList())
            ShopNews.markSeen(catalog.orEmpty().filter { it.isNew }.map { it.id } + bundles.filter { it.isNew }.map { it.id })
        } catch (e: Exception) { if (catalog == null) failed = true }
    }

    private fun work(id: String, block: suspend () -> String) {
        if (busy != null) return
        busy = id
        Boot.scope.launch { try { Toasts.show(block()) } catch (e: Exception) { Toasts.show(e.message ?: "Belum berhasil. Coba lagi.") } finally { busy = null } }
    }

    fun wear(type: String, item: CosmeticItem?) = work(item?.id ?: type) {
        Cosmetics.equip(type, item); equipped = equipped.with(type, item)
        if (item == null) "Dekorasi dilepas" else "${item.name} dipakai"
    }
    fun buy(item: CosmeticItem) = work(item.id) {
        val r = Cosmetics.buyItem(item); owned = owned + item.id; r.coins?.let { Wallet.coins = it }
        "${item.name} jadi milikmu"
    }
    fun buy(b: CosmeticBundle) = work(b.id) {
        val r = Cosmetics.buyBundle(b); owned = owned + b.items.map { it.id }; r.coins?.let { Wallet.coins = it }
        "${b.name} jadi milikmu"
    }

    // ---- bingkai klasik
    fun wearClassic(id: String) = work(id) { Wallet.use(id) }
    fun buyClassic(id: String) = work(id) { Wallet.buy(id) }
    fun daily() = work("harian") { Wallet.daily().also { runCatching { Account.refreshProfile() } } }
    fun price(item: CosmeticItem) = item.price?.let { Cosmetics.discounted(it, discount) }
}
