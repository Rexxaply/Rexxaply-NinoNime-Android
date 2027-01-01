package com.ninonime.app.data

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Satu bingkai di toko (price null = khusus pendukung Trakteer). */
data class ShopFrame(val id: String, val name: String, val price: Int?, val premium: Boolean)

/** Koin & bingkai avatar pengguna (supabase/nn-profil.sql). Bingkai terpilih disimpan di HP agar langsung tampil. */
object Wallet {
    var coins by mutableStateOf(0)
    var frame by mutableStateOf("rank")
    var owned by mutableStateOf<Set<String>>(emptySet())
    var shop by mutableStateOf<List<ShopFrame>>(emptyList())
    var dailyReady by mutableStateOf(false)
    var premiumUntil by mutableStateOf("")   // "dd/MM/yyyy" bila bingkai pendukung masih aktif
    var loaded by mutableStateOf(false)

    private fun key() = "frame:" + (Supa.session?.userId ?: "-")
    fun loadCached() { frame = Supa.prefs().getString(key(), "rank") ?: "rank" }
    fun clear() { coins = 0; frame = "rank"; owned = emptySet(); shop = emptyList(); dailyReady = false; premiumUntil = ""; loaded = false }

    suspend fun refresh() {
        val o = Supa.rpc("nn_wallet_get") as? JsonObject ?: return
        val now = (o["coins"] as? JsonPrimitive)?.intOrNull ?: 0
        if (loaded && now > coins) Chimes.ring(ChimeEvent.COIN)
        coins = now
        frame = (o["frame"] as? JsonPrimitive)?.contentOrNull ?: "rank"
        dailyReady = (o["daily_ready"] as? JsonPrimitive)?.contentOrNull == "true"
        premiumUntil = (o["premium_until"] as? JsonPrimitive)?.contentOrNull?.take(10)?.split("-")?.takeIf { it.size == 3 }?.let { "${it[2]}/${it[1]}/${it[0]}" }.orEmpty()
        owned = (o["owned"] as? JsonArray)?.mapNotNull { (it as? JsonPrimitive)?.contentOrNull }?.toSet().orEmpty()
        shop = (o["shop"] as? JsonArray)?.mapNotNull { it as? JsonObject }?.map {
            ShopFrame((it["id"] as JsonPrimitive).content, (it["name"] as? JsonPrimitive)?.contentOrNull.orEmpty(),
                (it["price"] as? JsonPrimitive)?.intOrNull, (it["premium"] as? JsonPrimitive)?.contentOrNull == "true")
        }.orEmpty()
        loaded = true
        Supa.prefs().edit().putString(key(), frame).apply()
    }

    private fun err(r: JsonObject?, def: String) = (r?.get("error") as? JsonPrimitive)?.contentOrNull ?: def
    private fun ok(r: JsonObject?) = (r?.get("ok") as? JsonPrimitive)?.contentOrNull == "true"

    /** Ambil bonus harian; mengembalikan pesan untuk ditampilkan. */
    suspend fun daily(): String {
        val r = Supa.rpc("nn_coin_daily") as? JsonObject
        refresh()
        return if (ok(r)) "+${(r?.get("added") as? JsonPrimitive)?.intOrNull ?: 30} koin diterima" else err(r, "Gagal mengambil bonus.")
    }

    /** ID top up tetap akun ini (TU-XXXXXXXX), ditempel di kolom Pesan Saweria/Trakteer. */
    suspend fun topupCode(): String {
        val r = Supa.rpc("nn_topup_my_id") as? JsonObject
        if (!ok(r)) throw IllegalStateException(err(r, "Gagal membuat kode top up."))
        return (r?.get("code") as? JsonPrimitive)?.contentOrNull ?: throw IllegalStateException("Gagal membuat kode top up.")
    }

    suspend fun buy(id: String): String {
        val r = Supa.rpc("nn_frame_buy", buildJsonObject { put("p_id", id) }) as? JsonObject
        refresh()
        return if (ok(r)) "Bingkai dibeli" else err(r, "Gagal membeli.")
    }

    suspend fun use(id: String): String {
        val r = Supa.rpc("nn_frame_set", buildJsonObject { put("p_id", id) }) as? JsonObject
        refresh()
        return if (ok(r)) "Bingkai dipakai" else err(r, "Gagal memakai bingkai.")
    }
}
