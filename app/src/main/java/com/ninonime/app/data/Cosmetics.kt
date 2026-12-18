package com.ninonime.app.data

import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.put

/** Satu kosmetik v2 (supabase/nn-cosmetics-v2.sql). Aset WebP ada di R2: [staticUrl] untuk thumbnail, [animatedUrl]/[introUrl] hanya untuk pratinjau/profil. */
data class CosmeticItem(
    val id: String, val slug: String, val name: String, val type: String, val rarity: String, val obtain: String,
    val animatedUrl: String, val staticUrl: String, val introUrl: String?, val scale: Float,
    val price: Int?, val tag: String?, val isNew: Boolean, val isLimited: Boolean,
)

/**
 * Bundle kosmetik aktif (panel admin → Bundle). [items] hanya item yang bisa dibaca aplikasi; [until] = batas jual (epoch ms) atau null.
 * Harga yang dibayar = [price] dipotong diskon toko aktif (dihitung server di purchase_bundle, aplikasi hanya menampilkan).
 */
data class CosmeticBundle(
    val id: String, val slug: String, val name: String, val description: String, val price: Int, val originalPrice: Int?,
    val bannerUrl: String?, val rarity: String, val isLimited: Boolean, val until: Long?, val items: List<CosmeticItem>,
    /** dibuat dalam [ShopNews.BUNDLE_DAYS] hari terakhir */
    val isNew: Boolean = false,
)

/** Hasil pembelian: saldo koin baru (null bila server tidak mengirim) dan jumlah item yang benar-benar masuk. */
data class CosmeticPurchase(val coins: Int?, val added: Int, val total: Int)

/** Slot terpasang milik satu pengguna. */
data class Equipped(val frame: CosmeticItem? = null, val nameplate: CosmeticItem? = null, val effect: CosmeticItem? = null) {
    fun of(type: String): CosmeticItem? = when (type) { Cosmetics.FRAME -> frame; Cosmetics.NAMEPLATE -> nameplate; else -> effect }
    fun with(type: String, item: CosmeticItem?): Equipped = when (type) {
        Cosmetics.FRAME -> copy(frame = item); Cosmetics.NAMEPLATE -> copy(nameplate = item); else -> copy(effect = item)
    }
}

object Cosmetics {
    const val FRAME = "avatar_frame"
    const val NAMEPLATE = "nameplate"
    const val EFFECT = "profile_effect"
    private const val COLS = "id,slug,name,type,rarity,obtain_method,animated_url,static_url,intro_url,scale,price_coins,tag,is_new,is_limited"

    fun parse(o: JsonObject): CosmeticItem? {
        val id = o.str("id") ?: return null
        val type = o.str("type") ?: return null
        val animated = o.str("animated_url") ?: return null
        val static = o.str("static_url") ?: animated
        return CosmeticItem(
            id, o.str("slug").orEmpty(), o.str("name").orEmpty(), type, o.str("rarity") ?: "common", o.str("obtain_method") ?: "shop",
            animated, static, o.str("intro_url")?.takeIf { it.isNotBlank() },
            (o["scale"] as? JsonPrimitive)?.content?.toFloatOrNull()?.coerceIn(.5f, 3f) ?: 1.22f,
            (o["price_coins"] as? JsonPrimitive)?.intOrNull, o.str("tag"),
            (o["is_new"] as? JsonPrimitive)?.booleanOrNull ?: false, (o["is_limited"] as? JsonPrimitive)?.booleanOrNull ?: false,
        )
    }

    /** Katalog aktif (semua tipe), urut sesuai panel admin. Dimuat saat sheet kosmetik pertama dibuka. */
    suspend fun catalog(): List<CosmeticItem> =
        (Supa.rest("cosmetic_items?is_active=eq.true&select=$COLS&order=sort_order.asc,created_at.desc&limit=200") as? JsonArray)
            ?.mapNotNull { (it as? JsonObject)?.let(::parse) }.orEmpty()

    private var bgMemo: Pair<Long, Map<String, String>>? = null

    /** Warna latar nameplate yang ditetapkan admin (id → #RRGGBB). Kolom/jaringan gagal → kosong (aplikasi pakai warna otomatis dari gambar); dicoba lagi ±1 menit. */
    suspend fun nameplateColors(): Map<String, String> {
        val now = System.currentTimeMillis()
        bgMemo?.let { if (now - it.first < TTL_MS) return it.second }
        val m = runCatching {
            (Supa.rest("cosmetic_items?type=eq.nameplate&bg_color=not.is.null&select=id,bg_color&limit=200") as? JsonArray)
                ?.mapNotNull { (it as? JsonObject)?.let { o -> val id = o.str("id"); val c = o.str("bg_color"); if (id != null && c != null) id to c else null } }?.toMap().orEmpty()
        }.getOrNull()
        bgMemo = (if (m != null) now else now - TTL_MS + 60_000L) to (m ?: emptyMap())
        return m ?: emptyMap()
    }

    /** Id item yang dimiliki pengguna yang sedang masuk (RLS membatasi ke miliknya sendiri). */
    suspend fun ownedIds(): Set<String> =
        (Supa.rest("user_cosmetics?select=item_id&limit=500") as? JsonArray)?.mapNotNull { (it as? JsonObject)?.str("item_id") }?.toSet().orEmpty()

    // Cache memori untuk slot ORANG LAIN (5 menit); milik sendiri selalu segar.
    private class Hit(val at: Long, val v: Equipped)
    private val memo = HashMap<String, Hit>()
    private const val TTL_MS = 5 * 60_000L
    // Terakhir diketahui (termasuk milik sendiri, tanpa kedaluwarsa): dipakai sebagai nilai awal layar supaya bingkai tidak berganti rupa setelah data tiba.
    private val last = HashMap<String, Equipped>()
    fun peek(uid: String): Equipped? = synchronized(last) { last[uid] } ?: synchronized(memo) { memo[uid]?.v }

    // Item kosmetik per id untuk chat (bingkai pengirim). null = sudah dicek tapi tidak terbaca. Disimpan selama aplikasi hidup;
    // bingkai jarang berganti isi, dan id baru (ganti bingkai) otomatis diminta.
    private val byId = HashMap<String, CosmeticItem?>()
    private val UUID_RE = Regex("^[0-9a-fA-F-]{36}$")
    val itemCache: androidx.compose.runtime.snapshots.SnapshotStateMap<String, CosmeticItem?> = androidx.compose.runtime.mutableStateMapOf()

    /** Muat item untuk [ids] yang belum dikenal (satu permintaan kecil, maks 50 id). Gagal → dicoba lagi lain waktu. */
    suspend fun ensureItems(ids: Collection<String>) {
        val need = synchronized(byId) { ids.filter { UUID_RE.matches(it) && it !in byId }.distinct().take(50) }
        if (need.isEmpty()) return
        val rows = runCatching { Supa.rest("cosmetic_items?id=in.(${need.joinToString(",")})&select=$COLS&limit=${need.size}") as? JsonArray }.getOrNull() ?: return
        val got = rows.mapNotNull { (it as? JsonObject)?.let(::parse) }.associateBy { it.id }
        synchronized(byId) { if (byId.size > 300) byId.clear(); for (id in need) byId[id] = got[id] }
        for (id in need) itemCache[id] = got[id]
    }

    /** Kosmetik terpasang milik [uid] (publik dibaca semua). Satu permintaan kecil dengan embed. Gagal → kosong, profil tetap tampil. */
    suspend fun equippedOf(uid: String): Equipped {
        val other = uid != Supa.session?.userId
        if (other) synchronized(memo) { memo[uid] }?.takeIf { System.currentTimeMillis() - it.at < TTL_MS }?.let { return it.v }
        val sel = "frame:cosmetic_items!avatar_frame_id($COLS),plate:cosmetic_items!nameplate_id($COLS),effect:cosmetic_items!profile_effect_id($COLS)"
        val row = runCatching { (Supa.rest("user_equipped_cosmetics?user_id=eq.$uid&select=$sel&limit=1") as? JsonArray)?.firstOrNull() as? JsonObject }.getOrNull()
        val e = Equipped(
            (row?.get("frame") as? JsonObject)?.let(::parse), (row?.get("plate") as? JsonObject)?.let(::parse), (row?.get("effect") as? JsonObject)?.let(::parse),
        )
        if (other) synchronized(memo) { if (memo.size > 60) memo.clear(); memo[uid] = Hit(System.currentTimeMillis(), e) }
        if (row != null) synchronized(last) { if (last.size > 200) last.clear(); last[uid] = e }
        return e
    }

    /**
     * Kosmetik terpasang banyak pengguna sekaligus (satu permintaan) untuk daftar seperti Peringkat. Yang sudah ada di cache (5 menit) tidak diminta lagi;
     * gagal → pengguna itu dianggap tanpa kosmetik, daftar tetap tampil.
     */
    suspend fun equippedMany(uids: List<String>): Map<String, Equipped> {
        val now = System.currentTimeMillis()
        val out = HashMap<String, Equipped>()
        val need = ArrayList<String>()
        synchronized(memo) {
            for (u in uids.distinct()) { val h = memo[u]; if (h != null && now - h.at < TTL_MS) out[u] = h.v else need.add(u) }
        }
        if (need.isEmpty()) return out
        val sel = "user_id,frame:cosmetic_items!avatar_frame_id($COLS),plate:cosmetic_items!nameplate_id($COLS),effect:cosmetic_items!profile_effect_id($COLS)"
        val rows = runCatching { Supa.rest("user_equipped_cosmetics?user_id=in.(${need.joinToString(",")})&select=$sel&limit=${need.size}") as? JsonArray }.getOrNull()
            ?: return out
        val got = HashMap<String, Equipped>()
        for (r in rows) {
            val o = r as? JsonObject ?: continue
            val id = o.str("user_id") ?: continue
            got[id] = Equipped((o["frame"] as? JsonObject)?.let(::parse), (o["plate"] as? JsonObject)?.let(::parse), (o["effect"] as? JsonObject)?.let(::parse))
        }
        synchronized(memo) {
            if (memo.size > 120) memo.clear()
            for (u in need) { val e = got[u] ?: Equipped(); memo[u] = Hit(now, e); out[u] = e }
        }
        return out
    }

    private const val BUNDLE_COLS = "id,slug,name,description,price_coins,original_price_coins,banner_url,rarity,is_limited,available_from,available_until,created_at"

    private fun time(o: JsonObject, k: String): Long? =
        o.str(k)?.let { runCatching { java.time.OffsetDateTime.parse(it).toInstant().toEpochMilli() }.getOrNull() }

    /** Bundle yang sedang dijual (aktif dan di dalam jendela waktu), urut sesuai panel admin. Gagal jaringan → melempar galat (layar menampilkan coba lagi). */
    suspend fun bundles(): List<CosmeticBundle> {
        val arr = Supa.rest(
            "cosmetic_bundles?is_active=eq.true&select=$BUNDLE_COLS,cosmetic_bundle_items(cosmetic_items($COLS))&order=sort_order.asc,created_at.desc&limit=50",
        ) as? JsonArray ?: return emptyList()
        val now = System.currentTimeMillis()
        return arr.mapNotNull { e ->
            val o = e as? JsonObject ?: return@mapNotNull null
            val id = o.str("id") ?: return@mapNotNull null
            val price = (o["price_coins"] as? JsonPrimitive)?.intOrNull ?: return@mapNotNull null
            val from = time(o, "available_from"); val until = time(o, "available_until")
            if ((from != null && now < from) || (until != null && now >= until)) return@mapNotNull null
            val items = (o["cosmetic_bundle_items"] as? JsonArray).orEmpty()
                .mapNotNull { ((it as? JsonObject)?.get("cosmetic_items") as? JsonObject)?.let(::parse) }
                .distinctBy { it.id }
                .sortedBy { TYPE_ORDER.indexOf(it.type).let { i -> if (i < 0) 9 else i } }
            if (items.isEmpty()) return@mapNotNull null
            CosmeticBundle(
                id, o.str("slug").orEmpty(), o.str("name").orEmpty(), o.str("description").orEmpty(), price,
                (o["original_price_coins"] as? JsonPrimitive)?.intOrNull, o.str("banner_url")?.takeIf { it.startsWith("https://") },
                o.str("rarity") ?: "epic", o.bool("is_limited"), until, items,
                time(o, "created_at")?.let { now - it < ShopNews.BUNDLE_DAYS * 86_400_000L } ?: false,
            )
        }
    }

    private val TYPE_ORDER = listOf(FRAME, NAMEPLATE, EFFECT)

    /** Diskon toko aktif (0–100 persen) dari promo event. Gagal → 0 (server tetap menghitung harga sebenarnya saat membeli). */
    suspend fun shopDiscount(): Int =
        runCatching { (Supa.rpc("get_active_shop_discount") as? JsonPrimitive)?.intOrNull }.getOrNull()?.coerceIn(0, 100) ?: 0

    /** Harga setelah diskon, dibulatkan ke atas, sama persis dengan perhitungan server (ceil(harga × (100 − diskon) / 100)). */
    fun discounted(price: Int, discount: Int): Int {
        val d = discount.coerceIn(0, 100)
        return ((price.toLong() * (100 - d) + 99) / 100).toInt()
    }

    private fun purchaseResult(r: JsonObject?, def: String, total: Int): CosmeticPurchase {
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: def)
        val coins = (r["coins"] as? JsonPrimitive)?.intOrNull
        return CosmeticPurchase(coins, (r["items_added"] as? JsonPrimitive)?.intOrNull ?: total, (r["items_total"] as? JsonPrimitive)?.intOrNull ?: total)
    }

    /** Beli bundle (supabase/nn-cosmetics-v2.sql purchase_bundle): koin dipotong sekali di server, item yang sudah dimiliki dilewati. */
    suspend fun buyBundle(b: CosmeticBundle): CosmeticPurchase =
        purchaseResult(Supa.rpc("purchase_bundle", buildJsonObject { put("p_bundle_id", b.id) }) as? JsonObject, "Gagal membeli bundle. Coba lagi.", b.items.size)

    /** Beli satu item toko (purchase_cosmetic). */
    suspend fun buyItem(item: CosmeticItem): CosmeticPurchase =
        purchaseResult(Supa.rpc("purchase_cosmetic", buildJsonObject { put("p_item_id", item.id) }) as? JsonObject, "Gagal membeli item. Coba lagi.", 1)

    /** Pasang ([item] != null) atau lepas (null) satu slot milik sendiri (supabase/nn-cosmetics-equip.sql). */
    suspend fun equip(type: String, item: CosmeticItem?) {
        val r = Supa.rpc("nn_cosmetic_equip", buildJsonObject { put("p_slot", type); if (item != null) put("p_item", item.id) }) as? JsonObject
        if (r == null || !r.bool("ok")) throw ApiError(r?.str("error") ?: "Gagal memasang item.")
    }
}
